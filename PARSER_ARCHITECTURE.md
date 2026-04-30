# Modular Parser Architecture for SH Planning System

## Overview

This document describes the modular parser architecture implemented for the SH Planning System as part of the research project "Design and Implementation of a Modular Parser for Hierarchical Planning Languages in the SH Planning System."

## Architecture Design

The modular parser architecture enables the SH Planning System to support multiple hierarchical planning languages (HPDL, HDDL, SHOP2) without modifying the core planner structure.

### Key Components

#### 1. PlanningLanguageParser Interface
**Location:** `src/main/scala/org/planx/sh/parsing/PlanningLanguageParser.scala`

Common interface that all language parsers must implement:
- `parseDomainFromString/File/InputStream`: Parse domain specifications
- `parseProblemFromString/File/InputStream`: Parse problem specifications
- `validateDomainSyntax/ProblemSyntax`: Validate syntax without full parsing
- `supportedFileExtensions`: Get supported file extensions
- `languageName`: Get language identifier

#### 2. ParserFactory
**Location:** `src/main/scala/org/planx/sh/parsing/ParserFactory.scala`

Factory pattern implementation for parser selection:
- **Manual Selection:** `getParser(languageName)` - Get parser by language name
- **File-based Detection:** `getParserForFile(filePath)` - Detect from file extension
- **Content-based Detection:** `getParserForContent(content)` - Detect from syntax patterns
- **Language Support:** `getSupportedLanguages`, `isLanguageSupported`

Detection patterns:
- **HDDL:** `:htn`, `:ordered-subtasks`, `:ordered-tasks`
- **SHOP2:** `defproblem`, `defdomain`, `:operator` + `:method`
- **HPDL:** `:action`, `:task`, `:method` (default for backward compatibility)

#### 3. Language-Specific Parsers

##### HPDL Parser
**Location:** `src/main/scala/org/planx/sh/parsing/hpdl/`
- `HPDLLanguageParser.scala` - Wrapper implementing PlanningLanguageParser
- `HPDLParser.scala` - Base parser (existing)
- `HPDLDomainParser.scala` - Domain parser (existing)
- `HPDLProblemParser.scala` - Problem parser (existing)
- `HPDLLexer.scala` - Lexical analyzer (existing)

**Supported Extensions:** `.hpdl`, `.pddl`

##### HDDL Parser
**Location:** `src/main/scala/org/planx/sh/parsing/hddl/`
- `HDDLLanguageParser.scala` - Wrapper implementing PlanningLanguageParser
- `HDDLParser.scala` - Base parser with HDDL-specific constructs
- `HDDLDomainParser.scala` - Domain parser supporting HTN extensions
- `HDDLProblemParser.scala` - Problem parser with `:htn` support
- `HDDLLexer.scala` - Lexical analyzer for HDDL keywords

**Key Features:**
- Supports `:ordered-subtasks`, `:subtasks`, `:ordered-tasks`, `:tasks`
- HTN-specific requirements (`:hierarchy`, `:method-preconditions`)
- Compatible with PDDL base syntax

**Supported Extensions:** `.hddl`, `.pddl`

##### SHOP2 Parser
**Location:** `src/main/scala/org/planx/sh/parsing/shop2/`
- `SHOP2LanguageParser.scala` - Wrapper implementing PlanningLanguageParser
- `SHOP2Parser.scala` - Base parser for Lisp-style syntax
- `SHOP2DomainParser.scala` - Domain parser with `defdomain`, `:operator`, `:method`
- `SHOP2ProblemParser.scala` - Problem parser with `defproblem`
- `SHOP2Lexer.scala` - Lexical analyzer for SHOP2 keywords

**Key Features:**
- Lisp-style syntax support
- Operators: `(:operator (head) preconditions delete-list add-list)`
- Methods: `(:method (head) preconditions task-list)`
- Ordered tasks by default

**Supported Extensions:** `.shop2`, `.shop`, `.lisp`

## Integration with SH Core

### PlanningServices Updates
**Location:** `src/main/scala/org/planx/sh/services/PlanningServices.scala`

All planning service methods now support:
1. **Optional language parameter:** Explicitly specify language
2. **Auto-detection:** Automatically detect language from content or file extension
3. **Backward compatibility:** Defaults to HPDL when detection fails

Updated methods:
- `planWithProvidedProblemInString(problem, numPlans, language)`
- `storeProvidedDomainAndProblemInString(domain, problem, language)`
- `planWithProvidedDomainAndProblemInString(domain, problem, numPlans, language)`
- `checkProvidedProblemInString(problem, language)`
- `checkProvidedDomainInString(domain, language)`
- `planWithGivenDomainAndProblemNameReturnString(domainName, problemName, numPlans, language)`
- `planWithGivenDomainObjectAndProblemPathReturnPlan(domain, domainName, problemPath, numPlans, language)`
- `planWithGivenDomainAndProblemNamePrintPlans(domainName, problemName, numPlans, language)`

## Usage Examples

### Example 1: Explicit Language Selection
```scala
import org.planx.sh.services.PlanningServices

// Use HDDL parser explicitly
PlanningServices.planWithGivenDomainAndProblemNamePrintPlans(
  "blocksworld", 
  "problem", 
  1, 
  Some("HDDL")
)

// Use SHOP2 parser explicitly
PlanningServices.planWithProvidedDomainAndProblemInString(
  domainString, 
  problemString, 
  1, 
  Some("SHOP2")
)
```

### Example 2: Auto-Detection from File
```scala
// Automatically detects language from .hddl extension
PlanningServices.planWithGivenDomainAndProblemNamePrintPlans(
  "my-domain", 
  "my-problem", 
  1
)
```

### Example 3: Auto-Detection from Content
```scala
val hddlDomain = """
(define (domain example)
  (:requirements :typing :hierarchy)
  ...
  (:task mytask :parameters (?x)
    (:method method1
      :precondition ()
      :ordered-subtasks (subtask1 subtask2)
    )
  )
)
"""

// Automatically detects HDDL from :ordered-subtasks keyword
PlanningServices.checkProvidedDomainInString(hddlDomain)
```

### Example 4: Using ParserFactory Directly
```scala
import org.planx.sh.parsing.ParserFactory

// Get all supported languages
val languages = ParserFactory.getSupportedLanguages
println(s"Supported: ${languages.mkString(", ")}")

// Get parser for specific language
val hddlParser = ParserFactory.getParser("HDDL")
val domain = hddlParser.parseDomainFromFile("domain.hddl")

// Auto-detect from content
val parser = ParserFactory.getParserForContent(domainString)
println(s"Detected language: ${parser.languageName}")
```

## Design Principles

### 1. Modularity
Each parser is independent and implements the common `PlanningLanguageParser` interface, enabling easy addition of new languages.

### 2. No Core Modification
The SH Planning System's core structure (`Domain`, `Problem`, `Task`, `Operator`) remains unchanged. Parsers translate language-specific syntax to this common representation.

### 3. Backward Compatibility
- Existing HPDL code continues to work without modification
- Default behavior uses HPDL when language cannot be detected
- All original methods remain functional

### 4. Extensibility
Adding a new planning language requires:
1. Create lexer extending `StdLexical`
2. Create base parser with common rules
3. Create domain and problem parsers
4. Create language parser wrapper implementing `PlanningLanguageParser`
5. Register in `ParserFactory`

### 5. Separation of Concerns
- **Lexical Analysis:** Language-specific lexers handle tokenization
- **Syntax Parsing:** Language-specific parsers handle grammar
- **Semantic Translation:** All parsers produce common SH objects
- **Parser Selection:** Factory handles language detection and selection

## File Organization

```
src/main/scala/org/planx/sh/parsing/
├── PlanningLanguageParser.scala      # Common interface
├── ParserFactory.scala                # Parser selection factory
├── hpdl/                              # HPDL parser
│   ├── HPDLLanguageParser.scala
│   ├── HPDLParser.scala
│   ├── HPDLDomainParser.scala
│   ├── HPDLProblemParser.scala
│   └── HPDLLexer.scala
├── hddl/                              # HDDL parser
│   ├── HDDLLanguageParser.scala
│   ├── HDDLParser.scala
│   ├── HDDLDomainParser.scala
│   ├── HDDLProblemParser.scala
│   └── HDDLLexer.scala
└── shop2/                             # SHOP2 parser
    ├── SHOP2LanguageParser.scala
    ├── SHOP2Parser.scala
    ├── SHOP2DomainParser.scala
    ├── SHOP2ProblemParser.scala
    └── SHOP2Lexer.scala
```

## Testing

### Unit Tests
Create test suites for each parser:
- `src/test/scala/org/planx/sh/parsing/HDDLParserSuite.scala`
- `src/test/scala/org/planx/sh/parsing/SHOP2ParserSuite.scala`
- `src/test/scala/org/planx/sh/parsing/ParserFactorySuite.scala`

### Integration Tests
Test end-to-end planning with different languages:
```scala
class MultiLanguagePlanningTest extends AnyFunSuite {
  test("HPDL planning") {
    PlanningServices.planWithGivenDomainAndProblemNamePrintPlans(
      "blocksworld", "problem", 1, Some("HPDL")
    )
  }
  
  test("HDDL planning") {
    PlanningServices.planWithGivenDomainAndProblemNamePrintPlans(
      "blocksworld-hddl", "problem", 1, Some("HDDL")
    )
  }
  
  test("SHOP2 planning") {
    PlanningServices.planWithGivenDomainAndProblemNamePrintPlans(
      "blocksworld-shop2", "problem", 1, Some("SHOP2")
    )
  }
}
```

## Future Extensions

### 1. Additional Languages
The architecture supports adding more planning languages:
- PDDL 3.0/3.1
- HTN-PDDL
- ANML
- Custom domain-specific languages

### 2. Optimization Layer
Implement preprocessing optimizations:
- Action schema splitting
- Domain model configuration
- Hierarchical planning optimization

### 3. Intermediate Representation
Consider adding an explicit IR layer for advanced transformations:
```scala
trait IntermediateRepresentation {
  def toDomain: Domain
  def toProblem: Problem
  def optimize: IntermediateRepresentation
}
```

### 4. Parser Plugins
Enable runtime parser registration:
```scala
ParserFactory.registerParser(customParser)
```

## Performance Considerations

1. **Lazy Initialization:** Parsers are objects (singletons) for efficiency
2. **Caching:** Consider caching parsed domains for repeated use
3. **Streaming:** Large files can be processed via InputStream
4. **Validation:** Syntax validation is faster than full parsing

## References

1. Georgievski, I. and Aiello, M. "HTN planning: Overview, comparison, and beyond." Artificial Intelligence, 222(0): 124-156. 2015.
2. Höller, D., et al. "HDDL: An Extension to PDDL for Expressing Hierarchical Planning Problems." AAAI 2020.
3. Nau, D. S., et al. "SHOP: Simple hierarchical ordered planner." IJCAI 1999.

## Contributors

- Aditya Kulthe
- Dr. Ilche Georgievski (Supervisor)

## License

This implementation is part of the SH Planning System and follows the same license terms.