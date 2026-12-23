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
import org.rulii.bind.Bindings;
import org.rulii.context.RuleContext;
import org.rulii.decisiontable.Decision;
import org.rulii.model.UnrulyException;
import org.rulii.rule.Rule;
import org.rulii.rule.RuleExecutionStatus;
import org.rulii.ruleflow.RuleFlow;
import org.rulii.ruleset.RuleSet;
import org.rulii.trace.record.Call;
import org.rulii.trace.record.CallKind;
import org.rulii.trace.record.RuleFlowRun;
import org.rulii.trace.record.RuleRun;
import org.rulii.trace.record.RuleSetRun;
import org.rulii.trace.record.RuleTrace;
import org.rulii.test.Ruler;
import org.rulii.trace.record.TraceEntry;
import org.rulii.validation.RuleViolation;
import org.rulii.validation.RuleViolations;
import org.rulii.validation.ValidationException;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.rulii.model.action.Actions.action;
import static org.rulii.model.condition.Conditions.condition;

/**
 * What {@link Ruler} records: the trace's tree, statuses, results, exceptions and violations.
 */
class RulerTest {

    static RuleTrace eligibility(String applicant, int years, String level) {
        return Ruler.run(LoanRules.ELIGIBILITY, name -> applicant, age -> years, tier -> level,
                notes -> new ArrayList<String>(), fastTrack -> false);
    }

    @Test
    void aRuleSetRunIsATreeOfItsRules() {
        RuleTrace trace = eligibility("Ann", 34, "GOLD");

        assertEquals(1, trace.getEntries().size());
        RuleSetRun ruleSet = assertInstanceOf(RuleSetRun.class, trace.getEntries().get(0));
        assertEquals("Eligibility", ruleSet.getName());
        assertEquals(List.of("hasName", "adult", "vip"), ruleSet.getRuleRuns().stream().map(TraceEntry::getName).toList());
        assertFalse(ruleSet.isStopped());
        assertTrue(ruleSet.isFinished());
        assertNotNull(ruleSet.getDuration());
        assertNotNull(ruleSet.getStatus());

        RuleRun vip = trace.getRuleRuns("vip").get(0);
        assertEquals(RuleExecutionStatus.PASS, vip.getStatus());
        assertEquals(Boolean.TRUE, vip.getPreCondition());
        assertEquals(Boolean.TRUE, vip.getCondition());
        assertTrue(vip.isThenRun());
        assertFalse(vip.isOtherwiseRun());
        assertEquals(3, vip.getPosition());
        assertSame(ruleSet, vip.getParent());
        assertSame(LoanRules.VIP, vip.getRule());
        assertNull(trace.getException());
    }

    @Test
    void aStopConditionIsRecordedWithTheRuleItStoppedAfter() {
        RuleTrace trace = eligibility("Tom", 16, "GOLD");

        RuleSetRun ruleSet = trace.getRuleSetRuns("Eligibility").get(0);
        assertTrue(ruleSet.isStopped());
        assertEquals("adult", ruleSet.getStoppedAfter().getName());
        assertNotNull(ruleSet.getStopCondition());

        RuleRun adult = trace.getRuleRuns("adult").get(0);
        assertEquals(RuleExecutionStatus.FAIL, adult.getStatus());
        assertEquals(Boolean.FALSE, adult.getCondition());
        assertTrue(adult.isOtherwiseRun());
        assertTrue(trace.getRuleRuns("vip").isEmpty());
    }

    @Test
    void aSkippedRuleHasAFalsePreCondition() {
        RuleRun vip = eligibility("Ann", 34, "").getRuleRuns("vip").get(0);
        assertEquals(RuleExecutionStatus.SKIPPED, vip.getStatus());
        assertEquals(Boolean.FALSE, vip.getPreCondition());
        assertNull(vip.getCondition());
    }

    @Test
    void theResultIsWhatTheRunReturned() {
        RuleTrace trace = Ruler.run(LoanRules.RATE, tier -> "GOLD", amount -> new java.math.BigDecimal("250000"));
        Decision decision = trace.getResult();
        assertEquals("gold", decision.getMatch().getRowId());
        assertEquals(List.of("Rate_gold"), trace.getRuleRuns().stream()
                .filter(run -> run.getStatus() == RuleExecutionStatus.PASS).map(TraceEntry::getName).toList());
    }

    @Test
    void anExceptionGoesIntoTheTraceNotOutOfRun() {
        Rule divide = Rule.builder().name("divide")
                .given(condition((Integer total, Integer count) -> total / count > 10))
                .build();

        RuleTrace trace = Ruler.run(divide, total -> 100, count -> 0);

        assertInstanceOf(UnrulyException.class, trace.getException());
        assertNull(trace.getResult());
        RuleRun run = trace.getRuleRuns("divide").get(0);
        assertEquals(RuleExecutionStatus.ERROR, run.getStatus());
        assertNotNull(run.getException());
    }

    @Test
    void violationsAreCollected() {
        RuleSet<?> signup = RuleSet.builder().with("Signup")
                .rule(org.rulii.validation.rules.Validators.notNull(org.rulii.validation.rules.Validators.binding("email")).build())
                .rule(org.rulii.validation.rules.Validators.min(org.rulii.validation.rules.Validators.binding("age"), 18L).build())
                .build();

        RuleTrace trace = Ruler.run(signup, email -> (String) null, age -> 12L, ruleViolations -> new RuleViolations());

        List<RuleViolation> violations = trace.getViolations();
        assertEquals(2, violations.size());
    }

    @Test
    void aMissingRuleViolationsBindingIsTheErrorTheApplicationGets() {
        Rule rule = org.rulii.validation.rules.Validators.notNull(org.rulii.validation.rules.Validators.binding("email")).build();
        Bindings bindings = Bindings.builder().standard();
        bindings.bind("email", String.class);

        Exception outside = assertThrows(UnrulyException.class, () -> rule.run(bindings));
        RuleTrace trace = Ruler.run(rule, bindings);

        assertEquals(outside.getMessage(), trace.getException().getMessage());
        assertTrue(trace.getException().getCause().getMessage().contains("RuleViolations not defined"), trace.toString());
        assertEquals(1, bindings.size(), "nothing is added to the caller's bindings");
    }

    @Test
    void aValidatingRuleSetNeedsNoRuleViolationsBinding() {
        RuleSet<?> signup = RuleSet.builder().with("Signup3")
                .rule(org.rulii.validation.rules.Validators.notNull(org.rulii.validation.rules.Validators.binding("email")).build())
                .validating()
                .build();
        Bindings bindings = Bindings.builder().standard();
        bindings.bind("email", String.class);

        for (int run = 1; run <= 2; run++) {
            RuleTrace trace = Ruler.run(signup, bindings);
            assertInstanceOf(ValidationException.class, trace.getException());
            assertEquals(1, trace.getViolations().size(), "only its own, run " + run);
        }
        assertEquals(1, bindings.size(), "nothing is added to the caller's bindings");
    }

    @Test
    void anOwnRuleViolationsBindingIsKept() {
        RuleViolations mine = new RuleViolations();
        Bindings bindings = Bindings.builder().standard();
        bindings.bind("ruleViolations", mine);
        bindings.bind("email", String.class);

        RuleSet<?> signup = RuleSet.builder().with("Signup2")
                .rule(org.rulii.validation.rules.Validators.notNull(org.rulii.validation.rules.Validators.binding("email")).build())
                .build();
        RuleTrace trace = Ruler.run(signup, bindings);

        assertSame(mine, trace.getBindings().getValue("ruleViolations"), "the own binding is the one used");
        assertEquals(mine.getViolations(), trace.getViolations());
        assertEquals(1, mine.size());
    }

    @Test
    void nestedRuleSetsSitInsideTheRuleThatRanThem() {
        RuleSet<?> inner = RuleSet.builder().with("Inner").rule(Rule.builder().name("innerRule")
                .given(condition(() -> true)).build()).build();
        RuleSet<?> outer = RuleSet.builder().with("Outer")
                .rule(Rule.builder().name("runsInner").given(condition(() -> true))
                        .then(action((RuleContext ruleContext) -> inner.run(ruleContext))).build())
                .build();

        RuleTrace trace = Ruler.run(outer);

        RuleRun runsInner = trace.getRuleRuns("runsInner").get(0);
        RuleSetRun innerRun = trace.getRuleSetRuns("Inner").get(0);
        Call action = assertInstanceOf(Call.class, innerRun.getParent(), "under the action that ran it");
        assertEquals(CallKind.ACTION, action.getKind());
        assertSame(runsInner, action.getParent());
        assertEquals(List.of("runsInner", "innerRule"), trace.getRuleRuns().stream().map(TraceEntry::getName).toList());
    }

    @Test
    void anAsyncFlowStepSitsInsideTheFlow() {
        RuleSet<?> ruleSet = RuleSet.builder().with("AsyncSet")
                .rule(Rule.builder().name("asyncRule").given(condition(() -> true)).build()).build();
        RuleFlow<RuleContext> flow = RuleFlow.builder().name("Checkout")
                .asyncRun(ruleSet, spec -> spec.as("f"))
                .await("f")
                .build();

        RuleTrace trace = Ruler.run(flow);

        RuleFlowRun flowRun = assertInstanceOf(RuleFlowRun.class, trace.getEntries().get(0));
        assertEquals(1, trace.getEntries().size());
        RuleSetRun setRun = trace.getRuleSetRuns("AsyncSet").get(0);
        assertSame(flowRun, setRun.getParent());
        assertTrue(trace.toString().contains("["), "the async part is marked with its thread:\n" + trace);
        assertFalse(flowRun.getCommands().isEmpty());
    }

    @Test
    void attachRecordsUntilStop() {
        RuleContext context = RuleContext.builder().build(name -> "Ann");
        Ruler ruler = Ruler.attach(context);
        LoanRules.HAS_NAME.run(context);
        LoanRules.HAS_NAME.run(RuleContext.builder().build(name -> "Bob"));
        RuleTrace trace = ruler.stop();

        assertEquals(1, trace.getRuleRuns("hasName").size(), "only runs with this context: " + trace);
        assertThrows(IllegalStateException.class, ruler::stop);
        assertSame(context.getBindings(), trace.getBindings());
    }

    @Test
    void aRulerLeftByAnExceptionStopsRecording() {
        RuleContext context = RuleContext.builder().build(name -> "Ann");

        assertThrows(UnsupportedOperationException.class, () -> {
            try (Ruler ruler = Ruler.attach(context)) {
                assertTrue(context.getContextTracer().hasCallListeners());
                throw new UnsupportedOperationException("the test itself");
            }
        });
        assertFalse(context.getContextTracer().hasCallListeners());

        try (Ruler ruler = Ruler.attach(context)) {
            LoanRules.HAS_NAME.run(context);
            assertEquals(1, ruler.stop().getRuleRuns("hasName").size());
        }
    }

    @Test
    void captureRecordsRulesRunInsideTheCodeOnThisThreadOnly() throws Exception {
        CountDownLatch otherStarted = new CountDownLatch(1);
        CountDownLatch captureDone = new CountDownLatch(1);
        ExecutorService other = Executors.newSingleThreadExecutor();
        try {
            Future<?> elsewhere = other.submit(() -> {
                otherStarted.countDown();
                while (captureDone.getCount() > 0) LoanRules.HAS_NAME.run(name -> "Other");
                return null;
            });
            otherStarted.await(5, TimeUnit.SECONDS);

            RuleTrace trace = Ruler.capture(() -> new LoanService().apply("Tom", 16));
            captureDone.countDown();
            elsewhere.get(5, TimeUnit.SECONDS);

            assertEquals(1, trace.getRuleSetRuns("Eligibility").size(), trace.toString());
            assertEquals(1, trace.getRuleRuns("hasName").size(), "the other thread's runs are not captured");
            assertNull(trace.getBindings());
            assertNull(trace.getViolations());
        } finally {
            other.shutdownNow();
        }
    }

    @Test
    void captureKeepsTheExceptionOfTheWork() {
        RuleTrace trace = Ruler.capture(() -> {
            throw new IllegalStateException("boom");
        });
        assertInstanceOf(IllegalStateException.class, trace.getException());
        assertTrue(trace.getEntries().isEmpty());
        assertTrue(trace.toString().contains("(nothing ran)"));
    }

    /** Application code that runs rules itself. */
    static final class LoanService {
        Object apply(String applicant, int years) {
            return LoanRules.ELIGIBILITY.run(name -> applicant, age -> years, tier -> "", notes -> new ArrayList<String>(),
                    fastTrack -> false);
        }
    }
}
