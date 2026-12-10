package org.planx.sh

import org.planx.sh.problem._
import org.planx.sh.services.PlanningServices
import org.planx.sh.solving._
import org.scalatest.funsuite.AnyFunSuite

import scala.concurrent.ExecutionContext.Implicits.global
import scala.concurrent.duration._
import scala.concurrent.{Await, Future}

class Wave5RegressionTest extends AnyFunSuite {

  private def operator(name: String,
                       precond: Expression = ExpressionNil(),
                       adds: List[Predicate] = Nil,
                       deletes: List[Predicate] = Nil,
                       assignments: List[Assignment] = Nil): Operator = new Operator {
    _name = name
    this.precondition = precond
    add = adds.map(Add)
    delete = deletes.map(Delete)
    assignment = assignments
  }

  private def primitiveOperator(name: String): DomainOperator =
    DomainOperator(
      name = name,
      parameters = List(),
      precondition = ExpressionNil(),
      add = List(),
      delete = List(),
      assignment = List(),
      cost = 0.0
    )

  test("Operator undo reverses numeric assignments exactly") {
    val state = State()
    state.add("light-level", Array(Number(10)))
    state.add("fuel", Array(Constant("t1"), Number(40)))

    val work = operator(
      "work",
      assignments = List(
        NumericAssignment("increase", Function("light-level", List()), Number(25)),
        NumericAssignment("decrease", Function("fuel", List(Constant("t1"))), Number(5))
      )
    )

    val instance = work(Nil)
    instance.execute(state, Binding())

    assert(state.evaluate("light-level", List(), Binding()).n == 35.0)
    assert(state.evaluate("fuel", List(Constant("t1")), Binding()).n == 35.0)

    instance.undo(state)

    assert(state.evaluate("light-level", List(), Binding()).n == 10.0)
    assert(state.evaluate("fuel", List(Constant("t1")), Binding()).n == 40.0)
  }

  test("Operator execute does not duplicate atoms and undo restores added and deleted atoms") {
    val state = State()
    state.add("todo", Array(Constant("a")))
    state.add("done", Array(Constant("a")))

    val work = operator(
      "work",
      adds = List(Predicate("done", List(Constant("a"))), Predicate("extra", List(Constant("a")))),
      deletes = List(Predicate("todo", List(Constant("a"))), Predicate("missing", List(Constant("a"))))
    )

    val instance = work(Nil)
    instance.execute(state, Binding())

    assert(state.size("done") == 1) // an atom already present is not duplicated
    assert(state.size("extra") == 1)
    assert(state.size("todo") == 0)
    assert(state.size("missing") == 0)

    instance.undo(state)

    assert(state.size("done") == 1)
    assert(state.size("extra") == 0)
    assert(state.size("todo") == 1)
    assert(state.size("missing") == 0)
  }

  test("PlanGeneration backtracking restores numeric fluents before trying the next ordering") {
    val state = State()
    state.add("level", Array(Number(0)))

    val bump = operator(
      "bump",
      assignments = List(NumericAssignment("increase", Function("level", List()), Number(1)))
    )
    val check = operator(
      "check",
      precond = ExpressionComparison(Comparison("=", List(Function("level", List()), Number(0)))),
      adds = List(Predicate("checked", Nil))
    )

    val doBoth = new Task {
      _name = "do-both"
      methods = List(
        Method("m_unordered", ExpressionNil(),
          TaskList("unordered", List(Predicate("bump"), Predicate("check"))))
      )
    }

    def run(numPlans: Int) =
      PlanGeneration(state, List(doBoth), List(bump, check)).process(List(List(doBoth(Nil))), numPlans)

    val first = run(1)
    assert(first.isDefined)
    assert(first.get.head.length == 2)
    val firstPlan = first.get.head.toString

    // Asking for more plans must not change the first one.
    val many = run(3)
    assert(many.isDefined)
    assert(many.get.head.toString == firstPlan)
  }

  test("Statistics are scoped to a single PlanGeneration") {
    val first = PlanGeneration(State(), Nil, Nil)
    val second = PlanGeneration(State(), Nil, Nil)

    first.statistics.numberOfRecursiveCalls = 7
    first.statistics.numberOfPlans = 3

    assert(first.statistics ne second.statistics)
    assert(second.statistics.numberOfRecursiveCalls == 0)
    assert(second.statistics.numberOfPlans == 0)
  }

  test("concurrent planning requests do not mix parser or statistics state") {
    val domainA =
      """(define (domain conc-a)
        |  (:requirements :strips :typing)
        |  (:types thing)
        |  (:predicates (ready-a ?x - thing) (done-a ?x - thing))
        |  (:action mark-a
        |    :parameters (?x - thing)
        |    :precondition (ready-a ?x)
        |    :effect (done-a ?x))
        |)""".stripMargin

    val problemA =
      """(define (problem conc-a-p)
        |  (:domain conc-a)
        |  (:requirements :strips)
        |  (:objects o1 - thing)
        |  (:init (ready-a o1))
        |  (:goal-tasks (sequence (mark-a o1)))
        |)""".stripMargin

    val domainB =
      """(define (domain conc-b)
        |  (:requirements :strips :typing)
        |  (:types thing)
        |  (:predicates (ready-b ?x - thing) (done-b ?x - thing))
        |  (:action mark-b
        |    :parameters (?x - thing)
        |    :precondition (ready-b ?x)
        |    :effect (done-b ?x))
        |)""".stripMargin

    val problemB =
      """(define (problem conc-b-p)
        |  (:domain conc-b)
        |  (:requirements :strips)
        |  (:objects o2 - thing)
        |  (:init (ready-b o2))
        |  (:goal-tasks (sequence (mark-b o2)))
        |)""".stripMargin

    val baselineA = PlanningServices.planWithProvidedDomainAndProblemInString(domainA, problemA, 1)
    val baselineB = PlanningServices.planWithProvidedDomainAndProblemInString(domainB, problemB, 1)
    assert(baselineA.contains("mark-a"))
    assert(baselineB.contains("mark-b"))

    val requests = (1 to 16).map { i =>
      Future {
        if (i % 2 == 0) PlanningServices.planWithProvidedDomainAndProblemInString(domainA, problemA, 1)
        else PlanningServices.planWithProvidedDomainAndProblemInString(domainB, problemB, 1)
      }
    }

    val results = Await.result(Future.sequence(requests.toList), 60.seconds)
    results.zipWithIndex.foreach { case (result, index) =>
      val request = index + 1
      if (request % 2 == 0) {
        assert(result == baselineA, s"request $request mixed domain state: $result")
        assert(!result.contains("mark-b"))
      } else {
        assert(result == baselineB, s"request $request mixed domain state: $result")
        assert(!result.contains("mark-a"))
      }
    }
  }

  test("goal task lists can mix atoms and nested lists") {
    val domain = Domain(
      name = "mixed-goal",
      requirements = List(),
      types = List(),
      predicates = List(),
      functions = List(),
      _operators = List(primitiveOperator("a"), primitiveOperator("b"), primitiveOperator("c")),
      uncoupledTasks = List(),
      axioms = List()
    )

    val unordered = domain.preprocessGoalTaskList(
      TaskList("unordered", List(
        Predicate("a"),
        TaskList("sequence", List(Predicate("b"), Predicate("c")))
      ))
    )
    assert(unordered.map(_.map(_.name)).toSet == Set(List("a", "b", "c"), List("b", "c", "a")))

    val sequence = domain.preprocessGoalTaskList(
      TaskList("sequence", List(
        Predicate("a"),
        TaskList("sequence", List(Predicate("b"), Predicate("c")))
      ))
    )
    assert(sequence.map(_.map(_.name)) == List(List("a", "b", "c")))
  }
}
