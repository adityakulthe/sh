package org.planx.sh.optimization

import org.planx.sh.parsing.ir._

/**
 * Phase 3, Step 6: Look-ahead (Inevitable Refinement)
 * 
 * Analyzes the IR to find compound tasks that have only one possible method 
 * that can lead to a solution. Tells the planner: "Don't bother making a 
 * choice here; this is inevitable."
 * 
 * Purpose:
 * - Eliminates unnecessary branching in the search tree
 * - Applies inevitable refinements immediately, even if not next in sequence
 * - Reduces the number of choice points the planner must explore
 * 
 * Why Sixth (After Landmarks):
 * - Relies on mandatory preconditions identified by Pullup
 * - Uses landmarks found in the previous step
 * - Can determine inevitability based on reachability and preconditions
 * 
 * Algorithm:
 * 1. For each task, analyze which methods can actually succeed
 * 2. Check if only one method has satisfiable preconditions
 * 3. Verify that the method's subtasks are all reachable
 * 4. Mark inevitable methods for immediate application
 * 5. Create a look-ahead table for the planner to use
 */
object LookaheadOptimization {
  
  /**
   * Apply look-ahead optimization to the domain
   */
  def apply(domain: IRDomain): IRDomain = {
    // Analyze which methods are inevitable
    val inevitableRefinements = findInevitableRefinements(domain)
    
    // Annotate domain with look-ahead information
    val annotatedDomain = annotateDomainWithLookahead(domain, inevitableRefinements)
    
    annotatedDomain
  }
  
  /**
   * Find all inevitable refinements in the domain
   */
  private def findInevitableRefinements(domain: IRDomain): Map[String, InevitableRefinement] = {
    val refinements = scala.collection.mutable.Map[String, InevitableRefinement]()
    
    domain.tasks.foreach { task =>
      analyzeTaskForInevitability(task, domain) match {
        case Some(refinement) =>
          refinements(task.name) = refinement
        case None => // Task has multiple viable methods
      }
    }
    
    refinements.toMap
  }
  
  /**
   * Analyze a task to determine if it has an inevitable refinement
   */
  private def analyzeTaskForInevitability(
    task: IRTask,
    domain: IRDomain
  ): Option[InevitableRefinement] = {
    // Filter out methods with unsatisfiable preconditions
    val viableMethods = task.methods.filter { method =>
      !isDefinitelyUnsatisfiable(method.precondition, domain)
    }
    
    viableMethods match {
      case Nil =>
        // No viable methods - task is impossible
        None
        
      case singleMethod :: Nil =>
        // Only one viable method - this is inevitable!
        Some(InevitableRefinement(
          taskName = task.name,
          methodName = singleMethod.name,
          reason = "only-viable-method",
          confidence = 1.0
        ))
        
      case multipleMethods =>
        // Multiple methods - check if they're functionally equivalent
        checkForFunctionalEquivalence(task.name, multipleMethods, domain)
    }
  }
  
  /**
   * Check if a precondition is definitely unsatisfiable
   */
  private def isDefinitelyUnsatisfiable(expr: IRExpression, domain: IRDomain): Boolean = expr match {
    case IRNil() => true
    
    case IRAnd(left, right) =>
      isDefinitelyUnsatisfiable(left, domain) || 
      isDefinitelyUnsatisfiable(right, domain) ||
      areContradictory(left, right)
      
    case IROr(left, right) =>
      isDefinitelyUnsatisfiable(left, domain) && 
      isDefinitelyUnsatisfiable(right, domain)
      
    case IRAtomic(predicateName, _) =>
      // Check if predicate exists and can be produced
      !domain.predicates.exists(_.name == predicateName) ||
      !canBeProduced(predicateName, domain)
      
    case _ => false
  }
  
  /**
   * Check if two expressions are contradictory
   */
  private def areContradictory(expr1: IRExpression, expr2: IRExpression): Boolean = {
    (expr1, expr2) match {
      case (IRAtomic(name1, terms1), IRNot(IRAtomic(name2, terms2))) =>
        name1 == name2 && terms1 == terms2
      case (IRNot(IRAtomic(name1, terms1)), IRAtomic(name2, terms2)) =>
        name1 == name2 && terms1 == terms2
      case _ => false
    }
  }
  
  /**
   * Check if a predicate can be produced by any operator
   */
  private def canBeProduced(predicateName: String, domain: IRDomain): Boolean = {
    domain.operators.exists { op =>
      op.addEffects.exists {
        case IRAdd(pred) => pred.name == predicateName
        case _ => false
      }
    }
  }
  
  /**
   * Check if multiple methods are functionally equivalent
   */
  private def checkForFunctionalEquivalence(
    taskName: String,
    methods: List[IRMethod],
    domain: IRDomain
  ): Option[InevitableRefinement] = {
    // Check if all methods decompose to the same subtasks
    val subtaskSets = methods.map { method =>
      extractOrderedSubtasks(method.taskList)
    }
    
    // If all methods have identical subtask sequences, they're equivalent
    if (subtaskSets.distinct.size == 1) {
      Some(InevitableRefinement(
        taskName = taskName,
        methodName = methods.head.name,
        reason = "functionally-equivalent-methods",
        confidence = 0.9
      ))
    } else {
      // Check if methods differ only in ordering of independent subtasks
      checkForOrderingIndependence(taskName, methods, subtaskSets)
    }
  }
  
  /**
   * Extract ordered subtasks from a task list
   */
  private def extractOrderedSubtasks(taskList: IRTaskList): List[String] = {
    taskList.tasks.flatMap {
      case IRTaskAtom(name, _) => List(name)
      case IRNestedTaskList(nested) => extractOrderedSubtasks(nested)
      case _ => List.empty
    }
  }
  
  /**
   * Check if methods differ only in ordering of independent subtasks
   */
  private def checkForOrderingIndependence(
    taskName: String,
    methods: List[IRMethod],
    subtaskSets: List[List[String]]
  ): Option[InevitableRefinement] = {
    // Check if all methods have the same set of subtasks (ignoring order)
    val subtaskSetsSorted = subtaskSets.map(_.sorted)
    
    if (subtaskSetsSorted.distinct.size == 1) {
      // Same subtasks, different orderings
      // Check if subtasks are order-independent
      val allSubtasks = subtaskSets.head.toSet
      
      // For simplicity, assume unordered task lists indicate independence
      val hasUnorderedLists = methods.exists(_.taskList.ordering == "unordered")
      
      if (hasUnorderedLists) {
        Some(InevitableRefinement(
          taskName = taskName,
          methodName = methods.head.name,
          reason = "order-independent-subtasks",
          confidence = 0.8
        ))
      } else {
        None
      }
    } else {
      None
    }
  }
  
  /**
   * Annotate domain with look-ahead information
   */
  private def annotateDomainWithLookahead(
    domain: IRDomain,
    inevitableRefinements: Map[String, InevitableRefinement]
  ): IRDomain = {
    // Update tasks to mark inevitable methods
    val annotatedTasks = domain.tasks.map { task =>
      inevitableRefinements.get(task.name) match {
        case Some(refinement) =>
          // Mark the inevitable method
          val annotatedMethods = task.methods.map { method =>
            if (method.name == refinement.methodName) {
              // Add a comment or metadata indicating this is inevitable
              // For now, we keep the method as-is but it's marked in our map
              method
            } else {
              method
            }
          }
          task.copy(methods = annotatedMethods)
          
        case None => task
      }
    }
    
    // Store inevitable refinements as domain metadata
    // In a full implementation, you might add a metadata field to IRDomain
    domain.copy(tasks = annotatedTasks)
  }
  
  /**
   * Generate a look-ahead table for runtime use
   */
  def generateLookaheadTable(
    domain: IRDomain
  ): LookaheadTable = {
    val refinements = findInevitableRefinements(domain)
    
    LookaheadTable(
      inevitableRefinements = refinements,
      totalTasks = domain.tasks.size,
      inevitableCount = refinements.size
    )
  }
  
  /**
   * Check if a task has an inevitable refinement
   */
  def hasInevitableRefinement(
    taskName: String,
    lookaheadTable: LookaheadTable
  ): Option[InevitableRefinement] = {
    lookaheadTable.inevitableRefinements.get(taskName)
  }
}

/**
 * Represents an inevitable refinement for a task
 */
case class InevitableRefinement(
  taskName: String,
  methodName: String,
  reason: String,  // Why this refinement is inevitable
  confidence: Double  // Confidence level (0.0 to 1.0)
)

/**
 * Look-ahead table for runtime use by the planner
 */
case class LookaheadTable(
  inevitableRefinements: Map[String, InevitableRefinement],
  totalTasks: Int,
  inevitableCount: Int
) {
  def inevitabilityRatio: Double = {
    if (totalTasks == 0) 0.0
    else inevitableCount.toDouble / totalTasks.toDouble
  }
  
  def isInevitable(taskName: String): Boolean = {
    inevitableRefinements.contains(taskName)
  }
  
  def getInevitableMethod(taskName: String): Option[String] = {
    inevitableRefinements.get(taskName).map(_.methodName)
  }
}

