package org.planx.sh

import java.io.{ByteArrayInputStream, InputStream}
import java.nio.charset.StandardCharsets
import org.planx.sh.parsing.hddl.{HDDLDomainParser, HDDLLexer}
import org.planx.sh.parsing.hpdl.{HPDLDomainParser, HPDLLexer}
import org.planx.sh.parsing.shop2.{SHOP2DomainParser, SHOP2Lexer}
import org.planx.sh.problem._
import org.planx.sh.solving._
import org.scalatest.funsuite.AnyFunSuite

import scala.util.parsing.input.CharArrayReader

class Wave4RegressionTest extends AnyFunSuite with ExpressionConversions {

  test("Domain.preprocessGoalTaskList supports primitive operators and duplicate unordered goals") {
    val op = DomainOperator(
      name = "step",
      parameters = List(Var('x)),
      precondition = ExpressionNil(),
      add = List(Add(Predicate("done", List(Var('x))))),
      delete = List(),
      assignment = List(),
      cost = 0.0
    )
    val domain = Domain(
      name = "op-goal-domain",
      requirements = List(),
      types = List(),
      predicates = List(),
      functions = List(),
      _operators = List(op),
      uncoupledTasks = List(),
      axioms = List()
    )

    val seqGoal = TaskList("sequence", List(Predicate("step", List(Constant("a")))))
    val seqInstances = domain.preprocessGoalTaskList(seqGoal)
    assert(seqInstances.size == 1)
    assert(seqInstances.head.size == 1)
    assert(seqInstances.head.head.name == "step")

    val planOpt = PlanGeneration(State(), domain.tasks, domain.operators).process(seqInstances, 1)
    assert(planOpt.isDefined)
    assert(planOpt.get.head.length == 1)

    val dupUnorderedGoal = TaskList("unordered", List(
      Predicate("step", List(Constant("a"))),
      Predicate("step", List(Constant("a")))
    ))
    val unorderedInstances = domain.preprocessGoalTaskList(dupUnorderedGoal)
    assert(unorderedInstances.size == 2)
    assert(unorderedInstances.forall(_.size == 2))

    intercept[IllegalArgumentException] {
      domain.preprocessGoalTaskList(TaskList("parallel", List(Predicate("step", List(Constant("a"))))))
    }
  }

  test("ExpressionForall preserves outer bound variables when evaluating secondExpr") {
    val state = State()
    state.add("package", Array(Constant("p1")))
    // p1 is in city1/t1, NOT city2/t2
    state.add("at", Array(Constant("p1"), Constant("city1")))
    state.add("in", Array(Constant("p1"), Constant("t1")))

    val z = Var('z, "package")
    val x = Var('x, "city")
    val t = Var('t, "truck")
    val expr = ExpressionForall(
      List(z),
      "package" -> z,
      ("at" -> (z, x)) & ("in" -> (z, t))
    )

    val outerWrong = Binding((x, Constant("city2")), (t, Constant("t2")))
    assert(expr.getBindings(state, outerWrong).isEmpty)

    val outerRight = Binding((x, Constant("city1")), (t, Constant("t1")))
    assert(expr.getBindings(state, outerRight).size == 1)
  }

  test("ExpressionOr evaluates left expression at most once when non-empty") {
    var leftCalls = 0
    val countingLeft = new Expression {
      override def getBindings(state: State, binding: Binding): Iterator[Binding] = {
        leftCalls += 1
        Iterator.single(binding)
      }
    }
    val right = new Expression {
      override def getBindings(state: State, binding: Binding): Iterator[Binding] = Iterator.empty
    }

    val results = ExpressionOr(countingLeft, right).getBindings(State(), Binding()).toList
    assert(results.size == 1)
    assert(leftCalls == 1)
  }

  test("Lexers reject unrecognized characters instead of matching empty OpIdLit without advancing") {
    val hddlLexer = new HDDLLexer
    val hpdlLexer = new HPDLLexer
    val shop2Lexer = new SHOP2Lexer

    Seq(
      ("HDDL", hddlLexer.token(new CharArrayReader("@".toCharArray))),
      ("HPDL", hpdlLexer.token(new CharArrayReader("@".toCharArray))),
      ("SHOP2", shop2Lexer.token(new CharArrayReader("@".toCharArray)))
    ).foreach { case (lang, result) =>
      assert(!result.successful || result.next.offset > 0, s"$lang lexer matched empty token without advancing")
    }

    // Verify full Scanner terminates cleanly on unrecognized characters and unknown :keywords
    Seq(
      new hddlLexer.Scanner("(define @ :unknown)"),
      new hpdlLexer.Scanner("(define @ :unknown)"),
      new shop2Lexer.Scanner("(defdomain @ :unknown)")
    ).foreach { initial =>
      var sc = initial
      var steps = 0
      while (!sc.atEnd && steps < 100) {
        sc = sc.rest
        steps += 1
      }
      assert(sc.atEnd, s"Scanner did not reach EOF cleanly within $steps steps")
    }
  }

  test("Domain parsers close provided InputStreams") {
    val hddlDomain =
      """(define (domain test-stream)
        |  (:requirements :strips)
        |  (:predicates (p ?x))
        |  (:action a :parameters (?x) :precondition () :effect (p ?x))
        |)""".stripMargin

    val hpdlDomain = hddlDomain

    val shop2Domain =
      """(defdomain test-stream (
        |  (:operator (!a ?x) () () ((p ?x)))
        |))""".stripMargin

    def trackingStream(content: String): (InputStream, () => Boolean) = {
      var closed = false
      val bytes = content.getBytes(StandardCharsets.UTF_8)
      val is = new ByteArrayInputStream(bytes) {
        override def close(): Unit = {
          closed = true
          super.close()
        }
      }
      (is, () => closed)
    }

    val (hddlIs, isHddlClosed) = trackingStream(hddlDomain)
    HDDLDomainParser.processDomainInputStreamToObject(hddlIs)
    assert(isHddlClosed())

    val (hpdlIs, isHpdlClosed) = trackingStream(hpdlDomain)
    HPDLDomainParser.processDomainInputStreamToObejct(hpdlIs)
    assert(isHpdlClosed())

    val (shop2Is, isShop2Closed) = trackingStream(shop2Domain)
    SHOP2DomainParser.processDomainInputStreamToObject(shop2Is)
    assert(isShop2Closed())
  }
}
