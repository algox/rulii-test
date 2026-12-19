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
import org.rulii.rule.Rule;
import org.rulii.ruleflow.RuleFlow;
import org.rulii.ruleset.RuleSet;
import org.rulii.trace.record.RuleFlowRun;
import org.rulii.trace.record.RuleSetRun;
import org.rulii.trace.record.RuleTrace;
import org.rulii.test.Ruler;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.rulii.model.action.Actions.action;
import static org.rulii.model.condition.Conditions.condition;
import static org.rulii.model.function.Functions.function;
import static org.rulii.test.RuliiAssertions.assertThat;

/**
 * Pre-conditions, initializers, finalizers and result extractors of rules, rule sets and rule flows.
 */
class HookTraceTest {

    private static final Rule PASSING = Rule.builder().name("passing").given(condition(() -> true)).build();

    private static String failure(Executable assertion) {
        return assertThrows(AssertionError.class, assertion).getMessage();
    }

    private static void contains(String text, String... parts) {
        for (String part : parts) assertTrue(text.contains(part), "missing [" + part + "] in:\n" + text);
    }

    private static RuleSet<?> hooked(boolean open, boolean initializerThrows) {
        return RuleSet.builder().with("Hooked")
                .preCondition(condition(() -> open))
                .initializer(action(() -> {
                    if (initializerThrows) throw new IllegalStateException("initializer broke");
                }))
                .rule(PASSING)
                .finalizer(action(() -> { }))
                .resultExtractor(function(() -> "done"))
                .build();
    }

    // Rules

    @Test
    void aRulesPreCondition() {
        RuleTrace passed = RulerTest.eligibility("Ann", 34, "GOLD");
        RuleTrace failed = RulerTest.eligibility("Ann", 34, "");

        assertThat(passed).rule("vip").checkedPreCondition().passedPreCondition();
        assertThat(failed).rule("vip").checkedPreCondition().failedPreCondition();
        assertThat(passed).rule("adult").didNotCheckPreCondition();

        contains(failure(() -> assertThat(passed).rule("adult").checkedPreCondition()),
                "Expected rule [adult] to check its pre-condition, but it PASSED (condition true).");
        contains(failure(() -> assertThat(failed).rule("vip").passedPreCondition()),
                "Expected rule [vip] to pass its pre-condition, but it was SKIPPED (pre-condition false).");
        contains(failure(() -> assertThat(passed).rule("vip").failedPreCondition()),
                "to fail its pre-condition, but it PASSED (pre-condition true, condition true, then ran).");
        contains(failure(() -> assertThat(passed).rule("vip").didNotCheckPreCondition()), "not to check a pre-condition");
    }

    // Rule sets

    @Test
    void aRuleSetThatRanEveryHook() {
        RuleTrace trace = Ruler.run(hooked(true, false));

        assertThat(trace).ruleSet("Hooked").passedPreCondition().ranInitializer().ranFinalizer().extractedResult();
        assertThat(trace).result().isEqualTo("done");
        contains(trace.toString(), "ruleSet Hooked  (initializer ran, finalizer ran)");
        contains(failure(() -> assertThat(trace).ruleSet("Hooked").didNotRunInitializer()), "not to run its initializer, but it did.");
        contains(failure(() -> assertThat(trace).ruleSet("Hooked").didNotRunFinalizer()), "not to run its finalizer, but it did.");
    }

    @Test
    void aSkippedRuleSetRunsNoInitializer() {
        RuleTrace trace = Ruler.run(hooked(false, false));

        assertThat(trace).ruleSet("Hooked").skipped().didNotRunInitializer();
        contains(failure(() -> assertThat(trace).ruleSet("Hooked").passedPreCondition()), "to pass its pre-condition, but it failed it.");
        contains(failure(() -> assertThat(trace).ruleSet("Hooked").ranInitializer()),
                "Expected rule set [Hooked] to run its initializer, but it did not finish (the run ended before it or in it).");
    }

    @Test
    void aThrowingInitializerIsAnErrorNotARun() {
        RuleTrace trace = Ruler.run(hooked(true, true));

        assertThat(trace).ruleSet("Hooked").didNotRunInitializer().errored(IllegalStateException.class);
        RuleSetRun run = trace.getRuleSetRuns("Hooked").get(0);
        assertFalse(run.isInitializerRun());
    }

    @Test
    void aRuleSetWithoutHooksSaysItHasNone() {
        RuleTrace trace = Ruler.run(RuleSet.builder().with("Bare").rule(PASSING).build());

        assertThat(trace).ruleSet("Bare").didNotRunInitializer().didNotRunFinalizer();
        contains(failure(() -> assertThat(trace).ruleSet("Bare").ranInitializer()), "to run its initializer, but it has none.");
        contains(failure(() -> assertThat(trace).ruleSet("Bare").ranFinalizer()), "to run its finalizer, but it has none.");
        contains(failure(() -> assertThat(trace).ruleSet("Bare").passedPreCondition()), "but it has no pre-condition.");
    }

    @Test
    void aDecisionTableExtractsItsDecision() {
        RuleTrace trace = Ruler.run(LoanRules.RATE, tier -> "GOLD", amount -> new java.math.BigDecimal("1"));
        assertThat(trace).ruleSet("Rate").extractedResult();
    }

    // Rule flows

    @Test
    void aFlowWithAFinalizerAndAResult() {
        RuleFlow<?> flow = RuleFlow.builder().name("Wrapped")
                .run(PASSING)
                .finalizer(action(() -> { }))
                .returning(function(() -> "wrapped"))
                .build();

        RuleTrace trace = Ruler.run(flow);

        assertThat(trace).ruleFlow("Wrapped").ranFinalizer().extractedResult().ranCommands(1);
        assertThat(trace).result().isEqualTo("wrapped");
        RuleFlowRun run = trace.getRuleFlowRuns("Wrapped").get(0);
        assertTrue(run.isFinalizerRun());
        contains(trace.toString(), "ruleFlow Wrapped  (finalizer ran)");
        contains(failure(() -> assertThat(trace).ruleFlow("Wrapped").didNotRunFinalizer()), "not to run its finalizer, but it did.");
        contains(failure(() -> assertThat(trace).ruleFlow("Wrapped").ranCommands(2)),
                "Expected rule flow [Wrapped] to complete 2 commands, but it completed 1.");
    }

    @Test
    void aFlowWithoutHooks() {
        RuleFlow<RuleContext> flow = RuleFlow.builder().name("Plain").run(PASSING).build();

        RuleTrace trace = Ruler.run(flow);

        assertThat(trace).ruleFlow("Plain").didNotRunFinalizer().ranCommands(1);
        contains(failure(() -> assertThat(trace).ruleFlow("Plain").ranFinalizer()), "to run its finalizer, but it has none.");
        contains(failure(() -> assertThat(trace).ruleFlow("Plain").extractedResult()), "to extract its result, but it has none.");
    }
}
