package org.planx.sh.solving

import grizzled.slf4j.Logging
import org.planx.sh.problem.{Operator, OperatorInstance, Task, TaskInstance, TaskList}
import org.planx.sh.utility.{Messaging, Statistics}
import org.planx.sh.solution.Plan

import scala.collection.mutable._
import compat.Platform._
import management._

/** Generates plans for a task network.
  *
  * Each `process` call owns the buffer that accumulates its plans and returns a
  * snapshot of it, so repeated and concurrent calls cannot see each other's results.
  * `statistics` is still per instance: use one PlanGeneration per run when the
  * counters matter.
  */
case class PlanGeneration(_state: State, domainTasks: List[Task], domainOperators: List[Operator]) extends Logging {
  /** Plans found by the most recently completed 'process' call. Purely informational;
    * 'process' returns a copy so callers cannot mutate this accumulator.
    */
  @volatile var plans = ListBuffer[Plan]()
  /** Statistics of this run, kept per instance so concurrent runs cannot corrupt each other. */
  val statistics = new Statistics

  info(Messaging.printPlanningSystemMessage + "Starting the plan-generation process.")

  def process(goalTaskList: List[List[InstanceUnifier]], numPlans: Int): Option[ListBuffer[Plan]] = {
    val foundPlans = ListBuffer[Plan]()
    val state = this._state.clone

    val tStart = currentTime

    try {
      search(goalTaskList, List(), state, new Stack[InstanceUnifier], foundPlans, numPlans)

      statistics.planningTime = (currentTime - tStart)
      statistics.memory = ManagementFactory.getMemoryMXBean.getHeapMemoryUsage.getUsed
      statistics.numberOfPlans = foundPlans.size

      if(foundPlans.isEmpty) None
      else {
        statistics.planLength = foundPlans.reverse.head.length
        info(Messaging.printPlanningSystemMessage + "Finished the plan-generation process.")
        info(Messaging.printPlanningSystemMessage + "Found plan(s).")
        Some(ListBuffer(foundPlans: _*))
      }
    } catch {
      case e: StackOverflowError => error(Messaging.printPlanningSystemMessage + " Could not find a plan due to stack overflow.")
        statistics.planningTime = (currentTime - tStart)
        statistics.memory = ManagementFactory.getMemoryMXBean.getHeapMemoryUsage.getUsed
        statistics.numberOfPlans = foundPlans.size
      None
    } finally {
      plans = foundPlans
    }
  }

  private def search(l: List[List[InstanceUnifier]], r: List[List[InstanceUnifier]], state: State, s: Stack[InstanceUnifier], plans: ListBuffer[Plan], nPlans: Int): Unit = {
    def helper(left: List[List[InstanceUnifier]], right: List[List[InstanceUnifier]]): Boolean = {
      statistics.numberOfRecursiveCalls += 1
      (left.head.isEmpty, right.isEmpty) match {
        case (true, false) => return helper(List(right.head), right.tail)
        case (true, true) => 
          plans += Plan(s)
          return !(plans.size < nPlans)
        case (_, _) =>
          left.head.head match {
            case (t: TaskInstance) =>
              statistics.numberOfEvaluatedStates += 1
              for (tl <- t.decompose(state, domainTasks, domainOperators)) {
                statistics.numberOfDecomposedTasks += 1
                val instanceList = translateToInstances(tl)
                if(instanceList.nonEmpty) {
                  for (instance <- instanceList) {
                    if(helper(List(List(instance.head)), ((instance.tail :::  left.head.tail) :: left.tail ::: right) filter (_ != Nil))) return true
                  }
                } else {
                  if (helper(List(left.head.tail) ++ left.tail, right)) return true
                }
              }
              false
            case (o: OperatorInstance) =>
              val temp = o.decompose2(state)
              statistics.numberOfEvaluatedStates += 1
              while (temp.hasNext) {
                val nextBinding = temp.next()
                o.execute(state, nextBinding)
                if(!o.name.startsWith("bk-")) s.push(o)
                val solved = (left.head.tail.isEmpty, right.isEmpty) match {
                  case (false, false) =>
                    helper(List(left.head.tail) ++ left.tail, right) ||
                      right.exists(r => helper(List(r), List(left.head.tail) ++ left.tail ++ right diff List(r)))
                  case (true, false) =>
                    right.exists(r => helper(List(r), right diff List(r)))
                  case (_, _) => helper(List(left.head.tail) ++ left.tail, List())
                }
                if (solved) return true
                o.undo(state)
                if(!o.name.startsWith("bk-")) s.pop
              }
              false
          }
      }
    }
    helper(l, r)
  }

  def flatten(taskList: TaskList): List[List[InstanceUnifier]] = {
    val expandedElements: List[List[List[InstanceUnifier]]] = taskList.tasks.flatMap {
      case unifier: InstanceUnifier => Some(List(List(unifier)))
      case nested: TaskList =>
        val flattened = flatten(nested)
        if (flattened.isEmpty) None else Some(flattened)
    }

    if (expandedElements.isEmpty) return List()

    def concatGroups(groups: List[List[List[InstanceUnifier]]]): List[List[InstanceUnifier]] = {
      groups.foldLeft(List(List.empty[InstanceUnifier])) { (acc, group) =>
        for {
          prefix <- acc
          seq <- group
        } yield prefix ::: seq
      }
    }

    taskList.ordering match {
      case "sequence" => concatGroups(expandedElements)
      case "unordered" => permutations(expandedElements).flatMap(concatGroups)
    }
  }

  private def permutations[T](list: List[T]): List[List[T]] = list match {
    case Nil => List(Nil)
    case _ =>
      list.indices.toList.flatMap { i =>
        val elem = list(i)
        val rest = list.take(i) ++ list.drop(i + 1)
        permutations(rest).map(elem :: _)
      }
  }

  private def translateToInstances(tl: TaskList): List[List[InstanceUnifier]] = flatten(tl)
}