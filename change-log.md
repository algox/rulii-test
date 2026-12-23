# Change log

## [2.4.0] (unreleased)

First release. Requires rulii 2.4.0.

#### Run traces
- `Ruler.run(runnable, bindings...)` runs a rule, rule set, decision table or rule flow and returns a `RuleTrace`,
  rulii's own (`org.rulii.trace.record`, rulii 2.4's trace recorder: `Ruler` records through a `TraceRecorder` with
  values on and references kept): a tree of `RuleRun`s (status, pre-condition and condition results, whether then
  or otherwise ran, the violations the rule added, exception, position, duration), `RuleSetRun`s and
  `DecisionTableRun`s (pre-condition, input check, initializer, the rule a stop condition stopped after, finalizer,
  result extractor, exception), `RuleFlowRun`s (commands, early exit, handled exceptions, finalizer, result
  extractor) and the calls each made (conditions, actions, steps, with their arguments, results and what an action
  changed), with the run's result, the exception it ended with, the violations it reported (`getViolations()`, a
  list) and its bindings afterwards (`getBindings()`). It never throws: the exception is in the trace. The run
  is the one the application would get: validation rules need a `ruleViolations` binding, as outside the test kit
  (`ruleViolations -> new RuleViolations()`; a validating rule set makes its own), and without one the trace holds
  the engine's error.
- `Ruler.capture(work)` records the rules that run on the calling thread while the work runs, including rules run
  by application code (`rule.run(bindings)` inside a service). Other threads are not recorded. A captured trace has
  no bindings, but its violations are those its rules added (`hasNoViolations()` and `hasViolation(code)` work on it).
- `Ruler.attach(context)` ... `stop()` records everything run with a context, its forks included; a `Ruler` is `AutoCloseable`, so a try-with-resources stops one an exception left recording.
- `Ruler.with(options)` sets up a `ConfiguredRuler` once (rulii 2.4's `RuleContextOptions.builder()`: locale, message
  bundles, registry ...) for many runs, each with a fresh context; `clock("2026-12-16T09:00:00Z")` or
  `clock("2026-12-16T09:00", "Europe/London")` fixes the time (the zone decides what day a rule sees);
  `context(bindings...)` gives a context made from the options, for application code.
- `RuleTrace.toString()` prints the tree, one line per rule, rule set, flow and call; work run on another thread is
  marked with the thread's name. `toJson()` writes it as JSON.

#### Assertions
- `RuliiAssertions.assertThat(trace)`: `rule(name)` (`passed`, `failed`, `skipped`, `errored(type)`, `ranThen`,
  `ranOtherwise`, `checkedPreCondition`, `passedPreCondition`, `failedPreCondition`, `didNotCheckPreCondition` ...), `rule(name, n)` and `everyRun(name)` for a rule that ran several times, `passed/failed/
  skipped(names...)`, `ran(names...).inOrder()`, `didNotRun(names...)`, `ruleSet(name)` (`stoppedAfter`,
  `didNotStop`, `skipped`, `passedPreCondition`, `ranInitializer`, `ranFinalizer`, `extractedResult` and their
  negatives, `errored`), `ruleFlow(name)` (`exitedEarly`, `handled`, `ranFinalizer`, `extractedResult`,
  `ranCommands(n)`, `errored`), `hasViolation(code)`,
  `violation(code)` (`fromRule`, `hasSeverity`, `hasMessage`, `messageContains`,
  `hasParam`) and `violation(code, n)` when a code was reported more than once, `hasViolations(n)`, `hasNoViolations()`, `binding(name)`, `result()`, `threw(type)`, `didNotThrow()`. The name lists take at least one name (`passed()` with none is refused, not passed), and a trace cut short by the recorder's limits (`isTruncated()`) is refused: record it whole with `TraceRecorder.builder().maxNodes(...)`.
- `RuliiAssertions.assertThat(decision)`: `matched`, `noMatch`, `usedDefaults`, `matchedRow(row)`,
  `matchedRows(rows...)`, `output(name, value)`. A row is named by its id (`gold`), its rule's name (`Rate_gold`), or
  `row3` when it has no id.
- Plain `AssertionError`s, so the assertions work with any test framework. Every message says what was expected and
  what happened, then shows the run. Numbers compare by value whatever their types (`output("rate", 3.9)` holds for
  a `BigDecimal` of `3.90`); exception types match the exception or any of its causes.

#### Scenario tables
- `Scenarios.of(target)` runs a rule, rule set, decision table or rule flow once per row of a table (package
  `org.rulii.test.scenario`), each row giving the inputs and what is expected. The table is a pipe grid in the code
  (`table("""| ... |""")`), CSV (`csv(...)`), or a file (`file("classpath:scenarios/pricing.md")`, `file:` or a
  path; `.csv` is CSV, anything else a pipe grid with any text before it), read as rulii reads decision tables.
  `given(name -> value, ...)` adds bindings every row starts with (made afresh per row); `with(options)` runs every
  row with `RuleContextOptions` (a fixed clock ...); `language(...)` sets the language of script cells.
- The header: `scenario` names the row; a plain name is an input, read into the type after a colon (`age:Integer`,
  a common type's simple name or a full class name), else the type the target declares (input parameters, a
  decision table's input columns, a rule's method parameters), else text; `name?` is an expectation: `result?`,
  `status?` (a rule's), `violations?`, `throws?`, `row?` (a decision table's matched rows), `check?` (a free script),
  or a decision table's output or a binding after the run.
- Input cells: a literal, `null`, blank (no binding, or the given one), or `= script` (sees the given bindings and
  the inputs to its left). Expectation cells: a decision table's input-cell test read into the type of the value
  found (`0.10`, `>= 0.05`, `[0.01..0.03]`, `GOLD, SILVER`, `not(...)`, `null`, `= script`), blank for not checked;
  `violations?` and `row?` compare as sets of names, `throws?` matches the exception or a cause by class name, `-`
  means none in all three. Expectation scripts see the run's bindings over `result`, `exception`, `violations`,
  `trace` and a table's outputs; a false one reports the bindings it read. A row that throws fails unless
  `throws?` expects it.
- `tests()` gives one JUnit dynamic test per row (for a `@TestFactory`), named by the `scenario` cell and the line;
  `verify()` runs every row and throws one `AssertionError` listing every failing row (works without JUnit);
  `run()` returns a `ScenarioResult` per row (failures, inputs, trace). Each failure shows what was expected and
  found, the row's inputs and its trace; the report lists every expectation of the row in column order, lined
  up, the ones that held marked `ok` (`getChecks()`; `getFailures()` has the failed ones), and the inputs include the
  `given` bindings no column names, marked `(given)`. A mistake in the table (an unknown type, a cell that does not read, a row
  of the wrong width, an expectation the target cannot have) fails when the table is read, naming the line (a cell of an expectation column with no type is read when its row runs, as the value it checks is known only then).

#### Rule coverage
- The coverage of a whole test run, from core's `RuleCoverage` (`org.rulii.trace.coverage`): with rulii-test on the test
  classpath, a JUnit `TestExecutionListener` (registered through `META-INF/services`) starts it when
  `junit-platform.properties` has `rulii.coverage.enabled=true` and `rulii.coverage.targets` names a
  `Supplier<RuleRegistry>` class; `rulii.coverage.minimum.rulesRan` / `bothOutcomes` / `rows` / `flowSteps` /
  `flowBranches`, `rulii.coverage.exclude.names` / `categories` / `tags`, `rulii.coverage.branches` and
  `rulii.coverage.output` (default `target/rulii-coverage`) are optional. It counts across every test plan of the
  JVM; at each plan's end it writes `coverage.txt` and `coverage.json` and prints the summary, with any minimum not
  met. An unknown `rulii.coverage.*` key is printed and fails `verify()` (a misspelt minimum would check nothing), and settings that cannot be used are printed rather than thrown.
- A JUnit listener cannot fail the build (the launcher logs what a listener throws), so the gate is
  `RuliiCoverage.verify()` in an `@AfterSuite` method of a `@Suite` class (`junit-platform-suite`): it writes the report
  and throws an `AssertionError` listing each shortfall and what is missing, or when no minimum is set. `verify(minimums...)` checks other
  minimums; `verify(report, minimums...)` checks a report from a `RuleCoverage` run by hand, under any framework;
  `report()` gives the run's coverage so far.
- `junit-platform-launcher` is a new optional `provided` dependency: only the listener uses it.
