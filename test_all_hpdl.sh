#!/bin/bash
echo "Testing All HPDL Domains"
echo "========================"
domains=("deployment" "dwr" "forall" "rover" "satellite")
passed=0
failed=0
for domain in "${domains[@]}"; do
    echo ""
    echo "Testing HPDL $domain..."
    result=$(/opt/homebrew/bin/sbt "runMain org.planx.sh.client.Client src/main/resources/repository/$domain/$domain.hpdl src/main/resources/repository/$domain/problem.hpdl" 2>&1 | tail -1)
    if echo "$result" | grep -q "success"; then
        echo "✅ PASSED"
        passed=$((passed + 1))
    else
        echo "❌ FAILED"
        failed=$((failed + 1))
    fi
done
echo ""
echo "HPDL Summary: $passed passed, $failed failed"
