package org.planx.sh.solving

import org.scalatest.funsuite.AnyFunSuite
import org.planx.sh.problem.{Add, Constant, Delete, Method, Operator, Predicate, Task, TaskList, Term, Var}

class PlanGenerationRegressionTest extends AnyFunSuite {

  private def makeSimpleOp(opName: String, precond: Expression, adds: List[Predicate], dels: List[Predicate] = Nil): Operator = {
    new Operator {
      _name = opName
      precondition = precond
      add = adds.map(Add)
      delete = dels.map(Delete)
    }
  }

  test("PlanGeneration backtracks across multiple operator bindings") {
    val state = State()
    state.add("candidate", Array(Constant("bad")))
    state.add("candidate", Array(Constant("good")))

    // Operator whose precondition yields two bindings for ?k ("bad" then "good")
    // and applies/undoes the chosen candidate in state.
    val chooseOp = new Operator {
      _name = "choose"
      precondition = ExpressionAtomic("candidate", Bindable(List(Var('k))))

      override def apply(_args: List[Term]) = new Instance {
        var arguments = _args
        val blueprint = Bindable(parameters)
        val name = _name
        private var lastChosen: Option[Term] = None

        override def execute(s: State, b: Binding): Unit = {
          val v = b(Var('k))
          lastChosen = Some(v)
          s.add("chosen", Array(v))
        }

        override def undo(s: State): Unit = {
          lastChosen.foreach(v => s.remove("chosen", Array(v)))
          lastChosen = None
        }
      }
    }

    val finishOp = makeSimpleOp(
      "finish",
      ExpressionAtomic("chosen", Bindable(List(Constant("good")))),
      List(Predicate("done", Nil))
    )

    val goal = List(List(chooseOp(Nil), finishOp(Nil)))
    val result = PlanGeneration(state, Nil, List(chooseOp, finishOp)).process(goal, 1)

    assert(result.isDefined)
    assert(result.get.size == 1)
    assert(result.get.head.length == 2)
  }

  test("PlanGeneration flattens nested sequence TaskLists without ClassCastException") {
    val state = State()
    state.add("ready", Array(Constant("a")))

    val op1 = makeSimpleOp("step1", ExpressionAtomic("ready", Bindable(List(Constant("a")))), List(Predicate("s1", Nil)))
    val op2 = makeSimpleOp("step2", ExpressionAtomic("s1", Bindable(Nil)), List(Predicate("s2", Nil)))
    val op3 = makeSimpleOp("step3", ExpressionAtomic("s2", Bindable(Nil)), List(Predicate("done", Nil)))

    val rootTask = new Task {
      _name = "achieve"
      methods = List(
        Method(
          "m_nested",
          ExpressionNil(),
          TaskList("sequence", List(
            Predicate("step1"),
            TaskList("sequence", List(Predicate("step2"), TaskList("sequence", Nil), Predicate("step3")))
          ))
        )
      )
    }

    val goal = List(List(rootTask(Nil)))
    val result = PlanGeneration(state, List(rootTask), List(op1, op2, op3)).process(goal, 1)

    assert(result.isDefined)
    assert(result.get.head.length == 3)
    val planStr = result.get.head.toString
    assert(planStr.contains("step1"))
    assert(planStr.contains("step2"))
    assert(planStr.contains("step3"))
  }

  test("PlanGeneration handles unordered TaskLists and tries valid permutations") {
    val state = State()
    state.add("start", Array(Constant("x")))

    // opA requires produced(), which is only added by opB.
    // With unordered(opA, opB), the first permutation [opA, opB] fails and [opB, opA] succeeds.
    val opA = makeSimpleOp("opA", ExpressionAtomic("produced", Bindable(Nil)), List(Predicate("finished", Nil)))
    val opB = makeSimpleOp("opB", ExpressionAtomic("start", Bindable(List(Constant("x")))), List(Predicate("produced", Nil)))

    val unorderedTask = new Task {
      _name = "do_both"
      methods = List(
        Method(
          "m_unordered",
          ExpressionNil(),
          TaskList("unordered", List(Predicate("opA"), Predicate("opB")))
        )
      )
    }

    val pg = PlanGeneration(state, List(unorderedTask), List(opA, opB))
    val flattened = pg.flatten(TaskList("unordered", List(opA(Nil), opB(Nil))))
    assert(flattened.size == 2)

    val result = pg.process(List(List(unorderedTask(Nil))), 1)
    assert(result.isDefined)
    val planStr = result.get.head.toString
    assert(planStr.indexOf("opB") < planStr.indexOf("opA"))
  }
}
