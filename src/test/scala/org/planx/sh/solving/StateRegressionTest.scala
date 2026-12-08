package org.planx.sh.solving

import org.scalatest.funsuite.AnyFunSuite
import org.planx.sh.problem.{Constant, Number, Var}

class StateRegressionTest extends AnyFunSuite {

  test("State.remove does not delete unrelated single predicate of same arity") {
    val state = State()
    state.add("edge", Array(Constant("a"), Constant("b")))
    assert(state.size("edge") == 1)

    // Removing a non-existent tuple of same arity must leave edge(a, b) intact
    state.remove("edge", Array(Constant("x"), Constant("y")))
    assert(state.size("edge") == 1)

    val bindings = state.getBindings("edge", Bindable(Var('from), Var('to)), Binding()).toList
    assert(bindings.size == 1)
    assert(bindings.head(Var('from)) == Constant("a"))
    assert(bindings.head(Var('to)) == Constant("b"))
  }

  test("State.remove removes only the matching tuple when multiple exist") {
    val state = State()
    state.add("edge", Array(Constant("a"), Constant("b")))
    state.add("edge", Array(Constant("a"), Constant("c")))

    state.remove("edge", Array(Constant("a"), Constant("b")))
    assert(state.size("edge") == 1)

    val bindings = state.getBindings("edge", Bindable(List(Constant("a"), Var('to))), Binding()).toList
    assert(bindings.size == 1)
    assert(bindings.head(Var('to)) == Constant("c"))
  }

  test("State.update preserves flat argument tuples when multiple fluents share the old value") {
    val state = State()
    state.add("fuel", Array(Constant("truck1"), Number(10.0)))
    state.add("fuel", Array(Constant("truck2"), Number(10.0)))

    // Update truck1 from 10.0 to 20.0 (hits multi-element byarguments bucket on value 10.0)
    state.update("fuel", Array(Constant("truck1"), Number(10.0)), Number(20.0))

    assert(state.evaluate("fuel", List(Constant("truck1")), Binding()) == Number(20.0))
    assert(state.evaluate("fuel", List(Constant("truck2")), Binding()) == Number(10.0))

    // Updating truck2 to 20.0 (same value as truck1) must also keep flat tuples
    state.update("fuel", Array(Constant("truck2"), Number(10.0)), Number(20.0))
    assert(state.evaluate("fuel", List(Constant("truck1")), Binding()) == Number(20.0))
    assert(state.evaluate("fuel", List(Constant("truck2")), Binding()) == Number(20.0))

    // No-op update to same value must not delete the entry
    state.update("fuel", Array(Constant("truck1"), Number(20.0)), Number(20.0))
    assert(state.evaluate("fuel", List(Constant("truck1")), Binding()) == Number(20.0))
  }

  test("State.evaluate intersects all bound positions instead of matching single-index bucket") {
    val state = State()
    state.add("dist", Array(Constant("a"), Constant("b"), Number(5.0)))
    state.add("dist", Array(Constant("c"), Constant("d"), Number(10.0)))

    assert(state.evaluate("dist", List(Constant("a"), Constant("b")), Binding()) == Number(5.0))
    assert(state.evaluate("dist", List(Var('x), Var('y)), Binding(Var('x) -> Constant("c"), Var('y) -> Constant("d"))) == Number(10.0))

    // Mismatched pair (a, d) must fail even though 'a' and 'd' each appear in other tuples
    assertThrows[RuntimeException] {
      state.evaluate("dist", List(Constant("a"), Constant("d")), Binding())
    }

    // Unknown second argument must fail rather than falling back to 'a' bucket
    assertThrows[RuntimeException] {
      state.evaluate("dist", List(Constant("a"), Constant("z")), Binding())
    }
  }

  test("State.evaluate supports zero-arity and partially bound functions") {
    val state = State()
    state.add("total_cost", Array(Number(42.0)))
    assert(state.evaluate("total_cost", Nil, Binding()) == Number(42.0))

    state.add("capacity", Array(Constant("r1"), Constant("c1"), Number(7.0)))
    assert(state.evaluate("capacity", List(Constant("r1"), Var('unbound)), Binding()) == Number(7.0))
  }
}
