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
package org.rulii.test.assertion;

import org.rulii.bind.Bindings;
import org.rulii.lib.spring.util.Assert;
import org.rulii.trace.record.RuleFlowRun;
import org.rulii.trace.record.RuleRun;
import org.rulii.trace.record.RuleSetRun;
import org.rulii.trace.record.RuleTrace;
import org.rulii.trace.record.TraceEntry;
import org.rulii.validation.RuleViolation;

import java.util.Arrays;
import java.util.List;

/**
 * Assertions on a {@link RuleTrace}. Every failure message ends with the trace.
 *
 * <p>A rule is named by its name. When a rule ran more than once (in a loop, or in two rule sets),
 * {@link #rule(String)} fails and says so: pick a run with {@link #rule(String, int)}, or assert on all of them
 * with {@link #everyRun(String)}.
 *
 * <p>A trace cut short by the recorder's limits ({@link RuleTrace#isTruncated()}) is refused: an assertion on it
 * could pass or fail on what it left out.
 *
 * @author Max Arulananthan
 * @since 2.4
 */
public final class RuleTraceAssert {

    private final RuleTrace trace;

    /**
     * Use {@link org.rulii.test.RuliiAssertions#assertThat(RuleTrace)}.
     *
     * @param trace the trace; must not be null.
     * @throws AssertionError when the trace was cut short ({@link RuleTrace#isTruncated()}): what it left out could
     *                        make an assertion pass or fail wrongly.
     */
    public RuleTraceAssert(RuleTrace trace) {
        super();
        Assert.notNull(trace, "trace cannot be null.");
        if (trace.isTruncated()) {
            throw new AssertionError("The trace was cut short (a limit on its nodes or depth was reached), so "
                    + "assertions on it could pass or fail on what is missing. Record it whole: "
                    + "TraceRecorder.builder().references(true).maxNodes(...).maxDepth(...).build(), then assertThat(trace).");
        }
        this.trace = trace;
    }

    /**
     * Assertions on the one run of a rule. Fails when the rule never ran, or ran more than once.
     *
     * @param ruleName the rule's name.
     * @return assertions on its run.
     */
    public RuleRunAssert rule(String ruleName) {
        List<RuleRun> runs = runsOf(ruleName);
        if (runs.size() > 1) {
            fail("Rule [" + ruleName + "] ran " + runs.size() + " times: name one run with rule(\"" + ruleName
                    + "\", n) or check them all with everyRun(\"" + ruleName + "\").");
        }
        return new RuleRunAssert("rule [" + ruleName + "]", runs, trace);
    }

    /**
     * Assertions on one run of a rule that ran several times.
     *
     * @param ruleName the rule's name.
     * @param run      which run, counting from 1 in the order they started.
     * @return assertions on that run.
     */
    public RuleRunAssert rule(String ruleName, int run) {
        List<RuleRun> runs = runsOf(ruleName);
        if (run < 1 || run > runs.size()) {
            fail("Rule [" + ruleName + "] ran " + runs.size() + (runs.size() == 1 ? " time" : " times")
                    + ": there is no run " + run + ".");
        }
        return new RuleRunAssert("rule [" + ruleName + "] (run " + run + ")", List.of(runs.get(run - 1)), trace);
    }

    /**
     * Assertions that must hold for every run of a rule. Fails when the rule never ran.
     *
     * @param ruleName the rule's name.
     * @return assertions on all its runs.
     */
    public RuleRunAssert everyRun(String ruleName) {
        return new RuleRunAssert("rule [" + ruleName + "]", runsOf(ruleName), trace);
    }

    /**
     * Asserts each of the rules ran once and passed.
     *
     * @param ruleNames the rules' names; at least one.
     * @return this.
     */
    public RuleTraceAssert passed(String... ruleNames) {
        Assert.isTrue(ruleNames.length > 0, "At least one rule name must be provided.");
        for (String name : ruleNames) rule(name).passed();
        return this;
    }

    /**
     * Asserts each of the rules ran once and failed.
     *
     * @param ruleNames the rules' names; at least one.
     * @return this.
     */
    public RuleTraceAssert failed(String... ruleNames) {
        Assert.isTrue(ruleNames.length > 0, "At least one rule name must be provided.");
        for (String name : ruleNames) rule(name).failed();
        return this;
    }

    /**
     * Asserts each of the rules ran once and was skipped.
     *
     * @param ruleNames the rules' names; at least one.
     * @return this.
     */
    public RuleTraceAssert skipped(String... ruleNames) {
        Assert.isTrue(ruleNames.length > 0, "At least one rule name must be provided.");
        for (String name : ruleNames) rule(name).skipped();
        return this;
    }

    /**
     * Asserts each of the rules ran at least once. Follow with {@link RunOrderAssert#inOrder()} to check the order.
     *
     * @param ruleNames the rules' names; at least one.
     * @return assertions on their order.
     */
    public RunOrderAssert ran(String... ruleNames) {
        Assert.isTrue(ruleNames.length > 0, "At least one rule name must be provided.");
        for (String name : ruleNames) runsOf(name);
        return new RunOrderAssert(Arrays.asList(ruleNames), trace, this);
    }

    /**
     * Asserts none of the rules ran.
     *
     * @param ruleNames the rules' names; at least one.
     * @return this.
     */
    public RuleTraceAssert didNotRun(String... ruleNames) {
        Assert.isTrue(ruleNames.length > 0, "At least one rule name must be provided.");
        for (String name : ruleNames) {
            List<RuleRun> runs = trace.getRuleRuns(name);
            if (!runs.isEmpty()) {
                fail("Expected rule [" + name + "] not to run, but it ran " + (runs.size() == 1 ? "once ("
                        + RuleRunAssert.describe(runs.get(0)) + ")" : runs.size() + " times") + ".");
            }
        }
        return this;
    }

    /**
     * Assertions on the one run of a rule set or decision table. Fails when it never ran, or ran more than once.
     *
     * @param ruleSetName the rule set's name.
     * @return assertions on its run.
     */
    public RuleSetRunAssert ruleSet(String ruleSetName) {
        return new RuleSetRunAssert("rule set [" + ruleSetName + "]",
                one(trace.getRuleSetRuns(ruleSetName), "Rule set", ruleSetName), trace);
    }

    /**
     * Assertions on the one run of a rule flow. Fails when it never ran, or ran more than once.
     *
     * @param ruleFlowName the rule flow's name.
     * @return assertions on its run.
     */
    public RuleFlowRunAssert ruleFlow(String ruleFlowName) {
        return new RuleFlowRunAssert("rule flow [" + ruleFlowName + "]",
                one(trace.getRuleFlowRuns(ruleFlowName), "Rule flow", ruleFlowName), trace);
    }

    /**
     * Asserts a violation with the error code was reported.
     *
     * @param errorCode the error code.
     * @return this.
     */
    public RuleTraceAssert hasViolation(String errorCode) {
        List<RuleViolation> violations = violations();
        for (RuleViolation violation : violations) {
            if (errorCode.equals(violation.getErrorCode())) return this;
        }
        fail("Expected a violation [" + errorCode + "], but " + (violations.isEmpty() ? "there were none"
                : "there were only " + codes(violations)) + ".");
        return this;
    }

    /**
     * Assertions on the one violation with the error code. Fails when there is none, or more than one.
     *
     * @param errorCode the error code.
     * @return assertions on the violation.
     */
    public RuleViolationAssert violation(String errorCode) {
        List<RuleViolation> found = violationsWith(errorCode);
        if (found.size() > 1) {
            fail("There are " + found.size() + " violations [" + errorCode + "]: name one with violation(\""
                    + errorCode + "\", n).");
        }
        return new RuleViolationAssert("violation [" + errorCode + "]", found.get(0), trace);
    }

    /**
     * Assertions on one of several violations with the error code.
     *
     * @param errorCode the error code.
     * @param index     which one, counting from 1 in the order they were reported.
     * @return assertions on the violation.
     */
    public RuleViolationAssert violation(String errorCode, int index) {
        List<RuleViolation> found = violationsWith(errorCode);
        if (index < 1 || index > found.size()) {
            fail("There " + (found.size() == 1 ? "is 1 violation" : "are " + found.size() + " violations") + " ["
                    + errorCode + "]: there is no number " + index + ".");
        }
        return new RuleViolationAssert("violation [" + errorCode + "] (number " + index + ")", found.get(index - 1), trace);
    }

    private List<RuleViolation> violationsWith(String errorCode) {
        List<RuleViolation> violations = violations();
        List<RuleViolation> found = violations.stream()
                .filter(violation -> errorCode.equals(violation.getErrorCode())).toList();
        if (found.isEmpty()) {
            fail("Expected a violation [" + errorCode + "], but " + (violations.isEmpty() ? "there were none"
                    : "there were only " + codes(violations)) + ".");
        }
        return found;
    }

    /**
     * Asserts the number of violations reported.
     *
     * @param count the expected number.
     * @return this.
     */
    public RuleTraceAssert hasViolations(int count) {
        List<RuleViolation> violations = violations();
        if (violations.size() != count) {
            fail("Expected " + count + (count == 1 ? " violation" : " violations") + ", but there "
                    + (violations.size() == 1 ? "was 1" : "were " + violations.size())
                    + (violations.isEmpty() ? "" : ": " + codes(violations)) + ".");
        }
        return this;
    }

    /**
     * Asserts no violation was reported.
     *
     * @return this.
     */
    public RuleTraceAssert hasNoViolations() {
        return hasViolations(0);
    }

    /**
     * Assertions on a binding's value after the run.
     *
     * @param name the binding's name.
     * @return assertions on its value.
     */
    public ValueAssert binding(String name) {
        Bindings bindings = trace.getBindings();
        if (bindings == null) {
            fail("A captured trace has no context to read binding [" + name + "] from: use Ruler.run or "
                    + "Ruler.attach to read bindings.");
        }
        if (!bindings.contains(name)) {
            fail("Expected a binding [" + name + "] after the run, but there is none.");
        }
        Object value = bindings.getValue(name);
        return new ValueAssert("binding [" + name + "]", value, "Run", trace);
    }

    /**
     * Assertions on what the run returned.
     *
     * @return assertions on the result.
     */
    public ValueAssert result() {
        return new ValueAssert("the result", trace.getResult(), "Run", trace);
    }

    /**
     * Asserts the run ended with an exception that is, or was caused by, the given type.
     *
     * @param type the exception type, matched against the exception and its causes.
     * @return this.
     */
    public RuleTraceAssert threw(Class<? extends Throwable> type) {
        if (!Failures.causedBy(trace.getException(), type)) {
            fail("Expected the run to throw an exception caused by " + type.getSimpleName() + ", but "
                    + (trace.getException() == null ? "it threw nothing" : "it threw " + trace.getException()) + ".");
        }
        return this;
    }

    /**
     * Asserts the run ended without an exception.
     *
     * @return this.
     */
    public RuleTraceAssert didNotThrow() {
        if (trace.getException() != null) fail("Expected the run not to throw, but it threw " + trace.getException() + ".");
        return this;
    }

    private List<RuleRun> runsOf(String ruleName) {
        List<RuleRun> runs = trace.getRuleRuns(ruleName);
        if (runs.isEmpty()) fail("Rule [" + ruleName + "] never ran.");
        return runs;
    }

    private <T extends TraceEntry> T one(List<T> runs, String kind, String name) {
        if (runs.isEmpty()) fail(kind + " [" + name + "] never ran.");
        if (runs.size() > 1) fail(kind + " [" + name + "] ran " + runs.size() + " times.");
        return runs.get(0);
    }

    private List<RuleViolation> violations() {
        if (trace.getViolations() == null) {
            fail("The trace has no violations to check: a captured trace does not collect them; use Ruler.run.");
        }
        return trace.getViolations();
    }

    private static String codes(List<RuleViolation> violations) {
        return violations.stream().map(RuleViolation::getErrorCode).toList().toString();
    }

    private void fail(String message) {
        Failures.fail(message, "Run", trace);
    }
}
