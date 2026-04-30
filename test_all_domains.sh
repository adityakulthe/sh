#!/bin/bash

# Test script for all 24 domains after BNF enhancement
# Tests backward compatibility

echo "========================================="
echo "Testing All 24 Domains - BNF Enhancement"
echo "========================================="
echo ""

PASSED=0
FAILED=0
SBT="/opt/homebrew/bin/sbt"

# Function to test a domain
test_domain() {
    local domain=$1
    local problem=$2
    echo -n "Testing $domain... "
    
    if $SBT "runMain org.planx.sh.client.Client $domain $problem" > /dev/null 2>&1; then
        echo "✅ PASSED"
        ((PASSED++))
    else
        echo "❌ FAILED"
        ((FAILED++))
    fi
}

echo "HPDL Domains (8):"
echo "-----------------"
test_domain "basic" "basic/problem"
test_domain "blocksworld" "blocksworld/problem"
test_domain "cafeteria" "cafeteria/problem"
test_domain "deployment" "deployment/problem"
test_domain "dwr" "dwr/problem"
test_domain "forall" "forall/problem"
test_domain "rover" "rover/problem"
test_domain "satellite" "satellite/problem"

echo ""
echo "HDDL Domains (8):"
echo "-----------------"
test_domain "basic-hddl" "basic-hddl/problem"
test_domain "blocksworld-hddl" "blocksworld-hddl/problem"
test_domain "cafeteria-hddl" "cafeteria-hddl/problem"
test_domain "deployment-hddl" "deployment-hddl/problem"
test_domain "dwr-hddl" "dwr-hddl/problem"
test_domain "forall-hddl" "forall-hddl/problem"
test_domain "rover-hddl" "rover-hddl/problem"
test_domain "satellite-hddl" "satellite-hddl/problem"

echo ""
echo "SHOP2 Domains (8):"
echo "------------------"
test_domain "basic-shop2" "basic-shop2/problem"
test_domain "blocksworld-shop2" "blocksworld-shop2/problem"
test_domain "cafeteria-shop2" "cafeteria-shop2/problem"
test_domain "deployment-shop2" "deployment-shop2/problem"
test_domain "dwr-shop2" "dwr-shop2/problem"
test_domain "forall-shop2" "forall-shop2/problem"
test_domain "rover-shop2" "rover-shop2/problem"
test_domain "satellite-shop2" "satellite-shop2/problem"

echo ""
echo "========================================="
echo "Test Results:"
echo "========================================="
echo "PASSED: $PASSED/24"
echo "FAILED: $FAILED/24"
echo ""

if [ $FAILED -eq 0 ]; then
    echo "✅ ALL TESTS PASSED! (100%)"
    exit 0
else
    echo "❌ SOME TESTS FAILED"
    exit 1
fi

# Made with Bob
