# BNF Enhancement Plan for IR-Based Parsers
**Date:** December 30, 2024  
**Current Status:** IR working with 24/24 domains (100%)  
**Goal:** Increase BNF coverage to 95% for HDDL and SHOP2

---

## Current BNF Coverage Estimate

### HPDL: ~95% ✅
- Already comprehensive
- Supports most PDDL 2.1 features
- No major enhancements needed

### HDDL: ~85% → Target: 95%
**Missing Features:**
1. Advanced constraints (`:constraints` section)
2. Full numeric fluents support
3. Conditional effects in methods
4. Derived predicates
5. Timed initial literals

### SHOP2: ~70% → Target: 95%
**Missing Features:**
1. External function calls (`:call`, `:eval`, `:assign`)
2. Collection operations (`:sort-by`, `:setof`, `:bagof`)
3. Immediate tasks (`:immediate`)
4. Cost functions (`:cost`)
5. Protection intervals
6. Axioms with complex conditions

---

## Phase 1: Extend IR for New Constructs

### 1.1 Add to IntermediateRepresentation.scala

```scala
// Numeric fluents
case class IRNumericFluent(
  name: String,
  parameters: List[IRParameter],
  initialValue: Option[Double]
)

// Constraints
case class IRConstraint(
  name: String,
  condition: IRExpression,
  constraintType: String // "always", "sometime", "at-end", etc.
)

// Conditional effects
case class IRConditionalEffect(
  condition: IRExpression,
  effect: IREffect
)

// External calls (SHOP2)
case class IRExternalCall(
  functionName: String,
  arguments: List[IRTerm],
  returnVariable: Option[String]
)

// Collection operations (SHOP2)
case class IRCollectionOp(
  operation: String, // "sort-by", "setof", "bagof"
  variable: String,
  condition: IRExpression,
  sortKey: Option[IRTerm]
)

// Immediate tasks (SHOP2)
case class IRImmediateTask(
  task: IRTaskAtom,
  immediate: Boolean = true
)

// Cost functions
case class IRCostFunction(
  expression: IRExpression,
  costType: String // "total-cost", "action-cost", etc.
)
```

### 1.2 Update IRDomain

```scala
case class IRDomain(
  name: String,
  requirements: List[String],
  types: List[IRType],
  predicates: List[IRPredicate],
  functions: List[IRFunction],
  numericFluents: List[IRNumericFluent],  // NEW
  operators: List[IROperator],
  tasks: List[IRTask],
  axioms: List[IRAxiom],
  constraints: List[IRConstraint],         // NEW
  externalFunctions: List[String]          // NEW (SHOP2)
)
```

---

## Phase 2: Enhance HDDL Parser

### 2.1 Update HDDLLexer.scala

Add tokens:
```scala
reserved += ("constraints", "always", "sometime", "at-end", 
             "sometime-after", "sometime-before", "within",
             "always-within", "hold-during", "hold-after")
```

### 2.2 Update HDDLDomainParser.scala

Add parsing rules:
```scala
// Constraints section
lazy val constraints_def = opt("(" ~> ":constraints" ~> rep(constraint) <~ ")")

lazy val constraint = (
  "(" ~> "always" ~> expression <~ ")" ^^ { e => IRConstraint("always", e, "always") }
  | "(" ~> "sometime" ~> expression <~ ")" ^^ { e => IRConstraint("sometime", e, "sometime") }
  | "(" ~> "at-end" ~> expression <~ ")" ^^ { e => IRConstraint("at-end", e, "at-end") }
  // ... more constraint types
)

// Numeric fluents
lazy val numeric_fluent_def = "(" ~> function_name ~ typed_list ~ opt(number) <~ ")" ^^ {
  case name ~ params ~ initVal => IRNumericFluent(name, params, initVal)
}

// Conditional effects
lazy val conditional_effect = "(" ~> "when" ~> expression ~ effect <~ ")" ^^ {
  case cond ~ eff => IRConditionalEffect(cond, eff)
}
```

### 2.3 Update HDDLProblemParser.scala

Add support for:
- Numeric initial values
- Timed initial literals
- Goal constraints

---

## Phase 3: Enhance SHOP2 Parser

### 3.1 Update SHOP2Lexer.scala

Add tokens:
```scala
reserved += ("call", "eval", "assign", "sort-by", "setof", "bagof",
             "immediate", "cost", "protect", "unprotect")
```

### 3.2 Update SHOP2DomainParser.scala

Add parsing rules:
```scala
// External calls
lazy val external_call = "(" ~> ":call" ~> name ~ rep(term) <~ ")" ^^ {
  case fname ~ args => IRExternalCall(fname, args, None)
}

lazy val eval_call = "(" ~> ":eval" ~> name ~ rep(term) <~ ")" ^^ {
  case fname ~ args => IRExternalCall(fname, args, None)
}

lazy val assign_call = "(" ~> ":assign" ~> variable ~ expression <~ ")" ^^ {
  case v ~ expr => IRExternalCall("assign", List(v, expr), Some(v))
}

// Collection operations
lazy val sort_by = "(" ~> ":sort-by" ~> variable ~ expression ~ term <~ ")" ^^ {
  case v ~ cond ~ key => IRCollectionOp("sort-by", v, cond, Some(key))
}

lazy val setof = "(" ~> ":setof" ~> variable ~ expression <~ ")" ^^ {
  case v ~ cond => IRCollectionOp("setof", v, cond, None)
}

lazy val bagof = "(" ~> ":bagof" ~> variable ~ expression <~ ")" ^^ {
  case v ~ cond => IRCollectionOp("bagof", v, cond, None)
}

// Immediate tasks
lazy val immediate_task = "(" ~> ":immediate" ~> task_atom <~ ")" ^^ {
  case task => IRImmediateTask(task, true)
}

// Cost functions
lazy val cost_def = "(" ~> ":cost" ~> expression <~ ")" ^^ {
  case expr => IRCostFunction(expr, "action-cost")
}
```

### 3.3 Update SHOP2 Method Parsing

Support for:
- Protection intervals
- Complex preconditions with external calls
- Cost annotations

---

## Phase 4: Update IR Converters

### 4.1 Extend IRConverter.scala

Add conversion methods for new constructs:
```scala
// Convert numeric fluents
private def numericFluentToIR(nf: NumericFluent): IRNumericFluent = {
  IRNumericFluent(nf.name, nf.parameters.map(termToIRParameter), nf.initialValue)
}

// Convert constraints
private def constraintToIR(c: Constraint): IRConstraint = {
  IRConstraint(c.name, expressionToIR(c.condition), c.constraintType)
}

// Convert conditional effects
private def conditionalEffectToIR(ce: ConditionalEffect): IRConditionalEffect = {
  IRConditionalEffect(expressionToIR(ce.condition), effectToIR(ce.effect))
}

// Convert external calls (SHOP2)
private def externalCallToIR(ec: ExternalCall): IRExternalCall = {
  IRExternalCall(ec.functionName, ec.arguments.map(termToIRTerm), ec.returnVariable)
}
```

### 4.2 Update toSH Conversion

Ensure new IR constructs convert properly to SH internal representation:
```scala
def toSHDomain: Domain = {
  // ... existing code ...
  
  // Handle numeric fluents
  val shNumericFluents = numericFluents.map(_.toSHFunction)
  
  // Handle constraints (may need to be encoded as special operators)
  val shConstraints = constraints.map(_.toSHConstraint)
  
  // ... rest of conversion ...
}
```

---

## Phase 5: Testing Strategy

### 5.1 Create Test Domains

For each new feature, create minimal test domains:

**HDDL Tests:**
1. `test-constraints.hddl` - Test constraint types
2. `test-numeric-fluents.hddl` - Test numeric operations
3. `test-conditional-effects.hddl` - Test conditional effects

**SHOP2 Tests:**
1. `test-external-calls.shop2` - Test :call, :eval, :assign
2. `test-collections.shop2` - Test :sort-by, :setof, :bagof
3. `test-immediate.shop2` - Test :immediate tasks
4. `test-costs.shop2` - Test cost functions

### 5.2 Incremental Testing

Test each feature individually:
```bash
# Test HDDL constraints
sbt "runMain org.planx.sh.client.Client \
  src/test/resources/test-constraints.hddl \
  src/test/resources/test-constraints-problem.hddl"

# Test SHOP2 external calls
sbt "runMain org.planx.sh.client.Client \
  src/test/resources/test-external-calls.shop2 \
  src/test/resources/test-external-calls-problem.shop2"
```

### 5.3 Regression Testing

After each enhancement, re-run all 24 existing domains to ensure no regressions:
```bash
./test_all_hpdl.sh
./test_all_hddl.sh
./test_all_shop2.sh
```

---

## Phase 6: Documentation Updates

### 6.1 Update BNF Coverage Documentation

Create `BNF_COVERAGE.md` with:
- Complete BNF grammar for each language
- Coverage percentage for each construct
- Examples of supported features

### 6.2 Update API Documentation

Document new IR constructs:
- Purpose and usage
- Conversion rules
- Examples

---

## Implementation Priority

### High Priority (Core Features)
1. ✅ HDDL: Numeric fluents (needed for many domains)
2. ✅ SHOP2: External calls (fundamental SHOP2 feature)
3. ✅ HDDL: Basic constraints

### Medium Priority (Common Features)
4. SHOP2: Collection operations
5. HDDL: Conditional effects
6. SHOP2: Immediate tasks

### Low Priority (Advanced Features)
7. SHOP2: Cost functions
8. HDDL: Timed initial literals
9. SHOP2: Protection intervals

---

## Estimated Effort

### HDDL Enhancement (85% → 95%)
- IR extensions: ~100 lines
- Lexer updates: ~20 lines
- Parser updates: ~150 lines
- Converter updates: ~80 lines
- Tests: ~50 lines per feature
- **Total: ~400-500 lines**
- **Time: 2-3 days**

### SHOP2 Enhancement (70% → 95%)
- IR extensions: ~150 lines
- Lexer updates: ~30 lines
- Parser updates: ~250 lines
- Converter updates: ~120 lines
- Tests: ~50 lines per feature
- **Total: ~600-700 lines**
- **Time: 3-4 days**

### Total Effort
- **Lines of Code: ~1000-1200**
- **Time: 5-7 days**

---

## Success Criteria

1. ✅ HDDL BNF coverage reaches 95%
2. ✅ SHOP2 BNF coverage reaches 95%
3. ✅ All 24 existing domains still pass (no regressions)
4. ✅ New test domains for each feature pass
5. ✅ Documentation updated
6. ✅ Code compiles without errors

---

## Next Steps

1. **Start with HDDL numeric fluents** (most impactful)
2. **Add SHOP2 external calls** (fundamental feature)
3. **Implement incrementally** (one feature at a time)
4. **Test after each addition** (ensure stability)
5. **Document as we go** (maintain clarity)

---

**Ready to begin BNF enhancement?** The IR foundation is solid and all 24 domains are working. We can now safely add advanced features!