package org.planx.sh.optimization

import org.planx.sh.parsing.ir._

/**
 * Phase 3, Step 7: Symmetry Breaking (Redundancy Elimination)
 * 
 * Groups identical objects (like five identical trucks) and forces the planner 
 * to only consider one canonical version of them, preventing re-solving the 
 * same problem sub-structure for each identical object.
 * 
 * Purpose:
 * - Eliminates symmetric search branches
 * - Reduces search space width dramatically for domains with many identical objects
 * - Adds symmetry-breaking constraints to prevent redundant exploration
 * 
 * Why Seventh (After Look-ahead):
 * - Requires the search tree to be at its smallest possible width first
 * - Works best after inevitable refinements have been identified
 * - Last step before adding safety guards
 * 
 * Algorithm:
 * 1. Identify groups of objects with identical types and properties
 * 2. Analyze operator/method usage to confirm objects are truly interchangeable
 * 3. Select canonical representatives for each symmetry group
 * 4. Add ordering constraints to break symmetries
 * 5. Generate symmetry-breaking predicates for the planner
 */
object SymmetryBreakingOptimization {
  
  /**
   * Apply symmetry breaking optimization to the domain
   */
  def apply(domain: IRDomain): IRDomain = {
    // Identify symmetry groups in the domain
    val symmetryGroups = identifySymmetryGroups(domain)
    
    // Generate symmetry-breaking constraints
    val symmetryConstraints = generateSymmetryBreakingConstraints(symmetryGroups, domain)
    
    // Add constraints to domain
    domain.copy(
      constraints = domain.constraints ++ symmetryConstraints
    )
  }
  
  /**
   * Identify groups of symmetric (interchangeable) objects
   */
  private def identifySymmetryGroups(domain: IRDomain): List[SymmetryGroup] = {
    // Group objects by type
    val typeGroups = groupObjectsByType(domain)
    
    // For each type group, check if objects are truly interchangeable
    typeGroups.flatMap { case (typeName, objects) =>
      if (objects.size > 1) {
        // Check if these objects are symmetric
        if (areObjectsSymmetric(objects, typeName, domain)) {
          Some(SymmetryGroup(
            typeName = typeName,
            objects = objects,
            canonicalObject = objects.head,
            symmetryType = "full"
          ))
        } else {
          // Try to find sub-groups of symmetric objects
          findSymmetricSubgroups(objects, typeName, domain)
        }
      } else {
        None
      }
    }.toList
  }
  
  /**
   * Group objects by their type
   */
  private def groupObjectsByType(domain: IRDomain): Map[String, List[String]] = {
    // Extract object type information from predicates and operators
    val objectTypes = scala.collection.mutable.Map[String, String]()
    
    // Analyze operator parameters to infer object types
    domain.operators.foreach { op =>
      op.parameters.foreach { param =>
        if (param.paramType.nonEmpty) {
          // This is a type constraint
          objectTypes(param.name) = param.paramType
        }
      }
    }
    
    // Group by type
    objectTypes.groupBy(_._2).map { case (typeName, objects) =>
      (typeName, objects.keys.toList)
    }.toMap
  }
  
  /**
   * Check if a group of objects are truly symmetric (interchangeable)
   */
  private def areObjectsSymmetric(
    objects: List[String],
    typeName: String,
    domain: IRDomain
  ): Boolean = {
    // Objects are symmetric if:
    // 1. They have the same type
    // 2. They appear in the same predicates with the same patterns
    // 3. No operator distinguishes between them
    
    // Check if any operator or predicate treats these objects differently
    val hasDistinguishingFeatures = domain.operators.exists { op =>
      hasObjectSpecificBehavior(op, objects)
    }
    
    !hasDistinguishingFeatures
  }
  
  /**
   * Check if an operator has object-specific behavior
   */
  private def hasObjectSpecificBehavior(
    operator: IROperator,
    objects: List[String]
  ): Boolean = {
    // Check if operator preconditions or effects mention specific objects
    val mentionsSpecificObject = 
      mentionsObjects(operator.precondition, objects) ||
      operator.addEffects.exists(eff => mentionsObjectsInEffect(eff, objects)) ||
      operator.deleteEffects.exists(eff => mentionsObjectsInEffect(eff, objects))
    
    mentionsSpecificObject
  }
  
  /**
   * Check if an expression mentions specific objects
   */
  private def mentionsObjects(expr: IRExpression, objects: List[String]): Boolean = expr match {
    case IRAtomic(_, terms) =>
      terms.exists {
        case IRConstant(value) => objects.contains(value)
        case _ => false
      }
    case IRAnd(left, right) =>
      mentionsObjects(left, objects) || mentionsObjects(right, objects)
    case IROr(left, right) =>
      mentionsObjects(left, objects) || mentionsObjects(right, objects)
    case IRNot(e) =>
      mentionsObjects(e, objects)
    case _ => false
  }
  
  /**
   * Check if an effect mentions specific objects
   */
  private def mentionsObjectsInEffect(effect: IREffect, objects: List[String]): Boolean = effect match {
    case IRAdd(predicate) =>
      predicate.parameters.exists(p => objects.contains(p.name))
    case IRDelete(predicate) =>
      predicate.parameters.exists(p => objects.contains(p.name))
  }
  
  /**
   * Find sub-groups of symmetric objects within a larger group
   */
  private def findSymmetricSubgroups(
    objects: List[String],
    typeName: String,
    domain: IRDomain
  ): Option[SymmetryGroup] = {
    // For now, return None - full implementation would cluster objects
    // based on their distinguishing features
    None
  }
  
  /**
   * Generate symmetry-breaking constraints
   */
  private def generateSymmetryBreakingConstraints(
    symmetryGroups: List[SymmetryGroup],
    domain: IRDomain
  ): List[IRConstraint] = {
    symmetryGroups.flatMap { group =>
      generateConstraintsForGroup(group, domain)
    }
  }
  
  /**
   * Generate constraints for a single symmetry group
   */
  private def generateConstraintsForGroup(
    group: SymmetryGroup,
    domain: IRDomain
  ): List[IRConstraint] = {
    val constraints = scala.collection.mutable.ListBuffer[IRConstraint]()
    
    // Strategy 1: Lexicographic ordering
    // Force the planner to use objects in a specific order
    constraints ++= generateLexicographicConstraints(group)
    
    // Strategy 2: Canonical representative
    // Prefer the canonical object when multiple choices exist
    constraints ++= generateCanonicalConstraints(group)
    
    // Strategy 3: Value precedence
    // If object A is used, object B can only be used if A is "full"
    constraints ++= generatePrecedenceConstraints(group, domain)
    
    constraints.toList
  }
  
  /**
   * Generate lexicographic ordering constraints
   */
  private def generateLexicographicConstraints(group: SymmetryGroup): List[IRConstraint] = {
    // Create ordering: if obj_i is used, obj_j (j > i) can only be used if obj_i is "active"
    val constraints = scala.collection.mutable.ListBuffer[IRConstraint]()
    
    for (i <- 0 until group.objects.size - 1) {
      val obj_i = group.objects(i)
      val obj_j = group.objects(i + 1)
      
      // Add constraint: use(obj_j) => use(obj_i)
      // Represented as: NOT use(obj_j) OR use(obj_i)
      constraints += IRStateConstraint(
        IROr(
          IRNot(IRAtomic(s"use-${obj_j}", List(IRConstant(obj_j)))),
          IRAtomic(s"use-${obj_i}", List(IRConstant(obj_i)))
        )
      )
    }
    
    constraints.toList
  }
  
  /**
   * Generate canonical representative constraints
   */
  private def generateCanonicalConstraints(group: SymmetryGroup): List[IRConstraint] = {
    // Prefer the canonical object
    val canonical = group.canonicalObject
    
    // If any object from the group is needed, prefer the canonical one first
    List(IRStateConstraint(
      IRAtomic(s"prefer-canonical-${group.typeName}", List(IRConstant(canonical)))
    ))
  }
  
  /**
   * Generate value precedence constraints
   */
  private def generatePrecedenceConstraints(
    group: SymmetryGroup,
    domain: IRDomain
  ): List[IRConstraint] = {
    val constraints = scala.collection.mutable.ListBuffer[IRConstraint]()
    
    // For each pair of objects in the group
    for {
      i <- 0 until group.objects.size - 1
      j <- i + 1 until group.objects.size
    } {
      val obj_i = group.objects(i)
      val obj_j = group.objects(j)
      
      // Add precedence constraint based on domain predicates
      // Example: if obj_j has property P, then obj_i must also have property P
      domain.predicates.foreach { predicate =>
        if (predicate.parameters.exists(_.paramType == group.typeName)) {
          constraints += IRStateConstraint(
            IRImply(
              IRAtomic(predicate.name, List(IRConstant(obj_j))),
              IRAtomic(predicate.name, List(IRConstant(obj_i)))
            )
          )
        }
      }
    }
    
    constraints.toList
  }
  
  /**
   * Analyze symmetry breaking effectiveness
   */
  def analyzeSymmetryBreaking(domain: IRDomain): SymmetryAnalysis = {
    val symmetryGroups = identifySymmetryGroups(domain)
    
    val totalObjects = symmetryGroups.map(_.objects.size).sum
    val symmetricObjects = symmetryGroups.count(_.objects.size > 1)
    val largestGroup = if (symmetryGroups.isEmpty) 0 else symmetryGroups.map(_.objects.size).max
    
    SymmetryAnalysis(
      totalSymmetryGroups = symmetryGroups.size,
      totalSymmetricObjects = totalObjects,
      largestSymmetryGroup = largestGroup,
      averageGroupSize = if (symmetryGroups.nonEmpty) totalObjects.toDouble / symmetryGroups.size else 0.0,
      estimatedSearchReduction = estimateSearchReduction(symmetryGroups)
    )
  }
  
  /**
   * Estimate search space reduction from symmetry breaking
   */
  private def estimateSearchReduction(groups: List[SymmetryGroup]): Double = {
    // Rough estimate: for each group of size n, we reduce search by factor of n!
    val reductionFactor = groups.map { group =>
      factorial(group.objects.size)
    }.product
    
    reductionFactor.toDouble
  }
  
  private def factorial(n: Int): Long = {
    if (n <= 1) 1L
    else n * factorial(n - 1)
  }
}

/**
 * Represents a group of symmetric (interchangeable) objects
 */
case class SymmetryGroup(
  typeName: String,
  objects: List[String],
  canonicalObject: String,
  symmetryType: String  // "full", "partial", "conditional"
)

/**
 * Analysis of symmetry in the domain
 */
case class SymmetryAnalysis(
  totalSymmetryGroups: Int,
  totalSymmetricObjects: Int,
  largestSymmetryGroup: Int,
  averageGroupSize: Double,
  estimatedSearchReduction: Double
)


