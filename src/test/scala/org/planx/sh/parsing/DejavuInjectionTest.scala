package org.planx.sh.parsing

import java.io.File
import org.scalatest.funsuite.AnyFunSuite
import org.planx.sh.optimization.DejavuOptimization
import org.planx.sh.parsing.ir._
import scala.io.Source

/**
 * Memoisation belongs in the search engine's visited set. Injecting
 * `failed-unification` / `successful-unification` atoms into user-visible method
 * preconditions makes every method permanently inapplicable because nothing in
 * the domain ever asserts those bookkeeping atoms.
 */
class DejavuInjectionTest extends AnyFunSuite {

  private val bookkeeping = Set("failed-unification", "successful-unification")

  private def read(path: String): String = {
    val source = Source.fromFile(new File(path))
    try source.mkString finally source.close()
  }

  private def mentions(expr: IRExpression, names: Set[String]): Boolean = expr match {
    case IRAtomic(name, _) => names.contains(name)
    case IRAnd(left, right) => mentions(left, names) || mentions(right, names)
    case IROr(left, right) => mentions(left, names) || mentions(right, names)
    case IRNot(inner) => mentions(inner, names)
    case IRImply(antecedent, consequent) => mentions(antecedent, names) || mentions(consequent, names)
    case _ => false
  }

  test("dejavu does not inject bookkeeping atoms into method preconditions") {
    val irDomain = ParserFactory.getParser("SHOP2")
      .parseDomainToIR(read("src/main/resources/repository/blocksworld-shop2/blocksworld.shop2"))

    val optimized = DejavuOptimization.apply(irDomain)

    val offending = optimized.tasks.flatMap { task =>
      task.methods.filter(method => mentions(method.precondition, bookkeeping))
        .map(method => s"${task.name}.${method.name}")
    }
    assert(offending.isEmpty, s"bookkeeping atoms injected into: ${offending.mkString(", ")}")

    val declared = optimized.predicates.map(_.name).filter(bookkeeping.contains)
    assert(declared.isEmpty, s"bookkeeping predicates declared: ${declared.mkString(", ")}")
  }

}
