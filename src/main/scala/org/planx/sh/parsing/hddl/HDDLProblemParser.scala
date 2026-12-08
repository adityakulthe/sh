package org.planx.sh.parsing.hddl

import grizzled.slf4j.Logging
import org.planx.sh
import org.planx.sh.problem.{Constant, Number, Objects, Predicate, Problem, ProblemObject, Term, Var}
import org.planx.sh.solving.State
import org.planx.sh.utility.{DomainRequirements, Messaging}

import scala.collection.mutable.ListBuffer
import scala.io.Source._

/**
 * HDDL Problem Parser
 * Parses HDDL problem specifications into the SH internal representation.
 */
class HDDLProblemParser extends HDDLParser with Logging {

  domain_parser_on = false
  dvars = new ListBuffer[Var]()

  lazy val problem = "(" ~> "define" ~> problem_name ~ domain_name ~ require_def ~ objects_dec ~ init ~ htn_def <~ ")" ^^ {
    case pn ~ dn ~ rd ~ od ~ i ~ htn =>
      for (o <- od.objects) i.add(o._type, Array(Constant(o._value)))
      sh.problem.Problem(pn, dn, rd, od, i, htn)
  }

  lazy val problem_name = "(" ~> "problem" ~> name <~ ")"
  lazy val domain_name = "(" ~> ":domain" ~> name <~ ")"

  // Objects declaration
  lazy val objects_dec = opt(objects_def_helper) ^^ {
    case Some(odh) => Objects(odh.flatten)
    case None => Objects()
  }

  lazy val objects_def_helper = "(" ~> ":objects" ~> rep(objects_list) <~ ")"
  lazy val objects_list = rep1(name) ~ opt(supertype) ^^ {
    case objectNames ~ Some (st) => objectNames map (on => ProblemObject(st, on))
    case objectNames ~ None => objectNames map (on => ProblemObject(DomainRequirements.OBJECT, on))
  }

  // Initial state with support for timed initial literals
  lazy val init: Parser[State] = "(" ~> ":init" ~> rep(init_elements) <~ ")" ^^ {
    case facts =>  {
      val s = new State
      facts foreach (fact => s.add(fact.name, fact.arguments.toArray))
      s
    }
  }

  lazy val init_elements: Parser[Predicate] = timed_initial_literal | simple_predicate | proper_predicate | init_fluent
  
  // Timed initial literals for HDDL (at <time> <literal>)
  lazy val timed_initial_literal = "(" ~> "at" ~> number ~ (simple_predicate | proper_predicate) <~ ")" ^^ {
    case time ~ pred => {
      // For now, add timed literals immediately to state (simplified temporal handling)
      pred
    }
  }
  
  lazy val init_fluent = "(" ~> "=" ~> basic_function_term ~ fluent_value <~ ")" ^^ {
    case bft ~ fv => if(bft._2.isEmpty) Predicate(bft._1, List(fv))
    else Predicate(bft._1, bft._2 ::: List(fv))
  }
  lazy val basic_function_term: Parser[(String, List[Term])] = function_symbol ^^ {case fs => (fs, List())} | "(" ~> function_symbol ~ rep(name) <~ ")" ^^ {case fs ~ ns => (fs, ns map (n => Constant(n)))}
  lazy val fluent_value: Parser[Term] = number ^^ {n => Number(n.toDouble)} | name ^^ {n => Constant(n)}

  // HTN definition (HDDL uses :htn instead of :goal-tasks)
  lazy val htn_def = "(" ~> ":htn" ~> htn_body <~ ")"
  
  lazy val htn_body = (":parameters" ~> "(" ~> ")" ~> htn_ordering ~ rep(tl)) ^^ {
    case o ~ tasks => o match {
      case ":ordered-subtasks" | ":ordered-tasks" => sh.problem.TaskList("sequence", tasks)
      case ":subtasks" | ":tasks" => sh.problem.TaskList("unordered", tasks)
    }
  } | (htn_ordering ~ rep(tl)) ^^ {
    case o ~ tasks => o match {
      case ":ordered-subtasks" | ":ordered-tasks" => sh.problem.TaskList("sequence", tasks)
      case ":subtasks" | ":tasks" => sh.problem.TaskList("unordered", tasks)
    }
  }
  
  lazy val htn_ordering = ":ordered-subtasks" | ":ordered-tasks" | ":subtasks" | ":tasks"
}

object HDDLProblemParser extends HDDLProblemParser {

  private def parseStringToObject(input: String) = {
    info(Messaging.printPlanningSystemMessage + "Processing the HDDL problem specification.")
    val parser = new HDDLProblemParser
    val phrase_problem = parser.phrase(parser.problem)
    val scan_phrased_problem = phrase_problem (new parser.lexical.Scanner(input))
    scan_phrased_problem match {
      case parser.Success(result, _) => {
        info(Messaging.printPlanningSystemMessage + "The HDDL problem specification is correctly processed.")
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
    case _ => throw new RuntimeException(Messaging.printPlanningSystemMessage + "HDDL problem processing failed. Please fix the problem file according to the HDDL syntax")
  }

  def processProblemStringToObject(problemString: String) = parseStringToObject(problemString) match {
    case p: Problem => p
    case _ => throw new RuntimeException(Messaging.printPlanningSystemMessage + "HDDL problem processing failed. Please fix the problem file according to the HDDL syntax")
  }

  def checkProblemStringSyntax(input: String) = {
    info(Messaging.printPlanningSystemMessage + "Processing the HDDL problem specification.")
    val parser = new HDDLProblemParser
    parser.phrase(parser.problem)(new parser.lexical.Scanner(input)) match {
      case parser.Success(result, _) => info(Messaging.printPlanningSystemMessage + "The HDDL problem specification is correctly formulated.")
      case parser.Failure(msg, next) => error(Messaging.printPlanningSystemMessage + "Failure at [" + next.pos.line +"."+ next.pos.column + "] - " + msg)
      case parser.Error(msg, next) => error(Messaging.printPlanningSystemMessage + "Error at ["+ next.pos.line +"."+ next.pos.column + "] - " + msg)
    }
  }

  def checkProblemFileSyntax(file: String) = checkProblemStringSyntax(readFile(file))
}

