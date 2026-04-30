#!/bin/bash
echo "Testing All HDDL Domains"
echo "========================"
domains=("basic" "blocksworld" "cafeteria" "deployment" "dwr" "forall" "rover" "satellite")
passed=0
failed=0
for domain in "${domains[@]}"; do
    echo ""
    echo "Testing HDDL $domain..."
    result=$(/opt/homebrew/bin/sbt "runMain org.planx.sh.client.Client src/main/resources/repository/$domain-hddl/$domain.hddl src/main/resources/repository/$domain-hddl/problem.hddl" 2>&1 | tail -1)
    if echo "$result" | grep -q "success"; then
        echo "✅ PASSED"
        passed=$((passed + 1))
    else
        echo "❌ FAILED"
        echo "$result"
        failed=$((failed + 1))
    fi
done
echo ""
echo "HDDL Summary: $passed passed, $failed failed"
