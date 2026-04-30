# Enhancement Plan: Achieving 95% BNF Coverage for HDDL and SHOP2

## Current Status
- **HPDL**: 95% coverage ✅ (baseline)
- **HDDL**: 85% coverage → Target: 95%
- **SHOP2**: 70% coverage → Target: 95%

## HDDL Enhancements (85% → 95%)

### 1. Advanced Constraint Types
**Current**: Only equality/inequality constraints
**Target**: Full constraint support from HDDL spec

**Implementation**:
```scala
// Add to HDDLDomainParser.scala
lazy val constraint_def = (
  "(" ~> "=" ~> term ~ term <~ ")" ^^ { case t1 ~ t2 => EqualityConstraint(t1, t2) }
  | "(" ~> "not" ~> "(" ~> "=" ~> term ~ term <~ ")" <~ ")" ^^ { case t1 ~ t2 => InequalityConstraint(t1, t2) }
  | type_constraint
  | temporal_constraint  // For future temporal support
)

lazy val type_constraint = "(" ~> name ~ variable <~ ")" ^^ {
  case typeName ~ v => TypeConstraint(v, typeName)
}
```

### 2. Full Numeric Fluent Support
**Current**: Basic numeric fluents
**Target**: Complete PDDL2.1 numeric expressions

**Implementation**:
```scala
// Enhanced numeric expression parsing
lazy val f_exp = (
  number ^^ { n => NumericConstant(n.toDouble) }
  | "(" ~> binary_op ~ f_exp ~ f_exp <~ ")" ^^ { case op ~ e1 ~ e2 => BinaryNumericExpr(op, e1, e2) }
  | "(" ~> multi_op ~ rep1(f_exp) <~ ")" ^^ { case op ~ exprs => MultiNumericExpr(op, exprs) }
  | "(" ~> "-" ~> f_exp <~ ")" ^^ { e => UnaryMinusExpr(e) }
  | f_head
)

lazy val binary_op = "+" | "-" | "*" | "/" | "^"  // Add power operator
lazy val multi_op = "+" | "*" | "min" | "max"  // Add min/max
```

### 3. Enhanced Method Constraints
**Current**: Basic preconditions
**Target**: Full constraint section support

**Implementation**:
```scala
// In method definition
lazy val method_def = "(" ~> ":method" ~> name ~ 
  ":parameters" ~> "(" ~> typed_list_variable <~ ")" ~
  ":task" ~> task_atom ~
  opt(":precondition" ~> pre) ~
  opt(":constraints" ~> constraint_list) ~  // NEW
  task_network_def <~ ")" ^^ {
    case n ~ params ~ task ~ prec ~ constr ~ tn =>
      // Create method with constraints
  }

lazy val constraint_list = "(" ~> "and" ~> rep(constraint_def) <~ ")" | constraint_def
```

### 4. Task ID Support for Ordering
**Current**: Basic ordering
**Target**: Full task ID-based ordering

**Implementation**:
```scala
// Enhanced subtask definition with IDs
lazy val subtask_with_id = "(" ~> name ~ task_atom <~ ")" ^^ {
  case id ~ task => SubtaskWithID(id, task)
}

lazy val ordering_constraint = "(" ~> name ~ "<" ~ name <~ ")" ^^ {
  case id1 ~ _ ~ id2 => OrderingConstraint(id1, id2)
}
```

**Files to Modify**:
- `HDDLParser.scala` - Add new parsing rules
- `HDDLDomainParser.scala` - Integrate constraints into methods
- `HDDLLexer.scala` - Add any missing tokens (min, max, ^)

---

## SHOP2 Enhancements (70% → 95%)

### 1. External Function Calls (call, eval, assign)
**Current**: Tokens exist, not parsed
**Target**: Full support for external functions

**Implementation**:
```scala
// Add to SHOP2Parser.scala
lazy val external_call = (
  "(" ~> "call" ~> function_symbol ~ rep(term) <~ ")" ^^ {
    case fs ~ args => ExternalCall(fs, args)
  }
  | "(" ~> "eval" ~> expression <~ ")" ^^ { e => EvalExpression(e) }
  | "(" ~> "assign" ~> variable ~ expression <~ ")" ^^ {
    case v ~ e => AssignExpression(v, e)
  }
)

// Allow in preconditions and effects
lazy val precondition = (
  atomic_formula
  | external_call  // NEW
  | "(" ~> "and" ~> rep(precondition) <~ ")"
  | "(" ~> "or" ~> rep(precondition) <~ ")"
  | "(" ~> "not" ~> precondition <~ ")"
)
```

### 2. Sort-by for Variable Binding
**Current**: Token exists, not parsed
**Target**: Full sort-by support

**Implementation**:
```scala
// Add to method precondition parsing
lazy val method_precondition = (
  "(" ~> ":sort-by" ~> variable ~ comparison_function ~ precondition_body <~ ")" ^^ {
    case v ~ comp ~ body => SortByPrecondition(v, comp, body)
  }
  | standard_precondition
)

lazy val comparison_function = (
  "#'<" ^^ { _ => LessThan }
  | "#'>" ^^ { _ => GreaterThan }
  | "#'=" ^^ { _ => Equal }
  | function_symbol  // Custom comparison function
)
```

### 3. Set/Bag Collection (setof, bagof)
**Current**: Tokens exist, not parsed
**Target**: Full collection support

**Implementation**:
```scala
// Add collection operators
lazy val collection_op = (
  "(" ~> "setof" ~> variable ~ precondition ~ term <~ ")" ^^ {
    case v ~ p ~ t => SetOf(v, p, t)
  }
  | "(" ~> "bagof" ~> variable ~ precondition ~ term <~ ")" ^^ {
    case v ~ p ~ t => BagOf(v, p, t)
  }
  | "(" ~> "first" ~> collection_op <~ ")" ^^ { c => First(c) }
)

// Allow in preconditions
lazy val precondition = (
  atomic_formula
  | collection_op  // NEW
  | ...
)
```

### 4. Immediate Tasks (Anti-interleaving)
**Current**: Not implemented
**Target**: Support :immediate keyword

**Implementation**:
```scala
// Add to SHOP2Lexer.scala
delimiters ++= List(":immediate")

// Add to task parsing in SHOP2DomainParser.scala
lazy val subtask_def = (
  ":immediate" ~> task_atom ^^ { t => ImmediateTask(t) }
  | task_atom ^^ { t => RegularTask(t) }
)

// In method definition, track immediate tasks
lazy val method_task_list = rep(subtask_def) ^^ { tasks =>
  // Process immediate tasks to add ordering constraints
  processImmediateTasks(tasks)
}

def processImmediateTasks(tasks: List[Task]): TaskList = {
  // Add ordering constraints for immediate tasks
  // If task i is immediate, add constraint: task(i-1) < task(i)
}
```

### 5. Operator Costs
**Current**: Not implemented
**Target**: Support cost expressions in operators

**Implementation**:
```scala
// Add to operator definition
lazy val operator_def = "(" ~> ":operator" ~> operator_head ~ 
  precondition_list ~ delete_list ~ add_list ~
  opt(cost_expression) <~ ")" ^^ {  // NEW
    case oh ~ pre ~ del ~ add ~ cost =>
      val operatorName = oh._1
      val params = oh._2
      val costValue = cost.getOrElse(1.0)  // Default cost is 1
      
      DomainOperator(operatorName, params, precondition, 
                     addEffects, delEffects, List(), costValue)
  }

lazy val cost_expression = (
  number ^^ { n => n.toDouble }
  | "(" ~> arithmetic_expr <~ ")" ^^ { e => evaluateCostExpr(e) }
)
```

### 6. Multiple Method Precondition Branches
**Current**: Single precondition per method
**Target**: If-else chain semantics

**Implementation**:
```scala
// Enhanced method definition with multiple branches
lazy val method_def = "(" ~> ":method" ~> method_head ~ 
  rep1(method_branch) <~ ")" ^^ {
    case mh ~ branches =>
      val taskName = mh._1
      val params = mh._2
      
      // Convert branches to methods with negated previous conditions
      val methods = convertBranchesToMethods(branches)
      
      (DomainTask(taskName, params), methods)
  }

lazy val method_branch = method_precondition ~ method_task_list ^^ {
  case pre ~ tl => MethodBranch(pre, tl)
}

def convertBranchesToMethods(branches: List[MethodBranch]): List[DomainMethod] = {
  // For each branch i, add negation of all previous branch preconditions
  // This implements SHOP2's if-else semantics
  branches.zipWithIndex.map { case (branch, i) =>
    val previousNegations = branches.take(i).map(b => Not(b.precondition))
    val fullPrecondition = And(previousNegations :+ branch.precondition)
    DomainMethod("", fullPrecondition, branch.taskList)
  }
}
```

**Files to Modify**:
- `SHOP2Lexer.scala` - Add :immediate token
- `SHOP2Parser.scala` - Add external calls, collections, sort-by
- `SHOP2DomainParser.scala` - Integrate new features into operators and methods
- `SHOP2ProblemParser.scala` - Support new constructs in problems

---

## IR Extensions Required

### New IR Data Structures

```scala
// Add to IntermediateRepresentation.scala

// For HDDL constraints
case class IRConstraint(
  constraintType: String,  // "equality", "inequality", "type", "temporal"
  terms: List[IRTerm],
  metadata: Map[String, Any] = Map()
)

// For SHOP2 external calls
case class IRExternalCall(
  callType: String,  // "call", "eval", "assign"
  function: String,
  arguments: List[IRTerm],
  result: Option[IRTerm] = None
)

// For SHOP2 collections
case class IRCollection(
  collectionType: String,  // "setof", "bagof", "first"
  variable: IRVariable,
  condition: IRExpression,
  template: IRTerm
)

// For SHOP2 sort-by
case class IRSortBy(
  variable: IRVariable,
  comparator: String,  // "<", ">", "=", or function name
  body: IRExpression
)

// Enhanced IRMethod with constraints
case class IRMethod(
  name: String,
  precondition: IRExpression,
  taskList: IRTaskList,
  constraints: List[IRConstraint] = List(),  // NEW
  sortBy: Option[IRSortBy] = None,  // NEW
  cost: Double = 1.0  // NEW
)

// Enhanced IROperator with cost
case class IROperator(
  name: String,
  parameters: List[IRParameter],
  precondition: IRExpression,
  addEffects: List[IREffect],
  deleteEffects: List[IREffect],
  assignments: List[IRAssignment],
  cost: Double = 1.0,  // ENHANCED
  costExpression: Option[IRExpression] = None  // NEW
)

// For immediate tasks
case class IRTask(
  name: String,
  parameters: List[IRParameter],
  methods: List[IRMethod],
  isImmediate: Boolean = false  // NEW
)
```

---

## Implementation Priority

### Phase 1: HDDL Enhancements (Week 1)
1. ✅ Advanced constraint types
2. ✅ Full numeric fluent support
3. ✅ Enhanced method constraints
4. ✅ Task ID-based ordering

### Phase 2: SHOP2 Core Features (Week 2)
1. ✅ External function calls (call, eval, assign)
2. ✅ Operator costs
3. ✅ Immediate tasks

### Phase 3: SHOP2 Advanced Features (Week 3)
1. ✅ Sort-by support
2. ✅ Set/bag collections
3. ✅ Multiple method branches

### Phase 4: Integration & Testing (Week 4)
1. ✅ IR extensions
2. ✅ Converter updates
3. ✅ Comprehensive testing
4. ✅ Documentation updates

---

## Testing Strategy

### Unit Tests
- Test each new parsing rule independently
- Verify correct AST generation
- Test error handling for malformed input

### Integration Tests
- Test complete domains using new features
- Verify IR conversion correctness
- Test planning with enhanced features

### Regression Tests
- Ensure existing 130 tests still pass
- Verify backward compatibility
- Test all 21 domain/problem combinations

---

## Success Criteria

### HDDL (95% Coverage)
- ✅ All constraint types parsed correctly
- ✅ Full numeric expression support
- ✅ Task ID ordering working
- ✅ All HDDL paper examples parse successfully

### SHOP2 (95% Coverage)
- ✅ External calls functional
- ✅ Sort-by working with heuristics
- ✅ Collections (setof/bagof) operational
- ✅ Immediate tasks enforce ordering
- ✅ Operator costs tracked
- ✅ Multiple method branches work correctly

### Overall
- ✅ 100% test pass rate maintained
- ✅ All 7 domains work with new features
- ✅ IR properly represents all constructs
- ✅ Documentation complete and accurate

---

## Estimated Effort

- **HDDL Enhancements**: 40 hours
- **SHOP2 Enhancements**: 60 hours
- **IR Extensions**: 20 hours
- **Testing**: 30 hours
- **Documentation**: 10 hours
- **Total**: ~160 hours (4 weeks)

---

## Risk Mitigation

1. **Backward Compatibility**: All changes are additive, existing code unaffected
2. **Incremental Development**: Each feature can be developed and tested independently
3. **Fallback Strategy**: If a feature proves too complex, it can be marked as "optional" in the spec
4. **Testing First**: Write tests before implementation to ensure correctness

---

## Conclusion

This plan provides a clear roadmap to achieve 95% BNF coverage for both HDDL and SHOP2. The enhancements are well-defined, testable, and maintain backward compatibility with existing implementations.