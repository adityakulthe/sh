package org.planx.sh.optimization

import org.planx.sh.parsing.ir._

/**
 * Phase 1, Step 1: Patterns (Auto-Method Generation)
 * 
 * Identifies recurring operator sequences in classical planning input and 
 * automatically groups them into HTN methods.
 * 
 * Purpose:
 * - Creates the initial IR structure for domains without explicit methods
 * - Converts flat operator sequences into hierarchical task decompositions
 * - Essential for domains converted from non-hierarchical formats
 * 
 * Why First:
 * - Establishes the hierarchical structure that other optimizations depend on
 * - Must run before type specialization and precondition analysis
 * - Creates the methods that will be optimized in subsequent phases
 * 
 * Algorithm:
 * 1. Analyze operator preconditions and effects to find common patterns
 * 2. Identify sequences of operators that frequently appear together
 * 3. Create compound tasks for these sequences
 * 4. Generate methods that decompose compound tasks into operator sequences
 */
object PatternsOptimization {
  
  /**
   * Apply pattern-based method generation to the domain
   */
  def apply(domain: IRDomain): IRDomain = {
    // If domain already has methods defined, skip this optimization
    if (hasExplicitMethods(domain)) {
      return domain
    }
    
    // Analyze operator sequences to find patterns
    val patterns = findOperatorPatterns(domain.operators)
    
    // Generate compound tasks and methods from patterns
    val generatedTasks = patterns.map(pattern => generateTaskFromPattern(pattern, domain))
    
    // Merge generated tasks with existing tasks
    val updatedTasks = domain.tasks ++ generatedTasks
    
    domain.copy(tasks = updatedTasks)
  }
  
  /**
   * Check if domain already has explicit method definitions
   */
  private def hasExplicitMethods(domain: IRDomain): Boolean = {
    domain.tasks.exists(_.methods.nonEmpty)
  }
  
  /**
   * Find common patterns in operator sequences
   * 
   * A pattern is a sequence of operators where:
   * - The effects of operator N match preconditions of operator N+1
   * - The sequence appears multiple times in potential plans
   */
  private def findOperatorPatterns(operators: List[IROperator]): List[OperatorPattern] = {
    val patterns = scala.collection.mutable.ListBuffer[OperatorPattern]()
    
    // Look for pairs of operators that commonly chain together
    for {
      op1 <- operators
      op2 <- operators
      if canChain(op1, op2)
    } {
      patterns += OperatorPattern(
        name = s"${op1.name}_then_${op2.name}",
        operators = List(op1, op2),
        frequency = estimateFrequency(op1, op2, operators)
      )
    }
    
    // Filter patterns by frequency threshold
    patterns.filter(_.frequency > 1).toList
  }
  
  /**
   * Check if two operators can chain together
   * (effects of op1 satisfy preconditions of op2)
   */
  private def canChain(op1: IROperator, op2: IROperator): Boolean = {
    val op1Effects = extractPredicateNames(op1.addEffects)
    val op2Preconditions = extractPredicateNamesFromExpressions(List(op2.precondition))
    
    // Check if any effect of op1 matches a precondition of op2
    op1Effects.intersect(op2Preconditions).nonEmpty
  }
  
  /**
   * Extract predicate names from effects
   */
  private def extractPredicateNames(effects: List[IREffect]): Set[String] = {
    effects.collect {
      case IRAdd(predicate) => predicate.name
      case IRDelete(predicate) => predicate.name
    }.toSet
  }
  
  /**
   * Extract predicate names from expressions
   */
  private def extractPredicateNamesFromExpressions(expressions: List[IRExpression]): Set[String] = {
    expressions.flatMap(extractPredicateNamesFromExpr).toSet
  }
  
  private def extractPredicateNamesFromExpr(expr: IRExpression): Set[String] = expr match {
    case IRAtomic(predicateName, _) => Set(predicateName)
    case IRAnd(left, right) => extractPredicateNamesFromExpr(left) ++ extractPredicateNamesFromExpr(right)
    case IROr(left, right) => extractPredicateNamesFromExpr(left) ++ extractPredicateNamesFromExpr(right)
    case IRNot(e) => extractPredicateNamesFromExpr(e)
    case _ => Set.empty
  }
  
  /**
   * Estimate how frequently this operator pair might be used
   * (simplified heuristic based on precondition/effect overlap)
   */
  private def estimateFrequency(op1: IROperator, op2: IROperator, allOperators: List[IROperator]): Int = {
    // Count how many other operators could potentially use this pattern
    val op1Effects = extractPredicateNames(op1.addEffects)
    val op2Preconditions = extractPredicateNamesFromExpressions(List(op2.precondition))
    val overlap = op1Effects.intersect(op2Preconditions)
    
    // More overlap = higher frequency estimate
    overlap.size
  }
  
  /**
   * Generate a compound task and method from an operator pattern
   */
  private def generateTaskFromPattern(pattern: OperatorPattern, domain: IRDomain): IRTask = {
    // Create parameters by merging operator parameters
    val allParams = pattern.operators.flatMap(_.parameters).groupBy(_.name).map(_._2.head).toList
    
    // Create task list from operator sequence
    val taskElements = pattern.operators.map { op =>
      IRTaskAtom(op.name, op.parameters.map(p => IRVariable(p.name, p.paramType)))
    }
    
    // Create method with combined preconditions
    val combinedPrecondition = combineOperatorPreconditions(pattern.operators)
    
    val method = IRMethod(
      name = s"${pattern.name}_method",
      precondition = combinedPrecondition,
      taskList = IRTaskList("sequence", taskElements)
    )
    
    IRTask(
      name = pattern.name,
      parameters = allParams,
      methods = List(method)
    )
  }
  
  /**
   * Combine preconditions from multiple operators
   */
  private def combineOperatorPreconditions(operators: List[IROperator]): IRExpression = {
    operators.map(_.precondition).reduceOption((left, right) => IRAnd(left, right))
      .getOrElse(IRNil())
  }
}

/**
 * Represents a pattern of operators that commonly appear together
 */
case class OperatorPattern(
  name: String,
  operators: List[IROperator],
  frequency: Int
)

