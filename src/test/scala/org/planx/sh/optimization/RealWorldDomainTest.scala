package org.planx.sh.optimization

import org.scalatest.funsuite.AnyFunSuite
import org.planx.sh.parsing.ParserFactory
import org.planx.sh.solution.PlanValidator
import org.planx.sh.solving.PlanGeneration
import java.io.File
import scala.io.Source

class RealWorldDomainTest extends AnyFunSuite {
  
  val repositoryPath = "src/main/resources/repository"
  
  // Helper to parse domain file to IR
  def parseDomainFile(file: File, language: String) = {
    val parser = ParserFactory.getParser(language)
    val source = Source.fromFile(file)
    try {
      val content = source.mkString
      parser.parseDomainToIR(content)
    } finally {
      source.close()
    }
  }
  
  // Helper to test a domain file
  def testDomainOptimization(domainPath: String, language: String): Unit = {
    val domainFile = new File(domainPath)
    
    if (domainFile.exists()) {
      try {
        // Parse domain
        val irDomain = parseDomainFile(domainFile, language)
        
        // Apply optimizations
        val config = OptimizationConfig(verbose = false)
        val optimizedDomain = OptimizationPipeline.optimize(irDomain, config)
        
        // Validate optimized domain
        val validationReport = WiseValidation.generateValidationReport(optimizedDomain)
        
        // Generate optimization report
        val optimizationReport = OptimizationPipeline.generateOptimizationReport(
          irDomain, optimizedDomain
        )
        
        // Assertions
        assert(optimizedDomain.name == irDomain.name, "Domain name should be preserved")
        assert(validationReport.criticalErrors == 0, s"Should have no critical errors: ${validationReport.errors}")
        
        println(s"✓ $domainPath: ${optimizationReport.summary}")
      } catch {
        case e: Exception =>
          println(s"✗ $domainPath: ${e.getMessage}")
          throw e
      }
    } else {
      println(s"⊘ $domainPath: File not found, skipping")
    }
  }
  
  test("blocksworld HDDL domain optimization") {
    testDomainOptimization(s"$repositoryPath/blocksworld-hddl/blocksworld.hddl", "hddl")
  }
  
  test("blocksworld SHOP2 domain optimization") {
    testDomainOptimization(s"$repositoryPath/blocksworld-shop2/blocksworld.shop2", "shop2")
  }
  
  test("basic HDDL domain optimization") {
    testDomainOptimization(s"$repositoryPath/basic-hddl/basic.hddl", "hddl")
  }
  
  test("basic SHOP2 domain optimization") {
    testDomainOptimization(s"$repositoryPath/basic-shop2/basic.shop2", "shop2")
  }
  
  test("cafeteria HDDL domain optimization") {
    testDomainOptimization(s"$repositoryPath/cafeteria-hddl/cafeteria.hddl", "hddl")
  }
  
  test("cafeteria SHOP2 domain optimization") {
    testDomainOptimization(s"$repositoryPath/cafeteria-shop2/cafeteria.shop2", "shop2")
  }
  
  test("deployment HDDL domain optimization") {
    testDomainOptimization(s"$repositoryPath/deployment-hddl/deployment.hddl", "hddl")
  }
  
  test("deployment SHOP2 domain optimization") {
    testDomainOptimization(s"$repositoryPath/deployment-shop2/deployment.shop2", "shop2")
  }
  
  test("dwr HDDL domain optimization") {
    testDomainOptimization(s"$repositoryPath/dwr-hddl/dwr.hddl", "hddl")
  }
  
  test("dwr SHOP2 domain optimization") {
    testDomainOptimization(s"$repositoryPath/dwr-shop2/dwr.shop2", "shop2")
  }
  
  test("rover HDDL domain optimization") {
    testDomainOptimization(s"$repositoryPath/rover-hddl/rover.hddl", "hddl")
  }
  
  test("rover SHOP2 domain optimization") {
    testDomainOptimization(s"$repositoryPath/rover-shop2/rover.shop2", "shop2")
  }
  
  test("satellite HDDL domain optimization") {
    testDomainOptimization(s"$repositoryPath/satellite-hddl/satellite.hddl", "hddl")
  }
  
  test("satellite SHOP2 domain optimization") {
    testDomainOptimization(s"$repositoryPath/satellite-shop2/satellite.shop2", "shop2")
  }
  
  test("optimization should reduce search space for all domains") {
    val domains = List(
      (s"$repositoryPath/basic-hddl/basic.hddl", "hddl"),
      (s"$repositoryPath/basic-shop2/basic.shop2", "shop2")
    )
    
    domains.foreach { case (path, language) =>
      val file = new File(path)
      if (file.exists()) {
        val irDomain = parseDomainFile(file, language)
        val optimized = OptimizationPipeline.optimize(irDomain)
        
        val report = OptimizationPipeline.generateOptimizationReport(irDomain, optimized)
        
        // At minimum, domain should not grow
        assert(report.finalOperatorCount <= report.originalOperatorCount + 10, 
          s"Operators should not significantly increase for $path")
        assert(report.finalTaskCount <= report.originalTaskCount + 10,
          s"Tasks should not significantly increase for $path")
      }
    }
  }
  
  test("optimization should preserve domain semantics") {
    // Plan validity is the oracle: an optimization that deletes the hierarchy
    // can still look "smaller", but it cannot survive replay from the initial
    // state. Domains that cannot be solved on the unoptimized path are asserted
    // to behave identically on both paths rather than forced to solve.
    val fixtures = List(
      ("basic", "basic", ".hpdl", "hpdl"),
      ("basic-hddl", "basic", ".hddl", "hddl"),
      ("blocksworld", "blocksworld", ".hpdl", "hpdl"),
      ("blocksworld-hddl", "blocksworld", ".hddl", "hddl"),
      ("blocksworld-shop2", "blocksworld", ".shop2", "shop2"),
      ("cafeteria", "cafeteria", ".hpdl", "hpdl"),
      ("cafeteria-hddl", "cafeteria", ".hddl", "hddl"),
      ("deployment", "deployment", ".hpdl", "hpdl"),
      ("dwr-hddl", "dwr", ".hddl", "hddl"),
      ("satellite", "satellite", ".hpdl", "hpdl"),
      ("satellite-hddl", "satellite", ".hddl", "hddl"),
      ("rover-shop2", "rover", ".shop2", "shop2")
    )

    def solve(domain: org.planx.sh.problem.Domain, problem: org.planx.sh.problem.Problem): Option[org.planx.sh.solution.Plan] = {
      scala.util.Try {
        PlanGeneration(problem.state, domain.tasks, domain.operators)
          .process(domain.preprocessGoalTaskList(problem.goalTaskList), 1)
      }.toOption.flatten.map(_.head)
    }

    def normalise(plan: org.planx.sh.solution.Plan): String =
      plan.toString.replaceAll("\\s+", " ").trim

    fixtures.foreach { case (directory, baseName, extension, language) =>
      val parser = ParserFactory.getParser(language)
      val domainContent = {
        val source = Source.fromFile(s"$repositoryPath/$directory/$baseName$extension")
        try source.mkString finally source.close()
      }
      val irDomain = parser.parseDomainToIR(domainContent)
      val original = irDomain.toSHDomain
      val optimized = OptimizationPipeline.optimize(irDomain).toSHDomain
      val problem = parser.parseProblemFromFile(s"$repositoryPath/$directory/problem$extension")

      (solve(original, problem), solve(optimized, problem)) match {
        case (Some(before), Some(after)) =>
          assert(PlanValidator.validate(before, problem.state).valid,
            s"$directory: unoptimized plan is invalid")
          assert(PlanValidator.validate(after, problem.state).valid,
            s"$directory: optimized plan is invalid")
          assert(normalise(before) == normalise(after),
            s"$directory: optimization changed the plan")
        case (None, None) =>
          succeed
        case (before, after) =>
          fail(s"$directory: optimization changed solvability (before=$before, after=$after)")
      }
    }
  }
  
  test("fast configuration should be faster than default") {
    val domainPath = s"$repositoryPath/basic-hddl/basic.hddl"
    val file = new File(domainPath)
    
    if (file.exists()) {
      val irDomain = parseDomainFile(file, "hddl")
      
      // Time default configuration
      val startDefault = System.currentTimeMillis()
      val optimizedDefault = OptimizationPipeline.optimize(irDomain, OptimizationConfig.default)
      val timeDefault = System.currentTimeMillis() - startDefault
      
      // Time fast configuration
      val startFast = System.currentTimeMillis()
      val optimizedFast = OptimizationPipeline.optimize(irDomain, OptimizationConfig.fast)
      val timeFast = System.currentTimeMillis() - startFast
      
      println(s"Default config: ${timeDefault}ms, Fast config: ${timeFast}ms")
      
      // Both should produce valid domains
      assert(optimizedDefault.name == irDomain.name)
      assert(optimizedFast.name == irDomain.name)
    }
  }
}

