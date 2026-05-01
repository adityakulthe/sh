package org.planx.sh.optimization

import org.planx.sh.parsing.ir._

/**
 * Phase 2, Step 5: Landmark Extraction (Mandatory Waypoints)
 * 
 * Precomputes a table of "landmarks" - facts or tasks that must be true or 
 * executed in every valid solution. Marks mandatory nodes in the decomposition tree.
 * 
 * Purpose:
 * - Identifies unavoidable facts and tasks
 * - Guides search toward necessary subgoals
 * - Enables early detection of unsolvable states
 * 
 * Why Fifth (After Pullup):
 * - Uses results of Pullup to see what is reachable
 * - Dead branches are already removed, making landmark calculation easier
 * - Identifies which tasks are unavoidable in remaining paths
 * 
 * Algorithm:
 * 1. Analyze goal requirements to find necessary preconditions
 * 2. Trace backward through methods to find mandatory tasks
 * 3. Identify facts that must be true at some point in every plan
 * 4. Mark tasks that appear in all valid decomposition paths
 * 5. Create landmark ordering constraints (A must come before B)
 */
object LandmarkExtraction {
  
  /**
   * Apply landmark extraction to the domain
   */
  def apply(domain: IRDomain): IRDomain = {
    // Extract landmarks from the domain structure
    val landmarks = extractLandmarks(domain)
    
    // Annotate domain with landmark information
    val annotatedDomain = annotateDomainWithLandmarks(domain, landmarks)
    
    annotatedDomain
  }
  
  /**
   * Extract all landmarks from the domain
   */
  private def extractLandmarks(domain: IRDomain): LandmarkSet = {
    // Extract fact landmarks (predicates that must be true)
    val factLandmarks = extractFactLandmarks(domain)
    
    // Extract task landmarks (tasks that must be executed)
    val taskLandmarks = extractTaskLandmarks(domain)
    
    // Extract ordering constraints between landmarks
    val orderingConstraints = extractOrderingConstraints(domain, factLandmarks, taskLandmarks)
    
    LandmarkSet(
      factLandmarks = factLandmarks,
      taskLandmarks = taskLandmarks,
      orderingConstraints = orderingConstraints
    )
  }
  
  /**
   * Extract fact landmarks - predicates that must be true in every solution
   */
  private def extractFactLandmarks(domain: IRDomain): Set[FactLandmark] = {
    val landmarks = scala.collection.mutable.Set[FactLandmark]()
    
    // Analyze operator preconditions to find mandatory facts
    domain.operators.foreach { op =>
      val mandatoryFacts = extractMandatoryFacts(op.precondition)
      mandatoryFacts.foreach { fact =>
        landmarks += FactLandmark(
          predicateName = fact.predicateName,
          isGoal = false,
          producers = findProducers(fact.predicateName, domain),
          consumers = findConsumers(fact.predicateName, domain)
        )
      }
    }
    
    // Analyze method preconditions
    domain.tasks.foreach { task =>
      task.methods.foreach { method =>
        val mandatoryFacts = extractMandatoryFacts(method.precondition)
        mandatoryFacts.foreach { fact =>
          landmarks += FactLandmark(
            predicateName = fact.predicateName,
            isGoal = false,
            producers = findProducers(fact.predicateName, domain),
            consumers = findConsumers(fact.predicateName, domain)
          )
        }
      }
    }
    
    landmarks.toSet
  }
  
  /**
   * Extract mandatory facts from a precondition expression
   */
  private def extractMandatoryFacts(expr: IRExpression): Set[MandatoryFact] = expr match {
    case IRAtomic(predicateName, terms) =>
      Set(MandatoryFact(predicateName, terms))
      
    case IRAnd(left, right) =>
      // Both sides must be true, so both are mandatory
      extractMandatoryFacts(left) ++ extractMandatoryFacts(right)
      
    case IROr(left, right) =>
      // Only one side needs to be true, so neither is individually mandatory
      Set.empty
      
    case IRNot(_) =>
      // Negative preconditions don't create landmarks
      Set.empty
      
    case _ => Set.empty
  }
  
  /**
   * Find all operators/methods that can produce a given fact
   */
  private def findProducers(predicateName: String, domain: IRDomain): Set[String] = {
    val producers = scala.collection.mutable.Set[String]()
    
    // Check operators
    domain.operators.foreach { op =>
      if (op.addEffects.exists {
        case IRAdd(pred) => pred.name == predicateName
        case _ => false
      }) {
        producers += op.name
      }
    }
    
    producers.toSet
  }
  
  /**
   * Find all operators/methods that consume (require) a given fact
   */
  private def findConsumers(predicateName: String, domain: IRDomain): Set[String] = {
    val consumers = scala.collection.mutable.Set[String]()
    
    // Check operators
    domain.operators.foreach { op =>
      if (requiresPredicate(op.precondition, predicateName)) {
        consumers += op.name
      }
    }
    
    // Check methods
    domain.tasks.foreach { task =>
      task.methods.foreach { method =>
        if (requiresPredicate(method.precondition, predicateName)) {
          consumers += s"${task.name}.${method.name}"
        }
      }
    }
    
    consumers.toSet
  }
  
  /**
   * Check if an expression requires a specific predicate
   */
  private def requiresPredicate(expr: IRExpression, predicateName: String): Boolean = expr match {
    case IRAtomic(name, _) => name == predicateName
    case IRAnd(left, right) => requiresPredicate(left, predicateName) || requiresPredicate(right, predicateName)
    case IROr(left, right) => requiresPredicate(left, predicateName) || requiresPredicate(right, predicateName)
    case IRNot(e) => requiresPredicate(e, predicateName)
    case _ => false
  }
  
  /**
   * Extract task landmarks - tasks that must be executed in every solution
   */
  private def extractTaskLandmarks(domain: IRDomain): Set[TaskLandmark] = {
    val landmarks = scala.collection.mutable.Set[TaskLandmark]()
    
    // Analyze task decomposition structure
    domain.tasks.foreach { task =>
      // A task is a landmark if:
      // 1. It has only one method (no choice)
      // 2. All methods lead to the same subtasks
      
      if (task.methods.size == 1) {
        // Single method - this task is mandatory if reached
        landmarks += TaskLandmark(
          taskName = task.name,
          isMandatory = true,
          alternativeMethods = Set.empty
        )
      } else if (task.methods.size > 1) {
        // Multiple methods - check if they all require the same subtasks
        val commonSubtasks = findCommonSubtasks(task.methods)
        if (commonSubtasks.nonEmpty) {
          commonSubtasks.foreach { subtaskName =>
            landmarks += TaskLandmark(
              taskName = subtaskName,
              isMandatory = true,
              alternativeMethods = task.methods.map(_.name).toSet
            )
          }
        }
      }
    }
    
    landmarks.toSet
  }
  
  /**
   * Find subtasks that appear in all methods
   */
  private def findCommonSubtasks(methods: List[IRMethod]): Set[String] = {
    if (methods.isEmpty) return Set.empty
    
    val subtaskSets = methods.map { method =>
      extractSubtaskNames(method.taskList)
    }
    
    // Find intersection of all subtask sets
    subtaskSets.reduce((set1, set2) => set1.intersect(set2))
  }
  
  /**
   * Extract subtask names from a task list
   */
  private def extractSubtaskNames(taskList: IRTaskList): Set[String] = {
    taskList.tasks.flatMap {
      case IRTaskAtom(name, _) => Set(name)
      case IRNestedTaskList(nested) => extractSubtaskNames(nested)
      case _ => Set.empty[String]
    }.toSet
  }
  
  /**
   * Extract ordering constraints between landmarks
   */
  private def extractOrderingConstraints(
    domain: IRDomain,
    factLandmarks: Set[FactLandmark],
    taskLandmarks: Set[TaskLandmark]
  ): Set[OrderingConstraint] = {
    val constraints = scala.collection.mutable.Set[OrderingConstraint]()
    
    // For each fact landmark, find what must come before it
    factLandmarks.foreach { factLandmark =>
      // Producers must come before consumers
      factLandmark.producers.foreach { producer =>
        factLandmark.consumers.foreach { consumer =>
          if (producer != consumer) {
            constraints += OrderingConstraint(
              before = producer,
              after = consumer,
              constraintType = "producer-consumer"
            )
          }
        }
      }
    }
    
    // For sequential task lists, extract ordering constraints
    domain.tasks.foreach { task =>
      task.methods.foreach { method =>
        if (method.taskList.ordering == "sequence") {
          val subtasks = method.taskList.tasks.collect {
            case IRTaskAtom(name, _) => name
          }
          
          // Create ordering constraints for sequential tasks
          for (i <- 0 until subtasks.length - 1) {
            constraints += OrderingConstraint(
              before = subtasks(i),
              after = subtasks(i + 1),
              constraintType = "sequential"
            )
          }
        }
      }
    }
    
    constraints.toSet
  }
  
  /**
   * Annotate domain with landmark information
   */
  private def annotateDomainWithLandmarks(
    domain: IRDomain,
    landmarks: LandmarkSet
  ): IRDomain = {
    // For now, we store landmarks as constraints
    // In a full implementation, you might add landmark metadata to tasks/operators
    
    val landmarkConstraints = landmarks.factLandmarks.map { factLandmark =>
      IRStateConstraint(
        IRAtomic(factLandmark.predicateName, List.empty)
      )
    }.toList
    
    domain.copy(
      constraints = domain.constraints ++ landmarkConstraints
    )
  }
}

/**
 * Set of all landmarks in the domain
 */
case class LandmarkSet(
  factLandmarks: Set[FactLandmark],
  taskLandmarks: Set[TaskLandmark],
  orderingConstraints: Set[OrderingConstraint]
)

/**
 * A fact that must be true at some point in every valid plan
 */
case class FactLandmark(
  predicateName: String,
  isGoal: Boolean,
  producers: Set[String],  // Operators/methods that can make this fact true
  consumers: Set[String]   // Operators/methods that require this fact
)

/**
 * A task that must be executed in every valid plan
 */
case class TaskLandmark(
  taskName: String,
  isMandatory: Boolean,
  alternativeMethods: Set[String]  // Different ways to achieve this task
)

/**
 * An ordering constraint between two landmarks
 */
case class OrderingConstraint(
  before: String,  // Task/operator that must come first
  after: String,   // Task/operator that must come after
  constraintType: String  // "producer-consumer", "sequential", etc.
)

/**
 * A mandatory fact extracted from preconditions
 */
case class MandatoryFact(
  predicateName: String,
  terms: List[IRTerm]
)

