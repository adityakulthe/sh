package org.planx.sh.services

import java.io.File
import org.scalatest.funsuite.AnyFunSuite
import org.planx.sh.parsing.ParserFactory
import org.planx.sh.solution.PlanValidator
import org.planx.sh.solving.PlanGeneration
import scala.io.Source

/**
 * The service's string endpoint is the primary interface. It must answer the
 * same HTN problem as the file path, and the answer must be a valid plan, not
 * merely non-empty text. Before this wave the string path ran the optimizer,
 * which removed every method, so nine of the twelve solvable domains returned
 * an empty string while the file path returned a plan.
 */
class ServicePlanEquivalenceTest extends AnyFunSuite {

  private val repositoryPath = "src/main/resources/repository"

  private case class SolvableDomain(directory: String, language: String, extension: String, baseName: String)

  private val solvable = List(
    SolvableDomain("basic", "HPDL", ".hpdl", "basic"),
    SolvableDomain("basic-hddl", "HDDL", ".hddl", "basic"),
    SolvableDomain("blocksworld", "HPDL", ".hpdl", "blocksworld"),
    SolvableDomain("blocksworld-hddl", "HDDL", ".hddl", "blocksworld"),
    SolvableDomain("blocksworld-shop2", "SHOP2", ".shop2", "blocksworld"),
    SolvableDomain("cafeteria", "HPDL", ".hpdl", "cafeteria"),
    SolvableDomain("cafeteria-hddl", "HDDL", ".hddl", "cafeteria"),
    SolvableDomain("deployment", "HPDL", ".hpdl", "deployment"),
    SolvableDomain("dwr-hddl", "HDDL", ".hddl", "dwr"),
    SolvableDomain("satellite", "HPDL", ".hpdl", "satellite"),
    SolvableDomain("satellite-hddl", "HDDL", ".hddl", "satellite"),
    SolvableDomain("rover-shop2", "SHOP2", ".shop2", "rover")
  )

  private def read(path: String): String = {
    val source = Source.fromFile(new File(path))
    try source.mkString finally source.close()
  }

  private def normalise(plan: String): String =
    plan.replaceAll("\\s+", " ").trim

  solvable.foreach { domain =>
    test(s"string API and file API agree on ${domain.directory}") {
      val domainPath = s"$repositoryPath/${domain.directory}/${domain.baseName}${domain.extension}"
      val problemPath = s"$repositoryPath/${domain.directory}/problem${domain.extension}"
      val domainContent = read(domainPath)
      val problemContent = read(problemPath)

      val parser = ParserFactory.getParser(domain.language)
      val fileDomain = parser.parseDomainFromFile(domainPath)
      val fileProblem = parser.parseProblemFromFile(problemPath)
      val initialState = fileProblem.state.clone

      val filePlans = PlanGeneration(fileProblem.state, fileDomain.tasks, fileDomain.operators)
        .process(fileDomain.preprocessGoalTaskList(fileProblem.goalTaskList), 1)
      assert(filePlans.isDefined, s"file path could not solve ${domain.directory}")
      val filePlan = filePlans.get.head
      assert(PlanValidator.validate(filePlan, initialState).valid,
        s"file path produced an invalid plan for ${domain.directory}: ${PlanValidator.validate(filePlan, initialState)}")

      val stringPlan = PlanningServices.planWithProvidedDomainAndProblemInString(
        domainContent, problemContent, 1, Some(domain.language))

      assert(stringPlan.trim.nonEmpty, s"string path returned no plan for ${domain.directory}")
      assert(normalise(stringPlan) == normalise(filePlan.toString),
        s"string and file plans differ for ${domain.directory}:\nstring=$stringPlan\nfile=$filePlan")
    }
  }
}
