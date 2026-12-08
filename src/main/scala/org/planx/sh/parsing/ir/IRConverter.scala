package org.planx.sh.parsing.ir

import org.planx.sh.problem._
import org.planx.sh.solving._

/**
 * Converter utilities for IR.
 * Provides bidirectional conversion between SH objects and IR.
 */
object IRConverter {
  
  /**
   * Convert SH Domain to IR Domain
   */
  def domainToIR(domain: Domain): IRDomain = {
    // Convert operators
    val irOperators = domain._operators.map { op =>
      val (stdAdds, stdDels, condEffects) = extractOperatorEffects(op.add, op.delete)
      IROperator(
        name = op.name,
        parameters = op.parameters.map(termToIRParameter),
        precondition = expressionToIR(op.precondition),
        addEffects = stdAdds,
        deleteEffects = stdDels,
        conditionalEffects = condEffects,
        cost = if (op.cost > 0.0) Some(IRConstantCost(op.cost)) else None
      )
    }
    
    // Convert tasks
    val irTasks = domain.uncoupledTasks.map { case (task, methods) =>
      IRTask(
        name = task.name,
        parameters = task.parameters.map(termToIRParameter),
        methods = methods.map { method =>
          IRMethod(
            name = method.name,
            precondition = expressionToIR(method.precondition),
            taskList = taskListToIR(method.tasks),
            conditionalEffects = List() // Extended in enhanced parsers
          )
        }
      )
    }
    
    IRDomain(
      name = domain.name,
      requirements = domain.requirements,
      types = domain.types.map(t => IRType(t.name, t.supertype)),
      predicates = domain.predicates.map(predicateToIR),
      functions = domain.functions.map(functionToIR),
      operators = irOperators,
      tasks = irTasks,
      axioms = List(), // Axioms are complex, skip for now
      constraints = List(), // Extended in HDDL parser
      derivedPredicates = List() // Extended in HDDL parser
    )
  }
  
  /**
   * Convert SH Problem to IR Problem
   */
  def problemToIR(problem: Problem): IRProblem = {
    IRProblem(
      name = problem.name,
      domainName = problem.domainName,
      requirements = problem.requirements,
      objects = objectsToIR(problem.objects),
      initialState = stateToIR(problem.state),
      goalTasks = taskListToIR(problem.goalTaskList),
      timedInitialLiterals = List() // Extended in HDDL parser
    )
  }
  
  // Helper conversion methods
  
  private def termToIRParameter(term: Term): IRParameter = term match {
    case Var(name, varType) => IRParameter(name.name, varType)
    case _ => IRParameter("unknown", "")
  }
  
  private def predicateToIR(p: Predicate): IRPredicate = {
    IRPredicate(p.name, p.arguments.map(termToIRParameter))
  }
  
  private def functionToIR(f: Function): IRFunction = {
    IRFunction(f.name, f.args.map(termToIRParameter), f.returnType)
  }
  
  private def expressionToIR(expr: Expression): IRExpression = expr match {
    case ExpressionAtomic(name, bindable) =>
      IRAtomic(name, bindable.arguments.map(termToIRTerm))
    case ExpressionAnd(left, right) =>
      IRAnd(expressionToIR(left), expressionToIR(right))
    case ExpressionOr(left, right) =>
      IROr(expressionToIR(left), expressionToIR(right))
    case ExpressionNot(e) =>
      IRNot(expressionToIR(e))
    case ExpressionNil() =>
      IRNil()
    case _ =>
      IRNil() // Default for unsupported expressions
  }
  
  private def extractEffectsFromList(effects: List[Effect]): (List[IREffect], List[IREffect], List[IRConditionalEffect]) = {
    val adds = scala.collection.mutable.ListBuffer[IREffect]()
    val dels = scala.collection.mutable.ListBuffer[IREffect]()
    val conds = scala.collection.mutable.ListBuffer[IRConditionalEffect]()

    def visit(eff: Effect): Unit = eff match {
      case Add(atom) => adds += IRAdd(predicateToIR(atom))
      case Delete(atom) => dels += IRDelete(predicateToIR(atom))
      case ForallEffect(expr, predicates, _) =>
        val nestedAdds = scala.collection.mutable.ListBuffer[IREffect]()
        val nestedDels = scala.collection.mutable.ListBuffer[IREffect]()
        def visitNested(sub: Effect): Unit = sub match {
          case Add(atom) => nestedAdds += IRAdd(predicateToIR(atom))
          case Delete(atom) => nestedDels += IRDelete(predicateToIR(atom))
          case ForallEffect(subExpr, subPreds, _) =>
            val (sa, sd, sc) = extractEffectsFromList(subPreds)
            conds += IRConditionalEffect(expressionToIR(subExpr), sa, sd)
            conds ++= sc
          case _ => ()
        }
        predicates.foreach(visitNested)
        if (nestedAdds.nonEmpty || nestedDels.nonEmpty) {
          conds += IRConditionalEffect(expressionToIR(expr), nestedAdds.toList, nestedDels.toList)
        }
      case _ => () // EmptyEffect and numeric Assignment do not introduce predicate effects
    }

    effects.foreach(visit)
    (adds.toList, dels.toList, conds.toList)
  }

  private def extractOperatorEffects(addList: List[Effect], deleteList: List[Effect]): (List[IREffect], List[IREffect], List[IRConditionalEffect]) = {
    val (a1, d1, c1) = extractEffectsFromList(addList)
    val (a2, d2, c2) = extractEffectsFromList(deleteList)
    (a1 ++ a2, d1 ++ d2, c1 ++ c2)
  }

  private def effectToIR(effect: Effect): IREffect = effect match {
    case Add(atom) => IRAdd(predicateToIR(atom))
    case Delete(atom) => IRDelete(predicateToIR(atom))
    case _ => IRAdd(IRPredicate("empty-effect", List()))
  }
  
  private def termToIRTerm(term: Term): IRTerm = term match {
    case Constant(value) => IRConstant(value)
    case Var(name, varType) => IRVariable(name.name, varType)
    case Number(value) => IRNumber(value)
    case _ => IRConstant("unknown")
  }
  
  private def taskListToIR(taskList: TaskList): IRTaskList = {
    IRTaskList(
      ordering = taskList.ordering,
      tasks = taskList.tasks.map(taskUnifierToIR)
    )
  }
  
  private def taskUnifierToIR(tu: TaskUnifier): IRTaskElement = tu match {
    case p: Predicate =>
      IRTaskAtom(p.name, p.arguments.map(termToIRTerm))
    case tl: TaskList =>
      IRNestedTaskList(taskListToIR(tl))
    case _ =>
      IRTaskAtom("unknown", List())
  }
  
  private def objectsToIR(objects: Objects): IRObjects = {
    val irObjects = objects.objects.map(o => IRObject(o._value, o._type))
    IRObjects(irObjects)
  }
  
  private def stateToIR(state: State): IRState = {
    // Extract facts from state
    val facts = state.atoms.flatMap { case (name, container) =>
      container.byarity.values.flatten.map { args =>
        IRFact(name, args.map(anyToIRTerm).toList)
      }
    }.toList
    IRState(facts)
  }
  
  private def anyToIRTerm(value: Any): IRTerm = value match {
    case s: String => IRConstant(s)
    case n: Double => IRNumber(n)
    case n: Int => IRNumber(n.toDouble)
    case Number(v) => IRNumber(v)
    case Constant(v) => IRConstant(v)
    case _ => IRConstant(value.toString)
  }
  
  /**
   * Helper method to convert IR Domain to SH Domain
   */
  def toSHDomain(irDomain: IRDomain): Domain = {
    irDomain.toSHDomain
  }
  
  /**
   * Helper method to convert IR Problem to SH Problem
   */
  def toSHProblem(irProblem: IRProblem): Problem = {
    irProblem.toSHProblem
  }
  
  /**
   * Helper methods for new constructs
   */
  
  def numericFluentToIR(function: Function, initialValue: Double): IRNumericFluent = {
    IRNumericFluent(functionToIR(function), initialValue)
  }
  
  def constraintToIR(constraintType: String, task1: String, task2: Option[String] = None): IRConstraint = {
    IRTemporalConstraint(constraintType, task1, task2)
  }
  
  def conditionalEffectToIR(condition: Expression, addEffects: List[Effect], deleteEffects: List[Effect]): IRConditionalEffect = {
    IRConditionalEffect(
      expressionToIR(condition),
      addEffects.map(effectToIR),
      deleteEffects.map(effectToIR)
    )
  }
  
  def derivedPredicateToIR(predicate: Predicate, condition: Expression): IRDerivedPredicate = {
    IRDerivedPredicate(predicateToIR(predicate), expressionToIR(condition))
  }
  
  def timedLiteralToIR(time: Double, fact: IRFact): IRTimedLiteral = {
    IRTimedLiteral(time, fact)
  }
  
  def externalCallToIR(functionName: String, args: List[IRTerm]): IRExternalCall = {
    IRCallExpression(functionName, args)
  }
  
  def evalExpressionToIR(expression: String): IRExternalCall = {
    IREvalExpression(expression)
  }
  
  def assignExpressionToIR(variable: String, value: IRTerm): IRExternalCall = {
    IRAssignExpression(variable, value)
  }
  
  def sortByToIR(list: List[IRTerm], comparator: String): IRCollectionOp = {
    IRSortBy(list, comparator)
  }
  
  def setOfToIR(variable: IRVariable, condition: IRExpression): IRCollectionOp = {
    IRSetOf(variable, condition)
  }
  
  def bagOfToIR(variable: IRVariable, condition: IRExpression): IRCollectionOp = {
    IRBagOf(variable, condition)
  }
  
  def immediateTaskToIR(task: IRTaskAtom): IRImmediateTask = {
    IRImmediateTask(task)
  }
  
  def numericExpressionToIR(operator: String, left: IRNumericExpression, right: IRNumericExpression): IRNumericExpression = {
    IRNumericBinaryOp(operator, left, right)
  }
  
  def numericComparisonToIR(operator: String, left: IRNumericExpression, right: IRNumericExpression): IRExpression = {
    IRNumericComparison(operator, left, right)
  }
}

