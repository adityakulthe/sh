package org.planx.sh.parsing.hddl

import org.planx.sh.parsing.PlanningLanguageParser
import org.planx.sh.parsing.ir.{IRDomain, IRProblem, IRConverter}
import org.planx.sh.problem.{Domain, Problem}
import grizzled.slf4j.Logging

import java.io.InputStream
import scala.io.Source

/**
 * HDDL (Hierarchical Domain Definition Language) parser implementation.
 * This object wraps the HDDL parser classes to conform to the
 * PlanningLanguageParser interface, enabling modular parser architecture with IR.
 */
object HDDLLanguageParser extends PlanningLanguageParser with Logging {
  
  override def languageName: String = "HDDL"
  
  override def parseDomainToIR(input: String): IRDomain = {
    try {
      val domain = HDDLDomainParser.processDomainStringToObject(input)
      IRConverter.domainToIR(domain)
    } catch {
      case e: Exception =>
        error(s"Failed to parse HDDL domain to IR from string: ${e.getMessage}")
        throw new RuntimeException(s"HDDL domain parsing failed: ${e.getMessage}", e)
    }
  }
  
  override def parseProblemToIR(input: String): IRProblem = {
    try {
      val problem = HDDLProblemParser.processProblemStringToObject(input)
      IRConverter.problemToIR(problem)
    } catch {
      case e: Exception =>
        error(s"Failed to parse HDDL problem to IR from string: ${e.getMessage}")
        throw new RuntimeException(s"HDDL problem parsing failed: ${e.getMessage}", e)
    }
  }
  
  override def parseDomainFromString(input: String): Domain = {
    try {
      HDDLDomainParser.processDomainStringToObject(input)
    } catch {
      case e: Exception =>
        error(s"Failed to parse HDDL domain from string: ${e.getMessage}")
        throw new RuntimeException(s"HDDL domain parsing failed: ${e.getMessage}", e)
    }
  }
  
  override def parseDomainFromFile(filePath: String): Domain = {
    try {
      HDDLDomainParser.processDomainFileToObject(filePath)
    } catch {
      case e: Exception =>
        error(s"Failed to parse HDDL domain from file $filePath: ${e.getMessage}")
        throw new RuntimeException(s"HDDL domain parsing failed: ${e.getMessage}", e)
    }
  }
  
  override def parseDomainFromInputStream(is: InputStream): Domain = {
    try {
      HDDLDomainParser.processDomainInputStreamToObject(is)
    } catch {
      case e: Exception =>
        error(s"Failed to parse HDDL domain from input stream: ${e.getMessage}")
        throw new RuntimeException(s"HDDL domain parsing failed: ${e.getMessage}", e)
    }
  }
  
  override def parseProblemFromString(input: String): Problem = {
    try {
      HDDLProblemParser.processProblemStringToObject(input)
    } catch {
      case e: Exception =>
        error(s"Failed to parse HDDL problem from string: ${e.getMessage}")
        throw new RuntimeException(s"HDDL problem parsing failed: ${e.getMessage}", e)
    }
  }
  
  override def parseProblemFromFile(filePath: String): Problem = {
    try {
      HDDLProblemParser.processProblemFileToObject(filePath)
    } catch {
      case e: Exception =>
        error(s"Failed to parse HDDL problem from file $filePath: ${e.getMessage}")
        throw new RuntimeException(s"HDDL problem parsing failed: ${e.getMessage}", e)
    }
  }
  
  override def parseProblemFromInputStream(is: InputStream): Problem = {
    try {
      val content = Source.fromInputStream(is).mkString
      HDDLProblemParser.processProblemStringToObject(content)
    } catch {
      case e: Exception =>
        error(s"Failed to parse HDDL problem from input stream: ${e.getMessage}")
        throw new RuntimeException(s"HDDL problem parsing failed: ${e.getMessage}", e)
    }
  }
  
  override def validateDomainSyntax(input: String): Boolean = {
    try {
      HDDLDomainParser.checkDomainStringSyntax(input)
      true
    } catch {
      case _: Exception => false
    }
  }
  
  override def validateProblemSyntax(input: String): Boolean = {
    try {
      HDDLProblemParser.checkProblemStringSyntax(input)
      true
    } catch {
      case _: Exception => false
    }
  }
  
  override def supportedFileExtensions: List[String] = List(".hddl", ".pddl")
}

