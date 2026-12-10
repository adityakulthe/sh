package org.planx.sh.parsing.hpdl

import org.planx.sh.parsing.PlanningLanguageParser
import org.planx.sh.parsing.ir.{IRDomain, IRProblem, IRConverter}
import org.planx.sh.problem.{Domain, Problem}
import grizzled.slf4j.Logging

import java.io.InputStream
import scala.io.Source

/**
 * HPDL (Hierarchical Planning Definition Language) parser implementation.
 * This object wraps the existing HPDL parser classes to conform to the
 * PlanningLanguageParser interface, enabling modular parser architecture with IR.
 */
object HPDLLanguageParser extends PlanningLanguageParser with Logging {
  
  override def languageName: String = "HPDL"
  
  override def parseDomainToIR(input: String): IRDomain = {
    try {
      val domain = HPDLDomainParser.processDomainStringToObject(input)
      IRConverter.domainToIR(domain)
    } catch {
      case e: Exception =>
        error(s"Failed to parse HPDL domain to IR from string: ${e.getMessage}")
        throw new RuntimeException(s"HPDL domain parsing failed: ${e.getMessage}", e)
    }
  }
  
  override def parseProblemToIR(input: String): IRProblem = {
    try {
      val problem = HPDLProblemParser.processProblemStringToObject(input)
      IRConverter.problemToIR(problem)
    } catch {
      case e: Exception =>
        error(s"Failed to parse HPDL problem to IR from string: ${e.getMessage}")
        throw new RuntimeException(s"HPDL problem parsing failed: ${e.getMessage}", e)
    }
  }
  
  override def parseDomainFromString(input: String): Domain = {
    try {
      HPDLDomainParser.processDomainStringToObject(input)
    } catch {
      case e: Exception =>
        error(s"Failed to parse HPDL domain from string: ${e.getMessage}")
        throw new RuntimeException(s"HPDL domain parsing failed: ${e.getMessage}", e)
    }
  }
  
  override def parseDomainFromFile(filePath: String): Domain = {
    try {
      HPDLDomainParser.processDomainFileToObject(filePath)
    } catch {
      case e: Exception =>
        error(s"Failed to parse HPDL domain from file $filePath: ${e.getMessage}")
        throw new RuntimeException(s"HPDL domain parsing failed: ${e.getMessage}", e)
    }
  }
  
  override def parseDomainFromInputStream(is: InputStream): Domain = {
    try {
      HPDLDomainParser.processDomainInputStreamToObejct(is)
    } catch {
      case e: Exception =>
        error(s"Failed to parse HPDL domain from input stream: ${e.getMessage}")
        throw new RuntimeException(s"HPDL domain parsing failed: ${e.getMessage}", e)
    }
  }
  
  override def parseProblemFromString(input: String): Problem = {
    try {
      HPDLProblemParser.processProblemStringToObject(input)
    } catch {
      case e: Exception =>
        error(s"Failed to parse HPDL problem from string: ${e.getMessage}")
        throw new RuntimeException(s"HPDL problem parsing failed: ${e.getMessage}", e)
    }
  }
  
  override def parseProblemFromFile(filePath: String): Problem = {
    try {
      HPDLProblemParser.processProblemFileToObject(filePath)
    } catch {
      case e: Exception =>
        error(s"Failed to parse HPDL problem from file $filePath: ${e.getMessage}")
        throw new RuntimeException(s"HPDL problem parsing failed: ${e.getMessage}", e)
    }
  }
  
  override def parseProblemFromInputStream(is: InputStream): Problem = {
    try {
      val content = Source.fromInputStream(is).mkString
      HPDLProblemParser.processProblemStringToObject(content)
    } catch {
      case e: Exception =>
        error(s"Failed to parse HPDL problem from input stream: ${e.getMessage}")
        throw new RuntimeException(s"HPDL problem parsing failed: ${e.getMessage}", e)
    }
  }
  
  override def validateDomainSyntax(input: String): Boolean = {
    try {
      HPDLDomainParser.checkDomainStringSyntax(input)
      true
    } catch {
      case _: Exception => false
    }
  }
  
  override def validateProblemSyntax(input: String): Boolean = {
    try {
      HPDLProblemParser.checkProblemStringSyntax(input)
      true
    } catch {
      case _: Exception => false
    }
  }
  
  override def supportedFileExtensions: List[String] = List(".hpdl", ".pddl")
}

