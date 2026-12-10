package org.planx.sh.parsing.shop2

import org.planx.sh.parsing.PlanningLanguageParser
import org.planx.sh.parsing.ir.{IRDomain, IRProblem, IRConverter}
import org.planx.sh.problem.{Domain, Problem}
import grizzled.slf4j.Logging

import java.io.InputStream
import scala.io.Source

/**
 * SHOP2 (Simple Hierarchical Ordered Planner 2) parser implementation.
 * This object wraps the SHOP2 parser classes to conform to the
 * PlanningLanguageParser interface, enabling modular parser architecture with IR.
 */
object SHOP2LanguageParser extends PlanningLanguageParser with Logging {
  
  override def languageName: String = "SHOP2"
  
  override def parseDomainToIR(input: String): IRDomain = {
    try {
      val domain = SHOP2DomainParser.processDomainStringToObject(input)
      IRConverter.domainToIR(domain)
    } catch {
      case e: Exception =>
        error(s"Failed to parse SHOP2 domain to IR from string: ${e.getMessage}")
        throw new RuntimeException(s"SHOP2 domain parsing failed: ${e.getMessage}", e)
    }
  }
  
  override def parseProblemToIR(input: String): IRProblem = {
    try {
      val problem = SHOP2ProblemParser.processProblemStringToObject(input)
      IRConverter.problemToIR(problem)
    } catch {
      case e: Exception =>
        error(s"Failed to parse SHOP2 problem to IR from string: ${e.getMessage}")
        throw new RuntimeException(s"SHOP2 problem parsing failed: ${e.getMessage}", e)
    }
  }
  
  override def parseDomainFromString(input: String): Domain = {
    try {
      SHOP2DomainParser.processDomainStringToObject(input)
    } catch {
      case e: Exception =>
        error(s"Failed to parse SHOP2 domain from string: ${e.getMessage}")
        throw new RuntimeException(s"SHOP2 domain parsing failed: ${e.getMessage}", e)
    }
  }
  
  override def parseDomainFromFile(filePath: String): Domain = {
    try {
      SHOP2DomainParser.processDomainFileToObject(filePath)
    } catch {
      case e: Exception =>
        error(s"Failed to parse SHOP2 domain from file $filePath: ${e.getMessage}")
        throw new RuntimeException(s"SHOP2 domain parsing failed: ${e.getMessage}", e)
    }
  }
  
  override def parseDomainFromInputStream(is: InputStream): Domain = {
    try {
      SHOP2DomainParser.processDomainInputStreamToObject(is)
    } catch {
      case e: Exception =>
        error(s"Failed to parse SHOP2 domain from input stream: ${e.getMessage}")
        throw new RuntimeException(s"SHOP2 domain parsing failed: ${e.getMessage}", e)
    }
  }
  
  override def parseProblemFromString(input: String): Problem = {
    try {
      SHOP2ProblemParser.processProblemStringToObject(input)
    } catch {
      case e: Exception =>
        error(s"Failed to parse SHOP2 problem from string: ${e.getMessage}")
        throw new RuntimeException(s"SHOP2 problem parsing failed: ${e.getMessage}", e)
    }
  }
  
  override def parseProblemFromFile(filePath: String): Problem = {
    try {
      SHOP2ProblemParser.processProblemFileToObject(filePath)
    } catch {
      case e: Exception =>
        error(s"Failed to parse SHOP2 problem from file $filePath: ${e.getMessage}")
        throw new RuntimeException(s"SHOP2 problem parsing failed: ${e.getMessage}", e)
    }
  }
  
  override def parseProblemFromInputStream(is: InputStream): Problem = {
    try {
      val content = Source.fromInputStream(is).mkString
      SHOP2ProblemParser.processProblemStringToObject(content)
    } catch {
      case e: Exception =>
        error(s"Failed to parse SHOP2 problem from input stream: ${e.getMessage}")
        throw new RuntimeException(s"SHOP2 problem parsing failed: ${e.getMessage}", e)
    }
  }
  
  override def validateDomainSyntax(input: String): Boolean = {
    try {
      SHOP2DomainParser.checkDomainStringSyntax(input)
      true
    } catch {
      case _: Exception => false
    }
  }
  
  override def validateProblemSyntax(input: String): Boolean = {
    try {
      SHOP2ProblemParser.checkProblemStringSyntax(input)
      true
    } catch {
      case _: Exception => false
    }
  }
  
  override def supportedFileExtensions: List[String] = List(".shop2", ".shop", ".lisp")
}

