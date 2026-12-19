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
import org.rulii.context.RuleContext;
import org.rulii.rule.Rule;
import org.rulii.ruleflow.RuleFlow;
import org.rulii.ruleset.RuleSet;
import org.rulii.trace.record.RuleFlowRun;
import org.rulii.trace.record.RuleRun;
import org.rulii.trace.record.RuleSetRun;
import org.rulii.trace.record.RuleTrace;
import org.rulii.test.Ruler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.rulii.model.condition.Conditions.condition;
import static org.rulii.test.RuliiAssertions.assertThat;

/**
 * Flows that exit early, handle exceptions or fail; rule sets that fail; async rule steps.
 */
class FlowAndErrorTraceTest {

    private static final Rule DIVIDE = Rule.builder().name("divide")
            .given(condition((Integer total, Integer count) -> total / count > 10))
            .build();

    private static String failure(org.junit.jupiter.api.function.Executable assertion) {
        return assertThrows(AssertionError.class, assertion).getMessage();
    }

    @Test
    void aFlowThatExitsEarly() {
        RuleFlow<RuleContext> flow = RuleFlow.builder().name("Quick")
                .run(LoanRules.HAS_NAME)
                .when(condition((String name) -> name.equals("Ann")), then -> then.exit())
                .run(LoanRules.ADULT)
                .build();

        RuleTrace trace = Ruler.run(flow, name -> "Ann", age -> 30);

        assertThat(trace).ruleFlow("Quick").exitedEarly();
        assertThat(trace).rule("hasName").passed();
        assertThat(trace).didNotRun("adult");
        RuleFlowRun run = trace.getRuleFlowRuns("Quick").get(0);
        assertTrue(run.isEarlyExit());
        assertNotNull(run.getEarlyExitResult());
        assertTrue(trace.toString().contains("ruleFlow Quick  (exited early)"), trace.toString());
        assertTrue(failure(() -> assertThat(trace).ruleFlow("Quick").didNotExitEarly()).contains("not to exit early, but it did."));
    }

    @Test
    void aFlowThatHandlesAnException() {
        RuleFlow<RuleContext> flow = RuleFlow.builder().name("Careful")
                .run(DIVIDE, spec -> spec.onException(Exception.class, handler -> { }))
                .build();

        RuleTrace trace = Ruler.run(flow, total -> 100, count -> 0);

        assertThat(trace).didNotThrow();
        assertThat(trace).ruleFlow("Careful").handled(ArithmeticException.class);
        assertThat(trace).rule("divide").errored(ArithmeticException.class);
        assertEquals(1, trace.getRuleFlowRuns("Careful").get(0).getHandledExceptions().size());
        assertTrue(trace.toString().contains("handled 1 exception"), trace.toString());
        assertTrue(failure(() -> assertThat(trace).ruleFlow("Careful").handled(IllegalStateException.class))
                .contains("but it handled ["));
    }

    @Test
    void aFlowThatFails() {
        RuleFlow<RuleContext> flow = RuleFlow.builder().name("Careless").run(DIVIDE).build();

        RuleTrace trace = Ruler.run(flow, total -> 100, count -> 0);

        assertThat(trace).threw(ArithmeticException.class);
        assertThat(trace).ruleFlow("Careless").errored(ArithmeticException.class);
        assertNotNull(trace.getRuleFlowRuns("Careless").get(0).getException());
        assertTrue(trace.toString().contains("ruleFlow Careless  (error: "), trace.toString());
        assertTrue(failure(() -> assertThat(trace).ruleFlow("Careless").errored(IllegalStateException.class))
                .contains("but it ended with"));
    }

    @Test
    void aRuleSetThatFails() {
        RuleSet<?> ruleSet = RuleSet.builder().with("Fragile").rule(DIVIDE).build();

        RuleTrace trace = Ruler.run(ruleSet, total -> 100, count -> 0);

        assertThat(trace).ruleSet("Fragile").errored(ArithmeticException.class);
        RuleSetRun run = trace.getRuleSetRuns("Fragile").get(0);
        assertNotNull(run.getException());
        assertTrue(trace.toString().contains("ruleSet Fragile  (error: "), trace.toString());
        assertTrue(failure(() -> assertThat(trace).ruleSet("Fragile").errored(IllegalStateException.class))
                .contains("but it ended with"));
    }

    @Test
    void anAsyncRuleStepSitsInsideTheFlow() {
        RuleFlow<RuleContext> flow = RuleFlow.builder().name("Parallel")
                .asyncRun(LoanRules.HAS_NAME, spec -> spec.as("f"))
                .await("f")
                .build();

        RuleTrace trace = Ruler.run(flow, name -> "Ann");

        RuleFlowRun flowRun = assertInstanceOf(RuleFlowRun.class, trace.getEntries().get(0));
        RuleRun rule = trace.getRuleRuns("hasName").get(0);
        assertSame(flowRun, rule.getParent());
        assertThat(trace).rule("hasName").passed();
    }

    @Test
    void asyncRunsOfARuleSetOutsideAFlowAreTopLevel() throws Exception {
        RuleContext context = RuleContext.builder().build(name -> "Ann");
        Ruler ruler = Ruler.attach(context);
        RuleSet<?> ruleSet = RuleSet.builder().with("Background").rule(LoanRules.HAS_NAME).build();
        ruleSet.runAsync(context).get();
        RuleTrace trace = ruler.stop();

        assertEquals(1, trace.getEntries().size(), trace.toString());
        assertThat(trace).rule("hasName").passed();
    }
}
