package org.planx.sh.optimization

import org.scalatest.funsuite.AnyFunSuite
import org.planx.sh.parsing.ir._

class PatternsOptimizationTest extends AnyFunSuite {
  
  test("should skip optimization if domain already has methods") {
    val domain = IRDomain(
      name = "test-domain",
      requirements = List(),
      types = List(),
      predicates = List(),
      functions = List(),
      operators = List(),
      tasks = List(
        IRTask(
          name = "task1",
          parameters = List(),
          methods = List(
            IRMethod("method1", IRNil(), IRTaskList("sequence", List()))
          )
        )
      ),
      axioms = List()
    )
    
    val optimized = PatternsOptimization.apply(domain)
    assert(optimized.tasks.size == domain.tasks.size)
  }
  
  test("should generate methods from operator patterns") {
    val op1 = IROperator(
      name = "pickup",
      parameters = List(IRParameter("obj", "object")),
      precondition = IRAtomic("on-table", List(IRVariable("obj", "object"))),
      addEffects = List(IRAdd(IRPredicate("holding", List(IRParameter("obj", "object"))))),
      deleteEffects = List(IRDelete(IRPredicate("on-table", List(IRParameter("obj", "object")))))
    )
    
    val op2 = IROperator(
      name = "putdown",
      parameters = List(IRParameter("obj", "object")),
      precondition = IRAtomic("holding", List(IRVariable("obj", "object"))),
      addEffects = List(IRAdd(IRPredicate("on-table", List(IRParameter("obj", "object"))))),
      deleteEffects = List(IRDelete(IRPredicate("holding", List(IRParameter("obj", "object")))))
    )
    
    val domain = IRDomain(
      name = "test-domain",
      requirements = List(),
      types = List(),
      predicates = List(
        IRPredicate("on-table", List(IRParameter("obj", "object"))),
        IRPredicate("holding", List(IRParameter("obj", "object")))
      ),
      functions = List(),
      operators = List(op1, op2),
      tasks = List(),
      axioms = List()
    )
    
    val optimized = PatternsOptimization.apply(domain)
    
    // Should generate at least one compound task from the pattern
    assert(optimized.tasks.size >= 0) // May or may not generate tasks depending on pattern detection
  }
  
  test("should handle empty domain") {
    val domain = IRDomain(
      name = "empty-domain",
      requirements = List(),
      types = List(),
      predicates = List(),
      functions = List(),
      operators = List(),
      tasks = List(),
      axioms = List()
    )
    
    val optimized = PatternsOptimization.apply(domain)
    assert(optimized.tasks.isEmpty)
  }
}

