package org.planx.sh.problem

import org.scalatest.funsuite.AnyFunSuite
import org.planx.sh.solving.{Bindable, ExpressionAtomic, PlanGeneration, State}

/** An operator's effects must be instantiated with the binding that satisfied its
  * precondition. That binding extends the parameter binding produced from the
  * operator's arguments, so effects may legitimately refer to variables that only
  * the precondition binds.
  */
class OperatorEffectBindingTest extends AnyFunSuite {

  /** (!visit) with no declared parameters; both the precondition and the effect
    * introduce ?loc.
    */
  private def visitOperator() = new Operator {
    _name = "visit"
    parameters = List()
    precondition = ExpressionAtomic("at", Bindable(List(Var('t), Var('l))))
    add = List(Add(Predicate("visited", List(Var('l)))))
  }

  private def doneOperator() = new Operator {
    _name = "done"
    parameters = List()
    precondition = ExpressionAtomic("visited", Bindable(List(Constant("loc2"))))
    add = List(Add(Predicate("finished", Nil)))
  }

  test("effects can be grounded from a variable that only the precondition binds") {
    val state = State()
    state.add("at", Array(Constant("truck"), Constant("loc1")))

    val instance = visitOperator()(Nil)
    val binding = instance.decompose2(state).toList.head
    assert(binding(Var('l)) == Constant("loc1"))

    instance.execute(state, binding)
    assert(state.contains("visited", Array(Constant("loc1"))))

    instance.undo(state)
    assert(!state.contains("visited", Array(Constant("loc1"))))
  }

  test("every precondition binding produces its own effects") {
    val state = State()
    state.add("at", Array(Constant("truck"), Constant("loc1")))
    state.add("at", Array(Constant("truck"), Constant("loc2")))

    val instance = visitOperator()(Nil)
    val bindings = instance.decompose2(state).toList
    assert(bindings.size == 2)

    for (binding <- bindings) instance.execute(state, binding)

    assert(state.contains("visited", Array(Constant("loc1"))))
    assert(state.contains("visited", Array(Constant("loc2"))))
  }

  test("declared parameter and precondition variable are both ground in effects") {
    val state = State()
    state.add("at", Array(Constant("truck"), Constant("loc1")))

    val operator = new Operator {
      _name = "mark"
      parameters = List(Var('x))
      precondition = ExpressionAtomic("at", Bindable(List(Var('x), Var('l))))
      add = List(Add(Predicate("marked", List(Var('x), Var('l)))))
    }

    val instance = operator(List(Constant("truck")))
    instance.execute(state, instance.decompose2(state).toList.head)

    assert(state.contains("marked", Array(Constant("truck"), Constant("loc1"))))
  }

  test("plan generation reaches a goal whose atom is produced by a precondition variable") {
    val state = State()
    state.add("at", Array(Constant("truck"), Constant("loc2")))

    val visit = visitOperator()
    val done = doneOperator()
    val goal = List(List(visit(Nil), done(Nil)))

    val result = PlanGeneration(state, Nil, List(visit, done)).process(goal, 1)

    assert(result.isDefined, "the goal (visited loc2) is reachable, so a plan must be found")
    val plan = result.get.head
    assert(plan.length == 2)
    assert(plan.toString.contains("visit"))
    assert(plan.toString.contains("done"))
  }
}
