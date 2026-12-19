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

import org.rulii.rule.RuleExecutionStatus;
import org.rulii.trace.record.RuleRun;
import org.rulii.trace.record.RuleTrace;

import java.util.List;
import java.util.function.Predicate;

/**
 * Assertions on the run of one rule, or on every run of it ({@link RuleTraceAssert#everyRun(String)}).
 *
 * @author Max Arulananthan
 * @since 2.4
 */
public final class RuleRunAssert {

    private final String what;
    private final List<RuleRun> runs;
    private final RuleTrace trace;

    /**
     * Use {@link org.rulii.test.RuliiAssertions}.
     *
     * @param what  what the runs are, for messages ("rule [adult]").
     * @param runs  the runs; at least one.
     * @param trace the trace they come from.
     */
    public RuleRunAssert(String what, List<RuleRun> runs, RuleTrace trace) {
        super();
        this.what = what;
        this.runs = List.copyOf(runs);
        this.trace = trace;
    }

    /**
     * Asserts the rule passed: its condition held (status {@code PASS}).
     *
     * @return this.
     */
    public RuleRunAssert passed() {
        return status(RuleExecutionStatus.PASS);
    }

    /**
     * Asserts the rule failed: its condition did not hold (status {@code FAIL}).
     *
     * @return this.
     */
    public RuleRunAssert failed() {
        return status(RuleExecutionStatus.FAIL);
    }

    /**
     * Asserts the rule was skipped: its pre-condition did not hold (status {@code SKIPPED}).
     *
     * @return this.
     */
    public RuleRunAssert skipped() {
        return status(RuleExecutionStatus.SKIPPED);
    }

    /**
     * Asserts the rule ended in an error (status {@code ERROR}).
     *
     * @return this.
     */
    public RuleRunAssert errored() {
        return status(RuleExecutionStatus.ERROR);
    }

    /**
     * Asserts the rule ended in an error that is, or was caused by, the given type.
     *
     * @param type the exception type, matched against the exception and its causes.
     * @return this.
     */
    public RuleRunAssert errored(Class<? extends Throwable> type) {
        errored();
        return check(run -> Failures.causedBy(run.getException(), type),
                "to end in an error caused by " + type.getSimpleName());
    }

    /**
     * Asserts the rule's then actions ran.
     *
     * @return this.
     */
    public RuleRunAssert ranThen() {
        return check(RuleRun::isThenRun, "to run its then actions");
    }

    /**
     * Asserts the rule's then actions did not run.
     *
     * @return this.
     */
    public RuleRunAssert didNotRunThen() {
        return check(run -> !run.isThenRun(), "not to run its then actions");
    }

    /**
     * Asserts the rule's otherwise action ran.
     *
     * @return this.
     */
    public RuleRunAssert ranOtherwise() {
        return check(RuleRun::isOtherwiseRun, "to run its otherwise action");
    }

    /**
     * Asserts the rule's otherwise action did not run.
     *
     * @return this.
     */
    public RuleRunAssert didNotRunOtherwise() {
        return check(run -> !run.isOtherwiseRun(), "not to run its otherwise action");
    }

    /**
     * Asserts the rule has a pre-condition and it was checked, whatever its result.
     *
     * @return this.
     */
    public RuleRunAssert checkedPreCondition() {
        return check(run -> run.getPreCondition() != null, "to check its pre-condition");
    }

    /**
     * Asserts the rule's pre-condition was checked and held.
     *
     * @return this.
     */
    public RuleRunAssert passedPreCondition() {
        return check(run -> Boolean.TRUE.equals(run.getPreCondition()), "to pass its pre-condition");
    }

    /**
     * Asserts the rule's pre-condition was checked and did not hold, so the rule was skipped.
     *
     * @return this.
     */
    public RuleRunAssert failedPreCondition() {
        return check(run -> Boolean.FALSE.equals(run.getPreCondition()), "to fail its pre-condition");
    }

    /**
     * Asserts no pre-condition was checked: the rule has none, or the run ended before it.
     *
     * @return this.
     */
    public RuleRunAssert didNotCheckPreCondition() {
        return check(run -> run.getPreCondition() == null, "not to check a pre-condition");
    }

    private RuleRunAssert status(RuleExecutionStatus expected) {
        for (int i = 0; i < runs.size(); i++) {
            RuleRun run = runs.get(i);
            if (run.getStatus() != expected) {
                Failures.fail("Expected " + which(i) + " to " + verb(expected) + ", but it "
                        + describe(run) + ".", "Run", trace);
            }
        }
        return this;
    }

    private RuleRunAssert check(Predicate<RuleRun> test, String expectation) {
        for (int i = 0; i < runs.size(); i++) {
            RuleRun run = runs.get(i);
            if (!test.test(run)) {
                Failures.fail("Expected " + which(i) + " " + expectation + ", but it " + describe(run) + ".",
                        "Run", trace);
            }
        }
        return this;
    }

    private String which(int index) {
        return runs.size() == 1 ? what : what + " (run " + (index + 1) + " of " + runs.size() + ")";
    }

    private static String verb(RuleExecutionStatus status) {
        return switch (status) {
            case PASS -> "PASS";
            case FAIL -> "FAIL";
            case SKIPPED -> "be SKIPPED";
            case ERROR -> "end in an ERROR";
        };
    }

    /**
     * @return how the run ended and what happened in it, as in "FAILED (condition false, otherwise ran)".
     */
    static String describe(RuleRun run) {
        String ended = run.getStatus() == null ? "did not finish" : switch (run.getStatus()) {
            case PASS -> "PASSED";
            case FAIL -> "FAILED";
            case SKIPPED -> "was SKIPPED";
            case ERROR -> "ended in an ERROR";
        };
        StringBuilder details = new StringBuilder();
        if (Boolean.TRUE.equals(run.getPreCondition())) details.append("pre-condition true");
        if (Boolean.FALSE.equals(run.getPreCondition())) details.append("pre-condition false");
        if (run.getCondition() != null) {
            details.append(details.isEmpty() ? "" : ", ").append("condition ").append(run.getCondition());
        }
        if (run.isThenRun()) details.append(details.isEmpty() ? "" : ", ").append("then ran");
        if (run.isOtherwiseRun()) details.append(details.isEmpty() ? "" : ", ").append("otherwise ran");
        if (run.getException() != null) {
            details.append(details.isEmpty() ? "" : ", ").append(run.getException().getClass().getSimpleName())
                    .append(": ").append(run.getException().getMessage());
        }
        return details.isEmpty() ? ended : ended + " (" + details + ")";
    }
}
