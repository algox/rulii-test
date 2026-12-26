# rulii-test

The test kit for [rulii](https://github.com/algox/rulii): run your rules in a test, see what each of them
did, and check it.

```xml
<dependency>
    <groupId>org.rulii</groupId>
    <artifactId>rulii-test</artifactId>
    <version>2.4.0</version>
    <scope>test</scope>
</dependency>
```

Requires Java 17 and rulii 2.4.0.

## What happened inside

```java
import static org.rulii.test.RuliiAssertions.assertThat;

RuleTrace trace = Ruler.run(leaveRequest, days -> 7, balance -> 3, noticeDays -> 30, teamAway -> 0);

assertThat(trace).threw(ValidationException.class).hasViolation("leave.balance");
assertThat(trace).rule("balanceCovers").failed().ranOtherwise();
```

`Ruler.capture(() -> service.request(...))` records the rules your own code runs. A failing assertion shows
the whole run. The assertions work with any test framework.

## Many cases, as a table

```java
@TestFactory
Stream<DynamicTest> whoApproves() {
    return Scenarios.of(approver).table("""
            | scenario              | days | teamAway | approver? | row?    |
            | two days              | 2    | 0        | NOBODY    | short   |
            | half the team is away | 1    | 3        | MANAGER   | crowded |
            """).tests();
}
```

Each row is a test. A column that ends in `?` is what you expect. The table can also be a Markdown or CSV file.

## Which rules the tests reached

In `src/test/resources/junit-platform.properties`:

```properties
rulii.coverage.enabled=true
rulii.coverage.targets=com.acme.rules.CoverageTargets
rulii.coverage.minimum.bothOutcomes=100
rulii.coverage.minimum.rows=100
```

The report is written to `target/rulii-coverage`. `RuliiCoverage.verify()`, called from the `@AfterSuite` method
of a JUnit suite, fails the build when a minimum isn't met.

## More

- Documentation: [Recorded Runs](https://www.rulii.org/testing/recorded-runs/),
  [Scenario Tables](https://www.rulii.org/testing/scenario-tables/),
  [Rule Coverage](https://www.rulii.org/testing/rule-coverage/)
- A complete example: [`testing-rules`](https://github.com/algox/rulii-samples/tree/develop/testing-rules)
- [Change log](change-log.md)

Licensed under the [Apache License 2.0](LICENSE).
