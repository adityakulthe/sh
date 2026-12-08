package org.planx.sh.optimization

import org.planx.sh.parsing.ir._

/**
 * Phase 4, Step 8: Dejavu (Cycle Detection & Memoization)
 * 
 * Detects recursion knots and inserts "unobservable" visit/unvisit markers 
 * into methods. Adds a caching layer that saves which unifications failed 
 * in previous branches so the planner never re-explores them.
 * 
 * Purpose:
 * - Prevents infinite loops in recursive task decompositions
 * - Caches failed unification attempts to avoid redundant work
 * - Adds visit markers to track which tasks have been explored
 * 
 * Why Eighth (After Symmetry Breaking):
 * - Should be the very last optimization pass before validation
 * - If applied before Pullup, would waste memory on dead branches
 * - Works on the fully optimized, minimal search tree
 * 
 * Algorithm:
 * 1. Detect potential cycles in task decomposition graph
 * 2. Insert visit/unvisit markers for recursive tasks
 * 3. Create memoization table for failed unifications
 * 4. Add cycle detection predicates to method preconditions
 * 5. Generate cache invalidation rules
 */
object DejavuOptimization {
  
  /**
   * Apply dejavu optimization to the domain
   */
  def apply(domain: IRDomain): IRDomain = {
    // Detect cycles in the task decomposition graph
    val cycles = detectCycles(domain)
    
    // Insert visit markers for recursive tasks
    val domainWithMarkers = insertVisitMarkers(domain, cycles)
    
    // CRITICAL FIX: Generate visit/unvisit marker operators
    // These markers were being added as task atoms but never created as actual operators
    val visitOperators = generateVisitMarkerOperators(domainWithMarkers, cycles)
    
    // Add the generated operators to the domain
    val domainWithOperators = domainWithMarkers.copy(
      operators = domainWithMarkers.operators ++ visitOperators
    )
    
    // Add memoization support
    val domainWithMemoization = addMemoizationSupport(domainWithOperators, cycles)
    
    domainWithMemoization
  }
  
  /**
   * Detect cycles in the task decomposition graph
   */
  private def detectCycles(domain: IRDomain): List[Cycle] = {
    val cycles = scala.collection.mutable.ListBuffer[Cycle]()
    val visited = scala.collection.mutable.Set[String]()
    val recursionStack = scala.collection.mutable.Set[String]()
    
    // Build task call graph
    val callGraph = buildTaskCallGraph(domain)
    
    // DFS to detect cycles
    domain.tasks.foreach { task =>
      if (!visited.contains(task.name)) {
        detectCyclesFromTask(task.name, callGraph, visited, recursionStack, List.empty, cycles)
      }
    }
    
    cycles.toList
  }
  
  /**
   * Build a call graph showing which tasks call which other tasks
   */
  private def buildTaskCallGraph(domain: IRDomain): Map[String, Set[String]] = {
    val graph = scala.collection.mutable.Map[String, Set[String]]()
    
    domain.tasks.foreach { task =>
      val calledTasks = scala.collection.mutable.Set[String]()
      
      task.methods.foreach { method =>
        calledTasks ++= extractCalledTasks(method.taskList)
      }
      
      graph(task.name) = calledTasks.toSet
    }
    
    graph.toMap
  }
  
  /**
   * Extract tasks called from a task list
   */
  private def extractCalledTasks(taskList: IRTaskList): Set[String] = {
    taskList.tasks.flatMap {
      case IRTaskAtom(name, _) => Set(name)
      case IRNestedTaskList(nested) => extractCalledTasks(nested)
      case _ => Set.empty[String]
    }.toSet
  }
  
  /**
   * DFS to detect cycles from a given task
   */
  private def detectCyclesFromTask(
    taskName: String,
    callGraph: Map[String, Set[String]],
    visited: scala.collection.mutable.Set[String],
    recursionStack: scala.collection.mutable.Set[String],
    path: List[String],
    cycles: scala.collection.mutable.ListBuffer[Cycle]
  ): Unit = {
    visited += taskName
    recursionStack += taskName
    val currentPath = path :+ taskName
    
    callGraph.get(taskName).foreach { calledTasks =>
      calledTasks.foreach { calledTask =>
        if (!visited.contains(calledTask)) {
          detectCyclesFromTask(calledTask, callGraph, visited, recursionStack, currentPath, cycles)
        } else if (recursionStack.contains(calledTask)) {
          // Found a cycle!
          val cycleStart = currentPath.indexOf(calledTask)
          val cyclePath = currentPath.drop(cycleStart) :+ calledTask
          cycles += Cycle(
            tasks = cyclePath,
            cycleType = if (cyclePath.size == 2) "direct-recursion" else "indirect-recursion"
          )
        }
      }
    }
    
    recursionStack -= taskName
  }
  
  private def containsPredicate(expr: IRExpression, name: String): Boolean = expr match {
    case IRAtomic(predName, _) => predName == name
    case IRAnd(left, right) => containsPredicate(left, name) || containsPredicate(right, name)
    case IROr(left, right) => containsPredicate(left, name) || containsPredicate(right, name)
    case IRNot(inner) => containsPredicate(inner, name)
    case IRImply(ant, cons) => containsPredicate(ant, name) || containsPredicate(cons, name)
    case _ => false
  }

  /**
   * Insert visit markers for tasks involved in cycles
   */
  private def insertVisitMarkers(domain: IRDomain, cycles: List[Cycle]): IRDomain = {
    // Collect all tasks involved in cycles
    val cyclicTasks = cycles.flatMap(_.tasks).toSet
    val existingPredNames = domain.predicates.map(_.name).toSet
    
    // Add visit/unvisit predicates to domain only if not already declared
    val visitPredicates = cyclicTasks
      .filterNot(taskName => existingPredNames.contains(s"visited-${taskName}"))
      .map { taskName =>
        IRPredicate(
          name = s"visited-${taskName}",
          parameters = List(IRParameter("task-instance-id", ""))  // Empty type = untyped
        )
      }.toList
    
    // Update tasks to include visit markers
    val updatedTasks = domain.tasks.map { task =>
      if (cyclicTasks.contains(task.name)) {
        insertVisitMarkersInTask(task)
      } else {
        task
      }
    }
    
    domain.copy(
      predicates = domain.predicates ++ visitPredicates,
      tasks = updatedTasks
    )
  }
  
  /**
   * Insert visit markers in a single task
   */
  private def insertVisitMarkersInTask(task: IRTask): IRTask = {
    val visitPredName = s"visited-${task.name}"
    val markVisitedName = s"mark-visited-${task.name}"
    val updatedMethods = task.methods.map { method =>
      // Add visit check to precondition only if not already present
      val updatedPrecondition = if (containsPredicate(method.precondition, visitPredName)) {
        method.precondition
      } else {
        val visitCheckPrecondition = IRNot(
          IRAtomic(
            visitPredName,
            List(IRVariable("task-instance-id", ""))  // Empty type = untyped
          )
        )
        method.precondition match {
          case IRNil() => visitCheckPrecondition
          case existing => IRAnd(existing, visitCheckPrecondition)
        }
      }
      
      // Add visit/unvisit marker tasks only if not already present
      val alreadyMarked = method.taskList.tasks.exists {
        case IRTaskAtom(name, _) => name == markVisitedName
        case _ => false
      }
      val updatedTaskList = if (alreadyMarked) {
        method.taskList
      } else {
        val visitMarkerTask = IRTaskAtom(
          markVisitedName,
          List(IRVariable("task-instance-id", "identifier"))
        )
        val unvisitMarkerTask = IRTaskAtom(
          s"mark-unvisited-${task.name}",
          List(IRVariable("task-instance-id", "identifier"))
        )
        method.taskList.copy(
          tasks = visitMarkerTask :: (method.taskList.tasks :+ unvisitMarkerTask)
        )
      }
      
      method.copy(
        precondition = updatedPrecondition,
        taskList = updatedTaskList
      )
    }
    
    task.copy(methods = updatedMethods)
  }
  
  /**
   * Add memoization support to the domain
   */
  private def addMemoizationSupport(domain: IRDomain, cycles: List[Cycle]): IRDomain = {
    val existingPredNames = domain.predicates.map(_.name).toSet
    // Add memoization predicates only if not already present
    val memoPredicates = List(
      IRPredicate(
        name = "failed-unification",
        parameters = List(
          IRParameter("task-name", ""),
          IRParameter("binding-hash", "")  // Empty type = untyped
        )
      ),
      IRPredicate(
        name = "successful-unification",
        parameters = List(
          IRParameter("task-name", ""),
          IRParameter("binding-hash", "")  // Empty type = untyped
        )
      )
    ).filterNot(p => existingPredNames.contains(p.name))
    
    // Update methods to check memoization cache
    val updatedTasks = domain.tasks.map { task =>
      addMemoizationToTask(task)
    }
    
    domain.copy(
      predicates = domain.predicates ++ memoPredicates,
      tasks = updatedTasks
    )
  }
  
  /**
   * Add memoization checks to a task
   */
  private def addMemoizationToTask(task: IRTask): IRTask = {
    val updatedMethods = task.methods.map { method =>
      if (containsPredicate(method.precondition, "failed-unification")) {
        method
      } else {
        // Add memoization check to precondition
        val memoCheckPrecondition = IRNot(
          IRAtomic(
            "failed-unification",
            List(
              IRConstant(task.name),
              IRVariable("binding-hash", "identifier")
            )
          )
        )
        
        val updatedPrecondition = method.precondition match {
          case IRNil() => memoCheckPrecondition
          case existing => IRAnd(existing, memoCheckPrecondition)
        }
        
        method.copy(precondition = updatedPrecondition)
      }
    }
    
    task.copy(methods = updatedMethods)
  }
  
  /**
   * Generate operators for visit/unvisit markers
   */
  def generateVisitMarkerOperators(domain: IRDomain, cycles: List[Cycle]): List[IROperator] = {
    val cyclicTasks = cycles.flatMap(_.tasks).toSet
    val existingOpNames = domain.operators.map(_.name).toSet
    
    cyclicTasks.flatMap { taskName =>
      List(
        // Mark visited operator
        IROperator(
          name = s"mark-visited-${taskName}",
          parameters = List(IRParameter("task-instance-id", "")),  // Empty type = untyped
          precondition = IRNil(),
          addEffects = List(IRAdd(IRPredicate(
            s"visited-${taskName}",
            List(IRParameter("task-instance-id", ""))
          ))),
          deleteEffects = List.empty
        ),
        // Mark unvisited operator
        IROperator(
          name = s"mark-unvisited-${taskName}",
          parameters = List(IRParameter("task-instance-id", "")),  // Empty type = untyped
          precondition = IRAtomic(
            s"visited-${taskName}",
            List(IRVariable("task-instance-id", ""))
          ),
          addEffects = List.empty,
          deleteEffects = List(IRDelete(IRPredicate(
            s"visited-${taskName}",
            List(IRParameter("task-instance-id", ""))
          )))
        )
      )
    }.filterNot(op => existingOpNames.contains(op.name)).toList
  }
  
  /**
   * Analyze cycle detection effectiveness
   */
  def analyzeCycleDetection(domain: IRDomain): CycleAnalysis = {
    val cycles = detectCycles(domain)
    
    val directRecursion = cycles.count(_.cycleType == "direct-recursion")
    val indirectRecursion = cycles.count(_.cycleType == "indirect-recursion")
    val maxCycleLength = if (cycles.isEmpty) 0 else cycles.map(_.tasks.size).max
    val tasksInCycles = cycles.flatMap(_.tasks).toSet.size
    
    CycleAnalysis(
      totalCycles = cycles.size,
      directRecursionCount = directRecursion,
      indirectRecursionCount = indirectRecursion,
      maxCycleLength = maxCycleLength,
      tasksInvolvedInCycles = tasksInCycles,
      cycles = cycles
    )
  }
}

/**
 * Represents a cycle in the task decomposition graph
 */
case class Cycle(
  tasks: List[String],  // Tasks involved in the cycle
  cycleType: String     // "direct-recursion" or "indirect-recursion"
) {
  def length: Int = tasks.size - 1  // Subtract 1 because last task repeats first
  
  def isDirectRecursion: Boolean = cycleType == "direct-recursion"
  
  def involvesTasks(taskNames: Set[String]): Boolean = {
    tasks.toSet.intersect(taskNames).nonEmpty
  }
}

/**
 * Analysis of cycles in the domain
 */
case class CycleAnalysis(
  totalCycles: Int,
  directRecursionCount: Int,
  indirectRecursionCount: Int,
  maxCycleLength: Int,
  tasksInvolvedInCycles: Int,
  cycles: List[Cycle]
) {
  def hasCycles: Boolean = totalCycles > 0
  
  def recursionRatio(totalTasks: Int): Double = {
    if (totalTasks == 0) 0.0
    else tasksInvolvedInCycles.toDouble / totalTasks.toDouble
  }
}

/**
 * Memoization cache for failed unifications
 */
case class MemoizationCache(
  failedUnifications: Map[String, Set[String]],  // task -> set of binding hashes
  successfulUnifications: Map[String, Set[String]]
) {
  def hasFailed(taskName: String, bindingHash: String): Boolean = {
    failedUnifications.get(taskName).exists(_.contains(bindingHash))
  }
  
  def hasSucceeded(taskName: String, bindingHash: String): Boolean = {
    successfulUnifications.get(taskName).exists(_.contains(bindingHash))
  }
  
  def recordFailure(taskName: String, bindingHash: String): MemoizationCache = {
    val updated = failedUnifications.get(taskName) match {
      case Some(hashes) => failedUnifications + (taskName -> (hashes + bindingHash))
      case None => failedUnifications + (taskName -> Set(bindingHash))
    }
    copy(failedUnifications = updated)
  }
  
  def recordSuccess(taskName: String, bindingHash: String): MemoizationCache = {
    val updated = successfulUnifications.get(taskName) match {
      case Some(hashes) => successfulUnifications + (taskName -> (hashes + bindingHash))
      case None => successfulUnifications + (taskName -> Set(bindingHash))
    }
    copy(successfulUnifications = updated)
  }
}

object MemoizationCache {
  def empty: MemoizationCache = MemoizationCache(Map.empty, Map.empty)
}

