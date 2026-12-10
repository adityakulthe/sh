package org.planx.sh.solution

import org.planx.sh.problem.{OperatorInstance, Term, Value, Var}
import org.planx.sh.solving.{InstanceUnifier, State}

/**
 * Test-scope oracle that replays a plan from a snapshot of the initial state.
 *
 * The planner's own search never re-checks an operator's precondition after the
 * plan has been assembled, so a plan that looks plausible can still be invalid
 * (for example when an optimization pass deleted the method that made it
 * reachable). This validator is deliberately independent of the optimizer: it
 * only looks at the plan the engine produced and the problem's initial state.
 *
 * A plan is accepted when, in execution order:
 *  - every step is an operator instance,
 *  - every step's arguments are ground,
 *  - the operator's precondition is satisfied by the state at that point, and
 *  - applying its effects does not reference an unbound variable.
 */
object PlanValidator {

  case class Result(valid: Boolean, message: String = "") {
    def describe: String = if (valid) "valid" else s"invalid: $message"
  }

  def validate(plan: Plan, initialState: State): Result = {
    val state = initialState.clone
    val steps = executionOrder(plan)

    if (steps.isEmpty) return Result(false, "plan contains no operator steps")

    var index = 0
    while (index < steps.length) {
      val step = steps(index)
      val position = index + 1

      step match {
        case _: OperatorInstance =>
          if (!step.arguments.forall(isGround)) {
            return Result(false, s"step $position (${step.name}) has unbound arguments ${step.arguments}")
          }
          try {
            val bindings = step.decompose2(state)
            if (!bindings.hasNext) {
              return Result(false, s"step $position (${step.name}) precondition is not satisfied")
            }
            step.execute(state, bindings.next())
          } catch {
            case e: Exception =>
              return Result(false, s"step $position (${step.name}) failed: ${e.getMessage}")
          }
        case other =>
          return Result(false, s"step $position is not an operator: $other")
      }

      index += 1
    }

    Result(true)
  }

  /** Plan steps are accumulated in reverse execution order (the stack top is the
    * last operator executed). Drop the defensive null some runs leave behind.
    */
  private def executionOrder(plan: Plan): List[InstanceUnifier] =
    plan.p.toList.filter(_ != null).reverse

  private def isGround(term: Term): Boolean = term match {
    case _: Value => true
    case v: Var => v.value != null
    case _ => false
  }
}
