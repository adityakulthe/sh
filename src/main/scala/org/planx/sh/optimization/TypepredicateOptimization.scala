package org.planx.sh.optimization

import org.planx.sh.parsing.ir._

/**
 * Phase 1, Step 2: Typredicate (Type Specialization)
 * 
 * Specializes generic predicates into type-specific versions based on rigid 
 * preconditions (e.g., splitting (at ?obj ?pos) into (at-vehicle ?obj ?pos) 
 * and (at-person ?obj ?pos)).
 * 
 * Purpose:
 * - Replaces broad variables with smaller, disjoint sets of objects
 * - Reduces the search space by eliminating impossible unifications
 * - Enables more precise precondition checking in later phases
 * 
 * Why Second (After Patterns):
 * - Requires the hierarchical structure to be established first
 * - Most critical "early" step for subsequent optimizations
 * - Allows Pullup to handle specific types rather than generic objects
 * 
 * Algorithm:
 * 1. Analyze type hierarchy to identify rigid type constraints
 * 2. Find predicates that always use specific types in practice
 * 3. Create specialized versions of predicates for each type
 * 4. Update operators and methods to use specialized predicates
 * 5. Update preconditions and effects with type-specific versions
 */
object TypepredicateOptimization {
  
  /**
   * Apply type specialization to the domain
   */
  def apply(domain: IRDomain): IRDomain = {
    // Build type hierarchy for analysis
    val typeHierarchy = buildTypeHierarchy(domain.types)
    
    // Analyze predicate usage to find specialization opportunities
    val specializationMap = analyzePredicateUsage(domain, typeHierarchy)
    
    // Create specialized predicates
    val specializedPredicates = createSpecializedPredicates(domain.predicates, specializationMap)
    
    // Update operators with specialized predicates
    val specializedOperators = domain.operators.map(op => 
      specializeOperator(op, specializationMap, typeHierarchy)
    )
    
    // Update tasks and methods with specialized predicates
    val specializedTasks = domain.tasks.map(task =>
      specializeTask(task, specializationMap, typeHierarchy)
    )
    
    domain.copy(
      predicates = domain.predicates ++ specializedPredicates,
      operators = specializedOperators,
      tasks = specializedTasks
    )
  }
  
  /**
   * Build type hierarchy from type definitions
   */
  private def buildTypeHierarchy(types: List[IRType]): TypeHierarchy = {
    val hierarchy = scala.collection.mutable.Map[String, TypeInfo]()
    
    // Build parent-child relationships
    types.foreach { t =>
      hierarchy(t.name) = TypeInfo(
        name = t.name,
        parent = if (t.supertype.nonEmpty) Some(t.supertype) else None,
        children = List.empty
      )
    }
    
    // Add children references
    types.foreach { t =>
      if (t.supertype.nonEmpty && hierarchy.contains(t.supertype)) {
        val parent = hierarchy(t.supertype)
        hierarchy(t.supertype) = parent.copy(children = parent.children :+ t.name)
      }
    }
    
    TypeHierarchy(hierarchy.toMap)
  }
  
  /**
   * Analyze how predicates are used to find specialization opportunities
   */
  private def analyzePredicateUsage(domain: IRDomain, typeHierarchy: TypeHierarchy): Map[String, List[PredicateSpecialization]] = {
    val usageMap = scala.collection.mutable.Map[String, scala.collection.mutable.Set[List[String]]]()
    
    // Analyze operator preconditions and effects
    domain.operators.foreach { op =>
      analyzeExpression(op.precondition, op.parameters, usageMap)
      op.addEffects.foreach(eff => analyzeEffect(eff, op.parameters, usageMap))
      op.deleteEffects.foreach(eff => analyzeEffect(eff, op.parameters, usageMap))
    }
    
    // Analyze method preconditions
    domain.tasks.foreach { task =>
      task.methods.foreach { method =>
        analyzeExpression(method.precondition, task.parameters, usageMap)
      }
    }
    
    // Convert usage patterns to specializations
    usageMap.map { case (predicateName, typePatterns) =>
      val specializations = typePatterns.toList.flatMap { pattern =>
        if (shouldSpecialize(pattern, typeHierarchy)) {
          Some(PredicateSpecialization(predicateName, pattern))
        } else {
          None
        }
      }
      (predicateName, specializations)
    }.toMap
  }
  
  /**
   * Analyze an expression to extract type usage patterns
   */
  private def analyzeExpression(
    expr: IRExpression, 
    parameters: List[IRParameter],
    usageMap: scala.collection.mutable.Map[String, scala.collection.mutable.Set[List[String]]]
  ): Unit = expr match {
    case IRAtomic(predicateName, terms) =>
      val types = terms.map(term => getTermType(term, parameters))
      usageMap.getOrElseUpdate(predicateName, scala.collection.mutable.Set.empty) += types
      
    case IRAnd(left, right) =>
      analyzeExpression(left, parameters, usageMap)
      analyzeExpression(right, parameters, usageMap)
      
    case IROr(left, right) =>
      analyzeExpression(left, parameters, usageMap)
      analyzeExpression(right, parameters, usageMap)
      
    case IRNot(e) =>
      analyzeExpression(e, parameters, usageMap)
      
    case _ => // Ignore other expression types
  }
  
  /**
   * Analyze an effect to extract type usage patterns
   */
  private def analyzeEffect(
    effect: IREffect,
    parameters: List[IRParameter],
    usageMap: scala.collection.mutable.Map[String, scala.collection.mutable.Set[List[String]]]
  ): Unit = effect match {
    case IRAdd(predicate) =>
      val types = predicate.parameters.map(p => p.paramType)
      usageMap.getOrElseUpdate(predicate.name, scala.collection.mutable.Set.empty) += types
      
    case IRDelete(predicate) =>
      val types = predicate.parameters.map(p => p.paramType)
      usageMap.getOrElseUpdate(predicate.name, scala.collection.mutable.Set.empty) += types
  }
  
  /**
   * Get the type of a term
   */
  private def getTermType(term: IRTerm, parameters: List[IRParameter]): String = term match {
    case IRVariable(name, varType) if varType.nonEmpty => varType
    case IRVariable(name, _) => 
      parameters.find(_.name == name).map(_.paramType).getOrElse("object")
    case IRConstant(_) => "object"
    case IRNumber(_) => "number"
  }
  
  /**
   * Determine if a type pattern should trigger specialization
   */
  private def shouldSpecialize(typePattern: List[String], typeHierarchy: TypeHierarchy): Boolean = {
    // Specialize if:
    // 1. All types are concrete (not "object")
    // 2. Types are from different branches of the hierarchy
    typePattern.forall(_ != "object") && 
    typePattern.distinct.size > 1
  }
  
  /**
   * Create specialized versions of predicates
   */
  private def createSpecializedPredicates(
    predicates: List[IRPredicate],
    specializationMap: Map[String, List[PredicateSpecialization]]
  ): List[IRPredicate] = {
    specializationMap.flatMap { case (predicateName, specializations) =>
      predicates.find(_.name == predicateName) match {
        case Some(predicate) =>
          specializations.map { spec =>
            val typeSuffix = spec.types.mkString("-")
            IRPredicate(
              name = s"${predicateName}-${typeSuffix}",
              parameters = predicate.parameters.zip(spec.types).map { case (param, newType) =>
                param.copy(paramType = newType)
              }
            )
          }
        case None => List.empty
      }
    }.toList
  }
  
  /**
   * Specialize an operator with type-specific predicates
   */
  private def specializeOperator(
    operator: IROperator,
    specializationMap: Map[String, List[PredicateSpecialization]],
    typeHierarchy: TypeHierarchy
  ): IROperator = {
    operator.copy(
      precondition = specializeExpression(operator.precondition, operator.parameters, specializationMap),
      addEffects = operator.addEffects.map(eff => specializeEffect(eff, operator.parameters, specializationMap)),
      deleteEffects = operator.deleteEffects.map(eff => specializeEffect(eff, operator.parameters, specializationMap))
    )
  }
  
  /**
   * Specialize a task with type-specific predicates
   */
  private def specializeTask(
    task: IRTask,
    specializationMap: Map[String, List[PredicateSpecialization]],
    typeHierarchy: TypeHierarchy
  ): IRTask = {
    task.copy(
      methods = task.methods.map { method =>
        method.copy(
          precondition = specializeExpression(method.precondition, task.parameters, specializationMap)
        )
      }
    )
  }
  
  /**
   * Specialize an expression with type-specific predicates
   */
  private def specializeExpression(
    expr: IRExpression,
    parameters: List[IRParameter],
    specializationMap: Map[String, List[PredicateSpecialization]]
  ): IRExpression = expr match {
    case IRAtomic(predicateName, terms) =>
      val types = terms.map(term => getTermType(term, parameters))
      specializationMap.get(predicateName).flatMap { specs =>
        specs.find(_.types == types)
      } match {
        case Some(spec) =>
          val typeSuffix = spec.types.mkString("-")
          IRAtomic(s"${predicateName}-${typeSuffix}", terms)
        case None => expr
      }
      
    case IRAnd(left, right) =>
      IRAnd(
        specializeExpression(left, parameters, specializationMap),
        specializeExpression(right, parameters, specializationMap)
      )
      
    case IROr(left, right) =>
      IROr(
        specializeExpression(left, parameters, specializationMap),
        specializeExpression(right, parameters, specializationMap)
      )
      
    case IRNot(e) =>
      IRNot(specializeExpression(e, parameters, specializationMap))
      
    case other => other
  }
  
  /**
   * Specialize an effect with type-specific predicates
   */
  private def specializeEffect(
    effect: IREffect,
    parameters: List[IRParameter],
    specializationMap: Map[String, List[PredicateSpecialization]]
  ): IREffect = effect match {
    case IRAdd(predicate) =>
      val types = predicate.parameters.map(_.paramType)
      specializationMap.get(predicate.name).flatMap { specs =>
        specs.find(_.types == types)
      } match {
        case Some(spec) =>
          val typeSuffix = spec.types.mkString("-")
          IRAdd(predicate.copy(name = s"${predicate.name}-${typeSuffix}"))
        case None => effect
      }
      
    case IRDelete(predicate) =>
      val types = predicate.parameters.map(_.paramType)
      specializationMap.get(predicate.name).flatMap { specs =>
        specs.find(_.types == types)
      } match {
        case Some(spec) =>
          val typeSuffix = spec.types.mkString("-")
          IRDelete(predicate.copy(name = s"${predicate.name}-${typeSuffix}"))
        case None => effect
      }
  }
}

/**
 * Type hierarchy information
 */
case class TypeHierarchy(types: Map[String, TypeInfo]) {
  def isSubtype(child: String, parent: String): Boolean = {
    types.get(child) match {
      case Some(typeInfo) =>
        typeInfo.parent match {
          case Some(p) if p == parent => true
          case Some(p) => isSubtype(p, parent)
          case None => false
        }
      case None => false
    }
  }
}

case class TypeInfo(
  name: String,
  parent: Option[String],
  children: List[String]
)

/**
 * Represents a specialization of a predicate for specific types
 */
case class PredicateSpecialization(
  predicateName: String,
  types: List[String]
)

