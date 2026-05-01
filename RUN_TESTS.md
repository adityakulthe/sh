# Running HTN Optimization Framework Tests

## Prerequisites

Ensure you have:
- Scala 2.13.x installed
- SBT (Scala Build Tool) installed
- Java 11 or higher

## Test Execution Commands

### 1. Run All Tests
```bash
sbt test
```

### 2. Run Only Optimization Tests
```bash
sbt "testOnly org.planx.sh.optimization.*"
```

### 3. Run Individual Test Suites

#### Unit Tests
```bash
sbt "testOnly org.planx.sh.optimization.PatternsOptimizationTest"
```

#### Integration Tests
```bash
sbt "testOnly org.planx.sh.optimization.OptimizationPipelineTest"
```

#### Validation Tests
```bash
sbt "testOnly org.planx.sh.optimization.WiseValidationTest"
```

#### Real-World Domain Tests
```bash
sbt "testOnly org.planx.sh.optimization.RealWorldDomainTest"
```

#### Performance Benchmarks
```bash
sbt "testOnly org.planx.sh.optimization.PerformanceBenchmarkTest"
```

### 4. Run Tests with Verbose Output
```bash
sbt "testOnly org.planx.sh.optimization.* -- -oD"
```

### 5. Run Tests and Generate Coverage Report
```bash
sbt clean coverage test coverageReport
```

## Expected Output

### Successful Test Run
```
[info] PatternsOptimizationTest:
[info] - should skip optimization if domain already has methods
[info] - should generate methods from operator patterns
[info] - should handle empty domain
[info] OptimizationPipelineTest:
[info] - should apply all optimizations in correct order
[info] - should generate optimization report
[info] - should support phase-by-phase optimization
[info] ...
[info] Run completed in X seconds.
[info] Total number of tests run: 88
[info] Suites: completed 5, aborted 0
[info] Tests: succeeded 88, failed 0, canceled 0, ignored 0, pending 0
[info] All tests passed.
```

### Performance Benchmark Output
```
================================================================================
HDDL DOMAIN BENCHMARKS
================================================================================

Domain: basic.hddl
  Parse Time: 45ms
  Optimization Time: 123ms
  Operators: 10 → 8
  Tasks: 5 → 4
  Methods: 12 → 9
  Reduction: 15.2%

Domain: blocksworld.hddl
  Parse Time: 67ms
  Optimization Time: 156ms
  Operators: 15 → 12
  Tasks: 8 → 6
  Methods: 20 → 15
  Reduction: 22.5%

--------------------------------------------------------------------------------
Average Optimization Time: 139ms
Average Reduction: 18.85%
--------------------------------------------------------------------------------
```

## Troubleshooting

### Issue: Tests Don't Compile
**Solution**: Ensure all dependencies are in build.sbt:
```scala
libraryDependencies ++= Seq(
  "org.scalatest" %% "scalatest" % "3.2.15" % Test
)
```

### Issue: Domain Files Not Found
**Solution**: Tests will skip missing files gracefully. Ensure repository path is correct:
```
src/main/resources/repository/
```

### Issue: Tests Timeout
**Solution**: Increase timeout in build.sbt:
```scala
Test / testOptions += Tests.Argument("-oD", "-l", "org.scalatest.tags.Slow")
```

### Issue: Out of Memory
**Solution**: Increase heap size:
```bash
sbt -J-Xmx2G test
```

## Continuous Integration

### GitHub Actions
```yaml
name: Test Optimization Framework
on: [push, pull_request]
jobs:
  test:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v2
      - uses: actions/setup-java@v2
        with:
          java-version: '11'
      - name: Run tests
        run: sbt test
```

## Next Steps After Testing

1. **If all tests pass**: Collect baseline metrics and proceed to integration
2. **If tests fail**: Fix issues and re-run tests
3. **Performance issues**: Use fast configuration or disable expensive optimizations
4. **Missing domains**: Tests will skip gracefully, but consider adding them

## Collecting Baseline Metrics

After successful test run, collect these metrics:
- Average optimization time per domain
- Average search space reduction
- Memory usage during optimization
- Optimization overhead percentage

Save these as baseline for future comparisons.