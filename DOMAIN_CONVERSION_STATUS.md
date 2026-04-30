# Domain Conversion Status Report

## Overview
This document tracks the conversion of all HPDL domains to HDDL and SHOP2 formats for the SH Planning System's modular parser architecture.

## Conversion Progress

### ✅ Completed Domains (4/7 = 57%)

1. **blocksworld** (97 lines)
   - ✓ HDDL: `src/main/resources/repository/blocksworld-hddl/`
   - ✓ SHOP2: `src/main/resources/repository/blocksworld-shop2/`
   - Status: COMPLETE

2. **dwr** (107 lines)
   - ✓ HDDL: `src/main/resources/repository/dwr-hddl/`
   - ✓ SHOP2: `src/main/resources/repository/dwr-shop2/`
   - Status: COMPLETE

3. **forall** (58 lines)
   - ✓ HDDL: `src/main/resources/repository/forall-hddl/`
   - ✓ SHOP2: `src/main/resources/repository/forall-shop2/`
   - Status: COMPLETE

4. **satellite** (120 lines)
   - ✓ HDDL: `src/main/resources/repository/satellite-hddl/`
   - ✓ SHOP2: `src/main/resources/repository/satellite-shop2/`
   - Status: COMPLETE

### ⏳ Remaining Domains (3/7 = 43%)

5. **rover** (195 lines)
   - ✗ HDDL: NOT CONVERTED
   - ✗ SHOP2: NOT CONVERTED
   - Complexity: HIGH (navigation, sampling, imaging tasks)
   - Features: Recursive methods, multiple task types

6. **cafeteria** (218 lines)
   - ✗ HDDL: NOT CONVERTED
   - ✗ SHOP2: NOT CONVERTED
   - Complexity: VERY HIGH (numeric fluents, conditional effects, forall)
   - Features: Light level management, presence detection

7. **deployment** (223 lines)
   - ✗ HDDL: NOT CONVERTED
   - ✗ SHOP2: NOT CONVERTED
   - Complexity: VERY HIGH (universal preconditions, numeric fluents)
   - Features: Component lifecycle, port binding

## Conversion Guidelines

### HDDL Conversion Pattern
```hddl
(define (domain name)
 (:requirements :strips :typing :hierarchy)
 (:types ...)
 (:predicates ...)
 
 ; Actions remain the same
 (:action name :parameters ... :precondition ... :effect ...)
 
 ; Task declarations
 (:task task-name :parameters (?x - type))
 
 ; Methods with ordered-subtasks
 (:method method-name
     :parameters (...)
     :task (task-name ...)
     :precondition (...)
     :ordered-subtasks (and
         (subtask1 ...)
         (subtask2 ...)
     )
 )
)
```

### SHOP2 Conversion Pattern
```shop2
(defdomain name (
  ; Operators (actions with ! prefix)
  (:operator (!action-name ?params)
    (preconditions)
    (delete-list)
    (add-list)
  )
  
  ; Methods
  (:method (task-name ?params)
    method-name
    (preconditions)
    ((subtask1) (subtask2))
  )
))
```

### Problem File Conversions

**HDDL Problem:**
```hddl
(:htn
    :ordered-subtasks (and
        (task1 ...)
        (task2 ...)
    )
)
```

**SHOP2 Problem:**
```shop2
(defproblem name domain
  (
    ; initial state facts
  )
  (
    ; task list
    (task1 ...)
    (task2 ...)
  )
)
```

## Key Conversion Challenges

### 1. Rover Domain
- **Challenge**: Complex navigation with visited/unvisited tracking
- **Solution**: Maintain state predicates for path tracking
- **Actions**: navigate, sample-soil, sample-rock, calibrate, take-image, communicate-*
- **Tasks**: navigate-m, navigate-mm, get-soil-data, get-rock-data, get-image-data

### 2. Cafeteria Domain
- **Challenge**: Numeric fluents (light-level), forall in effects
- **Solution**: HDDL supports numeric fluents directly; SHOP2 may need approximation
- **Actions**: turn-on-lamp, turn-off-lamp, bk-check, bk-increase/decrease-*
- **Tasks**: adjust, adjust-for-presence, turn-on-lamps, increase-level

### 3. Deployment Domain
- **Challenge**: Universal preconditions, instance creation with numeric functions
- **Solution**: Careful handling of forall and instance management
- **Actions**: createInstance, start, run, stop, terminate, bind, unbind
- **Tasks**: install, activate, makeRun, install-configuration

## Testing Strategy

Once all conversions are complete, test with:

```bash
# Run conversion status check
./generate_all_domain_conversions.sh

# Test all parsers with all domains
./test_all_domains.sh

# Test with IR layer
./test_parsers_with_ir.sh
```

## Implementation Notes

### Files Created (16/28 = 57%)
- ✓ blocksworld-hddl/blocksworld.hddl (145 lines)
- ✓ blocksworld-hddl/problem.hddl (21 lines)
- ✓ blocksworld-shop2/blocksworld.shop2 (97 lines)
- ✓ blocksworld-shop2/problem.shop2 (19 lines)
- ✓ dwr-hddl/dwr.hddl (153 lines)
- ✓ dwr-hddl/problem.hddl (48 lines)
- ✓ dwr-shop2/dwr.shop2 (93 lines)
- ✓ dwr-shop2/problem.shop2 (38 lines)
- ✓ forall-hddl/forall.hddl (76 lines)
- ✓ forall-hddl/problem.hddl (23 lines)
- ✓ forall-shop2/forall.shop2 (52 lines)
- ✓ forall-shop2/problem.shop2 (17 lines)
- ✓ satellite-hddl/satellite.hddl (180 lines)
- ✓ satellite-hddl/problem.hddl (26 lines)
- ✓ satellite-shop2/satellite.shop2 (130 lines)
- ✓ satellite-shop2/problem.shop2 (17 lines)

### Files Remaining (12/28 = 43%)
- ✗ rover-hddl/rover.hddl (~250 lines estimated)
- ✗ rover-hddl/problem.hddl (~65 lines estimated)
- ✗ rover-shop2/rover.shop2 (~200 lines estimated)
- ✗ rover-shop2/problem.shop2 (~65 lines estimated)
- ✗ cafeteria-hddl/cafeteria.hddl (~280 lines estimated)
- ✗ cafeteria-hddl/problem.hddl (~95 lines estimated)
- ✗ cafeteria-shop2/cafeteria.shop2 (~250 lines estimated)
- ✗ cafeteria-shop2/problem.shop2 (~95 lines estimated)
- ✗ deployment-hddl/deployment.hddl (~280 lines estimated)
- ✗ deployment-hddl/problem.hddl (~50 lines estimated)
- ✗ deployment-shop2/deployment.shop2 (~250 lines estimated)
- ✗ deployment-shop2/problem.shop2 (~50 lines estimated)

## Next Steps

1. **Complete Rover Domain** (4 files, ~580 lines)
   - Convert rover.hpdl → rover.hddl
   - Convert rover.hpdl → rover.shop2
   - Convert problem files

2. **Complete Cafeteria Domain** (4 files, ~720 lines)
   - Handle numeric fluents carefully
   - Convert cafeteria.hpdl → cafeteria.hddl
   - Convert cafeteria.hpdl → cafeteria.shop2
   - Convert problem files

3. **Complete Deployment Domain** (4 files, ~630 lines)
   - Handle universal preconditions
   - Convert deployment.hpdl → deployment.hddl
   - Convert deployment.hpdl → deployment.shop2
   - Convert problem files

4. **Comprehensive Testing**
   - Test all 21 domain/problem combinations (7 domains × 3 languages)
   - Validate parser correctness
   - Verify IR integration
   - Run planning tests

## Architecture Integration

All converted domains integrate with:
- ✓ `PlanningLanguageParser` interface
- ✓ `ParserFactory` for automatic language detection
- ✓ `IntermediateRepresentation` (IR) layer
- ✓ `IRConverter` for bidirectional conversion
- ✓ `PlanningServices` with language parameter support

## Success Metrics

- [x] Core parser architecture implemented
- [x] IR layer implemented and tested
- [x] 4/7 domains converted (57%)
- [ ] 7/7 domains converted (100%)
- [ ] All 21 combinations tested
- [ ] Documentation complete
- [ ] Ready for production use

## Estimated Completion

- **Current Progress**: 57% complete
- **Remaining Work**: ~1,930 lines of domain code
- **Estimated Time**: 2-3 hours for manual conversion
- **Alternative**: Use automated conversion tools or templates

---

*Last Updated: 2026-04-30*
*Status: IN PROGRESS*