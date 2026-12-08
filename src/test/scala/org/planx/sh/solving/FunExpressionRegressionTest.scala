package org.planx.sh.solving

import org.scalatest.funsuite.AnyFunSuite
import org.planx.sh.problem.{Constant, Number, Var}

class FunExpressionRegressionTest extends AnyFunSuite {

  test("Operation.calculate evaluates ground expressions and functions with empty binding") {
    val state = State()
    state.add("cost", Array(Constant("a"), Number(12.0)))

    val opGround = Operation("+", List(Number(2.0), Number(3.0)))
    assert(opGround.calculate(state, Binding()) == Number(5.0))

    val opWithFunc = Operation("*", List(Function("cost", List(Constant("a"))), Number(2.0)))
    assert(opWithFunc.calculate(state, Binding()) == Number(24.0))
  }

  test("Operation.calculate handles nested Operations") {
    val state = State()
    val nested = Operation(
      "*",
      List(
        Operation("+", List(Number(2.0), Number(3.0))),
        Operation("-", List(Var('x), Number(4.0)))
      )
    )

    assert(nested.calculate(state, Binding(Var('x) -> Number(10.0))) == Number(30.0))

    val groundNested = Operation("/", List(Operation("+", List(Number(6.0), Number(4.0))), Number(2.0)))
    assert(groundNested.calculate(state, Binding()) == Number(5.0))
  }

  test("Comparison.evaluate works on ground expressions with empty binding") {
    val state = State()
    assert(Comparison("<", List(Number(1.0), Number(2.0))).evaluate(state, Binding()))
    assert(!Comparison(">", List(Number(1.0), Number(2.0))).evaluate(state, Binding()))
    assert(Comparison("=", List(Operation("+", List(Number(2.0), Number(3.0))), Number(5.0))).evaluate(state, Binding()))
  }

  test("Calculator safely handles empty and short argument lists without throwing") {
    assert(Calculator.calculate("-", Nil) == Number(0.0))
    assert(Calculator.calculate("/", Nil) == Number(0.0))
    assert(Calculator.calculate("^", Nil) == Number(0.0))

    assert(!Calculator.compare("member", Nil))
    assert(!Calculator.compare("member", List(Constant("a"))))
    assert(Calculator.compare("member", List(Constant("a"), Constant("b"), Constant("a"))))
    assert(!Calculator.compare("member", List(Constant("c"), Constant("a"), Constant("b"))))
  }

  test("Calculator numeric comparisons reject unbound or non-numeric arguments safely") {
    assert(!Calculator.compare("<", List(Var('x), Number(2.0))))
    assert(!Calculator.compare("<=", List(Constant("a"), Number(2.0))))
  }
}
