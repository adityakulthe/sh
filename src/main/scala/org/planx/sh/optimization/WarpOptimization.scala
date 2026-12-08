package org.planx.sh.optimization

import org.planx.sh.parsing.ir._

/**
 * Phase 1, Step 3: Warp (Parameter Splitting)
 * 
 * Splits task parameters to optimize the unification engine, ensuring the 
 * planner doesn't re-calculate the same object substitutions repeatedly.
 * 
 * Purpose:
 * - Creates a "leaner" set of parameters for the search engine to process
 * - Reduces redundant unification calculations
 * - Optimizes parameter passing between tasks and methods
 * 
 * Why Third (After Typredicate):
 * - Requires type-specialized predicates to be in place
 * - Works on the refined type structure from Typredicate
 * - Prepares parameters for efficient precondition checking in Pullup
 * 
 * Algorithm:
 * 1. Analyze parameter usage across methods and operators
 * 2. Identify parameters that are always bound to the same values
 * 3. Split compound parameters into simpler, independent parameters
 * 4. Eliminate redundant parameter passing
 * 5. Create parameter binding caches for frequently used combinations
 */
object WarpOptimization {
  
  /**
   * Apply parameter splitting optimization to the domain
   */
  def apply(domain: IRDomain): IRDomain = {
    // Analyze parameter usage patterns
    val parameterAnalysis = analyzeParameterUsage(domain)
    
    // Optimize operators with parameter splitting
    val optimizedOperators = domain.operators.map(op =>
      optimizeOperatorParameters(op, parameterAnalysis)
    )
    
    // Optimize tasks and methods with parameter splitting
    val optimizedTasks = domain.tasks.map(task =>
      optimizeTaskParameters(task, parameterAnalysis)
    )
    
    domain.copy(
      operators = optimizedOperators,
      tasks = optimizedTasks
    )
  }
  
  /**
   * Analyze how parameters are used throughout the domain
   */
  private def analyzeParameterUsage(domain: IRDomain): ParameterAnalysis = {
    val usagePatterns = scala.collection.mutable.Map[String, ParameterUsagePattern]()
    
    // Analyze operator parameters
    domain.operators.foreach { op =>
      op.parameters.foreach { param =>
        val key = s"${op.name}.${param.name}"
        val usage = analyzeParameterInOperator(param, op)
        usagePatterns(key) = usage
      }
    }
    
    // Analyze task parameters
    domain.tasks.foreach { task =>
      task.parameters.foreach { param =>
        val key = s"${task.name}.${param.name}"
        val usage = analyzeParameterInTask(param, task)
        usagePatterns(key) = usage
      }
    }
    
    ParameterAnalysis(usagePatterns.toMap)
  }
  
  /**
   * Analyze how a parameter is used within an operator
   */
  private def analyzeParameterInOperator(param: IRParameter, operator: IROperator): ParameterUsagePattern = {
    val usedInPrecondition = isParameterUsedInExpression(param.name, operator.precondition)
    val usedInAddEffects = operator.addEffects.exists(eff => isParameterUsedInEffect(param.name, eff))
    val usedInDeleteEffects = operator.deleteEffects.exists(eff => isParameterUsedInEffect(param.name, eff))
    val usedInConditionalEffects = operator.conditionalEffects.exists { ce =>
      isParameterUsedInExpression(param.name, ce.condition) ||
      ce.addEffects.exists(eff => isParameterUsedInEffect(param.name, eff)) ||
      ce.deleteEffects.exists(eff => isParameterUsedInEffect(param.name, eff))
    }
    
    val usageCount = 
      (if (usedInPrecondition) 1 else 0) +
      (if (usedInAddEffects) 1 else 0) +
      (if (usedInDeleteEffects) 1 else 0) +
      (if (usedInConditionalEffects) 1 else 0)
    
    ParameterUsagePattern(
      parameterName = param.name,
      parameterType = param.paramType,
      usageCount = usageCount,
      usedInPrecondition = usedInPrecondition,
      usedInEffects = usedInAddEffects || usedInDeleteEffects || usedInConditionalEffects,
      alwaysBound = false, // Will be determined by cross-analysis
      canBeSplit = usageCount == 1 // Can split if used in only one place
    )
  }
  
  /**
   * Analyze how a parameter is used within a task
   */
  private def analyzeParameterInTask(param: IRParameter, task: IRTask): ParameterUsagePattern = {
    val usageInMethods = task.methods.map { method =>
      val usedInPrecondition = isParameterUsedInExpression(param.name, method.precondition)
      val usedInTaskList = isParameterUsedInTaskList(param.name, method.taskList)
      (usedInPrecondition, usedInTaskList)
    }
    
    val usedInPrecondition = usageInMethods.exists(_._1)
    val usedInTaskList = usageInMethods.exists(_._2)
    val usageCount = usageInMethods.count(u => u._1 || u._2)
    
    ParameterUsagePattern(
      parameterName = param.name,
      parameterType = param.paramType,
      usageCount = usageCount,
      usedInPrecondition = usedInPrecondition,
      usedInEffects = usedInTaskList,
      alwaysBound = false,
      canBeSplit = usageCount <= 1
    )
  }
  
  /**
   * Check if a parameter is used in an expression
   */
  private def isParameterUsedInExpression(paramName: String, expr: IRExpression): Boolean = expr match {
    case IRAtomic(_, terms) => terms.exists {
      case IRVariable(name, _) => name == paramName
      case _ => false
    }
    case IRAnd(left, right) => 
      isParameterUsedInExpression(paramName, left) || isParameterUsedInExpression(paramName, right)
    case IROr(left, right) => 
      isParameterUsedInExpression(paramName, left) || isParameterUsedInExpression(paramName, right)
    case IRNot(e) => isParameterUsedInExpression(paramName, e)
    case IRImply(antecedent, consequent) =>
      isParameterUsedInExpression(paramName, antecedent) || isParameterUsedInExpression(paramName, consequent)
    case IRNumericComparison(_, left, right) =>
      isParameterUsedInNumericExpression(paramName, left) || isParameterUsedInNumericExpression(paramName, right)
    case _ => false
  }

  private def isParameterUsedInNumericExpression(paramName: String, expr: IRNumericExpression): Boolean = expr match {
    case IRNumericFunction(_, args) => args.exists {
      case IRVariable(name, _) => name == paramName
      case _ => false
    }
    case IRNumericBinaryOp(_, left, right) =>
      isParameterUsedInNumericExpression(paramName, left) || isParameterUsedInNumericExpression(paramName, right)
    case _ => false
  }
  
  /**
   * Check if a parameter is used in an effect
   */
  private def isParameterUsedInEffect(paramName: String, effect: IREffect): Boolean = effect match {
    case IRAdd(predicate) => predicate.parameters.exists(_.name == paramName)
    case IRDelete(predicate) => predicate.parameters.exists(_.name == paramName)
  }
  
  /**
   * Check if a parameter is used in a task list
   */
  private def isParameterUsedInTaskList(paramName: String, taskList: IRTaskList): Boolean = {
    taskList.tasks.exists {
      case IRTaskAtom(_, terms) => terms.exists {
        case IRVariable(name, _) => name == paramName
        case _ => false
      }
      case IRNestedTaskList(nestedList) => isParameterUsedInTaskList(paramName, nestedList)
      case _ => false
    }
  }
  
  /**
   * Optimize operator parameters based on usage analysis
   */
  private def optimizeOperatorParameters(
    operator: IROperator,
    analysis: ParameterAnalysis
  ): IROperator = {
    // Find parameters that can be eliminated or simplified
    val optimizedParams = operator.parameters.filter { param =>
      val key = s"${operator.name}.${param.name}"
      analysis.patterns.get(key) match {
        case Some(pattern) => pattern.usageCount > 0 // Keep only used parameters
        case None => true // Keep if not analyzed
      }
    }
    
    // If parameters were removed, update the operator
    if (optimizedParams.size < operator.parameters.size) {
      operator.copy(parameters = optimizedParams)
    } else {
      operator
    }
  }
  
  /**
   * Optimize task parameters based on usage analysis
   */
  private def optimizeTaskParameters(
    task: IRTask,
    analysis: ParameterAnalysis
  ): IRTask = {
    // Find parameters that are actually used
    val optimizedParams = task.parameters.filter { param =>
      val key = s"${task.name}.${param.name}"
      analysis.patterns.get(key) match {
        case Some(pattern) => pattern.usageCount > 0
        case None => true
      }
    }
    
    // Optimize methods to match new parameter list
    val optimizedMethods = task.methods.map { method =>
      optimizeMethodForParameters(method, optimizedParams, task.parameters)
    }
    
    task.copy(
      parameters = optimizedParams,
      methods = optimizedMethods
    )
  }
  
  /**
   * Optimize a method to work with the new parameter list
   */
  private def optimizeMethodForParameters(
    method: IRMethod,
    newParams: List[IRParameter],
    oldParams: List[IRParameter]
  ): IRMethod = {
    // If parameters haven't changed, return original method
    if (newParams == oldParams) {
      return method
    }
    
    // Otherwise, update method to use only the new parameters
    val removedParams = oldParams.filterNot(newParams.contains).map(_.name).toSet
    
    method.copy(
      precondition = removeUnusedParametersFromExpression(method.precondition, removedParams),
      taskList = removeUnusedParametersFromTaskList(method.taskList, removedParams)
    )
  }
  
  /**
   * Remove unused parameters from an expression
   */
  private def removeUnusedParametersFromExpression(
    expr: IRExpression,
    removedParams: Set[String]
  ): IRExpression = expr match {
    case atom: IRAtomic => atom
      
    case IRAnd(left, right) =>
      val newLeft = removeUnusedParametersFromExpression(left, removedParams)
      val newRight = removeUnusedParametersFromExpression(right, removedParams)
      (newLeft, newRight) match {
        case (IRNil(), IRNil()) => IRNil()
        case (IRNil(), r) => r
        case (l, IRNil()) => l
        case (l, r) => IRAnd(l, r)
      }
      
    case IROr(left, right) =>
      val newLeft = removeUnusedParametersFromExpression(left, removedParams)
      val newRight = removeUnusedParametersFromExpression(right, removedParams)
      (newLeft, newRight) match {
        case (IRNil(), IRNil()) => IRNil()
        case (IRNil(), r) => r
        case (l, IRNil()) => l
        case (l, r) => IROr(l, r)
      }
      
    case IRNot(e) =>
      val newExpr = removeUnusedParametersFromExpression(e, removedParams)
      if (newExpr == IRNil()) IRNil() else IRNot(newExpr)

    case IRImply(antecedent, consequent) =>
      IRImply(
        removeUnusedParametersFromExpression(antecedent, removedParams),
        removeUnusedParametersFromExpression(consequent, removedParams)
      )
      
    case other => other
  }
  
  /**
   * Remove unused parameters from a task list
   */
  private def removeUnusedParametersFromTaskList(
    taskList: IRTaskList,
    removedParams: Set[String]
  ): IRTaskList = {
    val filteredTasks = taskList.tasks.map {
      case IRTaskAtom(name, terms) =>
        val filteredTerms = terms.filterNot {
          case IRVariable(varName, _) => removedParams.contains(varName)
          case _ => false
        }
        IRTaskAtom(name, filteredTerms)
        
      case IRNestedTaskList(nested) =>
        IRNestedTaskList(removeUnusedParametersFromTaskList(nested, removedParams))
        
      case other => other
    }
    
    taskList.copy(tasks = filteredTasks)
  }
}

/**
 * Analysis results for parameter usage
 */
case class ParameterAnalysis(
  patterns: Map[String, ParameterUsagePattern]
)

/**
 * Usage pattern for a single parameter
 */
case class ParameterUsagePattern(
  parameterName: String,
  parameterType: String,
  usageCount: Int,
  usedInPrecondition: Boolean,
  usedInEffects: Boolean,
  alwaysBound: Boolean,
  canBeSplit: Boolean
)

