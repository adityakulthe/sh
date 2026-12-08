package org.planx.sh.optimization

import org.planx.sh.parsing.ir._

/**
 * Phase 2, Step 4: Pullup (Precondition Migration)
 * 
 * Moves preconditions from low-level actions up the hierarchy to their parent 
 * methods, identifying "dead branches" (paths that can never be satisfied) and 
 * "loose branches" (paths never reached from top-level tasks).
 * 
 * Purpose:
 * - Identifies impossible decomposition paths early in the search
 * - Eliminates methods that can never succeed
 * - Reduces the branching factor of the search tree
 * 
 * Why Fourth (After Warp):
 * - Requires type-specialized predicates from Typredicate
 * - Works with optimized parameters from Warp
 * - Can be much more aggressive with specific types vs. generic objects
 * - Prepares the domain for landmark extraction
 * 
 * Algorithm:
 * 1. For each method, collect preconditions from all subtasks
 * 2. Propagate these preconditions up to the method level
 * 3. Identify contradictions (preconditions that can never be satisfied)
 * 4. Mark dead branches (methods with unsatisfiable preconditions)
 * 5. Remove loose branches (methods never reachable from top-level)
 * 6. Simplify remaining preconditions by removing redundancies
 */
object PullupOptimization {
  
  /**
   * Apply pullup optimization to the domain
   */
  def apply(domain: IRDomain): IRDomain = {
    // Build reachability graph from top-level tasks
    val reachabilityGraph = buildReachabilityGraph(domain)
    
    // FIRST: Identify and remove dead branches (before pullup modifies preconditions)
    val tasksWithoutDeadBranches = domain.tasks.map { task =>
      removeDeadBranches(task, domain)
    }
    
    // THEN: Propagate preconditions up the hierarchy (on remaining viable methods)
    val tasksWithPulledPreconditions = tasksWithoutDeadBranches.map { task =>
      pullupTaskPreconditions(task, domain, reachabilityGraph)
    }
    
    // Remove loose branches (unreachable from top-level)
    val tasksWithoutLooseBranches = removeLooseBranches(tasksWithPulledPreconditions, reachabilityGraph)
    
    domain.copy(tasks = tasksWithoutLooseBranches)
  }
  
  /**
   * Build a reachability graph showing which tasks can reach which other tasks
   */
  private def buildReachabilityGraph(domain: IRDomain): ReachabilityGraph = {
    val graph = scala.collection.mutable.Map[String, Set[String]]()
    
    // For each task, find all tasks it can reach through its methods
    domain.tasks.foreach { task =>
      val reachable = scala.collection.mutable.Set[String]()
      
      task.methods.foreach { method =>
        val subtasks = extractSubtaskNames(method.taskList)
        reachable ++= subtasks
      }
      
      graph(task.name) = reachable.toSet
    }
    
    // Compute transitive closure
    val transitiveGraph = computeTransitiveClosure(graph.toMap)
    
    ReachabilityGraph(transitiveGraph)
  }
  
  /**
   * Extract all subtask names from a task list
   */
  private def extractSubtaskNames(taskList: IRTaskList): Set[String] = {
    taskList.tasks.flatMap {
      case IRTaskAtom(name, _) => Set(name)
      case IRNestedTaskList(nested) => extractSubtaskNames(nested)
      case _ => Set.empty[String]
    }.toSet
  }
  
  /**
   * Compute transitive closure of reachability graph
   */
  private def computeTransitiveClosure(graph: Map[String, Set[String]]): Map[String, Set[String]] = {
    var closure = graph
    var changed = true
    
    while (changed) {
      changed = false
      val newClosure = closure.map { case (task, reachable) =>
        val expanded = reachable.flatMap(r => closure.getOrElse(r, Set.empty))
        val newReachable = reachable ++ expanded
        if (newReachable.size > reachable.size) {
          changed = true
        }
        (task, newReachable)
      }
      closure = newClosure
    }
    
    closure
  }
  
  /**
   * Pull up preconditions from subtasks to parent methods
   */
  private def pullupTaskPreconditions(
    task: IRTask,
    domain: IRDomain,
    reachability: ReachabilityGraph
  ): IRTask = {
    val optimizedMethods = task.methods.map { method =>
      pullupMethodPreconditions(method, domain)
    }
    
    task.copy(methods = optimizedMethods)
  }
  
  /**
   * Pull up preconditions for a single method
   */
  private def pullupMethodPreconditions(
    method: IRMethod,
    domain: IRDomain
  ): IRMethod = {
    // Collect preconditions from all subtasks
    val subtaskPreconditions = collectSubtaskPreconditions(method.taskList, domain)
    
    // Merge with existing method precondition
    val mergedPrecondition = mergePreconditions(method.precondition, subtaskPreconditions)
    
    // Simplify the merged precondition
    val simplifiedPrecondition = simplifyPrecondition(mergedPrecondition)
    
    method.copy(precondition = simplifiedPrecondition)
  }
  
  /**
   * Collect preconditions from all subtasks in a task list
   */
  private def collectSubtaskPreconditions(
    taskList: IRTaskList,
    domain: IRDomain
  ): List[IRExpression] = {
    taskList.tasks.flatMap {
      case IRTaskAtom(name, _) =>
        // Find the task definition and collect its method preconditions
        domain.tasks.find(_.name == name) match {
          case Some(task) => task.methods.map(_.precondition)
          case None =>
            // Might be an operator - check operators
            domain.operators.find(_.name == name) match {
              case Some(op) => List(op.precondition)
              case None => List.empty
            }
        }
        
      case IRNestedTaskList(nested) =>
        collectSubtaskPreconditions(nested, domain)
        
      case _ => List.empty
    }
  }
  
  /**
   * Merge multiple preconditions into a single expression
   */
  private def mergePreconditions(
    basePrecondition: IRExpression,
    additionalPreconditions: List[IRExpression]
  ): IRExpression = {
    val allPreconditions = basePrecondition :: additionalPreconditions
    val nonNilPreconditions = allPreconditions.filterNot(_ == IRNil())
    
    nonNilPreconditions match {
      case Nil => IRNil()
      case single :: Nil => single
      case multiple => multiple.reduce((left, right) => IRAnd(left, right))
    }
  }
  
  /**
   * Simplify a precondition by removing redundancies and contradictions
   */
  private def simplifyPrecondition(expr: IRExpression): IRExpression = expr match {
    case IRAnd(left, right) =>
      val simplifiedLeft = simplifyPrecondition(left)
      val simplifiedRight = simplifyPrecondition(right)
      
      // Preserve contradictions in explicit form so downstream checks detect unsatisfiability
      if (isContradiction(simplifiedLeft, simplifiedRight)) {
        IRAnd(simplifiedLeft, simplifiedRight)
      } else {
        // Remove redundancies
        (simplifiedLeft, simplifiedRight) match {
          case (IRNil(), _) => simplifiedRight
          case (_, IRNil()) => simplifiedLeft
          case (l, r) if l == r => l // Remove duplicate
          case (l, r) => IRAnd(l, r)
        }
      }
      
    case IROr(left, right) =>
      val simplifiedLeft = simplifyPrecondition(left)
      val simplifiedRight = simplifyPrecondition(right)
      
      (simplifiedLeft, simplifiedRight) match {
        case (IRNil(), _) => IRNil()
        case (_, IRNil()) => IRNil()
        case (l, r) if l == r => l
        case (l, r) => IROr(l, r)
      }
      
    case IRNot(e) =>
      IRNot(simplifyPrecondition(e))
      
    case other => other
  }
  
  /**
   * Check if two expressions contradict each other
   */
  private def isContradiction(expr1: IRExpression, expr2: IRExpression): Boolean = {
    (expr1, expr2) match {
      case (IRAtomic(name1, terms1), IRNot(IRAtomic(name2, terms2))) =>
        name1 == name2 && terms1 == terms2
      case (IRNot(IRAtomic(name1, terms1)), IRAtomic(name2, terms2)) =>
        name1 == name2 && terms1 == terms2
      case _ => false
    }
  }
  
  /**
   * Remove methods with unsatisfiable preconditions (dead branches)
   */
  private def removeDeadBranches(task: IRTask, domain: IRDomain): IRTask = {
    val viableMethods = task.methods.filter { method =>
      !isUnsatisfiable(method.precondition, domain)
    }
    
    task.copy(methods = viableMethods)
  }
  
  /**
   * Check if a precondition is unsatisfiable
   */
  private def isUnsatisfiable(expr: IRExpression, domain: IRDomain): Boolean = expr match {
    case IRNil() => false // Empty precondition is always satisfiable

    case IRNot(IRNil()) => true
    
    case IRAnd(left, right) =>
      // Check if either side is unsatisfiable
      if (isUnsatisfiable(left, domain) || isUnsatisfiable(right, domain)) {
        true
      } else {
        // Check for direct contradiction
        if (isContradiction(left, right)) {
          true
        } else {
          // Recursively check all pairs in nested ANDs for contradictions
          val leftAtoms = collectAtomicExpressions(left)
          val rightAtoms = collectAtomicExpressions(right)
          leftAtoms.exists(l => rightAtoms.exists(r => isContradiction(l, r)))
        }
      }
      
    case IROr(left, right) =>
      isUnsatisfiable(left, domain) && isUnsatisfiable(right, domain)
      
    case IRNot(IRNot(e)) => isUnsatisfiable(e, domain)
    
    case IRAtomic(predicateName, _) =>
      // Check if predicate exists in domain
      !domain.predicates.exists(_.name == predicateName)
      
    case _ => false
  }
  
  /**
   * Collect all atomic expressions from a complex expression
   */
  private def collectAtomicExpressions(expr: IRExpression): List[IRExpression] = expr match {
    case atom @ IRAtomic(_, _) => List(atom)
    case not @ IRNot(IRAtomic(_, _)) => List(not)
    case IRAnd(left, right) => collectAtomicExpressions(left) ++ collectAtomicExpressions(right)
    case IROr(left, right) => collectAtomicExpressions(left) ++ collectAtomicExpressions(right)
    case IRNot(e) => collectAtomicExpressions(e).map(a => IRNot(a))
    case _ => List.empty
  }
  
  /**
   * Remove tasks that are never reachable from top-level (loose branches)
   */
  private def removeLooseBranches(
    tasks: List[IRTask],
    reachability: ReachabilityGraph
  ): List[IRTask] = {
    // Map each task to its direct callers among remaining viable methods
    val callersByTask: Map[String, Set[String]] = tasks.foldLeft(Map.empty[String, Set[String]]) { (acc, caller) =>
      val subtasks = caller.methods.flatMap(m => extractSubtaskNames(m.taskList)).toSet
      subtasks.foldLeft(acc) { (m, callee) =>
        m.updated(callee, m.getOrElse(callee, Set.empty) + caller.name)
      }
    }

    // Identify top-level tasks: uncalled tasks as well as cyclic top-level components
    // whose only callers lie within their own reachability set.
    val topLevelTasks = tasks.filter { task =>
      val callers = callersByTask.getOrElse(task.name, Set.empty)
      val reachableFromTask = reachability.reachable.getOrElse(task.name, Set.empty) + task.name
      callers.forall(reachableFromTask.contains)
    }
    
    // Find all tasks reachable from top-level
    val reachableFromTop = topLevelTasks.flatMap { task =>
      reachability.reachable.getOrElse(task.name, Set.empty) + task.name
    }.toSet
    
    // Keep only reachable tasks
    tasks.filter(task => reachableFromTop.contains(task.name))
  }
}

/**
 * Reachability graph showing which tasks can reach which other tasks
 */
case class ReachabilityGraph(
  reachable: Map[String, Set[String]]
) {
  def canReach(from: String, to: String): Boolean = {
    reachable.get(from).exists(_.contains(to))
  }
  
  def isReachableFromAny(task: String, sources: Set[String]): Boolean = {
    sources.exists(source => canReach(source, task))
  }
}

