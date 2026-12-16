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

/**
 * Assertions on one value: a binding after a run, a run's result, a decision's output. Numbers compare by value
 * whatever their types: {@code isEqualTo(0.2)} holds for a {@code BigDecimal} of {@code 0.20}.
 *
 * @author Max Arulananthan
 * @since 2.4
 */
public final class ValueAssert {

    private final String what;
    private final Object actual;
    private final String title;
    private final Object about;

    /**
     * Use {@link org.rulii.test.RuliiAssertions}.
     *
     * @param what   what the value is, for messages ("binding [discount]").
     * @param actual the value.
     * @param title  the title of what messages show after the failure ("Run").
     * @param about  what messages show after the failure (the trace).
     */
    public ValueAssert(String what, Object actual, String title, Object about) {
        super();
        this.what = what;
        this.actual = actual;
        this.title = title;
        this.about = about;
    }

    /**
     * Asserts the value equals the expected one; numbers by value.
     *
     * @param expected the expected value.
     * @return this.
     */
    public ValueAssert isEqualTo(Object expected) {
        if (!Failures.same(expected, actual)) {
            Failures.fail("Expected " + what + " to be " + Failures.show(expected) + ", but it was "
                    + Failures.show(actual) + ".", title, about);
        }
        return this;
    }

    /**
     * Asserts the value is null.
     *
     * @return this.
     */
    public ValueAssert isNull() {
        if (actual != null) Failures.fail("Expected " + what + " to be null, but it was " + Failures.show(actual) + ".", title, about);
        return this;
    }

    /**
     * Asserts the value is not null.
     *
     * @return this.
     */
    public ValueAssert isNotNull() {
        if (actual == null) Failures.fail("Expected " + what + " not to be null.", title, about);
        return this;
    }

    /**
     * Asserts the value is of the type.
     *
     * @param type the type.
     * @return this.
     */
    public ValueAssert isInstanceOf(Class<?> type) {
        if (!type.isInstance(actual)) {
            Failures.fail("Expected " + what + " to be a " + type.getName() + ", but it was "
                    + (actual == null ? "null" : "a " + actual.getClass().getName()) + ".", title, about);
        }
        return this;
    }
}
