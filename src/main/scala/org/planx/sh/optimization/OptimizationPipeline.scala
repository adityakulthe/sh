package org.planx.sh.optimization

import org.planx.sh.parsing.ir._

/**
 * HTN Planner Optimization Pipeline
 * 
 * Applies a cascade of optimizations to the Intermediate Representation (IR)
 * in a specific order to maximize planning performance.
 * 
 * Optimization Order (CRITICAL - DO NOT CHANGE):
 * 
 * Phase 1: Foundational Structural Refinement
 *   1. Patterns - Auto-method generation from operator sequences
 *   2. Typredicate - Type specialization for predicates
 *   3. Warp - Parameter splitting for unification optimization
 * 
 * Phase 2: Static Pruning & Path Discovery
 *   4. Pullup - Precondition migration up the hierarchy
 *   5. Landmarks - Mandatory waypoint extraction
 * 
 * Phase 3: Active Pruning & Execution Logic
 *   6. Look-ahead - Inevitable refinement detection
 *   7. Symmetry Breaking - Redundancy elimination
 * 
 * Phase 4: Safety & Runtime Guards
 *   8. Dejavu - Cycle detection and memoization
 *   9. Wise - Final validation and error checking
 */
object OptimizationPipeline {
  
  /**
   * Apply the complete optimization cascade to an IR domain
   */
  def optimize(domain: IRDomain, config: OptimizationConfig = OptimizationConfig()): IRDomain = {
    var optimizedDomain = domain
    val startTime = System.currentTimeMillis()
    
    if (config.verbose) println("[Optimization] Starting optimization pipeline...")
    
    // Phase 1: Foundational Structural Refinement
    if (config.enablePatterns) {
      if (config.verbose) println("[Phase 1] Applying Patterns optimization...")
      optimizedDomain = PatternsOptimization.apply(optimizedDomain)
    }
    
    if (config.enableTypredicate) {
      if (config.verbose) println("[Phase 1] Applying Typredicate optimization...")
      optimizedDomain = TypepredicateOptimization.apply(optimizedDomain)
    }
    
    if (config.enableWarp) {
      if (config.verbose) println("[Phase 1] Applying Warp optimization...")
      optimizedDomain = WarpOptimization.apply(optimizedDomain)
    }
    
    // Phase 2: Static Pruning & Path Discovery
    if (config.enablePullup) {
      if (config.verbose) println("[Phase 2] Applying Pullup optimization...")
      optimizedDomain = PullupOptimization.apply(optimizedDomain)
    }
    
    if (config.enableLandmarks) {
      if (config.verbose) println("[Phase 2] Applying Landmark extraction...")
      optimizedDomain = LandmarkExtraction.apply(optimizedDomain)
    }
    
    // Phase 3: Active Pruning & Execution Logic
    if (config.enableLookahead) {
      if (config.verbose) println("[Phase 3] Applying Look-ahead optimization...")
      optimizedDomain = LookaheadOptimization.apply(optimizedDomain)
    }
    
    if (config.enableSymmetryBreaking) {
      if (config.verbose) println("[Phase 3] Applying Symmetry Breaking...")
      optimizedDomain = SymmetryBreakingOptimization.apply(optimizedDomain)
    }
    
    // Phase 4: Safety & Runtime Guards
    if (config.enableDejavu) {
      if (config.verbose) println("[Phase 4] Applying Dejavu optimization...")
      optimizedDomain = DejavuOptimization.apply(optimizedDomain)
    }
    
    if (config.enableWise) {
      // Validate, but do not throw and do not spam stdout: an optimization pass
      // may legitimately leave atoms the validator cannot resolve. Callers that
      // require a valid domain use WiseValidation.apply (the strict path).
      if (config.verbose) println("[Phase 4] Validating with Wise...")
      val report = WiseValidation.generateValidationReport(optimizedDomain)
      if (config.verbose && (report.criticalErrors > 0 || report.warnings > 0)) {
        println(s"[Wise] ${report.summary}")
        report.errors.foreach(e => println(s"[Wise] ${e.severity}: ${e.message}"))
      }
    }
    
    val endTime = System.currentTimeMillis()
    if (config.verbose) {
      println(s"[Optimization] Pipeline completed in ${endTime - startTime}ms")
    }
    
    optimizedDomain
  }
  
  /**
   * Apply optimizations up to a specific phase (for testing/debugging)
   */
  def optimizeUpToPhase(domain: IRDomain, phase: Int, config: OptimizationConfig = OptimizationConfig()): IRDomain = {
    val limitedConfig = config.copy(
      enableLookahead = phase >= 3 && config.enableLookahead,
      enableSymmetryBreaking = phase >= 3 && config.enableSymmetryBreaking,
      enableDejavu = phase >= 4 && config.enableDejavu,
      enableWise = phase >= 4 && config.enableWise
    )
    optimize(domain, limitedConfig)
  }
  
  /**
   * Generate a comprehensive optimization report
   */
  def generateOptimizationReport(
    originalDomain: IRDomain,
    optimizedDomain: IRDomain
  ): OptimizationReport = {
    OptimizationReport(
      originalOperatorCount = originalDomain.operators.size,
      originalTaskCount = originalDomain.tasks.size,
      originalMethodCount = originalDomain.tasks.flatMap(_.methods).size,
      originalPredicateCount = originalDomain.predicates.size,
      
      finalOperatorCount = optimizedDomain.operators.size,
      finalTaskCount = optimizedDomain.tasks.size,
      finalMethodCount = optimizedDomain.tasks.flatMap(_.methods).size,
      finalPredicateCount = optimizedDomain.predicates.size,
      
      operatorsRemoved = originalDomain.operators.size - optimizedDomain.operators.size,
      tasksRemoved = originalDomain.tasks.size - optimizedDomain.tasks.size,
      methodsRemoved = originalDomain.tasks.flatMap(_.methods).size - optimizedDomain.tasks.flatMap(_.methods).size,
      predicatesAdded = optimizedDomain.predicates.size - originalDomain.predicates.size,
      
      constraintsAdded = optimizedDomain.constraints.size - originalDomain.constraints.size
    )
  }
}

/**
 * Configuration for optimization pipeline
 */
case class OptimizationConfig(
  // Phase 1: Foundational Structural Refinement
  enablePatterns: Boolean = true,
  // Typredicate renames predicates to type-specialised names but the problem
  // state is ingested with the original names, so the renamed atoms never match
  // at solve time. Opt-in for IR analysis only.
  enableTypredicate: Boolean = false,
  enableWarp: Boolean = true,
  
  // Phase 2: Static Pruning & Path Discovery
  enablePullup: Boolean = true,
  enableLandmarks: Boolean = true,
  
  // Phase 3: Active Pruning & Execution Logic
  enableLookahead: Boolean = true,
  enableSymmetryBreaking: Boolean = true,
  
  // Phase 4: Safety & Runtime Guards
  // Dejavu injects visit-marker tasks whose `?task-instance-id` is never bound
  // by the search engine, which makes plans invalid or unreachable. Opt-in
  // until the search engine supplies the marker binding.
  enableDejavu: Boolean = false,
  enableWise: Boolean = true,
  
  // Additional settings
  verbose: Boolean = false,
  collectStatistics: Boolean = false
) {
  /**
   * Create a minimal configuration (only critical optimizations)
   */
  def minimal: OptimizationConfig = copy(
    enablePatterns = false,
    enableWarp = false,
    enableLandmarks = false,
    enableLookahead = false,
    enableSymmetryBreaking = false
  )
  
  /**
   * Create a fast configuration (skip expensive optimizations)
   */
  def fast: OptimizationConfig = copy(
    enablePatterns = false,
    enableSymmetryBreaking = false,
    enableDejavu = false
  )
  
  /**
   * Create a thorough configuration (all optimizations enabled)
   */
  def thorough: OptimizationConfig = this
}

object OptimizationConfig {
  /**
   * Default configuration with all optimizations enabled
   */
  def default: OptimizationConfig = OptimizationConfig()
  
  /**
   * Minimal configuration for quick parsing
   */
  def minimal: OptimizationConfig = OptimizationConfig().minimal
  
  /**
   * Fast configuration for development
   */
  def fast: OptimizationConfig = OptimizationConfig().fast
}

/**
 * Report of optimization results
 */
case class OptimizationReport(
  originalOperatorCount: Int,
  originalTaskCount: Int,
  originalMethodCount: Int,
  originalPredicateCount: Int,
  
  finalOperatorCount: Int,
  finalTaskCount: Int,
  finalMethodCount: Int,
  finalPredicateCount: Int,
  
  operatorsRemoved: Int,
  tasksRemoved: Int,
  methodsRemoved: Int,
  predicatesAdded: Int,
  
  constraintsAdded: Int
) {
  def reductionPercentage: Double = {
    val originalTotal = originalOperatorCount + originalTaskCount + originalMethodCount
    val finalTotal = finalOperatorCount + finalTaskCount + finalMethodCount
    if (originalTotal == 0) 0.0
    else ((originalTotal - finalTotal).toDouble / originalTotal.toDouble) * 100.0
  }
  
  def summary: String = {
    s"""Optimization Report:
       |  Operators: $originalOperatorCount → $finalOperatorCount (removed: $operatorsRemoved)
       |  Tasks: $originalTaskCount → $finalTaskCount (removed: $tasksRemoved)
       |  Methods: $originalMethodCount → $finalMethodCount (removed: $methodsRemoved)
       |  Predicates: $originalPredicateCount → $finalPredicateCount (added: $predicatesAdded)
       |  Constraints added: $constraintsAdded
       |  Overall reduction: ${reductionPercentage}%
       |""".stripMargin
  }
}

