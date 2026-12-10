package org.planx.sh.solving

import java.util.concurrent.CountDownLatch

import org.scalatest.funsuite.AnyFunSuite
import org.planx.sh.problem.{Add, Constant, Operator, Predicate}
import org.planx.sh.solution.Plan

import scala.collection.mutable.ListBuffer

/** 'process' must own the buffer that holds the plans of a single run. Accumulating
  * plans in instance state makes repeated and concurrent calls return each other's
  * results.
  */
class PlanGenerationReentrancyTest extends AnyFunSuite {

  private def step(name: String, required: String, produced: String): Operator = new Operator {
    _name = name
    precondition = ExpressionAtomic(required, Bindable(List(Constant("ready"))))
    add = List(Add(Predicate(produced, Nil)))
  }

  private def initialState(): State = {
    val state = State()
    state.add("ready", Array(Constant("ready")))
    state
  }

  test("a second process call on the same instance returns only its own plans") {
    val operator = step("onlyStep", "ready", "after")
    val planner = PlanGeneration(initialState(), Nil, List(operator))
    val goal = List(List(operator(Nil)))

    val first = planner.process(goal, 1)
    assert(first.isDefined)
    assert(first.get.size == 1)

    val second = planner.process(goal, 1)
    assert(second.isDefined)
    assert(second.get.size == 1, "re-running the same goal must not accumulate the previous run's plan")
    assert(!(first.get eq second.get), "each run must return its own plan buffer")
  }

  test("the caller cannot corrupt the plans recorded by the run") {
    val operator = step("onlyStep", "ready", "after")
    val planner = PlanGeneration(initialState(), Nil, List(operator))
    val goal = List(List(operator(Nil)))

    val first = planner.process(goal, 1)
    assert(first.isDefined)
    first.get.clear()

    assert(planner.plans.size == 1, "the returned buffer must be a snapshot, not the planner's accumulator")
    assert(planner.plans.head.length == 1)
  }

  test("concurrent process calls on one instance keep their plans separate") {
    val left = step("onlyLeft", "ready", "leftDone")
    val right = step("onlyRight", "ready", "rightDone")
    val planner = PlanGeneration(initialState(), Nil, List(left, right))

    val goals = Array(List(List(left(Nil))), List(List(right(Nil))))
    val results = new Array[Option[ListBuffer[Plan]]](goals.length)
    val failures = new Array[Throwable](goals.length)
    val start = new CountDownLatch(1)

    val threads = goals.indices.map { i =>
      val thread = new Thread(new Runnable {
        def run(): Unit = {
          try {
            start.await()
            results(i) = planner.process(goals(i), 1)
          } catch {
            case t: Throwable => failures(i) = t
          }
        }
      })
      thread.start()
      thread
    }

    start.countDown()
    threads.foreach(_.join())

    for (i <- goals.indices) {
      assert(failures(i) == null, "planning failed: " + failures(i))
      assert(results(i).isDefined, "thread " + i + " found no plan")
      val plans = results(i).get
      assert(plans.size == 1, "thread " + i + " saw plans from another run: " + plans)
      val expected = if (i == 0) "onlyLeft" else "onlyRight"
      assert(plans.head.toString.contains(expected), "thread " + i + " got " + plans.head)
    }
  }
}
