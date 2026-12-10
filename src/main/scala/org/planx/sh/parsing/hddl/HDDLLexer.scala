package org.planx.sh.parsing.hddl

import scala.util.matching.Regex
import scala.util.parsing.combinator.lexical.StdLexical
import scala.util.parsing.combinator.token.StdTokens

/**
 * Token definitions for HDDL (Hierarchical Domain Definition Language)
 */
trait HDDLTokens extends StdTokens {
  case class IdLit(chars: String) extends Token {
    override def toString = chars
  }
  case class OpIdLit(chars: String) extends Token {
    override def toString = chars
  }
  case class VarIdLit(chars: String) extends Token {
    override def toString = chars
  }
  case class FloatLit(chars: String) extends Token {
    override def toString = chars
  }
  case class IntLit(chars: String) extends Token {
    override def toString = chars
  }
}

/**
 * Lexical analyzer for HDDL language.
 * HDDL extends PDDL with hierarchical task network constructs.
 */
class HDDLLexer extends StdLexical with HDDLTokens {
  import scala.util.parsing.input.CharArrayReader.EofCh

  def regex(r: Regex): Parser[String] = new Parser[String] {
    def apply(in: Input) = {
      val source = in.source
      val offset = in.offset
      (r findPrefixMatchOf (source.subSequence(offset, source.length))) match {
        case Some(matched) => Success(source.subSequence(offset, offset + matched.end).toString, in.drop(matched.end))
        case None => Failure("String matching regex `" + r + "' expected, but `" + (if (in.atEnd) "EOF" else in.first) + "' found", in.drop(0))
      }
    }
  }

  // HDDL reserved words (includes PDDL + HTN extensions)
  reserved ++= List(
    "and",
    "assign",
    "increase",
    "decrease",
    "scale-up",
    "scale-down",
    "define",
    "domain",
    "problem",
    "forall",
    "imply",
    "member",
    "not",
    "or",
    "when",
    "either",
    "exists",
    // HDDL-specific keywords
    "ordered-subtasks",
    "subtasks",
    "ordered-tasks",
    "tasks",
    "task",
    "method",
    // Enhanced numeric operators for 95% coverage
    "min",
    "max",
    "abs",
    "sqrt",
    // Temporal keywords for constraints
    "before",
    "after",
    "between",
    "during",
    "at",
    "over",
    // Derived predicates
    "derived"
  )

  // HDDL delimiters (includes PDDL + HTN extensions)
  delimiters ++= List(
    "(", ")",
    ":action",
    ":domain",
    ":task",
    ":tasks",
    ":method",
    ":constraints",  // For HDDL method constraints
    ":ordering",     // For explicit ordering constraints
    ":derived",
    ":parameters",
    ":precondition",
    ":effect",
    ":requirements",
    ":strips",
    ":typing",
    ":negative-preconditions",
    ":disjunctive-preconditions",
    ":equality",
    ":universal-preconditions",
    ":existential-preconditions",
    ":fluents",
    ":numeric-fluents",
    ":derived-predicates",
    ":hierarchy",
    ":method-preconditions",
    ":predicates",
    ":functions",
    ":types",
    ":objects",
    ":init",
    ":goal",
    ":htn",
    ":ordered-subtasks",
    ":subtasks",
    ":ordered-tasks",
    ":constraints",
    ":constants",
    ":conditional-effects",
    ":timed-initial-literals",
    ":durative-actions",
    ":duration",
    ":condition",
    ":at-start",
    ":at-end",
    ":over-all",
    "+", "-", "/", "*", ".", "=", "<", "<=", ">", ">=", "!=", "^"
  )

  override def token: Parser[Token] = {
    (
      regex("""[a-z|A-Z|_][a-z|A-Z|\-|_|?|!|0-9|]*""".r)                            ^^ { case x => process(x) }
        | regex("""[?][a-z|A-Z|\-|_|?|!|0-9|]*""".r)                                ^^ { case x => VarIdLit(x) }
        | regex("""(\+|-)?([0-9]*)(((\.)?[0-9]*(e|E)(\+|-)?[0-9]+)|(\.[0-9]+))""".r) ^^ { case x => FloatLit(x) }
        | regex("""(\+|-)?[0-9]+""".r)                                               ^^ { case x => IntLit(x) }
        | delim
        | regex("""[a-z|A-Z|\-|_|?|!|0-9|]+""".r)                                ^^ { case x => OpIdLit(x) }
        | EofCh ^^^ EOF
      )
  }

  def process(name: String) = if (reserved contains name) Keyword(name) else IdLit(name)

  override def whitespace: Parser[Any] = rep(
    whitespaceChar
      | '/' ~ '*' ~ comment
      | ';' ~ rep(chrExcept('\n', '\r', EofCh))
      | '/' ~ '*' ~> failure("unclosed comment"))

  override protected def comment: Parser[Any] = (
    '*' ~ '/' ^^ { case _ => ' ' }
      | chrExcept(EofCh) ~ comment)
}

