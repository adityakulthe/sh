package org.planx.sh.solving

import java.util.concurrent.CountDownLatch

import org.scalatest.funsuite.AnyFunSuite
import org.planx.sh.problem.{Constant, Var}

/** The read paths of State (size, getBindings, evaluate) must not install containers
  * for predicates that are absent. A State is shared between planner threads, so a read
  * that mutates the `atoms` map races with every other reader and writer of that state.
  */
class StateConcurrentReadTest extends AnyFunSuite {

  private val ThreadCount = 8
  private val Iterations = 500
  private val JoinTimeoutMillis = 30000L

  test("read paths do not create containers for absent predicates") {
    val state = State()
    state.add("edge", Array(Constant("a"), Constant("b")))

    assert(state.size("missing") == 0)
    assert(!state.getBindings("missing", Bindable(Var('x)), Binding()).hasNext)
    assertThrows[RuntimeException] {
      state.evaluate("missing", Nil, Binding())
    }

    assert(state.atoms.keySet == Set("edge"), "a read installed a container: " + state.atoms.keySet)
  }

  test("concurrent reads of absent predicates do not corrupt the state") {
    val state = State()
    state.add("edge", Array(Constant("a"), Constant("b")))

    val start = new CountDownLatch(1)
    val failures = new Array[Throwable](ThreadCount)
    val observed = new Array[Int](ThreadCount)

    val threads = (0 until ThreadCount).map { t =>
      val thread = new Thread(new Runnable {
        def run(): Unit = {
          try {
            start.await()
            var total = 0
            var i = 0
            while (i < Iterations) {
              total += state.size("absent-" + t)
              total += state.size("absent-shared")
              total += state.size("edge")

              if (state.getBindings("absent-" + t, Bindable(Var('x)), Binding()).hasNext)
                throw new IllegalStateException("an absent predicate produced a binding")

              val present = state.getBindings("edge", Bindable(Var('from), Var('to)), Binding()).size
              if (present != 1) throw new IllegalStateException("present predicate returned " + present + " bindings")
              total += present

              var threw = false
              try state.evaluate("absent-" + t, Nil, Binding())
              catch { case _: RuntimeException => threw = true }
              if (!threw) throw new IllegalStateException("evaluate on an absent fluent must fail")

              i += 1
            }
            observed(t) = total
          } catch {
            case failure: Throwable => failures(t) = failure
          }
        }
      })
      thread.setDaemon(true)
      thread.start()
      thread
    }

    start.countDown()
    threads.foreach(_.join(JoinTimeoutMillis))

    threads.zipWithIndex.foreach { case (thread, i) =>
      assert(!thread.isAlive, "thread " + i + " did not finish: the state read path is stuck")
      assert(failures(i) == null, "thread " + i + " failed: " + failures(i))
    }
    assert(observed.forall(_ == Iterations * 2), "threads observed " + observed.mkString(", "))
    assert(state.atoms.keySet == Set("edge"), "reads installed containers: " + state.atoms.keySet)
  }
}
