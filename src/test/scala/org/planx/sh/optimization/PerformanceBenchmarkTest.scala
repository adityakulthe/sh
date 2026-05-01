package org.planx.sh.optimization

import org.scalatest.funsuite.AnyFunSuite
import org.planx.sh.parsing.ParserFactory
import java.io.File
import scala.io.Source

class PerformanceBenchmarkTest extends AnyFunSuite {
  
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
  
  case class BenchmarkResult(
    domainName: String,
    parseTimeMs: Long,
    optimizationTimeMs: Long,
    originalOperators: Int,
    originalTasks: Int,
    originalMethods: Int,
    finalOperators: Int,
    finalTasks: Int,
    finalMethods: Int,
    reductionPercentage: Double
  ) {
    override def toString: String = {
      s"""
         |Domain: $domainName
         |  Parse Time: ${parseTimeMs}ms
         |  Optimization Time: ${optimizationTimeMs}ms
         |  Operators: $originalOperators → $finalOperators
         |  Tasks: $originalTasks → $finalTasks
         |  Methods: $originalMethods → $finalMethods
         |  Reduction: ${reductionPercentage}%
         |""".stripMargin
    }
  }
  
  def benchmarkDomain(domainPath: String, language: String): Option[BenchmarkResult] = {
    val file = new File(domainPath)
    if (!file.exists()) {
      println(s"⊘ $domainPath: File not found")
      return None
    }
    
    try {
      // Measure parse time
      val parseStart = System.currentTimeMillis()
      val irDomain = parseDomainFile(file, language)
      val parseTime = System.currentTimeMillis() - parseStart
      
      // Measure optimization time
      val optimizeStart = System.currentTimeMillis()
      val optimized = OptimizationPipeline.optimize(irDomain, OptimizationConfig(verbose = false))
      val optimizeTime = System.currentTimeMillis() - optimizeStart
      
      // Generate report
      val report = OptimizationPipeline.generateOptimizationReport(irDomain, optimized)
      
      Some(BenchmarkResult(
        domainName = file.getName,
        parseTimeMs = parseTime,
        optimizationTimeMs = optimizeTime,
        originalOperators = report.originalOperatorCount,
        originalTasks = report.originalTaskCount,
        originalMethods = report.originalMethodCount,
        finalOperators = report.finalOperatorCount,
        finalTasks = report.finalTaskCount,
        finalMethods = report.finalMethodCount,
        reductionPercentage = report.reductionPercentage
      ))
    } catch {
      case e: Exception =>
        println(s"✗ $domainPath: ${e.getMessage}")
        None
    }
  }
  
  test("benchmark all HDDL domains") {
    val domains = List(
      "basic-hddl/basic.hddl",
      "blocksworld-hddl/blocksworld.hddl",
      "cafeteria-hddl/cafeteria.hddl",
      "deployment-hddl/deployment.hddl",
      "dwr-hddl/dwr.hddl",
      "rover-hddl/rover.hddl",
      "satellite-hddl/satellite.hddl"
    )
    
    println("\n" + "="*80)
    println("HDDL DOMAIN BENCHMARKS")
    println("="*80)
    
    val results = domains.flatMap { domain =>
      benchmarkDomain(s"$repositoryPath/$domain", "hddl")
    }
    
    results.foreach(println)
    
    if (results.nonEmpty) {
      val avgOptimizationTime = results.map(_.optimizationTimeMs).sum / results.size
      val avgReduction = results.map(_.reductionPercentage).sum / results.size
      
      println("\n" + "-"*80)
      println(s"Average Optimization Time: ${avgOptimizationTime}ms")
      println(s"Average Reduction: ${avgReduction}%")
      println("-"*80 + "\n")
    }
    
    assert(results.nonEmpty, "Should have benchmarked at least one domain")
  }
  
  test("benchmark all SHOP2 domains") {
    val domains = List(
      "basic-shop2/basic.shop2",
      "blocksworld-shop2/blocksworld.shop2",
      "cafeteria-shop2/cafeteria.shop2",
      "deployment-shop2/deployment.shop2",
      "dwr-shop2/dwr.shop2",
      "rover-shop2/rover.shop2",
      "satellite-shop2/satellite.shop2"
    )
    
    println("\n" + "="*80)
    println("SHOP2 DOMAIN BENCHMARKS")
    println("="*80)
    
    val results = domains.flatMap { domain =>
      benchmarkDomain(s"$repositoryPath/$domain", "shop2")
    }
    
    results.foreach(println)
    
    if (results.nonEmpty) {
      val avgOptimizationTime = results.map(_.optimizationTimeMs).sum / results.size
      val avgReduction = results.map(_.reductionPercentage).sum / results.size
      
      println("\n" + "-"*80)
      println(s"Average Optimization Time: ${avgOptimizationTime}ms")
      println(s"Average Reduction: ${avgReduction}%")
      println("-"*80 + "\n")
    }
    
    assert(results.nonEmpty, "Should have benchmarked at least one domain")
  }
  
  test("compare optimization configurations") {
    val domainPath = s"$repositoryPath/basic-hddl/basic.hddl"
    val file = new File(domainPath)
    
    if (file.exists()) {
      val irDomain = parseDomainFile(file, "hddl")
      
      println("\n" + "="*80)
      println("CONFIGURATION COMPARISON")
      println("="*80)
      
      // Test different configurations
      val configs = List(
        ("No Optimization", None),
        ("Minimal", Some(OptimizationConfig.minimal)),
        ("Fast", Some(OptimizationConfig.fast)),
        ("Default", Some(OptimizationConfig.default))
      )
      
      configs.foreach { case (name, configOpt) =>
        val start = System.currentTimeMillis()
        val optimized = configOpt match {
          case Some(config) => OptimizationPipeline.optimize(irDomain, config)
          case None => irDomain // No optimization
        }
        val time = System.currentTimeMillis() - start
        
        val report = OptimizationPipeline.generateOptimizationReport(irDomain, optimized)
        
        println(s"\n$name Configuration:")
        println(s"  Time: ${time}ms")
        println(s"  Operators: ${report.originalOperatorCount} → ${report.finalOperatorCount}")
        println(s"  Tasks: ${report.originalTaskCount} → ${report.finalTaskCount}")
        println(s"  Methods: ${report.originalMethodCount} → ${report.finalMethodCount}")
        println(s"  Reduction: ${report.reductionPercentage}%")
      }
      
      println("\n" + "="*80 + "\n")
    }
  }
  
  test("measure optimization overhead") {
    val domainPath = s"$repositoryPath/basic-hddl/basic.hddl"
    val file = new File(domainPath)
    
    if (file.exists()) {
      // Measure parse + no optimization
      val start1 = System.currentTimeMillis()
      val irDomain1 = parseDomainFile(file, "hddl")
      val shDomain1 = irDomain1.toSHDomain
      val timeNoOpt = System.currentTimeMillis() - start1
      
      // Measure parse + optimization
      val start2 = System.currentTimeMillis()
      val irDomain2 = parseDomainFile(file, "hddl")
      val optimized = irDomain2.optimize
      val shDomain2 = optimized.toSHDomain
      val timeWithOpt = System.currentTimeMillis() - start2
      
      val overhead = timeWithOpt - timeNoOpt
      val overheadPercent = (overhead.toDouble / timeNoOpt.toDouble) * 100.0
      
      println(s"\nOptimization Overhead:")
      println(s"  Without optimization: ${timeNoOpt}ms")
      println(s"  With optimization: ${timeWithOpt}ms")
      println(s"  Overhead: ${overhead}ms (${overheadPercent}%)")
      
      // Overhead should be reasonable (less than 10x the parse time)
      assert(timeWithOpt < timeNoOpt * 10, 
        s"Optimization overhead too high: ${overheadPercent}%")
    }
  }
  
  test("optimization should be idempotent") {
    val domainPath = s"$repositoryPath/basic-hddl/basic.hddl"
    val file = new File(domainPath)
    
    if (file.exists()) {
      val irDomain = parseDomainFile(file, "hddl")
      
      // Apply optimization twice
      val optimized1 = OptimizationPipeline.optimize(irDomain)
      val optimized2 = OptimizationPipeline.optimize(optimized1)
      
      // Results should be similar (allowing for minor differences)
      assert(optimized1.operators.size == optimized2.operators.size,
        "Optimization should be idempotent for operators")
      assert(optimized1.tasks.size == optimized2.tasks.size,
        "Optimization should be idempotent for tasks")
    }
  }
}

