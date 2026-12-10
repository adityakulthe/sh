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

  // SHOP2 domain: (defdomain domain-name operators-and-methods) or (defdomain domain-name (operators-and-methods))
  lazy val domain = "(" ~> "defdomain" ~> domain_name ~ domain_body <~ ")" ^^ {
    case dn ~ sd => {
      val tasks: scala.collection.mutable.Map[String, (DomainTask, List[DomainMethod])] = scala.collection.mutable.Map()
      val operators: Set[DomainOperator] = Set()
      val axioms: Set[Axiom] = Set()
      val predicates: scala.collection.mutable.Set[String] = scala.collection.mutable.Set()
      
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
          
          // Extract predicates from method preconditions
          t._2.foreach { method =>
            extractPredicatesFromExpression(method.precondition, predicates)
          }
        }
        case o: DomainOperator => {
          operators.update(o, true)
          // Extract predicates from operator preconditions and effects
          extractPredicatesFromExpression(o.precondition, predicates)
          o.add.foreach {
            case problem.Add(p) => predicates += p.name
            case _ =>
          }
          o.delete.foreach {
            case problem.Delete(p) => predicates += p.name
            case _ =>
          }
        }
        case a: Axiom => axioms.update(a, true)
      }

      // Create predicate list from extracted names
      val predicateList = predicates.toList.map(pname => Predicate(pname, List()))
      
      // SHOP2 doesn't have explicit types, so create a default "object" type
      val defaultType = DomainType("object", DomainRequirements.NOTYPE)
      
      // Debug output
      info(s"[SHOP2 Domain] Parsed ${operators.size} operators:")
      operators.foreach(op => info(s"  Operator: ${op.name} with ${op.parameters.size} parameters"))
      info(s"[SHOP2 Domain] Parsed ${tasks.size} tasks:")
      tasks.foreach { case (taskName, (task, methods)) =>
        info(s"  Task: ${task.name} with ${task.parameters.size} parameters and ${methods.size} methods")
        methods.foreach(m => info(s"    Method precondition: ${m.precondition}"))
      }
      
      // SHOP2 doesn't have explicit requirements or functions, but we extract predicates and add default type
      Domain(dn, List(), List(defaultType), predicateList, List(), operators.toList.reverse, tasks.values.toList, axioms.toList)
    }
  }
  
  // Helper to extract predicate names from expressions
  private def extractPredicatesFromExpression(expr: Expression, predicates: scala.collection.mutable.Set[String]): Unit = {
    expr match {
      case ExpressionAtomic(name, _) => predicates += name
      case ExpressionAnd(e1, e2) =>
        extractPredicatesFromExpression(e1, predicates)
        extractPredicatesFromExpression(e2, predicates)
      case ExpressionOr(e1, e2) =>
        extractPredicatesFromExpression(e1, predicates)
        extractPredicatesFromExpression(e2, predicates)
      case ExpressionNot(e) => extractPredicatesFromExpression(e, predicates)
      case _ =>
    }
  }
  
  // Domain body can be wrapped in parens or not
  lazy val domain_body = ("(" ~> structure_def <~ ")") | structure_def

  lazy val domain_name = name

  // Structure definition: operators and methods
  lazy val structure_def: Parser[List[Any]] = rep(element)
  lazy val element = operator_def | method_def | axiom_def

  // SHOP2 Operator: (:operator (head) preconditions delete-list add-list [cost])
  lazy val operator_def = "(" ~> ":operator" ~> operator_head ~ precondition_list ~ delete_list ~ add_list ~ opt(operator_cost) <~ ")" ^^ {
    case oh ~ pre ~ del ~ add ~ cost => {
      val operatorName = oh._1
      val params = oh._2
      
      // SHOP2 doesn't have types, so don't add type constraints to preconditions
      // Convert predicates to expressions, handling external calls
      val preExprs: List[Expression] = pre.map {
        case p: Predicate => ExpressionAtomic(p.name, Bindable(p.arguments))
        case e: Expression => e
        case _ => solving.ExpressionNil()
      }
      
      val precondition = preExprs match {
        case Nil => solving.ExpressionNil()
        case _ => createExpressionAnd(preExprs)
      }
      
      val addEffects = add.collect { case p: Predicate => problem.Add(p) }
      val delEffects = del.collect { case p: Predicate => problem.Delete(p) }
      
      val costValue = cost.getOrElse(0.0)
      
      problem.DomainOperator(operatorName, params, precondition, addEffects, delEffects, List(), costValue)
    }
  }
  
  // Operator cost (optional)
  lazy val operator_cost = number ^^ { n => n.toDouble }

  lazy val operator_head = "(" ~> opt("!" | "!!") ~ name ~ opt(terms) <~ ")" ^^ {
    case prefix ~ n ~ Some(t) => {
      // Don't include the ! prefix in the operator name - it's just a syntactic marker
      val vars = t.collect { case v: Var => v }
      dvars ++= vars
      (n, vars)
    }
    case prefix ~ n ~ None => {
      // Don't include the ! prefix in the operator name - it's just a syntactic marker
      (n, List())
    }
  }

  lazy val precondition_list = "(" ~> rep(precondition_element) <~ ")" | "(" ~> ")" ^^ {_ => List()}
  lazy val delete_list = "(" ~> rep(atomic_formula) <~ ")" | "(" ~> ")" ^^ {_ => List()}
  lazy val add_list = "(" ~> rep(atomic_formula) <~ ")" | "(" ~> ")" ^^ {_ => List()}
  
  // Precondition elements can include logical operators, negation, quantifiers, external calls, and atomic formulas
  lazy val precondition_element: Parser[Any] =
    or_formula | and_formula | negated_formula | forall_formula | imply_formula | external_call | atomic_formula

  private def toExpression(elem: Any): Expression = elem match {
    case p: Predicate => ExpressionAtomic(p.name, Bindable(p.arguments))
    case e: Expression => e
    case _ => ExpressionNil()
  }

  // Forall formula: (forall (?v...) precondition-element...)
  lazy val forall_formula: Parser[Expression] = "(" ~> "forall" ~> ("(" ~> rep(variable) <~ ")") ~ rep1(precondition_element) <~ ")" ^^ {
    case _ ~ elems =>
      val exprs = elems.map(toExpression)
      if (exprs.isEmpty) ExpressionNil() else createExpressionAnd(exprs)
  }

  // Imply formula: (imply antecedent consequent)
  lazy val imply_formula: Parser[Expression] = "(" ~> "imply" ~> precondition_element ~ precondition_element <~ ")" ^^ {
    case ant ~ cons => ExpressionOr(ExpressionNot(toExpression(ant)), toExpression(cons))
  }
  
  // Or formula: (or precondition-element...)
  lazy val or_formula = "(" ~> "or" ~> rep(precondition_element) <~ ")" ^^ {
    case elements => {
      val exprs = elements.collect {
        case p: Predicate => ExpressionAtomic(p.name, Bindable(p.arguments))
        case e: Expression => e
      }
      if (exprs.isEmpty) ExpressionNil() else createExpressionOr(exprs)
    }
  }
  
  // And formula: (and precondition-element...)
  lazy val and_formula = "(" ~> "and" ~> rep(precondition_element) <~ ")" ^^ {
    case elements => {
      val exprs = elements.collect {
        case p: Predicate => ExpressionAtomic(p.name, Bindable(p.arguments))
        case e: Expression => e
      }
      if (exprs.isEmpty) ExpressionNil() else createExpressionAnd(exprs)
    }
  }
  
  // Negated formula: (not precondition-element)
  lazy val negated_formula = "(" ~> "not" ~> precondition_element <~ ")" ^^ {
    case pred: Predicate => ExpressionNot(ExpressionAtomic(pred.name, Bindable(pred.arguments)))
    case expr: Expression => ExpressionNot(expr)
  }
  
  // External function calls: (call function-name args...)
  // Function name can be a regular name or a comparison operator
  lazy val external_call = "(" ~> "call" ~> (comparison_op | name) ~ opt(terms) <~ ")" ^^ {
    case op ~ Some(args) if isComparisonOp(op) => {
      // Convert comparison operations to ExpressionComparison for planner evaluation
      if (args.length == 2) {
        // Convert Terms to FunExpression (all Term types implement FunExpression)
        val fe1 = args(0).asInstanceOf[FunExpression]
        val fe2 = args(1).asInstanceOf[FunExpression]
        ExpressionComparison(Comparison(op, fe1 :: fe2 :: List()))
      } else {
        // Invalid comparison - treat as predicate
        Predicate(op, args)
      }
    }
    case fname ~ Some(args) => {
      // Non-comparison external calls are treated as predicates
      Predicate(fname, args)
    }
    case fname ~ None => Predicate(fname, List())
  }
  
  // Comparison operators that can be used in external calls
  lazy val comparison_op = ">" | "<" | ">=" | "<=" | "=" | "!="
  
  // Helper to check if a string is a comparison operator
  private def isComparisonOp(s: String): Boolean = {
    s == ">" || s == "<" || s == ">=" || s == "<=" || s == "=" || s == "!="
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
        // SHOP2 doesn't have types, so don't add type constraints to preconditions
        // Only use the actual preconditions from the method definition
        val precondition = pre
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

  lazy val method_case = opt(name) ~ method_precondition ~ opt(sort_by_clause) ~ method_task_list ^^ {
    case label ~ pre ~ sortBy ~ tl => (pre, tl)  // Label is parsed but not used in internal representation
  }

  lazy val method_precondition = "(" ~> rep(precondition_element) <~ ")" ^^ {
    case preds => if (preds.isEmpty) ExpressionNil() else createExpressionAnd(preds.collect {
      case p: Predicate => p.name -> p.arguments
      case e: Expression => e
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
    val parser = new SHOP2DomainParser
    val lexicalInput = new parser.lexical.Scanner(input)
    parser.phrase(parser.domain)(lexicalInput) match {
      case parser.Success(result, _) => {
        info(Messaging.printPlanningSystemMessage + "The SHOP2 domain specification is correctly processed.")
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
    case a => {
      error(s"SHOP2 domain parsing returned unexpected type: ${a.getClass.getName}")
      error(s"Parse result: $a")
      throw new RuntimeException(Messaging.printPlanningSystemMessage + "SHOP2 domain processing failed.")
    }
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
    val parser = new SHOP2DomainParser
    parser.phrase(parser.domain)(new parser.lexical.Scanner(input)) match {
      case parser.Success(result, _) => info(Messaging.printPlanningSystemMessage + "The SHOP2 domain specification is correctly formulated.")
      case parser.Failure(msg, next) => error(Messaging.printPlanningSystemMessage + "Processing failed. Failure at [" + next.pos.line +"."+ next.pos.column + "]: " + msg)
      case parser.Error(msg, next) => error(Messaging.printPlanningSystemMessage + "Processing failed. Error at ["+ next.pos.line +"."+ next.pos.column + "]: " + msg)
    }
  }

  def checkDomainFileSyntax(file: String) = checkDomainStringSyntax(readFile(file))
}

