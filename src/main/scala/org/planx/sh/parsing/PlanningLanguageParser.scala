package org.planx.sh.parsing

import org.planx.sh.problem.{Domain, Problem}
import org.planx.sh.parsing.ir.{IRDomain, IRProblem}
import java.io.InputStream

/**
 * Common interface for all planning language parsers in the SH Planning System.
 * This trait defines the contract that all language-specific parsers (HPDL, HDDL, SHOP2)
 * must implement to ensure modularity and interoperability.
 *
 * Parsers translate language-specific syntax to Intermediate Representation (IR),
 * which is then converted to SH's internal Domain/Problem representation.
 */
trait PlanningLanguageParser {
  
  /**
   * Returns the name/identifier of the planning language this parser handles
   * @return Language identifier (e.g., "HPDL", "HDDL", "SHOP2")
   */
  def languageName: String
  
  /**
   * Parse a domain specification from a string to IR
   * @param input Domain specification as string
   * @return IRDomain object
   */
  def parseDomainToIR(input: String): IRDomain
  
  /**
   * Parse a problem specification from a string to IR
   * @param input Problem specification as string
   * @return IRProblem object
   */
  def parseProblemToIR(input: String): IRProblem
  
  /**
   * Parse a domain specification from a string.
   *
   * This must use the same native parser as `parseDomainFromFile`, so that the
   * same bytes produce the same `Domain` regardless of how they are supplied.
   * Optimisation is deliberately not part of ingestion: it is opt-in through
   * `parseOptimizedDomainFromString`.
   *
   * @param input Domain specification as string
   * @return Domain object
   */
  def parseDomainFromString(input: String): Domain

  /**
   * Parse a domain specification from a string and run the optimization
   * pipeline over it. Explicit opt-in; never used by ingestion or the service
   * entry points, whose domains must match the file parser exactly.
   *
   * @param input Domain specification as string
   * @return Optimized Domain object
   */
  def parseOptimizedDomainFromString(input: String): Domain = {
    parseDomainToIR(input).optimize.toSHDomain
  }
  
  /**
   * Parse a domain specification from a file
   * @param filePath Path to domain file
   * @return Domain object
   */
  def parseDomainFromFile(filePath: String): Domain
  
  /**
   * Parse a domain specification from an input stream
   * @param is Input stream containing domain specification
   * @return Domain object
   */
  def parseDomainFromInputStream(is: InputStream): Domain
  
  /**
   * Parse a domain specification from an input stream (alias for parseDomainFromInputStream)
   * @param is Input stream containing domain specification
   * @return Domain object
   */
  def parseDomainFromStream(is: InputStream): Domain = parseDomainFromInputStream(is)
  
  /**
   * Parse a problem specification from a string.
   *
   * Like domain parsing, this uses the language's native parser so that string
   * and file ingestion agree byte for byte.
   *
   * @param input Problem specification as string
   * @return Problem object
   */
  def parseProblemFromString(input: String): Problem
  
  /**
   * Parse a problem specification from a file
   * @param filePath Path to problem file
   * @return Problem object
   */
  def parseProblemFromFile(filePath: String): Problem
  
  /**
   * Parse a problem specification from an input stream
   * @param is Input stream containing problem specification
   * @return Problem object
   */
  def parseProblemFromInputStream(is: InputStream): Problem
  
  /**
   * Parse a problem specification from an input stream (alias for parseProblemFromInputStream)
   * @param is Input stream containing problem specification
   * @return Problem object
   */
  def parseProblemFromStream(is: InputStream): Problem = parseProblemFromInputStream(is)
  
  /**
   * Validate domain syntax without full parsing
   * @param input Domain specification as string
   * @return true if syntax is valid, false otherwise
   */
  def validateDomainSyntax(input: String): Boolean
  
  /**
   * Validate problem syntax without full parsing
   * @param input Problem specification as string
   * @return true if syntax is valid, false otherwise
   */
  def validateProblemSyntax(input: String): Boolean
  
  /**
   * Get file extensions typically used for this language
   * @return List of file extensions (e.g., List(".hpdl", ".pddl"))
   */
  def supportedFileExtensions: List[String]
}

