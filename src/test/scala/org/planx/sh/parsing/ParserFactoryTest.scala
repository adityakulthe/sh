package org.planx.sh.parsing

import org.scalatest.funsuite.AnyFunSuite

/**
 * Test suite for ParserFactory
 */
class ParserFactoryTest extends AnyFunSuite {

  test("ParserFactory should return all supported languages") {
    val languages = ParserFactory.getSupportedLanguages
    assert(languages.contains("HPDL"))
    assert(languages.contains("HDDL"))
    assert(languages.contains("SHOP2"))
    assert(languages.size == 3)
  }

  test("ParserFactory should get parser by name") {
    val hpdlParser = ParserFactory.getParser("HPDL")
    assert(hpdlParser.languageName == "HPDL")
    
    val hddlParser = ParserFactory.getParser("HDDL")
    assert(hddlParser.languageName == "HDDL")
    
    val shop2Parser = ParserFactory.getParser("SHOP2")
    assert(shop2Parser.languageName == "SHOP2")
  }

  test("ParserFactory should get parser case-insensitively") {
    val parser1 = ParserFactory.getParser("hpdl")
    assert(parser1.languageName == "HPDL")
    
    val parser2 = ParserFactory.getParser("Hddl")
    assert(parser2.languageName == "HDDL")
  }

  test("ParserFactory should throw exception for unsupported language") {
    assertThrows[IllegalArgumentException] {
      ParserFactory.getParser("UNSUPPORTED")
    }
  }

  test("ParserFactory should detect language from file extension") {
    assert(ParserFactory.detectLanguageFromFile("domain.hpdl") == Some("HPDL"))
    assert(ParserFactory.detectLanguageFromFile("domain.hddl") == Some("HDDL"))
    assert(ParserFactory.detectLanguageFromFile("domain.shop2") == Some("SHOP2"))
    assert(ParserFactory.detectLanguageFromFile("domain.pddl") == Some("HPDL"))
    assert(ParserFactory.detectLanguageFromFile("domain.txt") == None)
  }

  test("ParserFactory should detect HDDL from content") {
    val hddlContent = """
      (define (domain test)
        (:requirements :typing :htn)
        (:task mytask
          (:method m1
            :precondition ()
            :ordered-subtasks (t1 t2)
          )
        )
      )
    """
    assert(ParserFactory.detectLanguageFromContent(hddlContent) == Some("HDDL"))
  }

  test("ParserFactory should detect SHOP2 from content") {
    val shop2Content = """
      (defdomain test-domain
        (:operator (!pickup ?obj)
          ()
          ()
          ((holding ?obj))
        )
        (:method (achieve-goal ?g)
          ()
          ((subtask1) (subtask2))
        )
      )
    """
    assert(ParserFactory.detectLanguageFromContent(shop2Content) == Some("SHOP2"))
  }

  test("ParserFactory should detect HPDL from content") {
    val hpdlContent = """
      (define (domain test)
        (:requirements :strips)
        (:action pickup
          :parameters (?obj)
          :precondition ()
          :effect (holding ?obj)
        )
        (:task achieve-goal
          :parameters (?g)
          (:method m1
            :precondition ()
            :tasks (subtask1 subtask2)
          )
        )
      )
    """
    assert(ParserFactory.detectLanguageFromContent(hpdlContent) == Some("HPDL"))
  }

  test("ParserFactory should check if language is supported") {
    assert(ParserFactory.isLanguageSupported("HPDL"))
    assert(ParserFactory.isLanguageSupported("HDDL"))
    assert(ParserFactory.isLanguageSupported("SHOP2"))
    assert(!ParserFactory.isLanguageSupported("UNKNOWN"))
  }

  test("All parsers should have correct file extensions") {
    val hpdlParser = ParserFactory.getParser("HPDL")
    assert(hpdlParser.supportedFileExtensions.contains(".hpdl"))
    assert(hpdlParser.supportedFileExtensions.contains(".pddl"))
    
    val hddlParser = ParserFactory.getParser("HDDL")
    assert(hddlParser.supportedFileExtensions.contains(".hddl"))
    
    val shop2Parser = ParserFactory.getParser("SHOP2")
    assert(shop2Parser.supportedFileExtensions.contains(".shop2"))
  }
}

// Made with Bob
