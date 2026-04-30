#!/bin/bash

# Quick IR parsing test for all domains
# Tests only parsing (domain + problem to IR and back), not full planning

echo "=========================================="
echo "IR Parsing Test - All Domains"
echo "=========================================="
echo ""

RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
NC='\033[0m'

total=0
passed=0
failed=0

# Create a simple Scala test program
cat > /tmp/TestIRParsing.scala << 'EOF'
import org.planx.sh.parsing.ParserFactory
import org.planx.sh.parsing.ir.IRConverter

object TestIRParsing {
  def main(args: Array[String]): Unit = {
    if (args.length < 2) {
      println("Usage: TestIRParsing <domain-file> <problem-file>")
      System.exit(1)
    }
    
    val domainFile = args(0)
    val problemFile = args(1)
    
    try {
      // Read files
      val domainContent = scala.io.Source.fromFile(domainFile).mkString
      val problemContent = scala.io.Source.fromFile(problemFile).mkString
      
      // Detect language
      val language = ParserFactory.detectLanguage(domainFile)
      println(s"Detected language: $language")
      
      // Get parser
      val parser = ParserFactory.getParser(language)
      
      // Parse to IR
      println("Parsing domain to IR...")
      val irDomain = parser.parseDomainToIR(domainContent)
      println(s"✓ Domain parsed: ${irDomain.name}, ${irDomain.operators.size} operators, ${irDomain.tasks.size} tasks")
      
      println("Parsing problem to IR...")
      val irProblem = parser.parseProblemToIR(problemContent)
      println(s"✓ Problem parsed: ${irProblem.name}, ${irProblem.objects.objects.size} objects")
      
      // Convert IR to SH
      println("Converting IR to SH...")
      val shDomain = irDomain.toSHDomain
      val shProblem = irProblem.toSHProblem
      println(s"✓ Conversion successful")
      
      println("SUCCESS: All parsing and conversion steps completed")
      
    } catch {
      case e: Exception =>
        println(s"ERROR: ${e.getMessage}")
        e.printStackTrace()
        System.exit(1)
    }
  }
}
EOF

# Function to test a domain
test_domain() {
    local lang=$1
    local domain_name=$2
    local domain_file=$3
    local problem_file=$4
    
    total=$((total + 1))
    echo "[$total] Testing $lang - $domain_name"
    
    if [ ! -f "$domain_file" ] || [ ! -f "$problem_file" ]; then
        echo -e "  ${YELLOW}SKIP${NC} - Files not found"
        return
    fi
    
    # Compile and run test
    result=$(cd /Users/anjalikulthe/Desktop/aditya_folder/sh && /opt/homebrew/bin/sbt "runMain TestIRParsing $domain_file $problem_file" 2>&1)
    
    if echo "$result" | grep -q "SUCCESS: All parsing"; then
        echo -e "  ${GREEN}✓ PASSED${NC}"
        passed=$((passed + 1))
    else
        echo -e "  ${RED}✗ FAILED${NC}"
        if echo "$result" | grep -q "ERROR:"; then
            echo "$result" | grep "ERROR:" | head -3
        fi
        failed=$((failed + 1))
    fi
}

# Copy test file to src
cp /tmp/TestIRParsing.scala /Users/anjalikulthe/Desktop/aditya_folder/sh/src/main/scala/TestIRParsing.scala

# Recompile
echo "Compiling test program..."
cd /Users/anjalikulthe/Desktop/aditya_folder/sh && /opt/homebrew/bin/sbt compile > /dev/null 2>&1

echo ""
echo "=== HPDL Domains ==="
test_domain "HPDL" "basic" "src/main/resources/repository/basic/basic.hpdl" "src/main/resources/repository/basic/problem.hpdl"
test_domain "HPDL" "blocksworld" "src/main/resources/repository/blocksworld/blocksworld.hpdl" "src/main/resources/repository/blocksworld/problem.hpdl"
test_domain "HPDL" "cafeteria" "src/main/resources/repository/cafeteria/cafeteria.hpdl" "src/main/resources/repository/cafeteria/problem.hpdl"
test_domain "HPDL" "deployment" "src/main/resources/repository/deployment/deployment.hpdl" "src/main/resources/repository/deployment/problem.hpdl"
test_domain "HPDL" "dwr" "src/main/resources/repository/dwr/dwr.hpdl" "src/main/resources/repository/dwr/problem.hpdl"
test_domain "HPDL" "forall" "src/main/resources/repository/forall/forall.hpdl" "src/main/resources/repository/forall/problem.hpdl"
test_domain "HPDL" "rover" "src/main/resources/repository/rover/rover.hpdl" "src/main/resources/repository/rover/problem.hpdl"
test_domain "HPDL" "satellite" "src/main/resources/repository/satellite/satellite.hpdl" "src/main/resources/repository/satellite/problem.hpdl"

echo ""
echo "=== HDDL Domains ==="
test_domain "HDDL" "basic" "src/main/resources/repository/basic-hddl/basic.hddl" "src/main/resources/repository/basic-hddl/problem.hddl"
test_domain "HDDL" "blocksworld" "src/main/resources/repository/blocksworld-hddl/blocksworld.hddl" "src/main/resources/repository/blocksworld-hddl/problem.hddl"
test_domain "HDDL" "cafeteria" "src/main/resources/repository/cafeteria-hddl/cafeteria.hddl" "src/main/resources/repository/cafeteria-hddl/problem.hddl"
test_domain "HDDL" "deployment" "src/main/resources/repository/deployment-hddl/deployment.hddl" "src/main/resources/repository/deployment-hddl/problem.hddl"
test_domain "HDDL" "dwr" "src/main/resources/repository/dwr-hddl/dwr.hddl" "src/main/resources/repository/dwr-hddl/problem.hddl"
test_domain "HDDL" "forall" "src/main/resources/repository/forall-hddl/forall.hddl" "src/main/resources/repository/forall-hddl/problem.hddl"
test_domain "HDDL" "rover" "src/main/resources/repository/rover-hddl/rover.hddl" "src/main/resources/repository/rover-hddl/problem.hddl"
test_domain "HDDL" "satellite" "src/main/resources/repository/satellite-hddl/satellite.hddl" "src/main/resources/repository/satellite-hddl/problem.hddl"

echo ""
echo "=== SHOP2 Domains ==="
test_domain "SHOP2" "basic" "src/main/resources/repository/basic-shop2/basic.shop2" "src/main/resources/repository/basic-shop2/problem.shop2"
test_domain "SHOP2" "blocksworld" "src/main/resources/repository/blocksworld-shop2/blocksworld.shop2" "src/main/resources/repository/blocksworld-shop2/problem.shop2"
test_domain "SHOP2" "cafeteria" "src/main/resources/repository/cafeteria-shop2/cafeteria.shop2" "src/main/resources/repository/cafeteria-shop2/problem.shop2"
test_domain "SHOP2" "deployment" "src/main/resources/repository/deployment-shop2/deployment.shop2" "src/main/resources/repository/deployment-shop2/problem.shop2"
test_domain "SHOP2" "dwr" "src/main/resources/repository/dwr-shop2/dwr.shop2" "src/main/resources/repository/dwr-shop2/problem.shop2"
test_domain "SHOP2" "forall" "src/main/resources/repository/forall-shop2/forall.shop2" "src/main/resources/repository/forall-shop2/problem.shop2"
test_domain "SHOP2" "rover" "src/main/resources/repository/rover-shop2/rover.shop2" "src/main/resources/repository/rover-shop2/problem.shop2"
test_domain "SHOP2" "satellite" "src/main/resources/repository/satellite-shop2/satellite.shop2" "src/main/resources/repository/satellite-shop2/problem.shop2"

# Cleanup
rm -f /Users/anjalikulthe/Desktop/aditya_folder/sh/src/main/scala/TestIRParsing.scala

echo ""
echo "=========================================="
echo "Summary"
echo "=========================================="
echo "Total: $total"
echo -e "${GREEN}Passed: $passed${NC}"
echo -e "${RED}Failed: $failed${NC}"
if [ $total -gt 0 ]; then
    echo "Success rate: $(awk "BEGIN {printf \"%.1f\", ($passed/$total)*100}")%"
fi
echo "=========================================="

# Made with Bob
