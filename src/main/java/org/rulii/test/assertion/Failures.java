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

import java.math.BigDecimal;
import java.util.Objects;

/**
 * Shared pieces of the assertions: failure messages and how values are compared.
 */
final class Failures {

    private Failures() {
        super();
    }

    /**
     * Throws an {@link AssertionError} with the message, then a blank line, a title and what the failure is about
     * (the trace, the decision).
     */
    static AssertionError fail(String message, String title, Object about) {
        throw new AssertionError(message + System.lineSeparator() + System.lineSeparator() + title + ":"
                + System.lineSeparator() + about);
    }

    /**
     * Compares two values: numbers by value whatever their types ({@code 0.20} equals {@code BigDecimal("0.2")},
     * {@code 5} equals {@code 5L}), anything else with {@code equals}.
     */
    static boolean same(Object expected, Object actual) {
        if (expected instanceof Number e && actual instanceof Number a) {
            BigDecimal left = decimal(e);
            BigDecimal right = decimal(a);
            if (left != null && right != null) return left.compareTo(right) == 0;
        }
        return Objects.equals(expected, actual);
    }

    private static BigDecimal decimal(Number number) {
        if (number instanceof BigDecimal value) return value;
        if (number instanceof Double value && (value.isNaN() || value.isInfinite())) return null;
        if (number instanceof Float value && (value.isNaN() || value.isInfinite())) return null;
        try {
            return new BigDecimal(number.toString());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * @return the value as the messages print it: strings quoted, others with their type when it helps.
     */
    static String show(Object value) {
        if (value == null) return "null";
        if (value instanceof CharSequence) return "\"" + value + "\"";
        if (value instanceof Number || value instanceof Boolean) return value + " (" + value.getClass().getSimpleName() + ")";
        return String.valueOf(value);
    }

    /**
     * @return whether the throwable or one of its causes is of the type.
     */
    static boolean causedBy(Throwable throwable, Class<? extends Throwable> type) {
        for (Throwable current = throwable; current != null; current = current.getCause()) {
            if (type.isInstance(current)) return true;
            if (current.getCause() == current) break;
        }
        return false;
    }
}
