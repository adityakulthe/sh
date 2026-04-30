package org.planx.sh.parsing.shop2

import org.planx.sh.problem.{Constant, Number, Predicate, TaskList, Term, Var}
import org.planx.sh.solving
import org.planx.sh.solving.{Comparison, Expression, ExpressionComparison, ExpressionConversions}

import scala.collection.mutable.ListBuffer
import scala.util.parsing.combinator.ImplicitConversions
import scala.util.parsing.combinator.syntactical.StdTokenParsers

/**
 * Base parser for SHOP2 (Simple Hierarchical Ordered Planner 2).
 * SHOP2 uses Lisp-style syntax for HTN planning.
 * This trait provides common parsing rules shared between domain and problem parsers.
 */
trait SHOP2Parser extends StdTokenParsers with ImplicitConversions with ExpressionConversions {
  type Tokens = SHOP2Tokens
  val lexical = new SHOP2Lexer
  protected var domain_parser_on = false
  protected var domain_requirements = List[String]()
  protected var problem_requirements = List[String]()
  var dpredicates: List[Predicate] = List()
  var dfunctions: List[solving.Function] = List()
  var dvars = new ListBuffer[Var]()

  // SHOP2 doesn't have explicit requirements like PDDL
  // Requirements are implicit based on constructs used
  lazy val require_def = opt("(" ~> ":requirements" ~> rep(require_key) <~ ")") ^^ {
    case Some(reqs) => reqs
    case None => List()
  }

  lazy val require_key = (":strips" ^^ {_ => "S"}
    | ":typing" ^^ {_ => "T"}
    | ":negative-preconditions" ^^ {_ => "NP"}
    | ":disjunctive-preconditions" ^^ {_ => "DP"}
    | ":equality" ^^ {_ => "E"}
    | ":universal-preconditions" ^^ {_ => "UP"}
    | ":fluents" ^^ {_ => "F"}
    | ":numeric-fluents" ^^ {_ => "NF"}
    | ":conditional-effects" ^^ {_ => "CE"}
    )

  lazy val supertype = "-" ~> name

  // Task list parsing - SHOP2 uses ordered tasks by default
  lazy val task_list: Parser[TaskList] = (
    "(" ~> rep(task_element) <~ ")" ^^ {
      case ta => TaskList("sequence", ta)  // SHOP2 tasks are ordered by default
    }
    | "(" ~> ":ordered-tasks" ~> rep(task_element) <~ ")" ^^ {
      case ta => TaskList("sequence", ta)
    }
    | "(" ~> ":unordered-tasks" ~> rep(task_element) <~ ")" ^^ {
      case ta => TaskList("unordered", ta)
    }
    | "(" ~> ")" ^^ {_ => TaskList("sequence", List())}
  )
  
  lazy val task_element = immediate_task | primitive_task | simple_task_atom | task_atom | task_list
  lazy val task_atom = "(" ~> name ~ terms <~ ")" ^^ {case n ~ t => Predicate(n, t)}
  lazy val simple_task_atom = "(" ~> name <~ ")" ^^ {case n => Predicate(n)}
  
  // Primitive tasks - marked with single !
  // The ! is just a syntactic marker - don't include it in the predicate name
  lazy val primitive_task = (
    "(" ~> "!" ~> name ~ opt(terms) <~ ")" ^^ {
      case n ~ Some(t) => Predicate(n, t)  // Don't include ! prefix
      case n ~ None => Predicate(n, List())
    }
  )
  
  // Immediate tasks (anti-interleaving) - marked with :immediate or !!
  // The ! is just a syntactic marker - don't include it in the predicate name
  lazy val immediate_task = (
    "(" ~> ":immediate" ~> name ~ opt(terms) <~ ")" ^^ {
      case n ~ Some(t) => Predicate(n, t)  // Don't include ! prefix
      case n ~ None => Predicate(n, List())
    }
    | "(" ~> "!!" ~> name ~ opt(terms) <~ ")" ^^ {
      case n ~ Some(t) => Predicate(n, t)  // Don't include ! prefix
      case n ~ None => Predicate(n, List())
    }
  )

  lazy val predicate_name = name

  // Atomic formulas
  lazy val atomic_formula = simple_predicate | proper_predicate | equality_predicate
  lazy val simple_predicate = "(" ~> predicate_name <~ ")" ^^ {case pn => Predicate(pn)}
  lazy val proper_predicate = "(" ~> predicate_name ~ terms <~ ")" ^^ {case pn ~ t => Predicate(pn, t)}
  lazy val equality_predicate = "(" ~> "=" ~> term ~ term <~ ")" ^^ {case t1 ~ t2 => ExpressionComparison(Comparison("=", t1 :: t2 :: List()))}

  // Terms
  lazy val terms: Parser[List[Term]] = rep1(term)
  lazy val term = name ^^ {c => Constant(c)} |
    variable ^^ {v => {
      var r: Var = Var(Symbol("-1"))
      for (dv <- dvars) if(dv.name.equals(Symbol(v))) r = dv

      if(!r.name.equals(Symbol("-1"))) r
      else Var(Symbol(v), "object")  // SHOP2 doesn't have types, use default "object" type
    }} |
    number ^^ {n => Number(n.toDouble)} |
    f_exp_f_head

  lazy val function_term = "(" ~> function_symbol ~ terms <~ ")" ^^ {
    case fs ~ t => solving.Function(fs, t)
  }

  lazy val f_exp_f_head = "(" ~> function_symbol ~ opt(terms) <~ ")" ^^ {
    case fs ~ Some(t) => {
      val f = (for {
        dfunction <- dfunctions
        if(fs.equals(dfunction.name) & t.size == dfunction.args.size)
      } yield dfunction).headOption.getOrElse(
        solving.Function(fs, t)
      )

      // SHOP2 is untyped - don't add type expressions to functions
      // Just create the function with terms and return type, no type constraints
      solving.Function(fs, t, f.returnType, List())
    }
    case fs ~ None => {
      val f = (for {
        dfunction <- dfunctions
        if(fs.equals(dfunction.name) & dfunction.args.size == 0)
      } yield dfunction).headOption.getOrElse(
        solving.Function(fs, List())
      )
      solving.Function(fs, List(), f.returnType)
    }
  }

  lazy val function_symbol = name
  lazy val assign_op = "assign" | "increase" | "decrease"

  // Lexical elements
  lazy val name = accept("name", { case lexical.IdLit(s) => s.toLowerCase } )
  lazy val variable = accept("string", { case lexical.VarIdLit(s) => s.toLowerCase.substring(1) } )
  lazy val number = accept("real", { case lexical.FloatLit(s) => s.toLowerCase } ) | accept("int", { case lexical.IntLit(s) => s.toLowerCase } )
}

// Made with Bob
