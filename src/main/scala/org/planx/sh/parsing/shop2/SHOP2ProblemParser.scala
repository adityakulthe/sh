package org.planx.sh.parsing.shop2

import grizzled.slf4j.Logging
import org.planx.sh
import org.planx.sh.problem.{Constant, Number, Objects, Predicate, Problem, ProblemObject, Term, Var}
import org.planx.sh.solving.State
import org.planx.sh.utility.{DomainRequirements, Messaging}

import scala.collection.mutable.ListBuffer
import scala.io.Source._

/**
 * SHOP2 Problem Parser
 * Parses SHOP2 problem specifications (defproblem) into the SH internal representation.
 */
class SHOP2ProblemParser extends SHOP2Parser with Logging {

  domain_parser_on = false
  dvars = new ListBuffer[Var]()

  // SHOP2 problem: (defproblem problem-name domain-name state tasks)
  lazy val problem = "(" ~> "defproblem" ~> problem_name ~ domain_name ~ state_def ~ tasks_def <~ ")" ^^ {
    case pn ~ dn ~ s ~ t =>
      sh.problem.Problem(pn, dn, List(), Objects(), s, t)
  }

  lazy val problem_name = name
  lazy val domain_name = name

  // State definition - SHOP2 uses a flat list of predicates
  lazy val state_def = "(" ~> rep(state_element) <~ ")" ^^ {
    case facts => {
      val s = new State
      facts foreach (fact => s.add(fact.name, fact.arguments.toArray))
      s
    }
  }

  lazy val state_element: Parser[Predicate] = simple_predicate | proper_predicate | state_fluent

  lazy val state_fluent = "(" ~> "=" ~> basic_function_term ~ fluent_value <~ ")" ^^ {
    case bft ~ fv => if(bft._2.isEmpty) Predicate(bft._1, List(fv))
    else Predicate(bft._1, bft._2 ::: List(fv))
  }

  lazy val basic_function_term: Parser[(String, List[Term])] = 
    function_symbol ^^ {case fs => (fs, List())} | 
    "(" ~> function_symbol ~ rep(name) <~ ")" ^^ {case fs ~ ns => (fs, ns map (n => Constant(n)))}

  lazy val fluent_value: Parser[Term] = number ^^ {n => Number(n.toDouble)} | name ^^ {n => Constant(n)}

  // Tasks definition - SHOP2 uses ordered task list
  lazy val tasks_def = "(" ~> rep(task_element) <~ ")" ^^ {
    case tasks => org.planx.sh.problem.TaskList("sequence", tasks)
  }
}

object SHOP2ProblemParser extends SHOP2ProblemParser {

  private def parseStringToObject(input: String) = {
    info(Messaging.printPlanningSystemMessage + "Processing the SHOP2 problem specification.")
    val parser = new SHOP2ProblemParser
    val phrase_problem = parser.phrase(parser.problem)
    val scan_phrased_problem = phrase_problem (new parser.lexical.Scanner(input))
    scan_phrased_problem match {
      case parser.Success(result, _) => {
        info(Messaging.printPlanningSystemMessage + "The SHOP2 problem specification is correctly processed.")
        Some(result).get
      }
      case parser.Failure(msg, next) => error(Messaging.printPlanningSystemMessage + "Failure at [" + next.pos.line +"."+ next.pos.column + "] - " + msg)
      case parser.Error(msg, next) => error(Messaging.printPlanningSystemMessage + "Error at ["+ next.pos.line +"."+ next.pos.column + "] - " + msg)
    }
  }

  private def readFile(file: String): String = {
    val src = fromFile(file)
    try src.mkString finally src.close()
  }

  private def parseFileToObject(file: String) = parseStringToObject(readFile(file))

  def processProblemFileToObject(file: String) = parseFileToObject(file) match {
    case p: Problem => p
    case _ => throw new RuntimeException(Messaging.printPlanningSystemMessage + "SHOP2 problem processing failed. Please fix the problem file according to the SHOP2 syntax")
  }

  def processProblemStringToObject(problemString: String) = parseStringToObject(problemString) match {
    case p: Problem => p
    case _ => throw new RuntimeException(Messaging.printPlanningSystemMessage + "SHOP2 problem processing failed. Please fix the problem file according to the SHOP2 syntax")
  }

  def checkProblemStringSyntax(input: String) = {
    info(Messaging.printPlanningSystemMessage + "Processing the SHOP2 problem specification.")
    val parser = new SHOP2ProblemParser
    parser.phrase(parser.problem)(new parser.lexical.Scanner(input)) match {
      case parser.Success(result, _) => info(Messaging.printPlanningSystemMessage + "The SHOP2 problem specification is correctly formulated.")
      case parser.Failure(msg, next) => error(Messaging.printPlanningSystemMessage + "Failure at [" + next.pos.line +"."+ next.pos.column + "] - " + msg)
      case parser.Error(msg, next) => error(Messaging.printPlanningSystemMessage + "Error at ["+ next.pos.line +"."+ next.pos.column + "] - " + msg)
    }
  }

  def checkProblemFileSyntax(file: String) = checkProblemStringSyntax(readFile(file))
}

