#!/bin/bash

echo "=========================================="
echo "Testing deployment domain with all 3 languages"
echo "=========================================="
echo ""

# Test HPDL (original)
echo "1. Testing HPDL (deployment/p-dashboard)..."
echo "-------------------------------------------"
/opt/homebrew/bin/sbt "runMain org.planx.sh.client.Client deployment p-dashboard" 2>&1 | grep -A 50 "Plan 1:"
echo ""

# Test HDDL
echo "2. Testing HDDL (deployment-hddl/problem)..."
echo "-------------------------------------------"
/opt/homebrew/bin/sbt "runMain org.planx.sh.client.Client deployment-hddl problem" 2>&1 | grep -A 50 "Plan 1:"
echo ""

# Test SHOP2
echo "3. Testing SHOP2 (deployment-shop2/problem)..."
echo "-------------------------------------------"
/opt/homebrew/bin/sbt "runMain org.planx.sh.client.Client deployment-shop2 problem" 2>&1 | grep -A 50 "Plan 1:"
echo ""

echo "=========================================="
echo "Test complete!"
echo "=========================================="

# Made with Bob
