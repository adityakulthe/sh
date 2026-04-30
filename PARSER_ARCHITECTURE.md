# Parser Architecture

## Overview

The SH Planning System features a modular parser architecture that supports multiple planning languages (HPDL, HDDL, and SHOP2) through a unified intermediate representation (IR).

## Architecture Components

### 1. Language-Specific Parsers

Each planning language has its own dedicated parser implementation:

#### HPDL Parser
- **Location**: `src/main/scala/org/planx/sh/parsing/hpdl/`
- **Components**:
  - `HPDLLexer.scala` - Tokenization
  - `HPDLParser.scala` - Main parser entry point
  - `HPDLLanguageParser.scala` - Language-specific parsing logic
  - `HPDLDomainParser.scala` - Domain file parsing
  - `HPDLProblemParser.scala` - Problem file parsing

#### HDDL Parser
- **Location**: `src/main/scala/org/planx/sh/parsing/hddl/`
- **Components**:
  - `HDDLLexer.scala` - Tokenization
  - `HDDLParser.scala` - Main parser entry point
  - `HDDLLanguageParser.scala` - Language-specific parsing logic
  - `HDDLDomainParser.scala` - Domain file parsing
  - `HDDLProblemParser.scala` - Problem file parsing
- **Features**:
  - Support for both inline and separate method definitions
  - Method merging for tasks with same name
  - Type constraints and method preconditions

#### SHOP2 Parser
- **Location**: `src/main/scala/org/planx/sh/parsing/shop2/`
- **Components**:
  - `SHOP2Lexer.scala` - Tokenization
  - `SHOP2Parser.scala` - Main parser entry point
  - `SHOP2LanguageParser.scala` - Language-specific parsing logic
  - `SHOP2DomainParser.scala` - Domain file parsing
  - `SHOP2ProblemParser.scala` - Problem file parsing
- **Features**:
  - Negation support: `(not ...)`
  - Logical operators: `(and ...)`, `(or ...)`
  - Comparison operators: `>`, `<`, `>=`, `<=`, `=`, `!=`
  - Numeric fluent evaluation
  - Method labels (optional)

### 2. Intermediate Representation (IR)

- **Location**: `src/main/scala/org/planx/sh/parsing/ir/`
- **Purpose**: Provides a common representation for all planning languages
- **Components**:
  - `IntermediateRepresentation.scala` - IR data structures
  - `IRConverter.scala` - Converts IR to internal domain model

**IR Structure**:
```scala
case class IRDomain(
  name: String,
  requirements: List[String],
  types: List[IRType],
  predicates: List[IRPredicate],
  functions: List[IRFunction],
  tasks: List[IRTask],
  methods: List[IRMethod],
  actions: List[IRAction]
)

case class IRProblem(
  name: String,
  domain: String,
  objects: List[IRObject],
  init: List[IRLiteral],
  goal: IRGoal,
  htn: Option[IRTaskNetwork]
)
```

### 3. Parser Factory

- **Location**: `src/main/scala/org/planx/sh/parsing/ParserFactory.scala`
- **Purpose**: Automatically selects the appropriate parser based on file extension
- **Supported Extensions**:
  - `.hpdl` → HPDLParser
  - `.hddl` → HDDLParser
  - `.shop2` → SHOP2Parser

### 4. Internal Domain Model

- **Location**: `src/main/scala/org/planx/sh/problem/`
- **Components**:
  - `Domain.scala` - Domain representation
  - `Problem.scala` - Problem representation
  - `Task.scala` - Task definitions
  - `Operator.scala` - Action/operator definitions
  - `Terms.scala` - Term and variable handling

## Parsing Flow

```
Input File (.hpdl/.hddl/.shop2)
    ↓
ParserFactory (detects language)
    ↓
Language-Specific Parser
    ↓
Intermediate Representation (IR)
    ↓
IRConverter
    ↓
Internal Domain Model
    ↓
Planning Engine
```

## Key Design Decisions

### 1. Intermediate Representation
Using an IR allows:
- Easy addition of new planning languages
- Separation of parsing logic from planning logic
- Consistent validation across all languages
- Simplified testing and debugging

### 2. Parser Combinators
All parsers use Scala's parser combinator library:
- Declarative syntax close to BNF grammars
- Composable parsing rules
- Built-in error handling

### 3. Method Merging
Multiple methods for the same task are automatically merged:
```scala
// HDDL allows multiple methods for same task
(:method m1 :task (do-something ?x) ...)
(:method m2 :task (do-something ?x) ...)

// Internally merged into single task with multiple methods
Task("do-something", List(Method("m1", ...), Method("m2", ...)))
```

### 4. Type System
- HPDL/HDDL: Typed parameters `(?x - type)`
- SHOP2: Untyped parameters `(?x)` with type predicates in state

## Error Handling

Parsers provide detailed error messages including:
- Line and column numbers
- Expected vs. actual tokens
- Context around the error
- Suggestions for common mistakes

## Extension Points

To add a new planning language:

1. Create parser package: `src/main/scala/org/planx/sh/parsing/<language>/`
2. Implement lexer, parser, domain parser, and problem parser
3. Convert to IR in the parser
4. Register in `ParserFactory.scala`
5. Add test domains in `src/main/resources/repository/`
6. Add tests in `src/test/scala/org/planx/sh/parsing/`

## Performance Considerations

- Lazy parsing: Files are only parsed when needed
- Caching: Parsed domains are cached in memory
- Streaming: Large files are processed incrementally
- Parallel parsing: Multiple files can be parsed concurrently

## Testing

Each parser has comprehensive test coverage:
- Unit tests for individual parsing rules
- Integration tests with real domain files
- Cross-language consistency tests
- Error handling tests

Test files are located in:
- `src/test/scala/org/planx/sh/parsing/`
- `src/main/resources/repository/` (test domains)

## References

- [PDDL Specification](https://planning.wiki/ref/pddl)
- [HDDL Specification](https://www.uni-ulm.de/fileadmin/website_uni_ulm/iui.inst.090/Publikationen/2020/hoeller2020hddl.pdf)
- [SHOP2 Manual](https://www.cs.umd.edu/projects/shop/description.html)
- [Scala Parser Combinators](https://github.com/scala/scala-parser-combinators)