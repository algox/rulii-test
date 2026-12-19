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

import org.rulii.trace.record.RuleSetRun;
import org.rulii.trace.record.RuleTrace;

/**
 * Assertions on the run of one rule set (or decision table).
 *
 * @author Max Arulananthan
 * @since 2.4
 */
public final class RuleSetRunAssert {

    private final String what;
    private final RuleSetRun run;
    private final RuleTrace trace;

    /**
     * Use {@link org.rulii.test.RuliiAssertions}.
     *
     * @param what  what the run is, for messages ("rule set [Eligibility]").
     * @param run   the run.
     * @param trace the trace it comes from.
     */
    public RuleSetRunAssert(String what, RuleSetRun run, RuleTrace trace) {
        super();
        this.what = what;
        this.run = run;
        this.trace = trace;
    }

    /**
     * Asserts the stop condition stopped the rule set right after the given rule ran.
     *
     * @param ruleName the rule's name.
     * @return this.
     */
    public RuleSetRunAssert stoppedAfter(String ruleName) {
        if (!run.isStopped()) {
            Failures.fail("Expected " + what + " to stop after rule [" + ruleName + "], but it did not stop.",
                    "Run", trace);
        }
        if (run.getStoppedAfter() == null || !run.getStoppedAfter().getName().equals(ruleName)) {
            Failures.fail("Expected " + what + " to stop after rule [" + ruleName + "], but it stopped after "
                    + (run.getStoppedAfter() == null ? "no rule" : "rule [" + run.getStoppedAfter().getName() + "]")
                    + ".", "Run", trace);
        }
        return this;
    }

    /**
     * Asserts the stop condition did not stop the rule set.
     *
     * @return this.
     */
    public RuleSetRunAssert notStopped() {
        if (run.isStopped()) {
            Failures.fail("Expected " + what + " not to stop, but it stopped after "
                    + (run.getStoppedAfter() == null ? "no rule" : "rule [" + run.getStoppedAfter().getName() + "]")
                    + ".", "Run", trace);
        }
        return this;
    }

    /**
     * Asserts the rule set was skipped: its pre-condition did not hold, so none of its rules ran.
     *
     * @return this.
     */
    public RuleSetRunAssert skipped() {
        if (!Boolean.FALSE.equals(run.getPreCondition())) {
            Failures.fail("Expected " + what + " to be skipped by its pre-condition, but it "
                    + (run.getPreCondition() == null ? "has no pre-condition" : "ran") + ".", "Run", trace);
        }
        return this;
    }

    /**
     * Asserts the rule set has a pre-condition, it was checked and it held.
     *
     * @return this.
     */
    public RuleSetRunAssert passedPreCondition() {
        if (!Boolean.TRUE.equals(run.getPreCondition())) {
            Failures.fail("Expected " + what + " to pass its pre-condition, but it "
                    + (run.getPreCondition() == null ? "has no pre-condition" : "failed it") + ".", "Run", trace);
        }
        return this;
    }

    /**
     * Asserts the rule set's initializer ran and finished.
     *
     * @return this.
     */
    public RuleSetRunAssert ranInitializer() {
        if (!run.isInitializerRun()) Failures.fail("Expected " + what + " to run its initializer, but " + why(run.getRuleSet().getInitializer() != null) + ".", "Run", trace);
        return this;
    }

    /**
     * Asserts the rule set's initializer did not run to its end: it has none, the pre-condition stopped the run, or
     * the initializer threw.
     *
     * @return this.
     */
    public RuleSetRunAssert didNotRunInitializer() {
        if (run.isInitializerRun()) Failures.fail("Expected " + what + " not to run its initializer, but it did.", "Run", trace);
        return this;
    }

    /**
     * Asserts the rule set's finalizer ran and finished.
     *
     * @return this.
     */
    public RuleSetRunAssert ranFinalizer() {
        if (!run.isFinalizerRun()) Failures.fail("Expected " + what + " to run its finalizer, but " + why(run.getRuleSet().getFinalizer() != null) + ".", "Run", trace);
        return this;
    }

    /**
     * Asserts the rule set's finalizer did not run to its end: it has none, or the run ended before it or in it.
     *
     * @return this.
     */
    public RuleSetRunAssert didNotRunFinalizer() {
        if (run.isFinalizerRun()) Failures.fail("Expected " + what + " not to run its finalizer, but it did.", "Run", trace);
        return this;
    }

    /**
     * Asserts the rule set's result extractor ran and finished.
     *
     * @return this.
     */
    public RuleSetRunAssert extractedResult() {
        if (!run.isResultExtracted()) Failures.fail("Expected " + what + " to extract its result, but " + why(run.getRuleSet().getResultExtractor() != null) + ".", "Run", trace);
        return this;
    }

    /**
     * @return why a hook did not run: the rule set has none, or the run ended before it or in it.
     */
    static String why(boolean hasHook) {
        return hasHook ? "it did not finish (the run ended before it or in it)" : "it has none";
    }

    /**
     * Asserts the rule set ended in an error that is, or was caused by, the given type.
     *
     * @param type the exception type, matched against the exception and its causes.
     * @return this.
     */
    public RuleSetRunAssert errored(Class<? extends Throwable> type) {
        if (!Failures.causedBy(run.getException(), type)) {
            Failures.fail("Expected " + what + " to end in an error caused by " + type.getSimpleName() + ", but "
                    + (run.getException() == null ? "it had none" : "it ended with " + run.getException()) + ".",
                    "Run", trace);
        }
        return this;
    }
}
