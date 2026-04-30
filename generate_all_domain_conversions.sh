#!/bin/bash

# Script to document the domain conversion status
# This tracks which domains have been converted to HDDL and SHOP2

echo "=========================================="
echo "Domain Conversion Status Report"
echo "=========================================="
echo ""

# Define domains
DOMAINS=("blocksworld" "cafeteria" "deployment" "dwr" "forall" "rover" "satellite")

echo "Total domains to convert: ${#DOMAINS[@]}"
echo ""

# Check conversion status
echo "Conversion Status:"
echo "------------------"

for domain in "${DOMAINS[@]}"; do
    echo ""
    echo "Domain: $domain"
    
    # Check HPDL (original)
    if [ -f "src/main/resources/repository/$domain/${domain}.hpdl" ]; then
        echo "  ✓ HPDL: EXISTS"
    else
        echo "  ✗ HPDL: MISSING"
    fi
    
    # Check HDDL
    if [ -f "src/main/resources/repository/${domain}-hddl/${domain}.hddl" ]; then
        echo "  ✓ HDDL: CONVERTED"
    else
        echo "  ✗ HDDL: NOT CONVERTED"
    fi
    
    # Check SHOP2
    if [ -f "src/main/resources/repository/${domain}-shop2/${domain}.shop2" ]; then
        echo "  ✓ SHOP2: CONVERTED"
    else
        echo "  ✗ SHOP2: NOT CONVERTED"
    fi
done

echo ""
echo "=========================================="
echo "Summary"
echo "=========================================="

# Count conversions
hddl_count=0
shop2_count=0

for domain in "${DOMAINS[@]}"; do
    if [ -f "src/main/resources/repository/${domain}-hddl/${domain}.hddl" ]; then
        ((hddl_count++))
    fi
    if [ -f "src/main/resources/repository/${domain}-shop2/${domain}.shop2" ]; then
        ((shop2_count++))
    fi
done

echo "HDDL conversions: $hddl_count / ${#DOMAINS[@]}"
echo "SHOP2 conversions: $shop2_count / ${#DOMAINS[@]}"
echo ""

# Calculate remaining work
remaining_hddl=$((${#DOMAINS[@]} - hddl_count))
remaining_shop2=$((${#DOMAINS[@]} - shop2_count))
total_remaining=$((remaining_hddl + remaining_shop2))

echo "Remaining conversions needed:"
echo "  HDDL: $remaining_hddl domains"
echo "  SHOP2: $remaining_shop2 domains"
echo "  Total: $total_remaining conversions"
echo ""

if [ $total_remaining -eq 0 ]; then
    echo "✓✓✓ ALL CONVERSIONS COMPLETE! ✓✓✓"
else
    echo "Domains still needing conversion:"
    for domain in "${DOMAINS[@]}"; do
        needs_conversion=false
        missing=""
        
        if [ ! -f "src/main/resources/repository/${domain}-hddl/${domain}.hddl" ]; then
            needs_conversion=true
            missing="$missing HDDL"
        fi
        
        if [ ! -f "src/main/resources/repository/${domain}-shop2/${domain}.shop2" ]; then
            needs_conversion=true
            missing="$missing SHOP2"
        fi
        
        if [ "$needs_conversion" = true ]; then
            echo "  - $domain:$missing"
        fi
    done
fi

echo ""
echo "=========================================="

# Made with Bob
