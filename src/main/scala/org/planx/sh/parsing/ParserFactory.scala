package org.planx.sh.parsing

import org.planx.sh.parsing.hpdl.HPDLLanguageParser
import org.planx.sh.parsing.hddl.HDDLLanguageParser
import org.planx.sh.parsing.shop2.SHOP2LanguageParser
import grizzled.slf4j.Logging

/**
 * Factory for creating appropriate parser instances based on language type.
 * This factory implements the Factory design pattern to provide a unified
 * interface for parser instantiation without exposing the creation logic.
 */
object ParserFactory extends Logging {
  
  // Registry of available parsers
  private val parsers: Map[String, PlanningLanguageParser] = Map(
    "HPDL" -> HPDLLanguageParser,
    "HDDL" -> HDDLLanguageParser,
    "SHOP2" -> SHOP2LanguageParser
  )
  
  /**
   * Get a parser for the specified language
   * @param languageName Name of the planning language (case-insensitive)
   * @return Parser instance for the specified language
   * @throws IllegalArgumentException if language is not supported
   */
  def getParser(languageName: String): PlanningLanguageParser = {
    val normalizedName = languageName.toUpperCase
    parsers.get(normalizedName) match {
      case Some(parser) => 
        info(s"Selected parser for language: $normalizedName")
        parser
      case None => 
        error(s"Unsupported planning language: $languageName")
        throw new IllegalArgumentException(
          s"Unsupported planning language: $languageName. " +
          s"Supported languages: ${getSupportedLanguages.mkString(", ")}"
        )
    }
  }
  
  /**
   * Detect language from file extension
   * @param filePath Path to the file
   * @return Detected language name or None if cannot be determined
   */
  def detectLanguageFromFile(filePath: String): Option[String] = {
    val extension = if (filePath.contains(".")) {
      "." + filePath.split("\\.").last.toLowerCase
    } else {
      return None
    }
    
    parsers.find { case (_, parser) =>
      parser.supportedFileExtensions.contains(extension)
    }.map(_._1)
  }
  
  /**
   * Detect language from content by analyzing syntax patterns
   * @param content File content as string
   * @return Detected language name or None if cannot be determined
   */
  def detectLanguageFromContent(content: String): Option[String] = {
    val normalizedContent = content.toLowerCase.trim
    
    // HDDL-specific patterns
    if (normalizedContent.contains(":htn") || 
        normalizedContent.contains(":ordered-subtasks") ||
        normalizedContent.contains(":ordered-tasks")) {
      return Some("HDDL")
    }
    
    // SHOP2-specific patterns (Lisp-style with specific keywords)
    if (normalizedContent.contains("defproblem") || 
        normalizedContent.contains("defdomain") ||
        normalizedContent.contains(":operator") && normalizedContent.contains(":method")) {
      return Some("SHOP2")
    }
    
    // HPDL-specific patterns (default for backward compatibility)
    if (normalizedContent.contains(":action") || 
        normalizedContent.contains(":task") ||
        normalizedContent.contains(":method")) {
      return Some("HPDL")
    }
    
    None
  }
  
  /**
   * Get parser by auto-detecting language from file
   * @param filePath Path to the file
   * @return Parser instance
   * @throws IllegalArgumentException if language cannot be detected
   */
  def getParserForFile(filePath: String): PlanningLanguageParser = {
    detectLanguageFromFile(filePath) match {
      case Some(lang) => getParser(lang)
      case None => 
        warn(s"Could not detect language from file extension: $filePath. Defaulting to HPDL.")
        getParser("HPDL")
    }
  }
  
  /**
   * Get parser by auto-detecting language from content
   * @param content File content as string
   * @return Parser instance
   * @throws IllegalArgumentException if language cannot be detected
   */
  def getParserForContent(content: String): PlanningLanguageParser = {
    detectLanguageFromContent(content) match {
      case Some(lang) => getParser(lang)
      case None => 
        warn("Could not detect language from content. Defaulting to HPDL.")
        getParser("HPDL")
    }
  }
  
  /**
   * Get list of all supported languages
   * @return List of supported language names
   */
  def getSupportedLanguages: List[String] = parsers.keys.toList.sorted
  
  /**
   * Check if a language is supported
   * @param languageName Name of the language
   * @return true if supported, false otherwise
   */
  def isLanguageSupported(languageName: String): Boolean = {
    parsers.contains(languageName.toUpperCase)
  }
  
  /**
   * Get all registered parsers
   * @return Map of language names to parser instances
   */
  def getAllParsers: Map[String, PlanningLanguageParser] = parsers
}

// Made with Bob
