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
package org.rulii.test.scenario;

/**
 * How a value is written in a scenario report: text in quotes, numbers and booleans with their type.
 *
 * @author Max Arulananthan
 * @since 2.4
 */
final class Show {

    private Show() {
        super();
    }

    static String value(Object value) {
        if (value == null) return "null";
        if (value instanceof CharSequence) return "\"" + value + "\"";
        if (value instanceof Number || value instanceof Boolean) return value + " (" + value.getClass().getSimpleName() + ")";
        return String.valueOf(value);
    }

    static String exception(Throwable e) {
        return e.getClass().getName() + (e.getMessage() != null ? ": " + e.getMessage() : "");
    }
}
