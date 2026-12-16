# Change log

## [2.4.0] (unreleased)

First release. Requires rulii 2.4.0.

#### Run traces
- `Ruler.run(runnable, bindings...)` runs a rule, rule set, decision table or rule flow and returns a `RuleTrace`: a
  tree of `RuleRun`s (status, pre-condition and condition results, whether then or otherwise ran, exception,
  position, duration), `RuleSetRun`s (pre-condition, initializer, the rule a stop condition stopped after, finalizer, result extractor, exception) and
  `RuleFlowRun`s (commands, early exit, handled exceptions, finalizer, result extractor), with the run's result, the exception it ended with and
  the violations it reported. It never throws: the exception is in the trace. When nothing is bound as
  `ruleViolations`, a `RuleViolations` is bound first so violations can be read afterwards.
- `Ruler.capture(work)` records the rules that run on the calling thread while the work runs, including rules run
  by application code (`rule.run(bindings)` inside a service). Other threads are not recorded.
- `Ruler.attach(context)` ... `stop()` records everything run with a context, its forks included.
- `Ruler.with(options)` sets up a `ConfiguredRuler` once (rulii 2.4's `RuleContextOptions.builder()`: locale, message
  bundles, registry ...) for many runs, each with a fresh context; `clock("2026-12-16T09:00:00Z")` or
  `clock("2026-12-16T09:00", "Europe/London")` fixes the time (the zone decides what day a rule sees);
  `context(bindings...)` gives a context made from the options, for application code.
- `RuleTrace.toString()` prints the tree, one line per rule, rule set and flow; work run on another thread is marked
  with the thread's name.

#### Assertions
- `RuliiAssertions.assertThat(trace)`: `rule(name)` (`passed`, `failed`, `skipped`, `errored(type)`, `ranThen`,
  `ranOtherwise`, `checkedPreCondition`, `passedPreCondition`, `failedPreCondition`, `didNotCheckPreCondition` ...), `rule(name, n)` and `everyRun(name)` for a rule that ran several times, `passed/failed/
  skipped(names...)`, `ran(names...).inOrder()`, `didNotRun(names...)`, `ruleSet(name)` (`stoppedAfter`,
  `notStopped`, `skipped`, `passedPreCondition`, `ranInitializer`, `ranFinalizer`, `extractedResult` and their
  negatives, `errored`), `ruleFlow(name)` (`exitedEarly`, `handled`, `ranFinalizer`, `extractedResult`,
  `ranCommands(n)`, `errored`), `hasViolation(code)`,
  `violation(code)` (`fromRule`, `hasSeverity`, `hasMessage`, `messageContains`,
  `hasParam`) and `violation(code, n)` when a code was reported more than once, `hasViolations(n)`, `hasNoViolations()`, `binding(name)`, `result()`, `threw(type)`, `didNotThrow()`.
- `RuliiAssertions.assertThat(decision)`: `matched`, `noMatch`, `usedDefaults`, `matchedRow(row)`,
  `matchedRows(rows...)`, `output(name, value)`. A row is named by its id (`gold`), its rule's name (`Rate_gold`), or
  `row3` when it has no id.
- Plain `AssertionError`s, so the assertions work with any test framework. Every message says what was expected and
  what happened, then shows the run. Numbers compare by value whatever their types (`output("rate", 3.9)` holds for
  a `BigDecimal` of `3.90`); exception types match the exception or any of its causes.
