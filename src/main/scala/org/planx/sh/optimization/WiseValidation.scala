package org.planx.sh.optimization

import org.planx.sh.parsing.ir._

/**
 * Phase 4, Step 9: Wise (Final Validation)
 * 
 * A final diagnostic tool that scans the fully transformed IR for name 
 * collisions, description mistakes, or errors introduced by other extensions.
 * Acts as the final "compiler check" before the IR is turned into executable code.
 * 
 * Purpose:
 * - Validates the integrity of the optimized domain
 * - Detects errors introduced by optimization passes
 * - Ensures all references are valid
 * - Checks for semantic consistency
 * 
 * Why Last:
 * - Acts as the final safety check after all optimizations
 * - Validates the complete, optimized domain
 * - Catches any errors introduced by the optimization pipeline
 * 
 * Validation Checks:
 * 1. Name collision detection
 * 2. Reference validation (all called tasks/operators exist)
 * 3. Type consistency checking
 * 4. Precondition satisfiability
 * 5. Effect consistency
 * 6. Parameter binding validation
 */
object WiseValidation {
  
  /**
   * Apply final validation to the domain (strict path).
   *
   * Throws `DomainValidation` when a critical error is present. Ingestion never
   * calls this and the optimization pipeline only generates a report, so an
   * optimization cannot turn a valid domain into an exception just because it
   * cannot resolve every atom.
   */
  def apply(domain: IRDomain): IRDomain = {
    // Collect all validation errors
    val errors = validateDomain(domain)
    
    // If there are critical errors, throw exception
    val criticalErrors = errors.filter(_.severity == "critical")
    if (criticalErrors.nonEmpty) {
      throw new DomainValidation(
        ValidationReport(
          totalErrors = errors.size,
          criticalErrors = criticalErrors.size,
          warnings = errors.count(_.severity == "warning"),
          infoMessages = errors.count(_.severity == "info"),
          errors = errors,
          isValid = false
        )
      )
    }
    
    // Log warnings
    val warnings = errors.filter(_.severity == "warning")
    if (warnings.nonEmpty) {
      println(s"[Wise] Validation warnings:\n${warnings.map(_.message).mkString("\n")}")
    }
    
    domain
  }

  /**
   * Validate the entire domain
   */
  private def validateDomain(domain: IRDomain): List[ValidationError] = {
    val errors = scala.collection.mutable.ListBuffer[ValidationError]()
    
    // 1. Check for name collisions
    errors ++= checkNameCollisions(domain)
    
    // 2. Validate all references
    errors ++= validateReferences(domain)
    
    // 3. Check type consistency
    errors ++= checkTypeConsistency(domain)
    
    // 4. Validate preconditions
    errors ++= validatePreconditions(domain)
    
    // 5. Check effect consistency
    errors ++= checkEffectConsistency(domain)
    
    // 6. Validate parameter bindings
    errors ++= validateParameterBindings(domain)
    
    // 7. Check for orphaned tasks
    errors ++= checkOrphanedTasks(domain)
    
    // 8. Validate constraints
    errors ++= validateConstraints(domain)
    
    errors.toList
  }
  
  /**
   * Check for name collisions
   */
  private def checkNameCollisions(domain: IRDomain): List[ValidationError] = {
    val errors = scala.collection.mutable.ListBuffer[ValidationError]()
    
    // Check predicate name collisions (allow PDDL/HDDL overloading across distinct arities/parameter types)
    val duplicatePredicates = domain.predicates
      .groupBy(p => (p.name, p.parameters.map(_.paramType)))
      .filter(_._2.size > 1)
      .keys
      .map(_._1)
      .toList
      .distinct
    duplicatePredicates.foreach { name =>
      errors += ValidationError(
        errorType = "name-collision",
        severity = "critical",
        message = s"Duplicate predicate name: $name",
        location = s"predicates"
      )
    }
    
    // Check operator name collisions
    val operatorNames = domain.operators.map(_.name)
    val duplicateOperators = operatorNames.groupBy(identity).filter(_._2.size > 1).keys
    duplicateOperators.foreach { name =>
      errors += ValidationError(
        errorType = "name-collision",
        severity = "critical",
        message = s"Duplicate operator name: $name",
        location = s"operators"
      )
    }
    
    // Check task name collisions
    val taskNames = domain.tasks.map(_.name)
    val duplicateTasks = taskNames.groupBy(identity).filter(_._2.size > 1).keys
    duplicateTasks.foreach { name =>
      errors += ValidationError(
        errorType = "name-collision",
        severity = "critical",
        message = s"Duplicate task name: $name",
        location = s"tasks"
      )
    }
    
    // Check for operator/task name collisions
    val operatorTaskCollisions = operatorNames.toSet.intersect(taskNames.toSet)
    operatorTaskCollisions.foreach { name =>
      errors += ValidationError(
        errorType = "name-collision",
        severity = "warning",
        message = s"Name used for both operator and task: $name",
        location = s"operators/tasks"
      )
    }
    
    errors.toList
  }
  
  /**
   * Validate all references (tasks, operators, predicates)
   */
  private def validateReferences(domain: IRDomain): List[ValidationError] = {
    val errors = scala.collection.mutable.ListBuffer[ValidationError]()
    
    val validTaskNames = domain.tasks.map(_.name).toSet
    val validOperatorNames = domain.operators.map(_.name).toSet
    val validPredicateNames = domain.predicates.map(_.name).toSet
    val validTypeNames = domain.types.map(_.name).toSet + "object" + "number" + "string"
    
    // Check task method references
    domain.tasks.foreach { task =>
      task.methods.foreach { method =>
        val referencedTasks = extractReferencedTasks(method.taskList)
        referencedTasks.foreach { refTask =>
          if (!validTaskNames.contains(refTask) && !validOperatorNames.contains(refTask)) {
            errors += ValidationError(
              errorType = "invalid-reference",
              severity = "critical",
              message = s"Task '${task.name}' references undefined task/operator: $refTask",
              location = s"task.${task.name}.method.${method.name}"
            )
          }
        }
        
        // Check predicate references in preconditions
        val referencedPredicates = extractReferencedPredicates(method.precondition)
        referencedPredicates.foreach { refPred =>
          // Only flag as error if it's not a predicate AND not a type
          if (!validPredicateNames.contains(refPred) && !validTypeNames.contains(refPred)) {
            errors += ValidationError(
              errorType = "invalid-reference",
              severity = "critical",
              message = s"Method references undefined predicate: $refPred",
              location = s"task.${task.name}.method.${method.name}.precondition"
            )
          }
        }
      }
    }
    
    // Check operator references
    domain.operators.foreach { op =>
      val referencedPredicates = 
        extractReferencedPredicates(op.precondition) ++
        op.addEffects.flatMap(extractPredicateFromEffect) ++
        op.deleteEffects.flatMap(extractPredicateFromEffect)
      
      referencedPredicates.foreach { refPred =>
        // Only flag as error if it's not a predicate AND not a type
        if (!validPredicateNames.contains(refPred) && !validTypeNames.contains(refPred)) {
          errors += ValidationError(
            errorType = "invalid-reference",
            severity = "critical",
            message = s"Operator '${op.name}' references undefined predicate: $refPred",
            location = s"operator.${op.name}"
          )
        }
      }
    }
    
    errors.toList
  }
  
  /**
   * Extract referenced tasks from a task list
   */
  private def extractReferencedTasks(taskList: IRTaskList): Set[String] = {
    taskList.tasks.flatMap {
      case IRTaskAtom(name, _) => Set(name)
      case IRNestedTaskList(nested) => extractReferencedTasks(nested)
      case _ => Set.empty[String]
    }.toSet
  }
  
  /**
   * Extract referenced predicates from an expression
   */
  private def extractReferencedPredicates(expr: IRExpression): Set[String] = expr match {
    case IRAtomic(name, _) => Set(name)
    case IRAnd(left, right) => extractReferencedPredicates(left) ++ extractReferencedPredicates(right)
    case IROr(left, right) => extractReferencedPredicates(left) ++ extractReferencedPredicates(right)
    case IRNot(e) => extractReferencedPredicates(e)
    case _ => Set.empty
  }
  
  /**
   * Extract predicate name from an effect
   */
  private def extractPredicateFromEffect(effect: IREffect): Option[String] = effect match {
    case IRAdd(pred) => Some(pred.name)
    case IRDelete(pred) => Some(pred.name)
  }
  
  /**
   * Check type consistency
   */
  private def checkTypeConsistency(domain: IRDomain): List[ValidationError] = {
    val errors = scala.collection.mutable.ListBuffer[ValidationError]()
    
    val validTypes = domain.types.map(_.name).toSet + "object" + "number" + "string"
    
    // Check operator parameter types
    domain.operators.foreach { op =>
      op.parameters.foreach { param =>
        if (param.paramType.nonEmpty && !validTypes.contains(param.paramType)) {
          errors += ValidationError(
            errorType = "invalid-type",
            severity = "critical",
            message = s"Operator '${op.name}' uses undefined type: ${param.paramType}",
            location = s"operator.${op.name}.parameter.${param.name}"
          )
        }
      }
    }
    
    // Check task parameter types
    domain.tasks.foreach { task =>
      task.parameters.foreach { param =>
        if (param.paramType.nonEmpty && !validTypes.contains(param.paramType)) {
          errors += ValidationError(
            errorType = "invalid-type",
            severity = "critical",
            message = s"Task '${task.name}' uses undefined type: ${param.paramType}",
            location = s"task.${task.name}.parameter.${param.name}"
          )
        }
      }
    }
    
    errors.toList
  }
  
  /**
   * Validate preconditions
   */
  private def validatePreconditions(domain: IRDomain): List[ValidationError] = {
    val errors = scala.collection.mutable.ListBuffer[ValidationError]()
    
    // Check for always-false preconditions
    domain.operators.foreach { op =>
      if (isAlwaysFalse(op.precondition)) {
        errors += ValidationError(
          errorType = "unsatisfiable-precondition",
          severity = "warning",
          message = s"Operator '${op.name}' has unsatisfiable precondition",
          location = s"operator.${op.name}.precondition"
        )
      }
    }
    
    domain.tasks.foreach { task =>
      task.methods.foreach { method =>
        if (isAlwaysFalse(method.precondition)) {
          errors += ValidationError(
            errorType = "unsatisfiable-precondition",
            severity = "warning",
            message = s"Method '${method.name}' in task '${task.name}' has unsatisfiable precondition",
            location = s"task.${task.name}.method.${method.name}.precondition"
          )
        }
      }
    }
    
    errors.toList
  }
  
  /**
   * Check if an expression is always false
   */
  private def isAlwaysFalse(expr: IRExpression): Boolean = expr match {
    case IRNil() => true
    case IRAnd(left, right) => isAlwaysFalse(left) || isAlwaysFalse(right)
    case _ => false
  }
  
  /**
   * Check effect consistency
   */
  private def checkEffectConsistency(domain: IRDomain): List[ValidationError] = {
    val errors = scala.collection.mutable.ListBuffer[ValidationError]()
    
    domain.operators.foreach { op =>
      // Check for conflicting effects (adding and deleting same predicate)
      val addedPredicates = op.addEffects.collect { case IRAdd(pred) => pred.name }.toSet
      val deletedPredicates = op.deleteEffects.collect { case IRDelete(pred) => pred.name }.toSet
      
      val conflicts = addedPredicates.intersect(deletedPredicates)
      conflicts.foreach { predName =>
        errors += ValidationError(
          errorType = "conflicting-effects",
          severity = "warning",
          message = s"Operator '${op.name}' both adds and deletes predicate: $predName",
          location = s"operator.${op.name}.effects"
        )
      }
    }
    
    errors.toList
  }
  
  /**
   * Validate parameter bindings
   */
  private def validateParameterBindings(domain: IRDomain): List[ValidationError] = {
    val errors = scala.collection.mutable.ListBuffer[ValidationError]()
    
    domain.tasks.foreach { task =>
      val taskParams = task.parameters.map(_.name).toSet
      
      task.methods.foreach { method =>
        // Check that all variables in precondition are bound
        val unboundVars = findUnboundVariables(method.precondition, taskParams)
        unboundVars.foreach { varName =>
          errors += ValidationError(
            errorType = "unbound-variable",
            severity = "warning",
            message = s"Unbound variable '$varName' in method '${method.name}' of task '${task.name}'",
            location = s"task.${task.name}.method.${method.name}.precondition"
          )
        }
      }
    }
    
    errors.toList
  }
  
  /**
   * Find unbound variables in an expression
   */
  private def findUnboundVariables(expr: IRExpression, boundVars: Set[String]): Set[String] = expr match {
    case IRAtomic(_, terms) =>
      terms.collect {
        case IRVariable(name, _) if !boundVars.contains(name) => name
      }.toSet
    case IRAnd(left, right) =>
      findUnboundVariables(left, boundVars) ++ findUnboundVariables(right, boundVars)
    case IROr(left, right) =>
      findUnboundVariables(left, boundVars) ++ findUnboundVariables(right, boundVars)
    case IRNot(e) =>
      findUnboundVariables(e, boundVars)
    case _ => Set.empty
  }
  
  /**
   * Check for orphaned tasks (tasks never called)
   */
  private def checkOrphanedTasks(domain: IRDomain): List[ValidationError] = {
    val errors = scala.collection.mutable.ListBuffer[ValidationError]()
    
    val calledTasks = domain.tasks.flatMap { task =>
      task.methods.flatMap { method =>
        extractReferencedTasks(method.taskList)
      }
    }.toSet
    
    val allTasks = domain.tasks.map(_.name).toSet
    val orphanedTasks = allTasks -- calledTasks
    
    orphanedTasks.foreach { taskName =>
      errors += ValidationError(
        errorType = "orphaned-task",
        severity = "info",
        message = s"Task '$taskName' is never called by any other task",
        location = s"task.$taskName"
      )
    }
    
    errors.toList
  }
  
  /**
   * Validate constraints
   */
  private def validateConstraints(domain: IRDomain): List[ValidationError] = {
    val errors = scala.collection.mutable.ListBuffer[ValidationError]()
    
    domain.constraints.foreach { constraint =>
      constraint match {
        case IRStateConstraint(expr) =>
          val referencedPredicates = extractReferencedPredicates(expr)
          val validPredicates = domain.predicates.map(_.name).toSet
          
          referencedPredicates.foreach { predName =>
            if (!validPredicates.contains(predName)) {
              errors += ValidationError(
                errorType = "invalid-constraint",
                severity = "warning",
                message = s"Constraint references undefined predicate: $predName",
                location = "constraints"
              )
            }
          }
        case _ => // Other constraint types
      }
    }
    
    errors.toList
  }
  
  /**
   * Generate a validation report
   */
  def generateValidationReport(domain: IRDomain): ValidationReport = {
    val errors = validateDomain(domain)
    
    val criticalCount = errors.count(_.severity == "critical")
    val warningCount = errors.count(_.severity == "warning")
    val infoCount = errors.count(_.severity == "info")
    
    ValidationReport(
      totalErrors = errors.size,
      criticalErrors = criticalCount,
      warnings = warningCount,
      infoMessages = infoCount,
      errors = errors,
      isValid = criticalCount == 0
    )
  }
}

/**
 * Validation error
 */
case class ValidationError(
  errorType: String,
  severity: String,  // "critical", "warning", "info"
  message: String,
  location: String
)

/**
 * Validation report
 */
case class ValidationReport(
  totalErrors: Int,
  criticalErrors: Int,
  warnings: Int,
  infoMessages: Int,
  errors: List[ValidationError],
  isValid: Boolean
) {
  def hasErrors: Boolean = criticalErrors > 0
  
  def hasWarnings: Boolean = warnings > 0
  
  def summary: String = {
    s"Validation Report: ${if (isValid) "PASSED" else "FAILED"}\n" +
    s"  Critical Errors: $criticalErrors\n" +
    s"  Warnings: $warnings\n" +
    s"  Info Messages: $infoMessages"
  }
}

/**
 * Exception thrown when critical validation errors are found
 */
class ValidationException(message: String) extends Exception(message)

/**
 * Typed validation failure carrying the full report, so callers that opt into
 * the strict path can inspect every finding instead of parsing a message.
 */
class DomainValidation(val report: ValidationReport)
  extends ValidationException(
    s"Critical validation errors found:\n${report.errors.filter(_.severity == "critical").map(_.message).mkString("\n")}"
  )

