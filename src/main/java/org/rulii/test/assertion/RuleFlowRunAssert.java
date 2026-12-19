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

import org.rulii.trace.record.RuleFlowRun;
import org.rulii.trace.record.RuleTrace;

/**
 * Assertions on the run of one rule flow.
 *
 * @author Max Arulananthan
 * @since 2.4
 */
public final class RuleFlowRunAssert {

    private final String what;
    private final RuleFlowRun run;
    private final RuleTrace trace;

    /**
     * Use {@link org.rulii.test.RuliiAssertions}.
     *
     * @param what  what the run is, for messages ("rule flow [Checkout]").
     * @param run   the run.
     * @param trace the trace it comes from.
     */
    public RuleFlowRunAssert(String what, RuleFlowRun run, RuleTrace trace) {
        super();
        this.what = what;
        this.run = run;
        this.trace = trace;
    }

    /**
     * Asserts the flow left early through an exit.
     *
     * @return this.
     */
    public RuleFlowRunAssert exitedEarly() {
        if (!run.isEarlyExit()) Failures.fail("Expected " + what + " to exit early, but it ran to its end.", "Run", trace);
        return this;
    }

    /**
     * Asserts the flow ran to its end without an exit.
     *
     * @return this.
     */
    public RuleFlowRunAssert didNotExitEarly() {
        if (run.isEarlyExit()) Failures.fail("Expected " + what + " not to exit early, but it did.", "Run", trace);
        return this;
    }

    /**
     * Asserts one of the flow's handlers dealt with an exception that is, or was caused by, the given type.
     *
     * @param type the exception type, matched against each handled exception and its causes.
     * @return this.
     */
    public RuleFlowRunAssert handled(Class<? extends Throwable> type) {
        boolean found = run.getHandledExceptions().stream().anyMatch(e -> Failures.causedBy(e, type));
        if (!found) {
            Failures.fail("Expected " + what + " to handle an exception caused by " + type.getSimpleName()
                    + ", but it handled " + (run.getHandledExceptions().isEmpty() ? "none"
                    : run.getHandledExceptions()) + ".", "Run", trace);
        }
        return this;
    }

    /**
     * Asserts the flow's finalizer ran and finished.
     *
     * @return this.
     */
    public RuleFlowRunAssert ranFinalizer() {
        if (!run.isFinalizerRun()) Failures.fail("Expected " + what + " to run its finalizer, but " + RuleSetRunAssert.why(run.getRuleFlow().getFinalizer() != null) + ".", "Run", trace);
        return this;
    }

    /**
     * Asserts the flow's finalizer did not run to its end: it has none, or it threw.
     *
     * @return this.
     */
    public RuleFlowRunAssert didNotRunFinalizer() {
        if (run.isFinalizerRun()) Failures.fail("Expected " + what + " not to run its finalizer, but it did.", "Run", trace);
        return this;
    }

    /**
     * Asserts the flow's result extractor ran and finished.
     *
     * @return this.
     */
    public RuleFlowRunAssert extractedResult() {
        if (!run.isResultExtracted()) Failures.fail("Expected " + what + " to extract its result, but " + RuleSetRunAssert.why(run.getRuleFlow().getResultExtractor() != null) + ".", "Run", trace);
        return this;
    }

    /**
     * Asserts the number of commands the flow completed.
     *
     * @param count the expected number.
     * @return this.
     */
    public RuleFlowRunAssert ranCommands(int count) {
        if (run.getCommands().size() != count) {
            Failures.fail("Expected " + what + " to complete " + count + (count == 1 ? " command" : " commands")
                    + ", but it completed " + run.getCommands().size() + ".", "Run", trace);
        }
        return this;
    }

    /**
     * Asserts the flow ended in an error that is, or was caused by, the given type.
     *
     * @param type the exception type, matched against the exception and its causes.
     * @return this.
     */
    public RuleFlowRunAssert errored(Class<? extends Throwable> type) {
        if (!Failures.causedBy(run.getException(), type)) {
            Failures.fail("Expected " + what + " to end in an error caused by " + type.getSimpleName() + ", but "
                    + (run.getException() == null ? "it had none" : "it ended with " + run.getException()) + ".",
                    "Run", trace);
        }
        return this;
    }
}
