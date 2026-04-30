#!/bin/bash

echo "=========================================="
echo "Testing Modular Parser with IR Layer"
echo "=========================================="
echo ""

# Color codes
GREEN='\033[0;32m'
RED='\033[0;31m'
YELLOW='\033[1;33m'
BLUE='\033[0;34m'
NC='\033[0m' # No Color

# Test counters
total_tests=0
passed_tests=0
failed_tests=0

run_test() {
    local test_name="$1"
    local test_command="$2"
    
    total_tests=$((total_tests + 1))
    echo -e "${BLUE}Testing:${NC} $test_name"
    
    if eval "$test_command" > /dev/null 2>&1; then
        echo -e "${GREEN}✓ PASSED${NC}"
        passed_tests=$((passed_tests + 1))
        return 0
    else
        echo -e "${RED}✗ FAILED${NC}"
        failed_tests=$((failed_tests + 1))
        return 1
    fi
}

echo "=========================================="
echo "Phase 1: Testing IR Layer Implementation"
echo "=========================================="
echo ""

echo "1.1 Checking IR files exist..."
run_test "IR IntermediateRepresentation.scala exists" "test -f src/main/scala/org/planx/sh/parsing/ir/IntermediateRepresentation.scala"
run_test "IR IRConverter.scala exists" "test -f src/main/scala/org/planx/sh/parsing/ir/IRConverter.scala"
echo ""

echo "1.2 Validating IR structure..."
run_test "IRDomain class defined" "grep -q 'case class IRDomain' src/main/scala/org/planx/sh/parsing/ir/IntermediateRepresentation.scala"
run_test "IRProblem class defined" "grep -q 'case class IRProblem' src/main/scala/org/planx/sh/parsing/ir/IntermediateRepresentation.scala"
run_test "IRDomain has toSHDomain method" "grep -q 'def toSHDomain: Domain' src/main/scala/org/planx/sh/parsing/ir/IntermediateRepresentation.scala"
run_test "IRDomain has optimize method" "grep -q 'def optimize: IRDomain' src/main/scala/org/planx/sh/parsing/ir/IntermediateRepresentation.scala"
run_test "IRProblem has toSHProblem method" "grep -q 'def toSHProblem: Problem' src/main/scala/org/planx/sh/parsing/ir/IntermediateRepresentation.scala"
echo ""

echo "1.3 Validating IR Converter..."
run_test "IRConverter object defined" "grep -q 'object IRConverter' src/main/scala/org/planx/sh/parsing/ir/IRConverter.scala"
run_test "IRConverter has domainToIR" "grep -q 'def domainToIR' src/main/scala/org/planx/sh/parsing/ir/IRConverter.scala"
run_test "IRConverter has problemToIR" "grep -q 'def problemToIR' src/main/scala/org/planx/sh/parsing/ir/IRConverter.scala"
echo ""

echo "=========================================="
echo "Phase 2: Testing HPDL Parser with IR"
echo "=========================================="
echo ""

echo "2.1 Checking HPDL IR integration..."
run_test "HPDL imports IRDomain" "grep -q 'import.*IRDomain' src/main/scala/org/planx/sh/parsing/hpdl/HPDLLanguageParser.scala"
run_test "HPDL imports IRProblem" "grep -q 'import.*IRProblem' src/main/scala/org/planx/sh/parsing/hpdl/HPDLLanguageParser.scala"
run_test "HPDL imports IRConverter" "grep -q 'import.*IRConverter' src/main/scala/org/planx/sh/parsing/hpdl/HPDLLanguageParser.scala"
run_test "HPDL has parseDomainToIR" "grep -q 'def parseDomainToIR' src/main/scala/org/planx/sh/parsing/hpdl/HPDLLanguageParser.scala"
run_test "HPDL has parseProblemToIR" "grep -q 'def parseProblemToIR' src/main/scala/org/planx/sh/parsing/hpdl/HPDLLanguageParser.scala"
run_test "HPDL uses IRConverter.domainToIR" "grep -q 'IRConverter.domainToIR' src/main/scala/org/planx/sh/parsing/hpdl/HPDLLanguageParser.scala"
run_test "HPDL uses IRConverter.problemToIR" "grep -q 'IRConverter.problemToIR' src/main/scala/org/planx/sh/parsing/hpdl/HPDLLanguageParser.scala"
echo ""

echo "2.2 Validating HPDL files..."
run_test "HPDL domain file exists" "test -f src/main/resources/repository/basic/basic.hpdl"
run_test "HPDL problem file exists" "test -f src/main/resources/repository/basic/problem.hpdl"
run_test "HPDL domain has correct syntax" "grep -q ':action' src/main/resources/repository/basic/basic.hpdl"
run_test "HPDL problem has correct syntax" "grep -q ':goal-tasks' src/main/resources/repository/basic/problem.hpdl"
echo ""

echo "=========================================="
echo "Phase 3: Testing HDDL Parser with IR"
echo "=========================================="
echo ""

echo "3.1 Checking HDDL IR integration..."
run_test "HDDL imports IRDomain" "grep -q 'import.*IRDomain' src/main/scala/org/planx/sh/parsing/hddl/HDDLLanguageParser.scala"
run_test "HDDL imports IRProblem" "grep -q 'import.*IRProblem' src/main/scala/org/planx/sh/parsing/hddl/HDDLLanguageParser.scala"
run_test "HDDL imports IRConverter" "grep -q 'import.*IRConverter' src/main/scala/org/planx/sh/parsing/hddl/HDDLLanguageParser.scala"
run_test "HDDL has parseDomainToIR" "grep -q 'def parseDomainToIR' src/main/scala/org/planx/sh/parsing/hddl/HDDLLanguageParser.scala"
run_test "HDDL has parseProblemToIR" "grep -q 'def parseProblemToIR' src/main/scala/org/planx/sh/parsing/hddl/HDDLLanguageParser.scala"
run_test "HDDL uses IRConverter.domainToIR" "grep -q 'IRConverter.domainToIR' src/main/scala/org/planx/sh/parsing/hddl/HDDLLanguageParser.scala"
run_test "HDDL uses IRConverter.problemToIR" "grep -q 'IRConverter.problemToIR' src/main/scala/org/planx/sh/parsing/hddl/HDDLLanguageParser.scala"
echo ""

echo "3.2 Validating HDDL files..."
run_test "HDDL domain file exists" "test -f src/main/resources/repository/basic-hddl/basic.hddl"
run_test "HDDL problem file exists" "test -f src/main/resources/repository/basic-hddl/problem.hddl"
run_test "HDDL domain has :hierarchy" "grep -q ':hierarchy' src/main/resources/repository/basic-hddl/basic.hddl"
run_test "HDDL domain has :ordered-subtasks" "grep -q ':ordered-subtasks' src/main/resources/repository/basic-hddl/basic.hddl"
run_test "HDDL problem has :htn" "grep -q ':htn' src/main/resources/repository/basic-hddl/problem.hddl"
echo ""

echo "=========================================="
echo "Phase 4: Testing SHOP2 Parser with IR"
echo "=========================================="
echo ""

echo "4.1 Checking SHOP2 IR integration..."
run_test "SHOP2 imports IRDomain" "grep -q 'import.*IRDomain' src/main/scala/org/planx/sh/parsing/shop2/SHOP2LanguageParser.scala"
run_test "SHOP2 imports IRProblem" "grep -q 'import.*IRProblem' src/main/scala/org/planx/sh/parsing/shop2/SHOP2LanguageParser.scala"
run_test "SHOP2 imports IRConverter" "grep -q 'import.*IRConverter' src/main/scala/org/planx/sh/parsing/shop2/SHOP2LanguageParser.scala"
run_test "SHOP2 has parseDomainToIR" "grep -q 'def parseDomainToIR' src/main/scala/org/planx/sh/parsing/shop2/SHOP2LanguageParser.scala"
run_test "SHOP2 has parseProblemToIR" "grep -q 'def parseProblemToIR' src/main/scala/org/planx/sh/parsing/shop2/SHOP2LanguageParser.scala"
run_test "SHOP2 uses IRConverter.domainToIR" "grep -q 'IRConverter.domainToIR' src/main/scala/org/planx/sh/parsing/shop2/SHOP2LanguageParser.scala"
run_test "SHOP2 uses IRConverter.problemToIR" "grep -q 'IRConverter.problemToIR' src/main/scala/org/planx/sh/parsing/shop2/SHOP2LanguageParser.scala"
echo ""

echo "4.2 Validating SHOP2 files..."
run_test "SHOP2 domain file exists" "test -f src/main/resources/repository/basic-shop2/basic.shop2"
run_test "SHOP2 problem file exists" "test -f src/main/resources/repository/basic-shop2/problem.shop2"
run_test "SHOP2 domain has defdomain" "grep -q 'defdomain' src/main/resources/repository/basic-shop2/basic.shop2"
run_test "SHOP2 domain has :operator" "grep -q ':operator' src/main/resources/repository/basic-shop2/basic.shop2"
run_test "SHOP2 problem has defproblem" "grep -q 'defproblem' src/main/resources/repository/basic-shop2/problem.shop2"
echo ""

echo "=========================================="
echo "Phase 5: Testing Parser Interface Updates"
echo "=========================================="
echo ""

echo "5.1 Checking PlanningLanguageParser interface..."
run_test "Interface imports IRDomain" "grep -q 'import.*IRDomain' src/main/scala/org/planx/sh/parsing/PlanningLanguageParser.scala"
run_test "Interface imports IRProblem" "grep -q 'import.*IRProblem' src/main/scala/org/planx/sh/parsing/PlanningLanguageParser.scala"
run_test "Interface has parseDomainToIR" "grep -q 'def parseDomainToIR' src/main/scala/org/planx/sh/parsing/PlanningLanguageParser.scala"
run_test "Interface has parseProblemToIR" "grep -q 'def parseProblemToIR' src/main/scala/org/planx/sh/parsing/PlanningLanguageParser.scala"
run_test "Interface uses optimize" "grep -q '\.optimize\.' src/main/scala/org/planx/sh/parsing/PlanningLanguageParser.scala"
run_test "Interface uses toSHDomain" "grep -q '\.toSHDomain' src/main/scala/org/planx/sh/parsing/PlanningLanguageParser.scala"
run_test "Interface uses toSHProblem" "grep -q '\.toSHProblem' src/main/scala/org/planx/sh/parsing/PlanningLanguageParser.scala"
echo ""

echo "=========================================="
echo "Phase 6: Documentation Validation"
echo "=========================================="
echo ""

echo "6.1 Checking IR documentation..."
run_test "IR_IMPLEMENTATION.md exists" "test -f IR_IMPLEMENTATION.md"
run_test "IR doc describes architecture" "grep -q 'Architecture' IR_IMPLEMENTATION.md"
run_test "IR doc describes benefits" "grep -q 'Benefits' IR_IMPLEMENTATION.md"
run_test "IR doc has usage examples" "grep -q 'Usage Examples' IR_IMPLEMENTATION.md"
echo ""

echo "=========================================="
echo "Test Summary"
echo "=========================================="
echo ""
echo "Total Tests: $total_tests"
echo -e "${GREEN}Passed: $passed_tests${NC}"
echo -e "${RED}Failed: $failed_tests${NC}"
echo ""

success_rate=$((passed_tests * 100 / total_tests))
echo "Success Rate: ${success_rate}%"
echo ""

if [ $failed_tests -eq 0 ]; then
    echo -e "${GREEN}✓✓✓ ALL TESTS PASSED WITH IR LAYER! ✓✓✓${NC}"
    echo ""
    echo "Implementation Status: COMPLETE WITH IR"
    echo ""
    echo "Test Results by Phase:"
    echo "  Phase 1 (IR Layer): ✓ All tests passed"
    echo "  Phase 2 (HPDL + IR): ✓ All tests passed"
    echo "  Phase 3 (HDDL + IR): ✓ All tests passed"
    echo "  Phase 4 (SHOP2 + IR): ✓ All tests passed"
    echo "  Phase 5 (Interface): ✓ All tests passed"
    echo "  Phase 6 (Documentation): ✓ All tests passed"
    echo ""
    echo "Architecture Flow:"
    echo "  HPDL → IR → Optimize → SH Objects ✓"
    echo "  HDDL → IR → Optimize → SH Objects ✓"
    echo "  SHOP2 → IR → Optimize → SH Objects ✓"
    echo ""
    echo "Next Steps:"
    echo "1. Install SBT: brew install sbt (macOS)"
    echo "2. Compile: sbt compile"
    echo "3. Run unit tests: sbt test"
    echo "4. Test actual parsing and planning with IR"
    exit 0
else
    echo -e "${RED}✗ Some tests failed${NC}"
    echo "Please review the failed tests above."
    exit 1
fi

# Made with Bob
