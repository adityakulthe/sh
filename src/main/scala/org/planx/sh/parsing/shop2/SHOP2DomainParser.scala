package org.planx.sh.parsing.shop2

import grizzled.slf4j.Logging
import org.planx.sh.problem._
import org.planx.sh.solving._
import org.planx.sh.utility.{DomainRequirements, Messaging}
import org.planx.sh.{problem, solving}

import java.io.InputStream
import scala.collection.mutable.Set
import scala.io.Source._

/**
 * SHOP2 Domain Parser
 * Parses SHOP2 domain specifications (defdomain) into the SH internal representation.
 * SHOP2 uses Lisp-style syntax with :operator and :method constructs.
 */
class SHOP2DomainParser extends SHOP2Parser with ExpressionConversions with Logging {

  domain_parser_on = true
  var dtypes: List[DomainType] = List()

  // SHOP2 domain: (defdomain domain-name operators-and-methods)
  lazy val domain = "(" ~> "defdomain" ~> domain_name ~ structure_def <~ ")" ^^ {
    case dn ~ sd => {
      val tasks: Set[(DomainTask, List[DomainMethod])] = Set()
      val operators: Set[DomainOperator] = Set()
      val axioms: Set[Axiom] = Set()
      
      for (element <- sd) element match {
        case t: (DomainTask, List[DomainMethod]) => tasks.update(t, true)
        case o: DomainOperator => operators.update(o, true)
        case a: Axiom => axioms.update(a, true)
      }

      // SHOP2 doesn't have explicit requirements, types, predicates, functions
      Domain(dn, List(), List(), List(), List(), operators.toList.reverse, tasks.toList, axioms.toList)
    }
  }

  lazy val domain_name = name

  // Structure definition: operators and methods
  lazy val structure_def: Parser[List[Any]] = rep(element)
  lazy val element = operator_def | method_def | axiom_def

  // SHOP2 Operator: (:operator (head) preconditions delete-list add-list [cost])
  lazy val operator_def = "(" ~> ":operator" ~> operator_head ~ precondition_list ~ delete_list ~ add_list ~ opt(operator_cost) <~ ")" ^^ {
    case oh ~ pre ~ del ~ add ~ cost => {
      val operatorName = oh._1
      val params = oh._2
      
      val typeExprs: List[Expression] = params map (p => ExpressionAtomic(p._type, Bindable(List(p))))
      
      // Convert predicates to expressions, handling external calls
      val preExprs: List[Expression] = pre.map {
        case p: Predicate => ExpressionAtomic(p.name, Bindable(p.arguments))
        case e: Expression => e
        case _ => solving.ExpressionNil()
      }
      
      val precondition = preExprs match {
        case Nil => createExpressionAnd(typeExprs)
        case _ => createExpressionAnd(createExpressionAnd(preExprs) :: typeExprs)
      }
      
      val addEffects = add.collect { case p: Predicate => problem.Add(p) }
      val delEffects = del.collect { case p: Predicate => problem.Delete(p) }
      
      val costValue = cost.getOrElse(0.0)
      
      problem.DomainOperator(operatorName, params, precondition, addEffects, delEffects, List(), costValue)
    }
  }
  
  // Operator cost (optional)
  lazy val operator_cost = number ^^ { n => n.toDouble }

  lazy val operator_head = "(" ~> name ~ opt(terms) <~ ")" ^^ {
    case n ~ Some(t) => {
      val vars = t.collect { case v: Var => v }
      dvars ++= vars
      (n, vars)
    }
    case n ~ None => (n, List())
  }

  lazy val precondition_list = "(" ~> rep(precondition_element) <~ ")" | "(" ~> ")" ^^ {_ => List()}
  lazy val delete_list = "(" ~> rep(atomic_formula) <~ ")" | "(" ~> ")" ^^ {_ => List()}
  lazy val add_list = "(" ~> rep(atomic_formula) <~ ")" | "(" ~> ")" ^^ {_ => List()}
  
  // Precondition elements can include external calls
  lazy val precondition_element: Parser[Any] = external_call | atomic_formula
  
  // External function calls: (call function-name args...)
  lazy val external_call = "(" ~> "call" ~> name ~ opt(terms) <~ ")" ^^ {
    case fname ~ Some(args) => {
      // External calls are parsed but treated as predicates for now
      Predicate(fname, args)
    }
    case fname ~ None => Predicate(fname, List())
  }
  
  // Eval expression: (eval lisp-expression)
  lazy val eval_call = "(" ~> "eval" ~> rep(term) <~ ")" ^^ {
    case terms => {
      // Eval expressions are parsed but treated as predicates for now
      Predicate("eval", terms)
    }
  }
  
  // Assign expression: (assign variable value)
  lazy val assign_call = "(" ~> "assign" ~> variable ~ term <~ ")" ^^ {
    case v ~ t => {
      // Assign expressions are parsed but treated as predicates for now
      val varTerm = Var(Symbol(v))
      Predicate("assign", List(varTerm, t))
    }
  }

  // SHOP2 Method: (:method (head) preconditions task-list)
  lazy val method_def = "(" ~> ":method" ~> method_head ~ rep(method_case) <~ ")" ^^ {
    case mh ~ cases => {
      val taskName = mh._1
      val params = mh._2
      
      val task = DomainTask(taskName, params)
      val methods = cases.map { case (pre, tl) =>
        val precondition = pre match {
          case ExpressionNil() => createExpressionAnd(params map (p => (p._type -> p)))
          case _ => createExpressionAnd(pre :: (params map (p => (p._type -> p))))
        }
        problem.DomainMethod("", precondition, tl)
      }
      
      (task, methods)
    }
  }

  lazy val method_head = "(" ~> name ~ opt(terms) <~ ")" ^^ {
    case n ~ Some(t) => {
      val vars = t.collect { case v: Var => v }
      dvars ++= vars
      (n, vars)
    }
    case n ~ None => (n, List())
  }

  lazy val method_case = method_precondition ~ opt(sort_by_clause) ~ method_task_list ^^ {
    case pre ~ sortBy ~ tl => (pre, tl)
  }

  lazy val method_precondition = "(" ~> rep(precondition_element) <~ ")" ^^ {
    case preds => if (preds.isEmpty) ExpressionNil() else createExpressionAnd(preds.collect {
      case p: Predicate => p.name -> p.arguments
      case ec: ExpressionComparison => ec
    })
  } | "(" ~> ")" ^^ {_ => ExpressionNil()}
  
  // Sort-by clause for ordering variable bindings
  lazy val sort_by_clause = ":sort-by" ~> "(" ~> comparator ~ variable <~ ")"
  lazy val comparator = "#'<" | "#'>" | "#'="
  
  // Collection operations
  lazy val setof_expr = "(" ~> "setof" ~> variable ~ atomic_formula <~ ")" ^^ {
    case v ~ pred => {
      // SetOf expressions are parsed but treated as predicates for now
      val varTerm = Var(Symbol(v))
      Predicate("setof", List(varTerm))
    }
  }
  
  lazy val bagof_expr = "(" ~> "bagof" ~> variable ~ atomic_formula <~ ")" ^^ {
    case v ~ pred => {
      // BagOf expressions are parsed but treated as predicates for now
      val varTerm = Var(Symbol(v))
      Predicate("bagof", List(varTerm))
    }
  }

  lazy val method_task_list = task_list

  // SHOP2 Axiom: (:- (head) body)
  lazy val axiom_def = "(" ~> ":-" ~> proper_predicate ~ axiom_body <~ ")" ^^ {
    case pp ~ ab => new Axiom(pp.name, Bindable(pp.arguments)) {
      ab map (t => test(t))
    }
  }

  lazy val axiom_body = rep1(atomic_formula) ^^ {
    case preds => preds.collect {
      case p: Predicate => p.name -> p.arguments
      case ec: ExpressionComparison => ec
    }
  }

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

object SHOP2DomainParser extends SHOP2DomainParser {
  private def parseStringToObject(input: String) = {
    info(Messaging.printPlanningSystemMessage + "Processing the SHOP2 domain specification.")
    val lexicalInput = new lexical.Scanner(input)
    phrase(domain)(lexicalInput) match {
      case Success(result, _) => {
        info(Messaging.printPlanningSystemMessage + "The SHOP2 domain specification is correctly processed.")
        Some(result).get
      }
      case Failure(msg, next) => error(Messaging.printPlanningSystemMessage + "Processing failed. Failure at [" + next.pos.line +"."+ next.pos.column + "]: " + msg)
      case Error(msg, next) => error(Messaging.printPlanningSystemMessage + "Processing failed. Error at ["+ next.pos.line +"."+ next.pos.column + "]: " + msg)
    }
  }

  private def parseFileToObject(file: String) = parseStringToObject(fromFile(file).mkString)

  private def parseInputStreamToObject(is: InputStream) = parseStringToObject(fromInputStream(is).mkString)

  def processDomainInputStreamToObject(is: InputStream) = parseInputStreamToObject(is) match {
    case d: Domain => d
    case a => throw new RuntimeException(Messaging.printPlanningSystemMessage + "SHOP2 domain processing failed.")
  }

  def processDomainFileToObject(file: String) = parseFileToObject(file) match {
    case d: Domain => d
    case a => throw new RuntimeException(Messaging.printPlanningSystemMessage + "SHOP2 domain processing failed.")
  }

  def processDomainStringToObject(input: String) = parseStringToObject(input) match {
    case d: Domain => d
    case _ => throw new RuntimeException(Messaging.printPlanningSystemMessage + "SHOP2 domain processing failed.")
  }

  def checkDomainStringSyntax(input: String) = {
    info(Messaging.printPlanningSystemMessage + "Processing the SHOP2 domain specification.")
    phrase(domain)(new lexical.Scanner(input)) match {
      case Success(result, _) => info(Messaging.printPlanningSystemMessage + "The SHOP2 domain specification is correctly formulated.")
      case Failure(msg, next) => error(Messaging.printPlanningSystemMessage + "Processing failed. Failure at [" + next.pos.line +"."+ next.pos.column + "]: " + msg)
      case Error(msg, next) => error(Messaging.printPlanningSystemMessage + "Processing failed. Error at ["+ next.pos.line +"."+ next.pos.column + "]: " + msg)
    }
  }

  def checkDomainFileSyntax(file: String) = checkDomainStringSyntax(fromFile(file).mkString)
}

// Made with Bob
