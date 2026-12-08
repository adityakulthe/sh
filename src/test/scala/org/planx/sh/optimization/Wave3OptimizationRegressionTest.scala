package org.planx.sh.optimization

import org.scalatest.funsuite.AnyFunSuite
import org.planx.sh.parsing.ir._

class Wave3OptimizationRegressionTest extends AnyFunSuite {

  test("WarpOptimization accounts for IRImply, IRNumericComparison, and conditionalEffects") {
    val op = IROperator(
      name = "complex-op",
      parameters = List(
        IRParameter("p_imply", "object"),
        IRParameter("p_num", "object"),
        IRParameter("p_cond", "object"),
        IRParameter("p_unused", "object")
      ),
      precondition = IRAnd(
        IRImply(
          IRAtomic("flag", List(IRVariable("p_imply", "object"))),
          IRAtomic("ready", List())
        ),
        IRNumericComparison(
          ">",
          IRNumericFunction("fuel", List(IRVariable("p_num", "object"))),
          IRNumericConstant(0.0)
        )
      ),
      addEffects = List(),
      deleteEffects = List(),
      conditionalEffects = List(
        IRConditionalEffect(
          condition = IRAtomic("active", List(IRVariable("p_cond", "object"))),
          addEffects = List(IRAdd(IRPredicate("done", List(IRParameter("p_cond", "object"))))),
          deleteEffects = List()
        )
      )
    )

    val domain = IRDomain(
      name = "warp-test",
      requirements = Nil,
      types = Nil,
      predicates = List(
        IRPredicate("flag", List(IRParameter("x", "object"))),
        IRPredicate("ready", Nil),
        IRPredicate("active", List(IRParameter("x", "object"))),
        IRPredicate("done", List(IRParameter("x", "object")))
      ),
      functions = List(IRFunction("fuel", List(IRParameter("x", "object")), "number")),
      operators = List(op),
      tasks = Nil,
      axioms = Nil
    )

    val optimized = WarpOptimization.apply(domain)
    val paramNames = optimized.operators.head.parameters.map(_.name)
    assert(paramNames == List("p_imply", "p_num", "p_cond"))
  }

  test("WarpOptimization preserves IRImply and IRAtomic terms in method preconditions") {
    val task = IRTask(
      name = "t",
      parameters = List(
        IRParameter("x", "object"),
        IRParameter("y", "object"),
        IRParameter("unused", "object")
      ),
      methods = List(
        IRMethod(
          name = "m",
          precondition = IRImply(
            IRAtomic("p", List(IRVariable("x", "object"))),
            IRAtomic("q", List(IRVariable("y", "object")))
          ),
          taskList = IRTaskList("sequence", List(IRTaskAtom("op", List(IRVariable("x", "object")))))
        )
      )
    )

    val domain = IRDomain(
      name = "warp-atomic-test",
      requirements = Nil,
      types = Nil,
      predicates = List(
        IRPredicate("p", List(IRParameter("a", "object"))),
        IRPredicate("q", List(IRParameter("b", "object")))
      ),
      functions = Nil,
      operators = List(IROperator("op", List(IRParameter("x", "object")), IRNil(), Nil, Nil)),
      tasks = List(task),
      axioms = Nil
    )

    val optimized = WarpOptimization.apply(domain)
    val optTask = optimized.tasks.head
    assert(optTask.parameters.map(_.name) == List("x", "y"))
    assert(optTask.methods.head.precondition == IRImply(
      IRAtomic("p", List(IRVariable("x", "object"))),
      IRAtomic("q", List(IRVariable("y", "object")))
    ))
  }

  test("PullupOptimization preserves IRNil methods, detects contradictions, and preserves cyclic top-level tasks") {
    val domain = IRDomain(
      name = "pullup-regression",
      requirements = Nil,
      types = Nil,
      predicates = List(IRPredicate("p", Nil), IRPredicate("q", Nil)),
      functions = Nil,
      operators = List(
        IROperator("base-op", Nil, IRNil(), Nil, Nil)
      ),
      tasks = List(
        IRTask(
          name = "top-cycle-a",
          parameters = Nil,
          methods = List(
            IRMethod(
              name = "viable-empty-precond",
              precondition = IRNil(),
              taskList = IRTaskList("sequence", List(IRTaskAtom("top-cycle-b", Nil)))
            ),
            IRMethod(
              name = "dead-contradiction",
              precondition = IRAnd(IRAtomic("p", Nil), IRNot(IRAtomic("p", Nil))),
              taskList = IRTaskList("sequence", List(IRTaskAtom("base-op", Nil)))
            ),
            IRMethod(
              name = "dead-nested-contradiction",
              precondition = IRAnd(IRAtomic("q", Nil), IRAnd(IRAtomic("p", Nil), IRNot(IRAtomic("p", Nil)))),
              taskList = IRTaskList("sequence", List(IRTaskAtom("base-op", Nil)))
            )
          )
        ),
        IRTask(
          name = "top-cycle-b",
          parameters = Nil,
          methods = List(
            IRMethod(
              name = "recurse-to-a",
              precondition = IRAtomic("q", Nil),
              taskList = IRTaskList("sequence", List(IRTaskAtom("top-cycle-a", Nil)))
            ),
            IRMethod(
              name = "base-case",
              precondition = IRNil(),
              taskList = IRTaskList("sequence", List(IRTaskAtom("base-op", Nil)))
            )
          )
        )
      ),
      axioms = Nil
    )

    val optimized = PullupOptimization.apply(domain)
    val taskA = optimized.tasks.find(_.name == "top-cycle-a")
    val taskB = optimized.tasks.find(_.name == "top-cycle-b")

    assert(taskA.isDefined, "Cyclic top-level task top-cycle-a should be preserved")
    assert(taskB.isDefined, "Cyclic top-level task top-cycle-b should be preserved")
    assert(taskA.get.methods.map(_.name) == List("viable-empty-precond"))
    assert(taskB.get.methods.map(_.name) == List("recurse-to-a", "base-case"))
  }
}
