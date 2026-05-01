package org.planx.sh.parsing.ir

import org.planx.sh.problem._
import org.planx.sh.solving._
import org.planx.sh.optimization.{OptimizationPipeline, OptimizationConfig}

/**
 * Intermediate Representation (IR) for hierarchical planning languages.
 * This IR serves as a common format that all language parsers translate to.
 */

/**
 * IR for Domain specification
 */
case class IRDomain(
  name: String,
  requirements: List[String],
  types: List[IRType],
  predicates: List[IRPredicate],
  functions: List[IRFunction],
  operators: List[IROperator],
  tasks: List[IRTask],
  axioms: List[IRAxiom],
  constraints: List[IRConstraint] = List(),
  derivedPredicates: List[IRDerivedPredicate] = List()
) {
  /**
   * Convert IR Domain to SH Domain
   */
  def toSHDomain: Domain = {
    val shTypes = types.map(_.toSHType)
    val shPredicates = predicates.map(_.toSHPredicate) ++ derivedPredicates.map(_.toSHPredicate)
    val shFunctions = functions.map(_.toSHFunction)
    val shOperators = operators.map(_.toSHOperator)
    val shTasks = tasks.map(t => (t.toSHTask, t.methods.map(_.toSHMethod)))
    val shAxioms = axioms.map(_.toSHAxiom) ++ derivedPredicates.map(_.toSHAxiom)
    
    Domain(name, requirements, shTypes, shPredicates, shFunctions, shOperators, shTasks, shAxioms)
  }
  
  /**
   * Apply optimizations to the IR before converting to SH
   *
   * This method applies the complete HTN optimization cascade:
   * Phase 1: Patterns → Typredicate → Warp
   * Phase 2: Pullup → Landmarks
   * Phase 3: Look-ahead → Symmetry Breaking
   * Phase 4: Dejavu → Wise
   */
  def optimize: IRDomain = {
    optimize(OptimizationConfig.default)
  }
  
  /**
   * Apply optimizations with custom configuration
   */
  def optimize(config: OptimizationConfig): IRDomain = {
    OptimizationPipeline.optimize(this, config)
  }
}

/**
 * IR for Problem specification
 */
case class IRProblem(
  name: String,
  domainName: String,
  requirements: List[String],
  objects: IRObjects,
  initialState: IRState,
  goalTasks: IRTaskList,
  timedInitialLiterals: List[IRTimedLiteral] = List()
) {
  /**
   * Convert IR Problem to SH Problem
   */
  def toSHProblem: Problem = {
    val state = initialState.toSHState
    // Add timed initial literals to state (simplified - actual implementation may need temporal support)
    timedInitialLiterals.foreach { tl =>
      state.add(tl.fact.name, tl.fact.terms.map(_.toSHTerm).toArray)
    }
    Problem(name, domainName, requirements, objects.toSHObjects, state, goalTasks.toSHTaskList)
  }
}

// Type definitions
case class IRType(name: String, supertype: String = "") {
  def toSHType: DomainType = DomainType(name, supertype)
}

// Predicate definitions
case class IRPredicate(name: String, parameters: List[IRParameter]) {
  def toSHPredicate: Predicate = {
    val terms = parameters.map(p => Var(Symbol(p.name), p.paramType))
    Predicate(name, terms)
  }
}

// Function definitions
case class IRFunction(name: String, parameters: List[IRParameter], returnType: String) {
  def toSHFunction: org.planx.sh.solving.Function = {
    val terms = parameters.map(p => Var(Symbol(p.name), p.paramType))
    org.planx.sh.solving.Function(name, terms, returnType)
  }
}

// Parameter
case class IRParameter(name: String, paramType: String)

// Operator definitions
case class IROperator(
  name: String,
  parameters: List[IRParameter],
  precondition: IRExpression,
  addEffects: List[IREffect],
  deleteEffects: List[IREffect],
  conditionalEffects: List[IRConditionalEffect] = List(),
  cost: Option[IRCostExpression] = None
) {
  def toSHOperator: DomainOperator = {
    val terms = parameters.map(p => Var(Symbol(p.name), p.paramType))
    val shPrecondition = precondition.toSHExpression
    val shAdd = addEffects.map(_.toSHEffect)
    val shDelete = deleteEffects.map(_.toSHEffect)
    val costValue = cost.map(_.evaluate).getOrElse(0.0)
    DomainOperator(name, terms, shPrecondition, shAdd, shDelete, List(), costValue)
  }
}

// Task definitions
case class IRTask(
  name: String,
  parameters: List[IRParameter],
  methods: List[IRMethod]
) {
  def toSHTask: DomainTask = {
    val terms = parameters.map(p => Var(Symbol(p.name), p.paramType))
    DomainTask(name, terms)
  }
}

// Method definitions
case class IRMethod(
  name: String,
  precondition: IRExpression,
  taskList: IRTaskList,
  conditionalEffects: List[IRConditionalEffect] = List()
) {
  def toSHMethod: DomainMethod = {
    val shPrecondition = precondition.toSHExpression
    val shTaskList = taskList.toSHTaskList
    DomainMethod(name, shPrecondition, shTaskList)
  }
}

// Axiom definitions
case class IRAxiom(
  head: IRPredicate,
  body: List[IRExpression]
) {
  def toSHAxiom: Axiom = {
    val terms = head.parameters.map(p => Var(Symbol(p.name), p.paramType))
    new Axiom(head.name, Bindable(terms)) {
      body.foreach(expr => test(expr.toSHExpression))
    }
  }
}

// Expression IR
sealed trait IRExpression {
  def toSHExpression: Expression
}

case class IRAtomic(predicateName: String, terms: List[IRTerm]) extends IRExpression {
  def toSHExpression: Expression = {
    ExpressionAtomic(predicateName, Bindable(terms.map(_.toSHTerm)))
  }
}

case class IRAnd(left: IRExpression, right: IRExpression) extends IRExpression {
  def toSHExpression: Expression = {
    ExpressionAnd(left.toSHExpression, right.toSHExpression)
  }
}

case class IROr(left: IRExpression, right: IRExpression) extends IRExpression {
  def toSHExpression: Expression = {
    ExpressionOr(left.toSHExpression, right.toSHExpression)
  }
}

case class IRNot(expr: IRExpression) extends IRExpression {
  def toSHExpression: Expression = {
    ExpressionNot(expr.toSHExpression)
  }
}

case class IRNil() extends IRExpression {
  def toSHExpression: Expression = ExpressionNil()
}

case class IRImply(antecedent: IRExpression, consequent: IRExpression) extends IRExpression {
  def toSHExpression: Expression = {
    // Imply(A, B) is equivalent to (NOT A) OR B
    ExpressionOr(
      ExpressionNot(antecedent.toSHExpression),
      consequent.toSHExpression
    )
  }
}

// Effect IR
sealed trait IREffect {
  def toSHEffect: Effect
}

case class IRAdd(predicate: IRPredicate) extends IREffect {
  def toSHEffect: Effect = {
    Add(predicate.toSHPredicate)
  }
}

case class IRDelete(predicate: IRPredicate) extends IREffect {
  def toSHEffect: Effect = {
    Delete(predicate.toSHPredicate)
  }
}

// Term IR
sealed trait IRTerm {
  def toSHTerm: Term
}

case class IRConstant(value: String) extends IRTerm {
  def toSHTerm: Term = Constant(value)
}

case class IRVariable(name: String, varType: String = "") extends IRTerm {
  def toSHTerm: Term = Var(Symbol(name), varType)
}

case class IRNumber(value: Double) extends IRTerm {
  def toSHTerm: Term = Number(value)
}

// Task List IR
case class IRTaskList(ordering: String, tasks: List[IRTaskElement]) {
  def toSHTaskList: TaskList = {
    TaskList(ordering, tasks.map(_.toSHTaskElement))
  }
}

sealed trait IRTaskElement {
  def toSHTaskElement: TaskUnifier
}

case class IRTaskAtom(name: String, terms: List[IRTerm]) extends IRTaskElement {
  def toSHTaskElement: TaskUnifier = {
    Predicate(name, terms.map(_.toSHTerm))
  }
}

case class IRNestedTaskList(taskList: IRTaskList) extends IRTaskElement {
  def toSHTaskElement: TaskUnifier = taskList.toSHTaskList
}

// Objects IR
case class IRObjects(objects: List[IRObject]) {
  def toSHObjects: Objects = {
    val problemObjects = objects.map(o => ProblemObject(o.objType, o.name))
    Objects(problemObjects)
  }
}

case class IRObject(name: String, objType: String)

// State IR
case class IRState(facts: List[IRFact]) {
  def toSHState: State = {
    val state = State()
    facts.foreach(fact => state.add(fact.name, fact.terms.map(_.toSHTerm).toArray))
    state
  }
}

case class IRFact(name: String, terms: List[IRTerm])

// ===== NEW CONSTRUCTS FOR BNF ENHANCEMENT =====

/**
 * Numeric fluent support for HDDL
 */
case class IRNumericFluent(
  function: IRFunction,
  initialValue: Double
) {
  def toSHFunction: org.planx.sh.solving.Function = function.toSHFunction
}

/**
 * Constraint definitions for HDDL
 */
sealed trait IRConstraint {
  def toSHExpression: Expression
}

case class IRTemporalConstraint(
  constraintType: String, // "before", "after", "between", etc.
  task1: String,
  task2: Option[String] = None
) extends IRConstraint {
  def toSHExpression: Expression = {
    // Simplified - actual temporal constraints may need special handling
    ExpressionNil()
  }
}

case class IRStateConstraint(
  expression: IRExpression
) extends IRConstraint {
  def toSHExpression: Expression = expression.toSHExpression
}

/**
 * Conditional effects for HDDL operators and methods
 */
case class IRConditionalEffect(
  condition: IRExpression,
  addEffects: List[IREffect],
  deleteEffects: List[IREffect]
) {
  def toSHEffects: (Expression, List[Effect], List[Effect]) = {
    (condition.toSHExpression, addEffects.map(_.toSHEffect), deleteEffects.map(_.toSHEffect))
  }
}

/**
 * Derived predicates for HDDL
 */
case class IRDerivedPredicate(
  predicate: IRPredicate,
  condition: IRExpression
) {
  def toSHPredicate: Predicate = predicate.toSHPredicate
  
  def toSHAxiom: Axiom = {
    val terms = predicate.parameters.map(p => Var(Symbol(p.name), p.paramType))
    new Axiom(predicate.name, Bindable(terms)) {
      test(condition.toSHExpression)
    }
  }
}

/**
 * Timed initial literals for HDDL
 */
case class IRTimedLiteral(
  time: Double,
  fact: IRFact
)

/**
 * Cost expressions for SHOP2
 */
sealed trait IRCostExpression {
  def evaluate: Double
}

case class IRConstantCost(value: Double) extends IRCostExpression {
  def evaluate: Double = value
}

case class IRFunctionCost(functionName: String, args: List[IRTerm]) extends IRCostExpression {
  def evaluate: Double = 1.0 // Simplified - actual evaluation would need function lookup
}

/**
 * External function calls for SHOP2
 */
sealed trait IRExternalCall extends IRExpression {
  def toSHExpression: Expression
}

case class IRCallExpression(
  functionName: String,
  args: List[IRTerm]
) extends IRExternalCall {
  def toSHExpression: Expression = {
    // External calls need special handling - for now return nil
    ExpressionNil()
  }
}

case class IREvalExpression(
  expression: String
) extends IRExternalCall {
  def toSHExpression: Expression = {
    // Eval expressions need special handling
    ExpressionNil()
  }
}

case class IRAssignExpression(
  variable: String,
  value: IRTerm
) extends IRExternalCall {
  def toSHExpression: Expression = {
    // Assignment expressions need special handling
    ExpressionNil()
  }
}

/**
 * Collection operations for SHOP2
 */
sealed trait IRCollectionOp extends IRExpression {
  def toSHExpression: Expression
}

case class IRSortBy(
  list: List[IRTerm],
  comparator: String
) extends IRCollectionOp {
  def toSHExpression: Expression = {
    // Collection operations need special handling
    ExpressionNil()
  }
}

case class IRSetOf(
  variable: IRVariable,
  condition: IRExpression
) extends IRCollectionOp {
  def toSHExpression: Expression = {
    // SetOf needs special handling
    ExpressionNil()
  }
}

case class IRBagOf(
  variable: IRVariable,
  condition: IRExpression
) extends IRCollectionOp {
  def toSHExpression: Expression = {
    // BagOf needs special handling
    ExpressionNil()
  }
}

/**
 * Immediate tasks for SHOP2
 */
case class IRImmediateTask(
  task: IRTaskAtom
) extends IRTaskElement {
  def toSHTaskElement: TaskUnifier = {
    // Immediate tasks execute without decomposition
    task.toSHTaskElement
  }
}

/**
 * Numeric expressions for fluents
 */
sealed trait IRNumericExpression {
  def evaluate: Double
}

case class IRNumericConstant(value: Double) extends IRNumericExpression {
  def evaluate: Double = value
}

case class IRNumericFunction(functionName: String, args: List[IRTerm]) extends IRNumericExpression {
  def evaluate: Double = 0.0 // Simplified
}

case class IRNumericBinaryOp(
  operator: String, // "+", "-", "*", "/"
  left: IRNumericExpression,
  right: IRNumericExpression
) extends IRNumericExpression {
  def evaluate: Double = {
    operator match {
      case "+" => left.evaluate + right.evaluate
      case "-" => left.evaluate - right.evaluate
      case "*" => left.evaluate * right.evaluate
      case "/" => left.evaluate / right.evaluate
      case _ => 0.0
    }
  }
}

/**
 * Numeric comparisons for constraints
 */
case class IRNumericComparison(
  operator: String, // "<", ">", "<=", ">=", "=", "!="
  left: IRNumericExpression,
  right: IRNumericExpression
) extends IRExpression {
  def toSHExpression: Expression = {
    // Numeric comparisons need special handling in SH
    ExpressionNil()
  }
}

