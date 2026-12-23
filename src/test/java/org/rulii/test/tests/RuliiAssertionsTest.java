/*
 * This software is licensed under the Apache 2 license, quoted below.
 *
 * Copyright (c) 1999-2026, Algorithmx Inc.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.rulii.test.tests;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.rulii.context.RuleContext;
import org.rulii.decisiontable.Decision;
import org.rulii.model.UnrulyException;
import org.rulii.rule.Rule;
import org.rulii.ruleflow.RuleFlow;
import org.rulii.ruleset.RuleSet;
import org.rulii.trace.record.RuleTrace;
import org.rulii.trace.record.TraceRecorder;
import org.rulii.test.Ruler;
import org.rulii.validation.RuleViolations;
import org.rulii.validation.rules.min.MinValidationRule;
import org.rulii.validation.rules.notnull.NotNullValidationRule;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.rulii.model.action.Actions.action;
import static org.rulii.model.condition.Conditions.condition;
import static org.rulii.test.RuliiAssertions.assertThat;
import static org.rulii.validation.rules.Validators.binding;

/**
 * The assertions: each one holding, and each one failing with a message that says what was expected, what
 * happened, and ends with the trace.
 */
class RuliiAssertionsTest {

    private static RuleTrace eligibility(String applicant, int years, String level) {
        return RulerTest.eligibility(applicant, years, level);
    }

    private static String failure(Executable assertion) {
        return assertThrows(AssertionError.class, assertion).getMessage();
    }

    private static void contains(String text, String... parts) {
        for (String part : parts) assertTrue(text.contains(part), "missing [" + part + "] in:\n" + text);
    }

    // Rules

    @Test
    void anAdultGoldCustomerIsFastTracked() {
        RuleTrace trace = eligibility("Ann", 34, "GOLD");

        assertThat(trace).passed("hasName", "adult", "vip");
        assertThat(trace).rule("vip").ranThen().didNotRunOtherwise();
        assertThat(trace).rule("adult").didNotRunThen();
        assertThat(trace).binding("fastTrack").isEqualTo(true);
        assertThat(trace).ruleSet("Eligibility").didNotStop();
        assertThat(trace).didNotThrow().hasNoViolations();
    }

    @Test
    void aMinorStopsTheRuleSetAtAdult() {
        RuleTrace trace = eligibility("Tom", 16, "GOLD");

        assertThat(trace).rule("adult").failed().ranOtherwise();
        assertThat(trace).failed("adult");
        assertThat(trace).ruleSet("Eligibility").stoppedAfter("adult");
        assertThat(trace).didNotRun("vip");
        assertThat(trace).binding("notes").isEqualTo(List.of("too young"));
    }

    @Test
    void noTierSkipsVip() {
        RuleTrace trace = eligibility("Ann", 34, "");

        assertThat(trace).rule("vip").skipped();
        assertThat(trace).skipped("vip");
        assertThat(trace).ran("hasName", "adult", "vip").inOrder();
        assertThat(trace).ran("vip").and().passed("adult");
    }

    @Test
    void aStatusMismatchSaysWhatHappenedAndShowsTheRun() {
        RuleTrace trace = eligibility("Tom", 16, "GOLD");

        String message = failure(() -> assertThat(trace).rule("adult").passed());

        contains(message,
                "Expected rule [adult] to PASS, but it FAILED (condition false, otherwise ran).",
                "Run:",
                "ruleSet Eligibility  (stopped after adult)",
                "1 PASS     hasName",
                "2 FAIL     adult  (otherwise ran)");
    }

    @Test
    void otherRuleFailuresNameTheExpectation() {
        RuleTrace trace = eligibility("Ann", 34, "");

        contains(failure(() -> assertThat(trace).rule("vip").passed()),
                "Expected rule [vip] to PASS, but it was SKIPPED (pre-condition false).");
        contains(failure(() -> assertThat(trace).rule("adult").failed()),
                "Expected rule [adult] to FAIL, but it PASSED (condition true).");
        contains(failure(() -> assertThat(trace).rule("adult").skipped()), "to be SKIPPED");
        contains(failure(() -> assertThat(trace).rule("adult").errored()), "to end in an ERROR");
        contains(failure(() -> assertThat(trace).rule("adult").ranThen()), "to run its then actions");
        contains(failure(() -> assertThat(trace).rule("adult").ranOtherwise()), "to run its otherwise action");
        contains(failure(() -> assertThat(eligibility("Tom", 16, "GOLD")).rule("adult").didNotRunOtherwise()),
                "not to run its otherwise action");
        contains(failure(() -> assertThat(eligibility("Ann", 34, "GOLD")).rule("vip").didNotRunThen()),
                "not to run its then actions");
    }

    @Test
    void aRuleThatNeverRanIsReportedAsSuch() {
        RuleTrace trace = eligibility("Tom", 16, "GOLD");

        contains(failure(() -> assertThat(trace).rule("vip")), "Rule [vip] never ran.", "Run:");
        contains(failure(() -> assertThat(trace).didNotRun("adult")),
                "Expected rule [adult] not to run, but it ran once (FAILED (condition false, otherwise ran)).");
        contains(failure(() -> assertThat(trace).ran("hasName", "vip")), "Rule [vip] never ran.");
    }

    @Test
    void theOrderCheckNamesTheRuleThatCameTooEarly() {
        RuleTrace trace = eligibility("Ann", 34, "GOLD");
        contains(failure(() -> assertThat(trace).ran("vip", "adult").inOrder()),
                "Expected rule [adult] to run after rule [vip], but it ran before it.");
    }

    @Test
    void aRuleThatRanTwiceMustBeNamedByRun() {
        Rule check = Rule.builder().name("check").given(condition((Integer value) -> value > 0)).build();
        RuleSet<?> twice = RuleSet.builder().with("Twice")
                .rule(check)
                .rule(Rule.builder().name("again").given(condition(() -> true))
                        .then(action((RuleContext ruleContext) -> check.run(ruleContext))).build())
                .build();

        RuleTrace trace = Ruler.run(twice, value -> 5);

        contains(failure(() -> assertThat(trace).rule("check")),
                "Rule [check] ran 2 times: name one run with rule(\"check\", n) or check them all with everyRun(\"check\").");
        assertThat(trace).rule("check", 1).passed();
        assertThat(trace).rule("check", 2).passed();
        assertThat(trace).everyRun("check").passed();
        contains(failure(() -> assertThat(trace).rule("check", 3)), "Rule [check] ran 2 times: there is no run 3.");
        contains(failure(() -> assertThat(trace).everyRun("check").failed()), "rule [check] (run 1 of 2) to FAIL");
        contains(failure(() -> assertThat(trace).didNotRun("check")), "but it ran 2 times.");
    }

    @Test
    void errorsMatchTheCauseChain() {
        Rule divide = Rule.builder().name("divide")
                .given(condition((Integer total, Integer count) -> total / count > 10))
                .build();

        RuleTrace trace = Ruler.run(divide, total -> 100, count -> 0);

        assertThat(trace).rule("divide").errored().errored(ArithmeticException.class);
        assertThat(trace).threw(UnrulyException.class).threw(ArithmeticException.class);
        contains(failure(() -> assertThat(trace).rule("divide").errored(IllegalStateException.class)),
                "to end in an error caused by IllegalStateException");
        contains(failure(() -> assertThat(trace).didNotThrow()), "Expected the run not to throw, but it threw");
        contains(failure(() -> assertThat(eligibility("Ann", 34, "GOLD")).threw(IllegalStateException.class)),
                "but it threw nothing.");
        contains(trace.toString(), "ERROR", "divide", "exception: UnrulyException", "<- ArithmeticException");
    }

    // Rule sets and flows

    @Test
    void ruleSetFailures() {
        RuleTrace stopped = eligibility("Tom", 16, "GOLD");
        RuleTrace ranAll = eligibility("Ann", 34, "GOLD");

        contains(failure(() -> assertThat(stopped).ruleSet("Eligibility").stoppedAfter("hasName")),
                "Expected rule set [Eligibility] to stop after rule [hasName], but it stopped after rule [adult].");
        contains(failure(() -> assertThat(ranAll).ruleSet("Eligibility").stoppedAfter("adult")), "but it did not stop.");
        contains(failure(() -> assertThat(stopped).ruleSet("Eligibility").didNotStop()), "not to stop, but it stopped after rule [adult].");
        contains(failure(() -> assertThat(ranAll).ruleSet("Eligibility").skipped()), "has no pre-condition");
        contains(failure(() -> assertThat(ranAll).ruleSet("Missing")), "Rule set [Missing] never ran.");
        contains(failure(() -> assertThat(ranAll).ruleSet("Eligibility").errored(IllegalStateException.class)), "it had none");
    }

    @Test
    void aSkippedRuleSet() {
        RuleSet<?> closed = RuleSet.builder().with("Closed").preCondition(condition(() -> false))
                .rule(Rule.builder().name("never").given(condition(() -> true)).build()).build();
        RuleTrace trace = Ruler.run(closed);

        assertThat(trace).ruleSet("Closed").skipped();
        assertThat(trace).didNotRun("never");
        contains(trace.toString(), "ruleSet Closed  (pre-condition false)");
    }

    @Test
    void flows() {
        RuleFlow<RuleContext> flow = RuleFlow.builder().name("Checkout")
                .run(LoanRules.HAS_NAME)
                .build();
        RuleTrace trace = Ruler.run(flow, name -> "Ann");

        assertThat(trace).ruleFlow("Checkout").didNotExitEarly();
        assertThat(trace).rule("hasName").passed();
        contains(failure(() -> assertThat(trace).ruleFlow("Checkout").exitedEarly()), "to exit early, but it ran to its end.");
        contains(failure(() -> assertThat(trace).ruleFlow("Checkout").handled(IllegalStateException.class)), "but it handled none.");
        contains(failure(() -> assertThat(trace).ruleFlow("Checkout").errored(IllegalStateException.class)), "it had none");
        contains(failure(() -> assertThat(trace).ruleFlow("Other")), "Rule flow [Other] never ran.");
    }

    // Violations, bindings, results

    @Test
    void violations() {
        RuleSet<?> signup = RuleSet.builder().with("Signup")
                .rule(org.rulii.validation.rules.Validators.notNull(binding("email")).build())
                .rule(org.rulii.validation.rules.Validators.min(binding("age"), 18L).build())
                .build();

        RuleTrace trace = Ruler.run(signup, email -> (String) null, age -> 30L, ruleViolations -> new RuleViolations());

        assertThat(trace).hasViolations(1).hasViolation(NotNullValidationRule.ERROR_CODE);
        contains(failure(() -> assertThat(trace).hasViolation(MinValidationRule.ERROR_CODE)),
                "Expected a violation [" + MinValidationRule.ERROR_CODE + "], but there were only ["
                        + NotNullValidationRule.ERROR_CODE + "].");
        contains(failure(() -> assertThat(trace).hasNoViolations()), "Expected 0 violations, but there was 1");
        contains(trace.toString(), "violations:", NotNullValidationRule.ERROR_CODE);
    }

    @Test
    void bindingsAndResults() {
        RuleTrace trace = eligibility("Ann", 34, "GOLD");

        assertThat(trace).binding("age").isEqualTo(34L).isEqualTo(34.0).isNotNull().isInstanceOf(Integer.class);
        assertThat(trace).result().isInstanceOf(org.rulii.ruleset.RuleSetExecutionStatus.class);
        contains(failure(() -> assertThat(trace).binding("age").isEqualTo(35)),
                "Expected binding [age] to be 35 (Integer), but it was 34 (Integer).");
        contains(failure(() -> assertThat(trace).binding("name").isEqualTo("Bob")),
                "Expected binding [name] to be \"Bob\", but it was \"Ann\".");
        contains(failure(() -> assertThat(trace).binding("missing")), "Expected a binding [missing] after the run, but there is none.");
        contains(failure(() -> assertThat(trace).binding("age").isNull()), "to be null");
        contains(failure(() -> assertThat(trace).result().isNull()), "Expected the result to be null, but it was pre = true;");
        contains(failure(() -> assertThat(Ruler.capture(() -> { })).result().isNotNull()), "not to be null");
        contains(failure(() -> assertThat(trace).binding("age").isInstanceOf(String.class)), "to be a java.lang.String");
    }

    @Test
    void aCapturedTraceHasNoBindingsButItsRulesViolations() {
        RuleTrace trace = Ruler.capture(() -> LoanRules.HAS_NAME.run(name -> "Ann"));

        assertThat(trace).rule("hasName").passed();
        contains(failure(() -> assertThat(trace).binding("name")), "A captured trace has no context");
        assertThat(trace).hasNoViolations();     // what its rules added: none
    }

    // Decisions

    @Test
    void aDecisionNamesItsRowByIdOrByRuleName() {
        Decision decision = Ruler.run(LoanRules.RATE, tier -> "GOLD", amount -> new BigDecimal("250000")).getResult();

        assertThat(decision).matched().matchedRow("gold").matchedRow("Rate_gold").output("rate", 3.9)
                .output("rate", new BigDecimal("3.90"));
        contains(failure(() -> assertThat(decision).matchedRow("big")),
                "Expected table [Rate] to match row [big], but it matched [row gold].", "Decision:");
        contains(failure(() -> assertThat(decision).output("rate", 4.5)),
                "Expected output [rate] to be 4.5 (Double), but it was 3.9 (BigDecimal) (row gold).");
        contains(failure(() -> assertThat(decision).output("fee", 1)), "has no output [fee]; its outputs are [rate].");
        contains(failure(() -> assertThat(decision).noMatch()), "to match no row, but it matched [row gold].");
        contains(failure(() -> assertThat(decision).usedDefaults()), "to use its defaults, but it matched [row gold].");
    }

    @Test
    void rowsWithoutIdsAreNamedByNumber() {
        Decision decision = Ruler.run(LoanRules.FLAGS, amount -> new BigDecimal("5000")).getResult();
        assertThat(decision).matchedRow("row1").matchedRow("Flags_row1").output("flag", "review");
    }

    @Test
    void noMatchAndDefaults() {
        Decision none = Ruler.run(LoanRules.RATE, tier -> "BRONZE", amount -> new BigDecimal("10")).getResult();
        Decision defaults = Ruler.run(LoanRules.RATE_WITH_DEFAULT, tier -> "BRONZE").getResult();

        assertThat(none).noMatch();
        assertThat(defaults).noMatch().usedDefaults().output("rate", 6);
        contains(failure(() -> assertThat(none).matched()), "to match a row, but no row matched.");
        contains(failure(() -> assertThat(defaults).matched()), "no row matched and the defaults were used.");
        contains(failure(() -> assertThat(none).usedDefaults()), "it has no defaults and no row matched.");
        contains(failure(() -> assertThat(none).output("rate", 1)), "matched no row and has no defaults.");
        contains(failure(() -> assertThat(defaults).matchedRow("gold")), "to match a row");
    }

    @Test
    void collectMatchesSeveralRows() {
        Decision decision = Ruler.run(LoanRules.FLAGS, amount -> new BigDecimal("250000")).getResult();

        assertThat(decision).matchedRows("row1", "row2");
        contains(failure(() -> assertThat(decision).matchedRows("row2", "row1")),
                "to match rows [row2, row1], but it matched [row 1, row 2].");
        contains(failure(() -> assertThat(decision).matchedRow("row1")), "alone, but it matched 2 rows");
        contains(failure(() -> assertThat(decision).output("flag", "review")), "matched 2 rows: read the output");
    }

    @Test
    void theExampleFromTheDesign() {
        RuleTrace trace = Ruler.run(LoanRules.ELIGIBILITY, name -> "Tom", age -> 16, tier -> "GOLD",
                notes -> new ArrayList<String>(), fastTrack -> false);
        assertThat(trace).rule("adult").failed().ranOtherwise();
        assertThat(trace).ruleSet("Eligibility").stoppedAfter("adult");
    }

    // What an assertion cannot judge

    @Test
    void anAssertionOnRulesNamesAtLeastOne() {
        RuleTrace trace = eligibility("Ann", 34, "GOLD");
        List<Executable> empty = List.of(() -> assertThat(trace).passed(), () -> assertThat(trace).failed(),
                () -> assertThat(trace).skipped(), () -> assertThat(trace).ran(), () -> assertThat(trace).didNotRun());
        for (Executable assertion : empty) {
            assertEquals("At least one rule name must be provided.",
                    assertThrows(IllegalArgumentException.class, assertion).getMessage());
        }
    }

    @Test
    void aTraceCutShortIsRefused() {
        List<Rule> rules = new ArrayList<>();
        for (int i = 0; i < 6_000; i++) rules.add(Rule.builder().name("r" + i).given(condition(() -> true)).build());
        RuleSet<?> big = RuleSet.builder().with("big").rules(rules).build();

        RuleTrace trace = Ruler.run(big, RuleContext.builder().build());
        assertTrue(trace.isTruncated(), "6,000 rules pass the default 10,000 nodes");
        contains(failure(() -> assertThat(trace)), "The trace was cut short", "maxNodes(...)");

        RuleTrace whole = TraceRecorder.builder().standard().references(true).maxNodes(100_000).build()
                .run(big, RuleContext.builder().build());
        assertThat(whole).passed("r0", "r5999");
    }

    @Test
    void aCircularCauseIsSearchedOnce() {
        RuntimeException a = new RuntimeException("a");
        a.initCause(new RuntimeException("b", a));
        RuleTrace trace = Ruler.run(Rule.builder().name("circular").given(condition(() -> { throw a; })).build());

        assertThat(trace).rule("circular").errored(RuntimeException.class);
        String message = assertTimeoutPreemptively(Duration.ofSeconds(5),
                () -> failure(() -> assertThat(trace).rule("circular").errored(IllegalStateException.class)));
        contains(message, "rule [circular]", "IllegalStateException");
    }
}
