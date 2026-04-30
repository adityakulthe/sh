#!/bin/bash

# Test full planning with IR for each domain one by one
# This allows us to see which domains work and which need improvement

echo "=========================================="
echo "Full Planning Test with IR - One by One"
echo "=========================================="
echo ""

RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
BLUE='\033[0;34m'
NC='\033[0m'

total=0
passed=0
failed=0

# Function to test a single domain with full planning
test_domain() {
    local lang=$1
    local domain_name=$2
    local domain_file=$3
    local problem_file=$4
    
    total=$((total + 1))
    
    echo ""
    echo "=========================================="
    echo -e "${BLUE}Test $total: $lang - $domain_name${NC}"
    echo "=========================================="
    echo "Domain:  $domain_file"
    echo "Problem: $problem_file"
    echo ""
    
    if [ ! -f "$domain_file" ] || [ ! -f "$problem_file" ]; then
        echo -e "${YELLOW}SKIP - Files not found${NC}"
        return
    fi
    
    echo "Running planner..."
    result=$(cd /Users/anjalikulthe/Desktop/aditya_folder/sh && timeout 30 /opt/homebrew/bin/sbt "runMain org.planx.sh.client.Client $domain_file $problem_file" 2>&1)
    exit_code=$?
    
    if [ $exit_code -eq 124 ]; then
        echo -e "${YELLOW}TIMEOUT - Planning took more than 30 seconds${NC}"
        failed=$((failed + 1))
    elif echo "$result" | grep -qi "error\|exception\|failed"; then
        echo -e "${RED}✗ FAILED${NC}"
        echo ""
        echo "Error details:"
        echo "$result" | grep -i "error\|exception" | head -5
        failed=$((failed + 1))
        echo ""
        echo "Press Enter to continue to next domain..."
        read
    else
        echo -e "${GREEN}✓ PASSED${NC}"
        # Show plan if found
        if echo "$result" | grep -q "Plan:"; then
            echo ""
            echo "Plan found:"
            echo "$result" | grep -A 10 "Plan:"
        fi
        passed=$((passed + 1))
    fi
}

# Test domains one by one
echo "Starting tests..."
echo "Press Ctrl+C to stop at any time"
echo ""

# HPDL Domains
echo "==================================="
echo "HPDL DOMAINS"
echo "==================================="
test_domain "HPDL" "basic" "src/main/resources/repository/basic/basic.hpdl" "src/main/resources/repository/basic/problem.hpdl"
test_domain "HPDL" "blocksworld" "src/main/resources/repository/blocksworld/blocksworld.hpdl" "src/main/resources/repository/blocksworld/problem.hpdl"
test_domain "HPDL" "cafeteria" "src/main/resources/repository/cafeteria/cafeteria.hpdl" "src/main/resources/repository/cafeteria/problem.hpdl"
test_domain "HPDL" "deployment" "src/main/resources/repository/deployment/deployment.hpdl" "src/main/resources/repository/deployment/problem.hpdl"
test_domain "HPDL" "dwr" "src/main/resources/repository/dwr/dwr.hpdl" "src/main/resources/repository/dwr/problem.hpdl"
test_domain "HPDL" "forall" "src/main/resources/repository/forall/forall.hpdl" "src/main/resources/repository/forall/problem.hpdl"
test_domain "HPDL" "rover" "src/main/resources/repository/rover/rover.hpdl" "src/main/resources/repository/rover/problem.hpdl"
test_domain "HPDL" "satellite" "src/main/resources/repository/satellite/satellite.hpdl" "src/main/resources/repository/satellite/problem.hpdl"

# HDDL Domains
echo ""
echo "==================================="
echo "HDDL DOMAINS"
echo "==================================="
test_domain "HDDL" "basic" "src/main/resources/repository/basic-hddl/basic.hddl" "src/main/resources/repository/basic-hddl/problem.hddl"
test_domain "HDDL" "blocksworld" "src/main/resources/repository/blocksworld-hddl/blocksworld.hddl" "src/main/resources/repository/blocksworld-hddl/problem.hddl"
test_domain "HDDL" "cafeteria" "src/main/resources/repository/cafeteria-hddl/cafeteria.hddl" "src/main/resources/repository/cafeteria-hddl/problem.hddl"
test_domain "HDDL" "deployment" "src/main/resources/repository/deployment-hddl/deployment.hddl" "src/main/resources/repository/deployment-hddl/problem.hddl"
test_domain "HDDL" "dwr" "src/main/resources/repository/dwr-hddl/dwr.hddl" "src/main/resources/repository/dwr-hddl/problem.hddl"
test_domain "HDDL" "forall" "src/main/resources/repository/forall-hddl/forall.hddl" "src/main/resources/repository/forall-hddl/problem.hddl"
test_domain "HDDL" "rover" "src/main/resources/repository/rover-hddl/rover.hddl" "src/main/resources/repository/rover-hddl/problem.hddl"
test_domain "HDDL" "satellite" "src/main/resources/repository/satellite-hddl/satellite.hddl" "src/main/resources/repository/satellite-hddl/problem.hddl"

# SHOP2 Domains
echo ""
echo "==================================="
echo "SHOP2 DOMAINS"
echo "==================================="
test_domain "SHOP2" "basic" "src/main/resources/repository/basic-shop2/basic.shop2" "src/main/resources/repository/basic-shop2/problem.shop2"
test_domain "SHOP2" "blocksworld" "src/main/resources/repository/blocksworld-shop2/blocksworld.shop2" "src/main/resources/repository/blocksworld-shop2/problem.shop2"
test_domain "SHOP2" "cafeteria" "src/main/resources/repository/cafeteria-shop2/cafeteria.shop2" "src/main/resources/repository/cafeteria-shop2/problem.shop2"
test_domain "SHOP2" "deployment" "src/main/resources/repository/deployment-shop2/deployment.shop2" "src/main/resources/repository/deployment-shop2/problem.shop2"
test_domain "SHOP2" "dwr" "src/main/resources/repository/dwr-shop2/dwr.shop2" "src/main/resources/repository/dwr-shop2/problem.shop2"
test_domain "SHOP2" "forall" "src/main/resources/repository/forall-shop2/forall.shop2" "src/main/resources/repository/forall-shop2/problem.shop2"
test_domain "SHOP2" "rover" "src/main/resources/repository/rover-shop2/rover.shop2" "src/main/resources/repository/rover-shop2/problem.shop2"
test_domain "SHOP2" "satellite" "src/main/resources/repository/satellite-shop2/satellite.shop2" "src/main/resources/repository/satellite-shop2/problem.shop2"

# Final Summary
echo ""
echo "=========================================="
echo "FINAL SUMMARY"
echo "=========================================="
echo "Total domains tested: $total"
echo -e "${GREEN}Passed: $passed${NC}"
echo -e "${RED}Failed: $failed${NC}"
if [ $total -gt 0 ]; then
    success_rate=$(awk "BEGIN {printf \"%.1f\", ($passed/$total)*100}")
    echo "Success rate: $success_rate%"
fi
echo "=========================================="

# Made with Bob
