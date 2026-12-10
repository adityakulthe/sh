package org.planx.sh.services

import org.planx.sh.parsing.ParserFactory
import org.planx.sh.parsing.hpdl.{HPDLDomainParser, HPDLProblemParser}
import org.planx.sh.problem.Domain
import org.planx.sh.solution.Plan
import org.planx.sh.utility.Resources
import org.planx.sh.solving.PlanGeneration
import org.planx.sh.storing.ResourceStorer

import compat.Platform._
import scala.collection.mutable.ListBuffer

object PlanningServices {

  /**
   * Render the plans returned by `PlanGeneration.process`.
   *
   * `process` returns `Option[ListBuffer[Plan]]`; iterating that value directly
   * iterates the `Option` (one element), which previously rendered the whole
   * buffer as `ListBuffer(...)` and dropped every plan but one. A single plan
   * is rendered exactly as `Plan.toString`; multiple plans are numbered.
   */
  private def renderPlans(plans: Option[ListBuffer[Plan]]): String = plans match {
    case Some(found) if found.nonEmpty =>
      if (found.size == 1) found.head.toString
      else found.iterator.zipWithIndex.map { case (p, i) => s"Plan ${i + 1}:\n$p" }.mkString
    case _ => ""
  }
  
  /**
   * Plan with provided problem string, auto-detecting language or using specified language
   * @param problemToBeSolved Problem specification as string
   * @param numberOfPlans Number of plans to generate
   * @param language Optional language specification (HPDL, HDDL, SHOP2). If None, auto-detect.
   */
  def planWithProvidedProblemInString(problemToBeSolved: String, numberOfPlans: Int = 1, language: Option[String] = None): String = {
    val parser = language match {
      case Some(lang) => ParserFactory.getParser(lang)
      case None => ParserFactory.getParserForContent(problemToBeSolved)
    }
    
    val problem = parser.parseProblemFromString(problemToBeSolved)
    val domain = parser.parseDomainFromFile(Resources.getDomainPath(problem.domainName))
    val state = problem.state
    val goal = domain.preprocessGoalTaskList(problem.goalTaskList)

    val plans = PlanGeneration(state, domain.tasks, domain.operators).process(goal, numberOfPlans)
    renderPlans(plans)
  }

  /**
   * Store provided domain and problem strings, auto-detecting language or using specified language
   * @param domainToBeSolved Domain specification as string
   * @param problemToBeSolved Problem specification as string
   * @param language Optional language specification (HPDL, HDDL, SHOP2). If None, auto-detect.
   */
  def storeProvidedDomainAndProblemInString(domainToBeSolved: String, problemToBeSolved: String, language: Option[String] = None): String = {
    val parser = language match {
      case Some(lang) => ParserFactory.getParser(lang)
      case None => ParserFactory.getParserForContent(domainToBeSolved)
    }
    
    val problem = parser.parseProblemFromString(problemToBeSolved)
    val domain = parser.parseDomainFromString(domainToBeSolved)
    var result = ""
    if (ResourceStorer.storeDomainFileInRepository(domain.name, domainToBeSolved)) {
      if (ResourceStorer.storeProblemFileInRepository(domain.name, problem.name, problemToBeSolved)) {
        result = "Domain and problem stored successfully."
      } else {
        result = "Failed to store the problem. Domain stored successfully. Make sure problem name and domain name are different."
      }
    } else {
      result = "Failed to store the domain."
    }
    result
  }

  /**
   * Plan with provided domain and problem strings, auto-detecting language or using specified language
   * @param domainToBeSolved Domain specification as string
   * @param problemToBeSolved Problem specification as string
   * @param numberOfPlans Number of plans to generate
   * @param language Optional language specification (HPDL, HDDL, SHOP2). If None, auto-detect.
   */
  def planWithProvidedDomainAndProblemInString(domainToBeSolved: String, problemToBeSolved: String, numberOfPlans: Int = 1, language: Option[String] = None): String = {
    val parser = language match {
      case Some(lang) => ParserFactory.getParser(lang)
      case None => ParserFactory.getParserForContent(domainToBeSolved)
    }
    
    val problem = parser.parseProblemFromString(problemToBeSolved)
    val domain = parser.parseDomainFromString(domainToBeSolved)
    val state = problem.state
    val goal = domain.preprocessGoalTaskList(problem.goalTaskList)

    val plans = PlanGeneration(state, domain.tasks, domain.operators).process(goal, numberOfPlans)
    renderPlans(plans)
  }

  /**
   * Check provided problem string syntax, auto-detecting language or using specified language
   * @param problemToBeChecked Problem specification as string
   * @param language Optional language specification (HPDL, HDDL, SHOP2). If None, auto-detect.
   */
  def checkProvidedProblemInString(problemToBeChecked: String, language: Option[String] = None): String = {
    try {
      val parser = language match {
        case Some(lang) => ParserFactory.getParser(lang)
        case None => ParserFactory.getParserForContent(problemToBeChecked)
      }
      
      if (parser.validateProblemSyntax(problemToBeChecked)) {
        s"The problem specification is correctly formulated (${parser.languageName})."
      } else {
        s"Processing failed. Please fix the problem string according to the ${parser.languageName} syntax"
      }
    } catch {
      case e: Exception => s"Processing failed: ${e.getMessage}"
    }
  }

  /**
   * Check provided domain string syntax, auto-detecting language or using specified language
   * @param domainToBeChecked Domain specification as string
   * @param language Optional language specification (HPDL, HDDL, SHOP2). If None, auto-detect.
   */
  def checkProvidedDomainInString(domainToBeChecked: String, language: Option[String] = None): String = {
    try {
      val parser = language match {
        case Some(lang) => ParserFactory.getParser(lang)
        case None => ParserFactory.getParserForContent(domainToBeChecked)
      }
      
      if (parser.validateDomainSyntax(domainToBeChecked)) {
        s"The domain specification is correctly formulated (${parser.languageName})."
      } else {
        s"Processing failed. Please fix the domain string according to the ${parser.languageName} syntax"
      }
    } catch {
      case e: Exception => s"Processing failed: ${e.getMessage}"
    }
  }

  /**
   * Plan with given domain and problem names, auto-detecting language from file extension
   * @param domainName Name of the domain
   * @param problemName Name of the problem
   * @param numberOfPlans Number of plans to generate
   * @param language Optional language specification (HPDL, HDDL, SHOP2). If None, auto-detect from file.
   */
  def planWithGivenDomainAndProblemNameReturnString(domainName: String, problemName: String, numberOfPlans: Int = 1, language: Option[String] = None): String = {
    val domainPath = Resources.getDomainPath(domainName)
    val problemPath = Resources.getProblemPath(domainName, problemName)
    
    val parser = language match {
      case Some(lang) => ParserFactory.getParser(lang)
      case None => ParserFactory.getParserForFile(domainPath)
    }
    
    val domain = parser.parseDomainFromFile(domainPath)
    val problem = parser.parseProblemFromFile(problemPath)
    val state = problem.state
    val goal = domain.preprocessGoalTaskList(problem.goalTaskList)

    val plans = PlanGeneration(state, domain.tasks, domain.operators).process(goal, numberOfPlans)
    renderPlans(plans)
  }

  /**
   * Plan with given domain object and problem path, auto-detecting language from file extension
   * @param domain Domain object
   * @param domainName Name of the domain
   * @param problemPath Path to problem file
   * @param numberOfPlans Number of plans to generate
   * @param language Optional language specification (HPDL, HDDL, SHOP2). If None, auto-detect from file.
   */
  def planWithGivenDomainObjectAndProblemPathReturnPlan(domain: Domain, domainName: String, problemPath: String, numberOfPlans: Int = 1, language: Option[String] = None): Option[ListBuffer[Plan]] = {
    val parser = language match {
      case Some(lang) => ParserFactory.getParser(lang)
      case None => ParserFactory.getParserForFile(problemPath)
    }
    
    val problem = parser.parseProblemFromFile(problemPath)
    val state = problem.state
    val goal = domain.preprocessGoalTaskList(problem.goalTaskList)

    PlanGeneration(state, domain.tasks, domain.operators).process(goal, numberOfPlans)
  }

  /**
   * Plan with given domain and problem names and print plans, auto-detecting language from file extension
   * @param domainName Name of the domain
   * @param problemName Name of the problem
   * @param numberOfPlans Number of plans to generate
   * @param language Optional language specification (HPDL, HDDL, SHOP2). If None, auto-detect from file.
   */
  def planWithGivenDomainAndProblemNamePrintPlans(domainName: String, problemName: String, numberOfPlans: Int = 1, language: Option[String] = None): Unit = {
    // Detect language from domain name suffix (-hddl, -shop2, or default HPDL)
    val (detectedLang, extension, baseDomainName) = if (domainName.endsWith("-hddl")) {
      ("HDDL", ".hddl", domainName.stripSuffix("-hddl"))
    } else if (domainName.endsWith("-shop2")) {
      ("SHOP2", ".shop2", domainName.stripSuffix("-shop2"))
    } else {
      ("HPDL", ".hpdl", domainName)
    }
    
    val parser = language match {
      case Some(lang) => ParserFactory.getParser(lang)
      case None => ParserFactory.getParser(detectedLang)
    }

    val start_time = currentTime
    
    // Use InputStreams for resource loading (works with both file system and JAR)
    // Domain file is named after the base domain name (e.g., deployment.hddl in deployment-hddl folder)
    val domainStream = getClass.getResourceAsStream(s"/repository/$domainName/$baseDomainName$extension")
    val problemStream = getClass.getResourceAsStream(s"/repository/$domainName/$problemName$extension")

    val (domain, problem) = try {
      if (domainStream == null) {
        throw new RuntimeException(s"Domain file not found: /repository/$domainName/$baseDomainName$extension")
      }
      if (problemStream == null) {
        throw new RuntimeException(s"Problem file not found: /repository/$domainName/$problemName$extension")
      }

      (parser.parseDomainFromStream(domainStream), parser.parseProblemFromStream(problemStream))
    } finally {
      if (domainStream != null) domainStream.close()
      if (problemStream != null) problemStream.close()
    }
    val parsingTime = (currentTime - start_time)

    println(s"Using ${parser.languageName} parser")

    val state = problem.state
    val goal = domain.preprocessGoalTaskList(problem.goalTaskList)

    val generation = PlanGeneration(state, domain.tasks, domain.operators)
    generation.statistics.parsingTime = parsingTime
    generation.process(goal, numberOfPlans) match {
      case Some(plans) =>
        for ((p, i) <- plans.reverse.zipWithIndex) {
          println("Plan %d:".format(i + 1))
          p.print
          println
        }
      case None => "Planning process failed to deliver result."
    }
    generation.statistics.print
  }
}