package org.planx.sh.parsing.hddl

import grizzled.slf4j.Logging
import org.planx.sh.problem._
import org.planx.sh.solving._
import org.planx.sh.utility.{DomainRequirements, Messaging}
import org.planx.sh.{problem, solving}

import java.io.InputStream
import scala.collection.mutable.Set
import scala.io.Source._

/**
 * HDDL Domain Parser
 * Parses HDDL domain specifications into the SH internal representation.
 * HDDL extends PDDL with hierarchical task network constructs.
 */
class HDDLDomainParser extends HDDLParser with ExpressionConversions with Logging {

  domain_parser_on = true
  var dtypes: List[DomainType] = List()

  lazy val domain = "(" ~> "define" ~> domain_name ~ require_def ~ types_def ~ predicates_def ~ functions_def ~ structure_def <~ ")" ^^ {
    case dn ~ rd ~ td ~ pd ~ fd ~ sd => {
      val tasks: scala.collection.mutable.Map[String, (DomainTask, List[DomainMethod])] = scala.collection.mutable.Map()
      val operators: Set[DomainOperator] = Set()
      val axioms: Set[Axiom] = Set()
      for (element <- sd) element match {
        case t: (DomainTask, List[DomainMethod]) => {
          val taskName = t._1.name
          // Merge methods for the same task
          if (tasks.contains(taskName)) {
            val existing = tasks(taskName)
            tasks(taskName) = (existing._1, existing._2 ::: t._2)
          } else {
            tasks(taskName) = t
          }
        }
        case o: DomainOperator => operators.update(o, true)
        case a: Axiom => axioms.update(a, true)
      }

      // Debug output
      info(s"[HDDL Domain] Parsed ${operators.size} operators:")
      operators.foreach(op => info(s"  Operator: ${op.name} with ${op.parameters.size} parameters"))
      info(s"[HDDL Domain] Parsed ${tasks.size} tasks:")
      tasks.foreach { case (taskName, (task, methods)) =>
        info(s"  Task: ${task.name} with ${task.parameters.size} parameters and ${methods.size} methods")
        methods.foreach(m => info(s"    Method: ${m.name}, precondition: ${m.precondition}"))
      }

      Domain(dn, rd, td, pd, fd, operators.toList.reverse, tasks.values.toList, axioms.toList)
    }
  }

  lazy val domain_name = "(" ~> "domain" ~> name <~ ")"

  // Types definition
  lazy val types_def = opt(types_def_helper) ^^ {
    case Some(types) => {
      val temp_types = types.flatten
      dtypes = createDomainTypes(temp_types, temp_types)
      dtypes
    }
    case None => List()
  }

  lazy val types_def_helper = "(" ~> ":types" ~> rep(typed_list) <~ ")"
  lazy val typed_list = rep1(name) ~ opt(supertype) ^^ {
    case type_names ~ Some(st) => type_names map (tn => DomainType(tn, st))
    case type_names ~ None => type_names map (tn => DomainType(tn, DomainRequirements.NOTYPE))
  }

  // Predicates definition
  lazy val predicates_def = opt(predicates_def_helper) ^^ {
    case Some(predicates) => dpredicates = predicates; dpredicates
    case None => List()
  }

  lazy val predicates_def_helper = "(" ~> ":predicates" ~> rep1(atomic_formula_skeleton) <~ ")"
  lazy val atomic_formula_skeleton = "(" ~> predicate_name ~ predicate_args <~ ")" ^^ {
    case pn ~ pa => {
      val args = pa.flatten
      val argsTypes: Set[(Int, String)] = Set()
      for(arg <- args){
        argsTypes.update((args.indexOf(arg), arg._type), true)
        for(dtype <- dtypes){
          if(arg._type.equals(dtype.supertype)) argsTypes.update((args.indexOf(arg), dtype.name), true)
        }
      }
      Predicate(pn, pa.flatten, argsTypes)
    }}

  lazy val predicate_args = rep(typed_list_variable)

  lazy val typed_list_variable = rep1(variable) ~ opt(supertype) ^^ {
    case variables ~ Some(st) => variables map (v => {
      val temp = Var(Symbol(v), st)
      dvars += temp
      temp
    })
    case variables ~ None => variables map (v => {
      val temp = Var(Symbol(v))
      dvars += temp
      temp
    })
  }

  // Functions definition
  lazy val functions_def = opt(functions_def_helper) ^^ {
    case Some(functions) => dfunctions = functions.flatten; dfunctions
    case None => List()
  }

  lazy val functions_def_helper = "(" ~> ":functions" ~> function_typed_list <~ ")"
  lazy val function_typed_list = rep(function_typed_list_helper)

  lazy val function_typed_list_helper: Parser[List[solving.Function]] = rep1(atomic_function_skeleton) ~ opt(function_type) ^^ {
    case afss ~ Some(ft) => {
      afss map (afs => {
        var typeExpr: List[Expression] = List()
        for(arg <- afs._2)
          typeExpr = (arg._type -> arg) :: typeExpr

        solving.Function(afs._1, afs._2, ft, typeExpr)
      })
    }
    case affs ~ None => affs map (afs => {
      var typeExpr: List[Expression] = List()
      for(arg <- afs._2)
        typeExpr = (arg._type -> arg) :: typeExpr

      solving.Function(afs._1, afs._2, DomainRequirements.NUMBER, typeExpr)
    })
  }

  lazy val atomic_function_skeleton = "(" ~> function_symbol ~ function_args <~ ")" ^^ {
    case fs ~ fa => (fs, fa.flatten)
  }

  lazy val function_args = rep(typed_list_variable)
  lazy val function_type = "-" ~> name

  // Structure definition: actions, tasks, methods, constraints
  lazy val structure_def: Parser[List[Any]] = rep1(element)
  lazy val element = action_def | task_def | method_def | derived_def | constraint_def

  // Action definition
  lazy val action_def = "(" ~> ":action" ~> name ~ parameters_def ~ action_body <~ ")" ^^ {
    case an ~ pd ~ ab => {
      val params = pd.flatten

      val pre = ab._1 match {
        case a: ExpressionNil => createExpressionAnd(params map (p => (p._type -> p)))
        case _ => createExpressionAnd(ab._1 :: (params map (p => (p._type -> p))))
      }

      problem.DomainOperator(an, params, pre, ab._2, ab._3, ab._4, ab._5)
    }
  }

  lazy val parameters_def = ":parameters" ~> "(" ~> parameters <~ ")"
  lazy val parameters = rep(typed_list_variable)

  lazy val action_body = pre_def ~ effect_def ~ opt(conditional_effects_def) ~ cost ^^ {
    case pd ~ ed ~ ced ~ c => {
      var del: List[Effect] = List()
      var add: List[Effect] = List()
      var assignment: List[Assignment] = List()
      for (e <- ed) e match {
        case _add: Add => add = _add :: add
        case _del: Delete => del = _del :: del
        case _forall: ForallEffect => if(_forall.addList) add = _forall :: add else del = _forall :: del
        case _assignment: Assignment => assignment = _assignment :: assignment
        case _empty: EmptyEffect =>
      }
      // Conditional effects are stored but not yet fully integrated
      (pd, add, del, assignment, c)
    }
  }
  
  // Conditional effects for HDDL
  lazy val conditional_effects_def = ":conditional-effects" ~> "(" ~> rep(conditional_effect) <~ ")"
  lazy val conditional_effect = "(" ~> "when" ~> pre ~ effect <~ ")"

  // Precondition
  lazy val pre_def = ":precondition" ~> pre
  lazy val pre: Parser[Expression] = pre_atomic_formula | pre_and | pre_not | pre_or | pre_imply | pre_forall | pre_comp | pre_empty

  lazy val pre_empty = "(" ~> ")" ^^ {_ => ExpressionNil()}

  lazy val pre_atomic_formula = atomic_formula ^^ {
    case p: Predicate => (p.name -> p.arguments)
    case c: ExpressionComparison => c
  }

  lazy val pre_and = "(" ~> "and" ~> rep(pre) <~ ")" ^^ {exprs => createExpressionAnd(exprs)}
  lazy val pre_not = "(" ~> "not" ~> pre <~ ")" ^^ {expr => ExpressionNot(expr)}
  lazy val pre_or = "(" ~> "or" ~> rep(pre) <~ ")" ^^ {exprs => createExpressionOr(exprs)}
  lazy val pre_imply = "(" ~> "imply" ~> pre ~ pre <~ ")" ^^ {case expr1 ~ expr2 => ExpressionImply(expr1, expr2)}
  lazy val pre_forall = "(" ~> "forall" ~> pre_forall_parameters ~ pre <~ ")" ^^ {
    case pfp ~ expr2 => {
      val expr1 = createExpressionAnd(pfp.flatten map (darg => (darg._type -> darg)))
      ExpressionForall(pfp.flatten, expr1, expr2)
    }}

  lazy val pre_comp = "(" ~> binary_comp ~ f_exp ~ f_exp <~ ")" ^^ {case comp ~ fe1 ~ fe2 => ExpressionComparison(Comparison(comp, fe1 :: fe2 :: List()))}

  lazy val binary_comp = "=" | "<" | "<=" | ">" | ">=" | "!="
  lazy val f_exp: Parser[FunExpression] = term | f_exp_binary_op | f_exp_multi_op | f_exp_min | f_exp_max | f_exp_abs | f_exp_sqrt | f_exp_f_head

  lazy val f_exp_number = number ^^ {case _n => Number(_n.toDouble)}
  lazy val f_exp_binary_op = "(" ~> binary_op ~ f_exp ~ f_exp <~ ")" ^^ {case op ~ fe1 ~ fe2 => Operation(op, fe1 :: fe2 :: List())}
  lazy val f_exp_multi_op = "(" ~> multi_op ~ f_exp ~ rep1(f_exp) <~ ")"  ^^ {case op ~ fe1 ~ fe2 => Operation(op, fe1 :: fe2)}
  lazy val f_exp_min = "(" ~> "-" ~> f_exp <~ ")" ^^ {case fe => Operation("-", fe :: List())}
  lazy val f_exp_max = "(" ~> "max" ~> f_exp ~ f_exp <~ ")" ^^ {case fe1 ~ fe2 => Operation("max", fe1 :: fe2 :: List())}
  lazy val f_exp_abs = "(" ~> "abs" ~> f_exp <~ ")" ^^ {case fe => Operation("abs", fe :: List())}
  lazy val f_exp_sqrt = "(" ~> "sqrt" ~> f_exp <~ ")" ^^ {case fe => Operation("sqrt", fe :: List())}

  lazy val binary_op = multi_op | "-" | "/" | "^"
  lazy val multi_op = "*" | "+"

  lazy val pre_forall_parameters = "(" ~> parameters <~ ")"

  // Effect
  lazy val effect_def: Parser[List[Effect]] = ":effect" ~> effect
  lazy val effect = c_effect_and | c_effect ^^ {e => List(e)}
  lazy val c_effect_and: Parser[List[Effect]] = "(" ~> "and" ~> rep(c_effect) <~ ")"

  lazy val c_effect: Parser[Effect] = p_effect | c_effect_forall

  lazy val c_effect_forall: Parser[Effect] = "(" ~> "forall" ~> (c_effect_forall_when | c_effect_forall_basic) <~ ")"

  lazy val c_effect_forall_basic = c_effect_forall_parameters ~ effect ^^ {
    case cefp ~ e => {
      val expr = createExpressionAnd(cefp.flatten map (darg => (darg._type -> darg)))
      e.head match {
        case add: Add => ForallEffect(expr, e)
        case del: Delete => problem.ForallEffect(expr, e, false)
        case assignOp: NumericAssignment => problem.ForallEffect(expr, e)
      }
    }
  }
  
  lazy val c_effect_forall_when = c_effect_forall_parameters ~ c_effect_when ^^ {
    case cefp ~ w => {
      val typeExpr = createExpressionAnd(cefp.flatten map (darg => (darg._type -> darg)))
      val expr = ExpressionAnd(typeExpr, w._1)
      w._2.head match {
        case add: Add => problem.ForallEffect(expr, w._2)
        case del: Delete => problem.ForallEffect(expr, w._2, false)
        case assignOp: NumericAssignment => problem.ForallEffect(expr, w._2)
      }
    }
  }

  lazy val c_effect_when = "(" ~> "when" ~> pre ~ effect <~ ")"
  lazy val c_effect_forall_parameters = "(" ~> parameters <~ ")"

  lazy val p_effect: Parser[Effect] = p_effect_delete | p_effect_add | p_effect_numeric | p_effect_object | p_empty

  lazy val p_effect_delete = "(" ~> "not" ~> atomic_formula <~ ")" ^^ {case del: Predicate => problem.Delete(del)}
  lazy val p_effect_add = atomic_formula ^^ {case add: Predicate => problem.Add(add)}
  lazy val p_effect_numeric = "(" ~> assign_op ~ f_exp_f_head ~ f_exp <~ ")" ^^ {case ap ~ fefh ~ fe => NumericAssignment(ap, fefh, fe)}
  lazy val p_effect_object = "(" ~> "assign" ~> f_exp_f_head ~ p_effect_object_helper <~ ")" ^^ {case fefh ~ peoh => problem.ObjectAssignment(fefh, peoh)}
  lazy val p_effect_object_helper = "undefined" ^^ {_ => Constant("undefined")} | term
  lazy val p_empty = "(" ~> ")" ^^ {_ => EmptyEffect()}
  
  lazy val cost = opt(number) ^^ {
    case Some(t) => t.toDouble
    case None => 0.0
  }

  // Task definition (HDDL-specific) - supports both inline methods and standalone task declarations
  lazy val task_def = "(" ~> ":task" ~> name ~ parameters_def ~ task_body <~ ")" ^^ {
    case tn ~ pd ~ tb => {
      val params = pd.flatten

      (DomainTask(tn, params),
        tb.map(m => {
          val pre = m._2 match {
            case a: ExpressionNil => createExpressionAnd(params map (p => (p._type -> p)))
            case _ => createExpressionAnd(m._2 :: (params map (p => (p._type -> p))))
          }
          problem.DomainMethod(m._1, pre, m._3)
        })
      )
    }
  }
  
  // Task body can be empty (for standalone task declarations) or contain inline methods
  lazy val task_body = rep(method)

  // Top-level method definition (HDDL-specific) - for methods defined separately from tasks
  lazy val method_def = "(" ~> ":method" ~> name ~ parameters_def ~ method_task ~ pre_def ~ opt(method_constraints) ~ tasks <~ ")" ^^ {
    case mn ~ pd ~ mt ~ pre ~ mc ~ tl => {
      val params = pd.flatten
      val precondition = pre match {
        case a: ExpressionNil => createExpressionAnd(params map (p => (p._type -> p)))
        case _ => createExpressionAnd(pre :: (params map (p => (p._type -> p))))
      }
      
      // Extract task name and arguments from method_task predicate
      val (taskName, taskArgs) = mt match {
        case p: Predicate => (p.name, p.arguments.collect { case v: Var => v })
        case other => throw new RuntimeException(s"Invalid method :task expression: $other")
      }
      
      (DomainTask(taskName, taskArgs),
        List(problem.DomainMethod(mn, precondition, tl))
      )
    }
  }
  
  // Method task reference (e.g., ":task (do_put_on ?x ?y)")
  lazy val method_task = ":task" ~> atomic_formula

  // Method definition (HDDL-specific) with optional constraints
  lazy val method: Parser[(String, Expression, TaskList)] = "(" ~> ":method" ~> opt(name) ~ pre_def ~ opt(method_constraints) ~ tasks <~ ")" ^^ {
    case Some(mn) ~ pd ~ mc ~ t => (mn, pd, t)
    case None ~ pd ~ mc ~ t => ("", pd, t)
  }
  
  // Method constraints for temporal ordering
  lazy val method_constraints = ":constraints" ~> "(" ~> rep(temporal_constraint) <~ ")"
  lazy val temporal_constraint = "(" ~> temporal_relation ~ name ~ name <~ ")"
  lazy val temporal_relation = "before" | "after" | "between" | "during"

  lazy val tasks = (":tasks" | ":ordered-subtasks" | ":subtasks" | ":ordered-tasks") ~> task_list

  // Derived predicates
  lazy val derived_def = "(" ~> ":derived" ~> proper_predicate ~ axiom_tail <~ ")" ^^ {
    case pp ~ at => new Axiom(pp.name, Bindable(pp.arguments)) {
      at map (t => test(t))
    }
  }

  lazy val axiom_tail = rep1(pre)
  
  // Constraint definitions for HDDL
  lazy val constraint_def = "(" ~> ":constraints" ~> rep(constraint) <~ ")" ^^ {
    case constraints => {
      // Constraints are parsed but not yet fully integrated into Domain
      // Return empty axiom as placeholder
      new Axiom("constraint", Bindable(List())) {}
    }
  }
  
  lazy val constraint = state_constraint | temporal_constraint_def
  lazy val state_constraint = pre
  lazy val temporal_constraint_def = "(" ~> temporal_relation ~ name ~ name <~ ")"

  // Helper methods
  private def createDomainTypes(base: List[DomainType], derived: List[DomainType]): List[DomainType] = {
    if(derived.isEmpty) base
    else {
      val t = for {
        t1 <- base
        t2 <- derived
        if(t1.supertype.equals(t2.name))
      } yield DomainType(t1.name, t2.supertype)

      createDomainTypes(base ::: t, t)
    }
  }

  private def createExpressionAnd(exprs: List[Expression]): Expression = exprs match {
    case expr1 :: expr2 :: _exprs => ExpressionAnd(expr1, createExpressionAnd(expr2 :: _exprs))
    case _expr :: Nil => _expr
    case Nil => ExpressionNil()
  }

  private def createExpressionOr(exprs: List[Expression]): Expression = exprs match {
    case expr1 :: expr2 :: _exprs => ExpressionOr(expr1, createExpressionOr(expr2 :: _exprs))
    case _expr :: Nil => _expr
    case Nil => ExpressionNil()
  }
}

object HDDLDomainParser extends HDDLDomainParser {
  private def parseStringToObject(input: String) = {
    info(Messaging.printPlanningSystemMessage + "Processing the HDDL domain specification.")
    val parser = new HDDLDomainParser
    val lexicalInput = new parser.lexical.Scanner(input)
    parser.phrase(parser.domain)(lexicalInput) match {
      case parser.Success(result, _) => {
        info(Messaging.printPlanningSystemMessage + "The HDDL domain specification is correctly processed.")
        Some(result).get
      }
      case parser.Failure(msg, next) => error(Messaging.printPlanningSystemMessage + "Processing failed. Failure at [" + next.pos.line +"."+ next.pos.column + "]: " + msg)
      case parser.Error(msg, next) => error(Messaging.printPlanningSystemMessage + "Processing failed. Error at ["+ next.pos.line +"."+ next.pos.column + "]: " + msg)
    }
  }

  private def readFile(file: String): String = {
    val src = fromFile(file)
    try src.mkString finally src.close()
  }

  private def parseFileToObject(file: String) = parseStringToObject(readFile(file))

  private def parseInputStreamToObject(is: InputStream) = {
    val src = fromInputStream(is)
    try parseStringToObject(src.mkString)
    finally {
      try src.close() finally is.close()
    }
  }

  def processDomainInputStreamToObject(is: InputStream) = parseInputStreamToObject(is) match {
    case d: Domain => d
    case a => throw new RuntimeException(Messaging.printPlanningSystemMessage + s"HDDL domain processing failed. Got: ${a.getClass.getName}")
  }

  def processDomainFileToObject(file: String) = parseFileToObject(file) match {
    case d: Domain => d
    case a => throw new RuntimeException(Messaging.printPlanningSystemMessage + "HDDL domain processing failed.")
  }

  def processDomainStringToObject(input: String) = parseStringToObject(input) match {
    case d: Domain => d
    case _ => throw new RuntimeException(Messaging.printPlanningSystemMessage + "HDDL domain processing failed.")
  }

  def checkDomainStringSyntax(input: String) = {
    info(Messaging.printPlanningSystemMessage + "Processing the HDDL domain specification.")
    val parser = new HDDLDomainParser
    parser.phrase(parser.domain)(new parser.lexical.Scanner(input)) match {
      case parser.Success(result, _) => info(Messaging.printPlanningSystemMessage + "The HDDL domain specification is correctly formulated.")
      case parser.Failure(msg, next) => error(Messaging.printPlanningSystemMessage + "Processing failed. Failure at [" + next.pos.line +"."+ next.pos.column + "]: " + msg)
      case parser.Error(msg, next) => error(Messaging.printPlanningSystemMessage + "Processing failed. Error at ["+ next.pos.line +"."+ next.pos.column + "]: " + msg)
    }
  }

  def checkDomainFileSyntax(file: String) = checkDomainStringSyntax(readFile(file))
}

