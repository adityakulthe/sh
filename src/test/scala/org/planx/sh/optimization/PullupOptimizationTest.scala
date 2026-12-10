package org.planx.sh.optimization

import java.io.File
import org.scalatest.funsuite.AnyFunSuite
import org.planx.sh.parsing.ParserFactory
import org.planx.sh.parsing.ir._
import scala.io.Source

/**
 * Pullup must never delete a method because a precondition mentions an atom
 * that is not declared in `:predicates`. HDDL method preconditions routinely
 * carry type guards such as `(block ?x)`; an undeclared atom is *unknown*, not
 * false. Only a proven contradiction inside one `IRAnd` may prune a branch.
 */
class PullupOptimizationTest extends AnyFunSuite {

  private def read(path: String): String = {
    val source = Source.fromFile(new File(path))
    try source.mkString finally source.close()
  }

  test("pullup preserves method count on type-guarded HDDL domains") {
    val irDomain = ParserFactory.getParser("HDDL")
      .parseDomainToIR(read("src/main/resources/repository/blocksworld-hddl/blocksworld.hddl"))

    val originalCounts = irDomain.tasks.map(_.methods.size)
    assert(originalCounts == List(2, 2, 2, 2), s"fixture changed: $originalCounts")

    val once = PullupOptimization.apply(irDomain)
    assert(once.tasks.map(_.methods.size) == originalCounts,
      s"Pullup deleted methods: ${once.tasks.map(t => t.name -> t.methods.size)}")

    val twice = PullupOptimization.apply(once)
    assert(twice.tasks.map(_.methods.size) == originalCounts,
      s"Pullup is not idempotent: ${twice.tasks.map(t => t.name -> t.methods.size)}")
    assert(twice.tasks.map(_.name) == once.tasks.map(_.name))
    assert(twice.operators.map(_.name) == once.operators.map(_.name))
  }

  test("undeclared atom is not treated as unsatisfiable") {
    val precondition = IRAnd(
      IRAtomic("block", List(IRVariable("x", "block"))),
      IRAtomic("clear", List(IRVariable("x", "block")))
    )
    val domain = IRDomain(
      name = "type-guard",
      requirements = Nil,
      types = List(IRType("block", "object")),
      predicates = List(IRPredicate("clear", List(IRParameter("x", "block")))),
      functions = Nil,
      operators = List(
        IROperator("use", List(IRParameter("x", "block")), IRAtomic("clear", List(IRVariable("x", "block"))), Nil, Nil)
      ),
      tasks = List(
        IRTask(
          name = "guard",
          parameters = List(IRParameter("x", "block")),
          methods = List(
            IRMethod("only", precondition, IRTaskList("sequence", List(IRTaskAtom("use", List(IRVariable("x", "block"))))))
          )
        )
      ),
      axioms = Nil
    )

    val optimized = PullupOptimization.apply(domain)
    val task = optimized.tasks.find(_.name == "guard")
    assert(task.isDefined, "task with an undeclared precondition atom must survive")
    assert(task.get.methods.map(_.name) == List("only"))
  }

  test("proven contradiction is still pruned") {
    val domain = IRDomain(
      name = "contradiction",
      requirements = Nil,
      types = Nil,
      predicates = List(IRPredicate("p", Nil)),
      functions = Nil,
      operators = List(IROperator("base", Nil, IRNil(), Nil, Nil)),
      tasks = List(
        IRTask(
          name = "root",
          parameters = Nil,
          methods = List(
            IRMethod("dead", IRAnd(IRAtomic("p", Nil), IRNot(IRAtomic("p", Nil))),
              IRTaskList("sequence", List(IRTaskAtom("base", Nil)))),
            IRMethod("viable", IRNil(), IRTaskList("sequence", List(IRTaskAtom("base", Nil))))
          )
        )
      ),
      axioms = Nil
    )

    val optimized = PullupOptimization.apply(domain)
    assert(optimized.tasks.find(_.name == "root").get.methods.map(_.name) == List("viable"))
  }
}
