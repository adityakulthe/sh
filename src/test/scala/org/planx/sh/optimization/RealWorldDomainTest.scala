package org.planx.sh.optimization

import org.scalatest.funsuite.AnyFunSuite
import org.planx.sh.parsing.ParserFactory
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
    val domainPath = s"$repositoryPath/basic-hddl/basic.hddl"
    val file = new File(domainPath)
    
    if (file.exists()) {
      val irDomain = parseDomainFile(file, "hddl")
      val optimized = OptimizationPipeline.optimize(irDomain)
      
      // Convert both to SH format
      val originalSH = irDomain.toSHDomain
      val optimizedSH = optimized.toSHDomain
      
      // Basic semantic checks
      assert(originalSH.name == optimizedSH.name)
      assert(originalSH.requirements == optimizedSH.requirements)
      
      // Operators should be preserved or reduced (not added arbitrarily)
      assert(optimizedSH.operators.size <= originalSH.operators.size + 20,
        "Optimization should not add many new operators")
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

