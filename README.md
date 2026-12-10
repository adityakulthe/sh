# SH Planning System

SH is a software system designed to solve complex planning problems in various domains. It is based on state-based Hierarchical Task Network (HTN) planning and supports multiple planning languages for specifying planning problems. What sets SH apart is its modular and service-oriented architecture, providing flexibility, extensibility, and maintainability. The SH planning system offers versatile capabilities, including modular parsing of planning problems, quick variable binding and predicate grounding on the fly during plan generation, resource-efficient plan generation, and seamless integration into other larger systems. These capabilities make SH suitable for addressing real-world challenges in planning, automation, assistance, and decision-making.

## Features

- **Multi-Language Support**: Parse and solve planning problems written in HPDL, HDDL, or SHOP2
- **Plan-Preserving Ingestion**: String and file parsers produce identical domains; optimization is opt-in
- **Modular Parser Architecture**: Extensible design for adding new planning languages
- **Opt-In HTN Optimization**: IR-level pipeline with conservative, plan-verified pruning
- **Service-Oriented**: Available as a library or web service
- **Resource-Efficient**: Optimized plan generation with on-the-fly variable binding
- **Concurrency-Safe Core**: Non-mutating state reads, reentrant plan generation, and per-run statistics
- **Comprehensive Domain Library**: 8 benchmark domains with examples in all three languages
- **Verified Plan Equivalence**: File and string APIs return the same validated plan across the solvable corpus

## Supported Planning Languages

### HPDL (Hierarchical Planning Definition Language)
The native language of SH, based on PDDL with HTN extensions.

**Example:**
```lisp
(define (domain basic)
  (:requirements :typing :hierarchy)
  (:types thing)
  (:predicates (p ?x - thing) (q ?x - thing))
  
  (:task do-something :parameters (?x - thing))
  
  (:method m-do-something
    :parameters (?x - thing)
    :task (do-something ?x)
    :precondition (p ?x)
    :subtasks (and
      (make-q ?x)))
  
  (:action make-q
    :parameters (?x - thing)
    :precondition (p ?x)
    :effect (q ?x)))
```

### HDDL (Hierarchical Domain Definition Language)
A standardized HTN planning language with support for both inline and separate method definitions.

**Example:**
```lisp
(define (domain basic)
  (:requirements :typing :method-preconditions)
  (:types thing)
  (:predicates (p ?x - thing) (q ?x - thing))
  
  (:task do-something :parameters (?x - thing))
  
  (:method m-do-something
    :parameters (?x - thing)
    :task (do-something ?x)
    :precondition (p ?x)
    :ordered-subtasks (and
      (make-q ?x)))
  
  (:action make-q
    :parameters (?x - thing)
    :precondition (p ?x)
    :effect (q ?x)))
```

### SHOP2 (Simple Hierarchical Ordered Planner 2)
A classic HTN planning language with Lisp-style syntax.

**Example:**
```lisp
(defdomain basic (
  (:operator (!make-q ?x)
    ((p ?x))
    ()
    ((q ?x)))
  
  (:method (do-something ?x)
    ((p ?x))
    ((!make-q ?x)))))
```

## Getting Started

### Prerequisites

- JDK 1.8 or higher
- Scala 2.11.12
- sbt (Scala Build Tool)
- Dependencies specified in [`build.sbt`](build.sbt)

### Installation

1. Clone the repository:
```bash
git clone https://github.com/PlanX-Universe/sh.git
cd sh
```

2. Build the project:
```bash
sbt compile
```

3. Run tests:
```bash
sbt -batch test
```

### Usage

#### Using the `Client` Object

To run a planning problem, use the `PlanningServices.planWithGivenDomainAndProblemNamePrintPlans` service within the [`Client`](src/main/scala/org/planx/sh/client/Client.scala) object:

```scala
PlanningServices.planWithGivenDomainAndProblemNamePrintPlans(
  domainName = "deployment",
  problemName = "p-dashboard",
  numberOfPlans = 1
)
```

**Parameters:**
1. `domainName`: Name of the domain (matches directory in `resources/repository/`)
2. `problemName`: Name of the problem file (without extension)
3. `numberOfPlans`: Number of plans to generate (default: 1)

The system automatically detects the planning language based on file extension:
- `.hpdl` → HPDL parser
- `.hddl` → HDDL parser
- `.shop2` → SHOP2 parser

#### Running from Command Line

```bash
sbt run
```

Then modify the [`Client.scala`](src/main/scala/org/planx/sh/client/Client.scala) file to specify your domain and problem.

### Example Output

```
Plan 1:
1) createinstance(dashboard)
2) createinstance(apache2)
3) start(1.0)
4) bind(httpd,0.0,1.0)
5) start(0.0)
6) createinstance(cassandra)
7) start(2.0)
8) run(2.0)
9) bind(cass-up,0.0,2.0)
10) run(0.0)

-------------------------------------------* Statistics *-------------------------------------------
Number of found plans: 1
First plan length: 10
*************************************************
Parsing time: 968.0 ms
Plan-generation time: 63.0 ms
Memory usage: 133.169152 MB
*************************************************
Number of evaluated states: 34
Number of decomposed tasks: 24
Number of recursions: 36
----------------------------------------------------------------------------------------------------
```

## Available Domains

The system includes 8 benchmark domains, each available in all three planning languages:

| Domain | Description | HPDL | HDDL | SHOP2 |
|--------|-------------|------|------|-------|
| **basic** | Simple domain for testing | ✅ | ✅ | ✅ |
| **blocksworld** | Classic blocks stacking problem | ✅ | ✅ | ✅ |
| **cafeteria** | Restaurant service planning | ✅ | ✅ | ✅ |
| **deployment** | Software deployment planning | ✅ | ✅ | ⚠️ |
| **dwr** | Dock Worker Robot domain | ✅ | ✅ | ✅ |
| **forall** | Universal quantification testing | ✅ | ⚠️ | ⚠️ |
| **rover** | Mars rover navigation | ✅ | ⚠️ | ✅ |
| **satellite** | Satellite observation planning | ✅ | ✅ | ✅ |

**Legend:**
- ✅ Fully working
- ⚠️ Known issues (under investigation)

Domain files are located in [`src/main/resources/repository/`](src/main/resources/repository/).

## Integration

### As a Library

Create and import a JAR of the SH Planning System. The following methods from the [`PlanningServices`](src/main/scala/org/planx/sh/services/PlanningServices.scala) object are available:

```scala
// Plan with problem string (domain must be in repository)
PlanningServices.planWithProvidedProblemInString(
  problemToBeSolved: String,
  numberOfPlans: Int = 1
)

// Store domain and problem
PlanningServices.storeProvidedDomainAndProblemInString(
  domainToBeSolved: String,
  problemToBeSolved: String
)

// Plan with both domain and problem strings
PlanningServices.planWithProvidedDomainAndProblemInString(
  domainToBeSolved: String,
  problemToBeSolved: String,
  numberOfPlans: Int = 1
)

// Syntax verification
PlanningServices.checkProvidedProblemInString(problemToBeChecked: String)
PlanningServices.checkProvidedDomainInString(domainToBeChecked: String)

// Plan with stored domain/problem
PlanningServices.planWithGivenDomainAndProblemNameReturnString(
  domainName: String,
  problemName: String,
  numberOfPlans: Int = 1
)
```

**Note:** Domain and problem files must be in `resources/repository/<domainName>/` directory.

### As Web Services

Start the HTTP server:

```scala
sbt run
// Then run HTTPServer object
```

By default, the server runs at `http://127.0.0.1:9090`. Configure host and port in [`application.conf`](src/main/resources/application.conf).

#### API Endpoints

| Endpoint | Method | Description | Body |
|----------|--------|-------------|------|
| `/services/status` | GET | Check system status | - |
| `/services/syntax-verification/domain` | POST | Verify domain syntax | Domain definition (text) |
| `/services/syntax-verification/problem` | POST | Verify problem syntax | Problem definition (text) |
| `/services/plan-generation/domain-and-problem` | POST | Generate plan from strings | Domain + Problem (text) |
| `/services/plan-generation/problem-in-string` | POST | Generate plan (domain in repo) | Problem definition (text) |
| `/services/storing/domain-and-problem` | POST | Store domain and problem | Domain + Problem (text) |

**Example Request:**

```bash
curl -X POST http://127.0.0.1:9090/services/plan-generation/domain-and-problem \
  -H "Content-Type: text/plain" \
  --data-binary @domain.hpdl
```

## Architecture

### Parser Architecture

The system uses a modular parser architecture with three main components:

1. **Language-Specific Parsers**: [`HPDLParser`](src/main/scala/org/planx/sh/parsing/hpdl/HPDLParser.scala), [`HDDLParser`](src/main/scala/org/planx/sh/parsing/hddl/HDDLParser.scala), [`SHOP2Parser`](src/main/scala/org/planx/sh/parsing/shop2/SHOP2Parser.scala)
2. **Intermediate Representation**: [`IntermediateRepresentation`](src/main/scala/org/planx/sh/parsing/ir/IntermediateRepresentation.scala) — used for analysis and opt-in optimization
3. **IR Converter**: [`IRConverter`](src/main/scala/org/planx/sh/parsing/ir/IRConverter.scala) - Converts IR to internal domain model

Ingestion is single-source: `parseDomainFromString`, `parseDomainFromFile`, and
`parseDomainFromInputStream` all delegate to the same native parser, so the
same bytes produce the same `Domain` regardless of how they are supplied. The
IR is no longer on the ingestion path.

See [`PARSER_ARCHITECTURE.md`](PARSER_ARCHITECTURE.md) for detailed architecture documentation.

### Key Components

- **Parsers**: [`src/main/scala/org/planx/sh/parsing/`](src/main/scala/org/planx/sh/parsing/)
- **Domain Model**: [`src/main/scala/org/planx/sh/problem/`](src/main/scala/org/planx/sh/problem/)
- **Planner**: [`src/main/scala/org/planx/sh/solving/`](src/main/scala/org/planx/sh/solving/)
- **Services**: [`src/main/scala/org/planx/sh/services/`](src/main/scala/org/planx/sh/services/)

## Concurrency and State Semantics

`State`, `Operator`, and `PlanGeneration` are safe to use from concurrent planning runs, and the
guarantees are pinned by tests rather than by convention:

- **Non-mutating reads.** [`State`](src/main/scala/org/planx/sh/solving/State.scala) `size`, `getBindings`, `evaluate`, and `contains` look up containers without installing them, so a read of an absent predicate cannot mutate `atoms` and race with concurrent readers or writers. Writes (`add`, `remove`, `update`) stay single-owner: `PlanGeneration` clones the state before searching.
- **Precondition-grounded effects.** [`Operator`](src/main/scala/org/planx/sh/problem/Operator.scala) instantiates its effects with the binding that satisfied the precondition, which extends the parameter binding. Effects may therefore reference variables that only the precondition binds. `apply` returns a fresh instance whose `execute` records each applied effect in a journal, so `undo` replays it in reverse and touches only atoms that were actually added or removed. `NumericAssignment.evaluate` returns `(name, arguments, value)` instead of writing shared mutable fields.
- **Reentrant planning.** [`PlanGeneration`](src/main/scala/org/planx/sh/solving/PlanGeneration.scala) allocates the plan buffer inside `process` and returns a snapshot, so repeated or concurrent calls on one instance never observe each other's plans. `Statistics` is a per-instance class: read counters from `planGeneration.statistics`.

## HTN Optimization Framework

Optimization operates on the IR and is explicitly opt-in. Ingestion — every
`parseDomainFrom*` method and every `PlanningServices` entry point — always uses
the language's native parser, so optimization can never silently rewrite a
domain that was submitted as text.

### Optimization Pipeline

The cascade consists of four phases:

**Phase 1: Structural Transformations**
- **Patterns**: Generates methods from operator patterns
- **Typredicate**: Type-specialised predicate names (opt-in)
- **Warp**: Optimizes method preconditions and task lists

**Phase 2: Search Space Reduction**
- **Pullup**: Removes only methods whose precondition contains a proven contradiction; undeclared atoms are unknown, never false
- **Landmarks**: Identifies must-achieve goals for pruning

**Phase 3: Advanced Optimizations**
- **Look-ahead**: Detects inevitable refinements
- **Symmetry Breaking**: Reduces search width for symmetric objects

**Phase 4: Validation & Cycle Detection**
- **Dejavu**: Visit markers for recursive tasks (opt-in)
- **Wise**: Reports validation findings; the strict path throws a typed `DomainValidation`

`Typredicate` and `Dejavu` are disabled by default: the former renames
predicates without transforming the problem state, and the latter injects
`?task-instance-id` markers the search engine does not bind.

### Verified Effectiveness

Effectiveness is measured by plan validity, not by tree size. The test-scope
[`PlanValidator`](src/test/scala/org/planx/sh/solution/PlanValidator.scala)
replays every produced plan from a snapshot of the initial state and rejects
unmet preconditions, ungrounded effects, and non-operator steps. On the 12
solvable corpus domains, the string and file APIs return the same validated
plan. The default optimization pipeline preserves that plan on every domain
that solves from IR; domains that fail to parse or solve are asserted to behave
identically before and after optimization.

### Usage

Optimization is opt-in:

```scala
// IR-level, explicit
val irDomain = HDDLLanguageParser.parseDomainToIR(content)
val optimized = irDomain.optimize

// Parser-level convenience
val optimizedDomain = HDDLLanguageParser.parseOptimizedDomainFromString(content)

// Custom configuration
val config = OptimizationConfig(
  enablePullup = true,
  enableSymmetryBreaking = true,
  enableLookahead = true
)
val tuned = irDomain.optimize(config)
```

See [`OPTIMIZATION_FRAMEWORK.md`](OPTIMIZATION_FRAMEWORK.md) for detailed documentation.

## Documentation

- [SH Wiki](https://github.com/PlanX-Universe/sh/wiki/)
- [Parser Architecture](PARSER_ARCHITECTURE.md)
- [Optimization Framework](OPTIMIZATION_FRAMEWORK.md)
- [Optimization Implementation](OPTIMIZATION_IMPLEMENTATION_SUMMARY.md)
- [Optimization Tests](OPTIMIZATION_TEST_SUMMARY.md)
- [Implementation Summary](IMPLEMENTATION_SUMMARY.md)
- [Validation and Next Steps](VALIDATION_AND_NEXT_STEPS.md)

## Contributing

Contributions are welcome! Please follow these guidelines:

1. Fork the repository
2. Create a feature branch
3. Make your changes with clear commit messages
4. Add tests for new functionality
5. Ensure all tests pass: `sbt -batch test`
6. Submit a pull request

### Adding a New Planning Language

To add support for a new planning language:

1. Create parser in `src/main/scala/org/planx/sh/parsing/<language>/`
2. Implement lexer, parser, domain parser, and problem parser
3. Convert to Intermediate Representation
4. Register in [`ParserFactory`](src/main/scala/org/planx/sh/parsing/ParserFactory.scala)
5. Add test domains in `src/main/resources/repository/`
6. Add tests in `src/test/scala/org/planx/sh/parsing/`

See [`fetch_instructions`](fetch_instructions) tool for detailed instructions.

## Testing

### Running Tests

```bash
# Run all tests (non-interactive, CI-safe)
sbt -batch test

# Run optimization tests only
sbt -batch "testOnly org.planx.sh.optimization.*"

# Run specific test suite
sbt -batch "testOnly org.planx.sh.optimization.OptimizationValidationTest"
```

### Test Coverage

135 tests in 20 suites, all passing.

- **Ingestion equivalence**: `DomainPipelineEquivalenceTest` (all 24 repository domains), `ServicePlanEquivalenceTest` (string vs file plans and a replay oracle)
- **Concurrency and state**: `StateConcurrentReadTest`, `PlanGenerationReentrancyTest`, `OperatorEffectBindingTest`
- **Optimizer safety**: `PullupOptimizationTest`, `DejavuInjectionTest`, `RealWorldDomainTest` (plan preservation before/after optimization)
- **Regression suites**: `StateRegressionTest`, `FunExpressionRegressionTest`, `PlanGenerationRegressionTest`, `Wave3OptimizationRegressionTest`, `Wave4RegressionTest`, `Wave5RegressionTest`
- **Validation Tests**: `WiseValidationTest` (synthetic domains with measurable findings)

See [`RUN_TESTS.md`](RUN_TESTS.md) for detailed testing instructions.

## Known Issues

### Parser Issues
- **rover-hddl**: Parser error with inline method syntax
- **deployment-shop2**: Parser error (under investigation)

### Domain-Specific Issues
- **cafeteria-hddl**: Duplicate predicates in source domain
- **deployment-hddl**: References undefined predicate `unknown`
- **cafeteria-shop2**: Plan length mismatch (generates 2 steps vs expected 7)

These issues are related to domain specifications, not the optimization framework.

## How to Cite

Georgievski, I., Palghadmal, A. V., Alnazer, E., and Aiello, M. SH: Service-oriented HTN Planning system for real-world domains. *SoftwareX*, 27: 101779. 2024.

```bibtex
@article{georgievski2024sh,
  title={SH: Service-oriented HTN Planning system for real-world domains},
  author={Georgievski, Ilche and Palghadmal, Aditya V and Alnazer, Eyad and Aiello, Marco},
  journal={SoftwareX},
  volume={27},
  pages={101779},
  year={2024},
  publisher={Elsevier}
}
```

## Relevant Literature

1. Georgievski, I. Coordinating services embedded everywhere via hierarchical planning. Ph.D. Thesis, University of Groningen, October 2015.

2. Georgievski, I. and Aiello, M. HTN planning: Overview, comparison, and beyond. *Artificial Intelligence*, 222(0): 124-156. 2015.

3. Georgievski, I., Nguyen, T. A., Nizamic, F., Setz, B., Lazovik, A., and Aiello, M. Planning meets activity recognition: Service coordination for intelligent buildings. *Pervasive and Mobile Computing*, 38(1): 110–139. 2017.

4. Georgievski, I., Nizamic, F., Lazovik, A., and Aiello, M. Cloud Ready Applications Composed via HTN Planning. In *IEEE International Conference on Service Oriented Computing and Applications*, pages 23–33, 2017.

## License

See [LICENSE](LICENSE) file for details.

## Contact

For questions, issues, or contributions, please open an issue on GitHub or contact the maintainers.

---

**Version:** 2.2.0
**Last Updated:** December 2026
**Status:** Active Development - Plan-Preserving Ingestion, Concurrency-Safe Solver Core
