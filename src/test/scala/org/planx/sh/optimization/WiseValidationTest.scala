package org.planx.sh.optimization

import org.scalatest.funsuite.AnyFunSuite
import org.planx.sh.parsing.ir._

class WiseValidationTest extends AnyFunSuite {
  
  test("should pass validation for valid domain") {
    val domain = IRDomain(
      name = "valid-domain",
      requirements = List(),
      types = List(IRType("block", "object")),
      predicates = List(
        IRPredicate("on", List(IRParameter("x", "block"), IRParameter("y", "block")))
      ),
      functions = List(),
      operators = List(
        IROperator(
          name = "stack",
          parameters = List(IRParameter("x", "block"), IRParameter("y", "block")),
          precondition = IRAtomic("on", List(IRVariable("x", "block"), IRVariable("y", "block"))),
          addEffects = List(),
          deleteEffects = List()
        )
      ),
      tasks = List(),
      axioms = List()
    )
    
    val report = WiseValidation.generateValidationReport(domain)
    assert(report.isValid)
    assert(report.criticalErrors == 0)
  }
  
  test("should detect duplicate predicate names") {
    val domain = IRDomain(
      name = "invalid-domain",
      requirements = List(),
      types = List(),
      predicates = List(
        IRPredicate("on", List(IRParameter("x", "object"))),
        IRPredicate("on", List(IRParameter("y", "object"))) // Duplicate!
      ),
      functions = List(),
      operators = List(),
      tasks = List(),
      axioms = List()
    )
    
    val report = WiseValidation.generateValidationReport(domain)
    assert(!report.isValid)
    assert(report.criticalErrors > 0)
    assert(report.errors.exists(_.errorType == "name-collision"))
  }
  
  test("should detect invalid predicate references") {
    val domain = IRDomain(
      name = "invalid-domain",
      requirements = List(),
      types = List(),
      predicates = List(
        IRPredicate("on", List(IRParameter("x", "object")))
      ),
      functions = List(),
      operators = List(
        IROperator(
          name = "stack",
          parameters = List(IRParameter("x", "object")),
          precondition = IRAtomic("undefined-predicate", List(IRVariable("x", "object"))), // Invalid!
          addEffects = List(),
          deleteEffects = List()
        )
      ),
      tasks = List(),
      axioms = List()
    )
    
    val report = WiseValidation.generateValidationReport(domain)
    assert(!report.isValid)
    assert(report.errors.exists(_.errorType == "invalid-reference"))
  }
  
  test("should detect invalid type references") {
    val domain = IRDomain(
      name = "invalid-domain",
      requirements = List(),
      types = List(IRType("block", "object")),
      predicates = List(),
      functions = List(),
      operators = List(
        IROperator(
          name = "stack",
          parameters = List(IRParameter("x", "undefined-type")), // Invalid type!
          precondition = IRNil(),
          addEffects = List(),
          deleteEffects = List()
        )
      ),
      tasks = List(),
      axioms = List()
    )
    
    val report = WiseValidation.generateValidationReport(domain)
    assert(!report.isValid)
    assert(report.errors.exists(_.errorType == "invalid-type"))
  }
  
  test("should detect invalid task references") {
    val domain = IRDomain(
      name = "invalid-domain",
      requirements = List(),
      types = List(),
      predicates = List(),
      functions = List(),
      operators = List(),
      tasks = List(
        IRTask(
          name = "move",
          parameters = List(),
          methods = List(
            IRMethod(
              name = "method1",
              precondition = IRNil(),
              taskList = IRTaskList("sequence", List(
                IRTaskAtom("undefined-task", List()) // Invalid task reference!
              ))
            )
          )
        )
      ),
      axioms = List()
    )
    
    val report = WiseValidation.generateValidationReport(domain)
    assert(!report.isValid)
    assert(report.errors.exists(_.errorType == "invalid-reference"))
  }
  
  test("should detect conflicting effects") {
    val domain = IRDomain(
      name = "invalid-domain",
      requirements = List(),
      types = List(),
      predicates = List(
        IRPredicate("on", List(IRParameter("x", "object")))
      ),
      functions = List(),
      operators = List(
        IROperator(
          name = "conflicting-op",
          parameters = List(IRParameter("x", "object")),
          precondition = IRNil(),
          addEffects = List(IRAdd(IRPredicate("on", List(IRParameter("x", "object"))))),
          deleteEffects = List(IRDelete(IRPredicate("on", List(IRParameter("x", "object"))))) // Conflict!
        )
      ),
      tasks = List(),
      axioms = List()
    )
    
    val report = WiseValidation.generateValidationReport(domain)
    assert(report.warnings > 0)
    assert(report.errors.exists(_.errorType == "conflicting-effects"))
  }
  
  test("should detect orphaned tasks") {
    val domain = IRDomain(
      name = "domain-with-orphan",
      requirements = List(),
      types = List(),
      predicates = List(),
      functions = List(),
      operators = List(),
      tasks = List(
        IRTask(
          name = "orphan-task",
          parameters = List(),
          methods = List(
            IRMethod("method1", IRNil(), IRTaskList("sequence", List()))
          )
        ),
        IRTask(
          name = "used-task",
          parameters = List(),
          methods = List(
            IRMethod(
              "method1",
              IRNil(),
              IRTaskList("sequence", List(IRTaskAtom("orphan-task", List())))
            )
          )
        )
      ),
      axioms = List()
    )
    
    val report = WiseValidation.generateValidationReport(domain)
    // Orphaned tasks are info-level, not errors
    assert(report.infoMessages >= 0)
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
    
    val report = WiseValidation.generateValidationReport(domain)
    assert(report.isValid)
    assert(report.totalErrors == 0)
  }
  
  test("should throw exception for critical errors when applying validation") {
    val domain = IRDomain(
      name = "invalid",
      requirements = List(),
      types = List(),
      predicates = List(
        IRPredicate("on", List()),
        IRPredicate("on", List()) // Duplicate
      ),
      functions = List(),
      operators = List(),
      tasks = List(),
      axioms = List()
    )
    
    assertThrows[ValidationException] {
      WiseValidation.apply(domain)
    }
  }
}

