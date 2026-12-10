package org.planx.sh.parsing.shop2

import scala.util.matching.Regex
import scala.util.parsing.combinator.lexical.StdLexical
import scala.util.parsing.combinator.token.StdTokens

/**
 * Token definitions for SHOP2 (Simple Hierarchical Ordered Planner 2)
 */
trait SHOP2Tokens extends StdTokens {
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
 * Lexical analyzer for SHOP2 language.
 * SHOP2 uses Lisp-style syntax for hierarchical task network planning.
 */
class SHOP2Lexer extends StdLexical with SHOP2Tokens {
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

  // SHOP2 reserved words (Lisp-style)
  reserved ++= List(
    "defdomain",
    "defproblem",
    "and",
    "or",
    "not",
    "forall",
    "exists",
    "imply",
    "call",
    "assign",
    "eval",
    "setof",
    "bagof",
    "first",
    "sort-by",
    "nil",
    "t"
  )

  // SHOP2 delimiters
  delimiters ++= List(
    "(", ")",
    ":operator",
    ":method",
    ":axiom",
    ":state",
    ":tasks",
    ":ordered-tasks",
    ":unordered-tasks",
    ":protection",
    ":domain",
    ":problem",
    ":immediate",  // for immediate tasks (anti-interleaving)
    ":sort-by",    // for sorting variable bindings
    ":cost",       // for operator costs
    "!",  // for primitive tasks
    "!!",  // for immediate tasks (alternative syntax)
    "+", "-", "/", "*", ".", "=", "<", "<=", ">", ">=", "!=", "^",
    "#'<", "#'>", "#'="  // for sort-by comparators
  )

  override def token: Parser[Token] = {
    (
      delim  // Parse delimiters FIRST (including ! and !!)
        | regex("""[a-z|A-Z|_][a-z|A-Z|\-|_|0-9|]*""".r)                            ^^ { case x => process(x) }  // Removed ! from name pattern
        | regex("""[?][a-z|A-Z|\-|_|0-9|]*""".r)                                ^^ { case x => VarIdLit(x) }  // Removed ! from variable pattern
        | regex("""(\+|-)?([0-9]*)(((\.)?[0-9]*(e|E)(\+|-)?[0-9]+)|(\.[0-9]+))""".r) ^^ { case x => FloatLit(x) }
        | regex("""(\+|-)?[0-9]+""".r)                                               ^^ { case x => IntLit(x) }
        | regex("""[a-z|A-Z|\-|_|0-9|]+""".r)                                ^^ { case x => OpIdLit(x) }
        | EofCh ^^^ EOF
      )
  }

  def process(name: String) = if (reserved contains name) Keyword(name) else IdLit(name)

  override def whitespace: Parser[Any] = rep(
    whitespaceChar
      | ';' ~ rep(chrExcept('\n', '\r', EofCh))
      | '/' ~ '*' ~ comment
      | '/' ~ '*' ~> failure("unclosed comment"))

  override protected def comment: Parser[Any] = (
    '*' ~ '/' ^^ { case _ => ' ' }
      | chrExcept(EofCh) ~ comment)
}

