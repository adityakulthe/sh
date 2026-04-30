#!/bin/bash

# Test IR implementation with all domains
# This script tests each domain individually and reports results

echo "=========================================="
echo "Testing IR Implementation with All Domains"
echo "=========================================="
echo ""

# Colors for output
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
NC='\033[0m' # No Color

# Counters
total=0
passed=0
failed=0

# Function to test a domain
test_domain() {
    local lang=$1
    local domain_dir=$2
    local domain_file=$3
    local problem_file=$4
    
    total=$((total + 1))
    echo "----------------------------------------"
    echo "Test $total: $lang - $domain_dir"
    echo "----------------------------------------"
    
    # Check if files exist
    if [ ! -f "$domain_file" ]; then
        echo -e "${RED}✗ SKIP${NC} - Domain file not found: $domain_file"
        return
    fi
    
    if [ ! -f "$problem_file" ]; then
        echo -e "${RED}✗ SKIP${NC} - Problem file not found: $problem_file"
        return
    fi
    
    # Test with sbt
    result=$(cd /Users/anjalikulthe/Desktop/aditya_folder/sh && /opt/homebrew/bin/sbt "runMain org.planx.sh.client.Client $domain_file $problem_file" 2>&1)
    
    if echo "$result" | grep -q "error\|Error\|Exception\|failed"; then
        echo -e "${RED}✗ FAILED${NC}"
        echo "Error details:"
        echo "$result" | grep -A 3 "error\|Error\|Exception"
        failed=$((failed + 1))
    else
        echo -e "${GREEN}✓ PASSED${NC}"
        passed=$((passed + 1))
    fi
    echo ""
}

# Test HPDL domains
echo "=== Testing HPDL Domains ==="
test_domain "HPDL" "basic" "src/main/resources/repository/basic/basic.hpdl" "src/main/resources/repository/basic/problem.hpdl"
test_domain "HPDL" "blocksworld" "src/main/resources/repository/blocksworld/blocksworld.hpdl" "src/main/resources/repository/blocksworld/problem.hpdl"
test_domain "HPDL" "cafeteria" "src/main/resources/repository/cafeteria/cafeteria.hpdl" "src/main/resources/repository/cafeteria/problem.hpdl"
test_domain "HPDL" "deployment" "src/main/resources/repository/deployment/deployment.hpdl" "src/main/resources/repository/deployment/problem.hpdl"
test_domain "HPDL" "dwr" "src/main/resources/repository/dwr/dwr.hpdl" "src/main/resources/repository/dwr/problem.hpdl"
test_domain "HPDL" "forall" "src/main/resources/repository/forall/forall.hpdl" "src/main/resources/repository/forall/problem.hpdl"
test_domain "HPDL" "rover" "src/main/resources/repository/rover/rover.hpdl" "src/main/resources/repository/rover/problem.hpdl"
test_domain "HPDL" "satellite" "src/main/resources/repository/satellite/satellite.hpdl" "src/main/resources/repository/satellite/problem.hpdl"

# Test HDDL domains
echo "=== Testing HDDL Domains ==="
test_domain "HDDL" "basic-hddl" "src/main/resources/repository/basic-hddl/basic.hddl" "src/main/resources/repository/basic-hddl/problem.hddl"
test_domain "HDDL" "blocksworld-hddl" "src/main/resources/repository/blocksworld-hddl/blocksworld.hddl" "src/main/resources/repository/blocksworld-hddl/problem.hddl"
test_domain "HDDL" "cafeteria-hddl" "src/main/resources/repository/cafeteria-hddl/cafeteria.hddl" "src/main/resources/repository/cafeteria-hddl/problem.hddl"
test_domain "HDDL" "deployment-hddl" "src/main/resources/repository/deployment-hddl/deployment.hddl" "src/main/resources/repository/deployment-hddl/problem.hddl"
test_domain "HDDL" "dwr-hddl" "src/main/resources/repository/dwr-hddl/dwr.hddl" "src/main/resources/repository/dwr-hddl/problem.hddl"
test_domain "HDDL" "forall-hddl" "src/main/resources/repository/forall-hddl/forall.hddl" "src/main/resources/repository/forall-hddl/problem.hddl"
test_domain "HDDL" "rover-hddl" "src/main/resources/repository/rover-hddl/rover.hddl" "src/main/resources/repository/rover-hddl/problem.hddl"
test_domain "HDDL" "satellite-hddl" "src/main/resources/repository/satellite-hddl/satellite.hddl" "src/main/resources/repository/satellite-hddl/problem.hddl"

# Test SHOP2 domains
echo "=== Testing SHOP2 Domains ==="
test_domain "SHOP2" "basic-shop2" "src/main/resources/repository/basic-shop2/basic.shop2" "src/main/resources/repository/basic-shop2/problem.shop2"
test_domain "SHOP2" "blocksworld-shop2" "src/main/resources/repository/blocksworld-shop2/blocksworld.shop2" "src/main/resources/repository/blocksworld-shop2/problem.shop2"
test_domain "SHOP2" "cafeteria-shop2" "src/main/resources/repository/cafeteria-shop2/cafeteria.shop2" "src/main/resources/repository/cafeteria-shop2/problem.shop2"
test_domain "SHOP2" "deployment-shop2" "src/main/resources/repository/deployment-shop2/deployment.shop2" "src/main/resources/repository/deployment-shop2/problem.shop2"
test_domain "SHOP2" "dwr-shop2" "src/main/resources/repository/dwr-shop2/dwr.shop2" "src/main/resources/repository/dwr-shop2/problem.shop2"
test_domain "SHOP2" "forall-shop2" "src/main/resources/repository/forall-shop2/forall.shop2" "src/main/resources/repository/forall-shop2/problem.shop2"
test_domain "SHOP2" "rover-shop2" "src/main/resources/repository/rover-shop2/rover.shop2" "src/main/resources/repository/rover-shop2/problem.shop2"
test_domain "SHOP2" "satellite-shop2" "src/main/resources/repository/satellite-shop2/satellite.shop2" "src/main/resources/repository/satellite-shop2/problem.shop2"

# Summary
echo "=========================================="
echo "Test Summary"
echo "=========================================="
echo "Total tests: $total"
echo -e "${GREEN}Passed: $passed${NC}"
echo -e "${RED}Failed: $failed${NC}"
echo "Success rate: $(awk "BEGIN {printf \"%.1f\", ($passed/$total)*100}")%"
echo "=========================================="

# Made with Bob
