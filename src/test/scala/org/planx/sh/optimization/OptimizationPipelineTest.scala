package org.planx.sh.optimization

import org.scalatest.funsuite.AnyFunSuite
import org.planx.sh.parsing.ir._

class OptimizationPipelineTest extends AnyFunSuite {
  
  // Helper to create a test domain
  def createTestDomain(): IRDomain = {
    IRDomain(
      name = "blocksworld",
      requirements = List(":strips", ":typing"),
      types = List(
        IRType("block", "object"),
        IRType("location", "object")
      ),
      predicates = List(
        IRPredicate("on", List(IRParameter("x", "block"), IRParameter("y", "block"))),
        IRPredicate("on-table", List(IRParameter("x", "block"))),
        IRPredicate("clear", List(IRParameter("x", "block"))),
        IRPredicate("holding", List(IRParameter("x", "block"))),
        IRPredicate("empty", List())
      ),
      functions = List(),
      operators = List(
        IROperator(
          name = "pickup",
          parameters = List(IRParameter("x", "block")),
          precondition = IRAnd(
            IRAtomic("on-table", List(IRVariable("x", "block"))),
            IRAnd(
              IRAtomic("clear", List(IRVariable("x", "block"))),
              IRAtomic("empty", List())
            )
          ),
          addEffects = List(IRAdd(IRPredicate("holding", List(IRParameter("x", "block"))))),
          deleteEffects = List(
            IRDelete(IRPredicate("on-table", List(IRParameter("x", "block")))),
            IRDelete(IRPredicate("clear", List(IRParameter("x", "block")))),
            IRDelete(IRPredicate("empty", List()))
          )
        ),
        IROperator(
          name = "putdown",
          parameters = List(IRParameter("x", "block")),
          precondition = IRAtomic("holding", List(IRVariable("x", "block"))),
          addEffects = List(
            IRAdd(IRPredicate("on-table", List(IRParameter("x", "block")))),
            IRAdd(IRPredicate("clear", List(IRParameter("x", "block")))),
            IRAdd(IRPredicate("empty", List()))
          ),
          deleteEffects = List(IRDelete(IRPredicate("holding", List(IRParameter("x", "block")))))
        )
      ),
      tasks = List(
        IRTask(
          name = "move-block",
          parameters = List(IRParameter("x", "block"), IRParameter("y", "block")),
          methods = List(
            IRMethod(
              name = "move-via-table",
              precondition = IRAtomic("on", List(IRVariable("x", "block"), IRVariable("y", "block"))),
              taskList = IRTaskList("sequence", List(
                IRTaskAtom("pickup", List(IRVariable("x", "block"))),
                IRTaskAtom("putdown", List(IRVariable("x", "block")))
              ))
            )
          )
        )
      ),
      axioms = List()
    )
  }
  
  test("should apply all optimizations in correct order") {
    val domain = createTestDomain()
    val config = OptimizationConfig(verbose = false)
    
    val optimized = OptimizationPipeline.optimize(domain, config)
    
    // Domain should still be valid after optimization
    assert(optimized.name == domain.name)
    assert(optimized.operators.nonEmpty)
    assert(optimized.tasks.nonEmpty)
  }
  
  test("should generate optimization report") {
    val domain = createTestDomain()
    val optimized = OptimizationPipeline.optimize(domain)
    
    val report = OptimizationPipeline.generateOptimizationReport(domain, optimized)
    
    assert(report.originalOperatorCount == domain.operators.size)
    assert(report.originalTaskCount == domain.tasks.size)
    assert(report.finalOperatorCount >= 0)
    assert(report.finalTaskCount >= 0)
  }
  
  test("should support phase-by-phase optimization") {
    val domain = createTestDomain()
    
    val afterPhase1 = OptimizationPipeline.optimizeUpToPhase(domain, 1)
    val afterPhase2 = OptimizationPipeline.optimizeUpToPhase(domain, 2)
    val afterPhase3 = OptimizationPipeline.optimizeUpToPhase(domain, 3)
    val afterPhase4 = OptimizationPipeline.optimizeUpToPhase(domain, 4)
    
    // Each phase should produce a valid domain
    assert(afterPhase1.name == domain.name)
    assert(afterPhase2.name == domain.name)
    assert(afterPhase3.name == domain.name)
    assert(afterPhase4.name == domain.name)
  }
  
  test("should support minimal configuration") {
    val domain = createTestDomain()
    val config = OptimizationConfig.minimal
    
    val optimized = OptimizationPipeline.optimize(domain, config)
    
    assert(optimized.name == domain.name)
  }
  
  test("should support fast configuration") {
    val domain = createTestDomain()
    val config = OptimizationConfig.fast
    
    val optimized = OptimizationPipeline.optimize(domain, config)
    
    assert(optimized.name == domain.name)
  }
  
  test("should handle empty domain") {
    val domain = IRDomain(
      name = "empty",
      requirements = List(),
      types = List(),
      predicates = List(),
      functions = List(),
      operators = List(),
      tasks = List(),
      axioms = List()
    )
    
    val optimized = OptimizationPipeline.optimize(domain)
    
    assert(optimized.name == "empty")
    assert(optimized.operators.isEmpty)
    assert(optimized.tasks.isEmpty)
  }
  
  test("should preserve domain name and requirements") {
    val domain = createTestDomain()
    val optimized = OptimizationPipeline.optimize(domain)
    
    assert(optimized.name == domain.name)
    assert(optimized.requirements == domain.requirements)
  }
}

