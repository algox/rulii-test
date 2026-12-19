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

import org.rulii.trace.record.RuleTrace;
import org.rulii.validation.RuleViolation;
import org.rulii.validation.Severity;

import java.util.Objects;

/**
 * Assertions on one violation a run reported: the rule that reported it, its severity, its message and its
 * parameters. Obtained from {@link RuleTraceAssert#violation(String)}.
 *
 * @author Max Arulananthan
 * @since 2.4
 */
public final class RuleViolationAssert {

    private final String what;
    private final RuleViolation violation;
    private final RuleTrace trace;

    /**
     * Use {@link org.rulii.test.RuliiAssertions}.
     *
     * @param what      what the violation is, for messages ("violation [minValidationRule.errorCode]").
     * @param violation the violation.
     * @param trace     the trace it comes from.
     */
    public RuleViolationAssert(String what, RuleViolation violation, RuleTrace trace) {
        super();
        this.what = what;
        this.violation = violation;
        this.trace = trace;
    }

    /**
     * Asserts the violation was reported by the named rule.
     *
     * @param ruleName the rule's name.
     * @return this.
     */
    public RuleViolationAssert fromRule(String ruleName) {
        if (!Objects.equals(ruleName, violation.getRuleName())) {
            fail("Expected " + what + " to come from rule [" + ruleName + "], but it came from rule ["
                    + violation.getRuleName() + "].");
        }
        return this;
    }

    /**
     * Asserts the violation's severity.
     *
     * @param severity the expected severity.
     * @return this.
     */
    public RuleViolationAssert hasSeverity(Severity severity) {
        if (violation.getSeverity() != severity) {
            fail("Expected " + what + " to have severity " + severity + ", but it has " + violation.getSeverity() + ".");
        }
        return this;
    }

    /**
     * Asserts the violation's message, as resolved and formatted for the run's locale.
     *
     * @param message the expected message.
     * @return this.
     */
    public RuleViolationAssert hasMessage(String message) {
        if (!Objects.equals(message, violation.getErrorMessage())) {
            fail("Expected " + what + " to have the message " + Failures.show(message) + ", but it has "
                    + Failures.show(violation.getErrorMessage()) + ".");
        }
        return this;
    }

    /**
     * Asserts the violation's message contains the text.
     *
     * @param text the text.
     * @return this.
     */
    public RuleViolationAssert messageContains(String text) {
        if (violation.getErrorMessage() == null || !violation.getErrorMessage().contains(text)) {
            fail("Expected the message of " + what + " to contain " + Failures.show(text) + ", but it is "
                    + Failures.show(violation.getErrorMessage()) + ".");
        }
        return this;
    }

    /**
     * Asserts a parameter of the violation (a value the message can show, as {@code min} for a minimum). The value
     * is compared with the parameter's value; numbers by value whatever their types.
     *
     * @param name     the parameter's name.
     * @param expected the expected value.
     * @return this.
     */
    public RuleViolationAssert hasParam(String name, Object expected) {
        if (!violation.getParameterValues().containsKey(name)) {
            fail("Expected " + what + " to have a parameter [" + name + "], but its parameters are "
                    + violation.getParameterValues().keySet() + ".");
        }
        Object actual = violation.getParameterValues().get(name);
        if (!Failures.same(expected, actual)) {
            fail("Expected parameter [" + name + "] of " + what + " to be " + Failures.show(expected)
                    + ", but it was " + Failures.show(actual) + ".");
        }
        return this;
    }

    private void fail(String message) {
        Failures.fail(message, "Run", trace);
    }
}
