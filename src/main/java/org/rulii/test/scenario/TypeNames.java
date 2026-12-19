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

import java.util.HashMap;
import java.util.Map;

/**
 * Reads the type written in a header ({@code age:Integer}): the simple name of a common type, a primitive (read as
 * its wrapper), or a full class name ({@code com.acme.Tier}, a nested class as {@code com.acme.Order.Status} or
 * {@code com.acme.Order$Status}).
 *
 * @author Max Arulananthan
 * @since 2.4
 */
final class TypeNames {

    private static final Map<String, Class<?>> SIMPLE = new HashMap<>();

    static {
        for (Class<?> type : new Class<?>[] {
                String.class, Object.class, Boolean.class, Character.class, Byte.class, Short.class, Integer.class,
                Long.class, Float.class, Double.class, Number.class, CharSequence.class,
                java.math.BigDecimal.class, java.math.BigInteger.class,
                java.time.LocalDate.class, java.time.LocalDateTime.class, java.time.LocalTime.class,
                java.time.Instant.class, java.time.Duration.class, java.time.Period.class,
                java.time.ZonedDateTime.class, java.time.OffsetDateTime.class, java.time.OffsetTime.class,
                java.time.Year.class, java.time.YearMonth.class, java.time.MonthDay.class,
                java.time.DayOfWeek.class, java.time.Month.class, java.time.ZoneId.class,
                java.util.UUID.class, java.util.Currency.class, java.util.Locale.class, java.util.Date.class}) {
            SIMPLE.put(type.getSimpleName(), type);
        }
        SIMPLE.put("boolean", Boolean.class);
        SIMPLE.put("char", Character.class);
        SIMPLE.put("byte", Byte.class);
        SIMPLE.put("short", Short.class);
        SIMPLE.put("int", Integer.class);
        SIMPLE.put("long", Long.class);
        SIMPLE.put("float", Float.class);
        SIMPLE.put("double", Double.class);
    }

    private TypeNames() {
        super();
    }

    /**
     * @param name the type as written.
     * @return the type.
     * @throws IllegalArgumentException when no such type is found.
     */
    static Class<?> resolve(String name) {
        Class<?> simple = SIMPLE.get(name);
        if (simple != null) return simple;
        if (name.contains(".") || name.contains("$")) {
            String candidate = name;
            while (true) {
                Class<?> found = load(candidate);
                if (found != null) return found;
                int dot = candidate.lastIndexOf('.');
                if (dot < 0) break;
                // a nested class written with dots: com.acme.Order.Status -> com.acme.Order$Status
                candidate = candidate.substring(0, dot) + "$" + candidate.substring(dot + 1);
            }
        }
        throw new IllegalArgumentException("unknown type [" + name + "]; write a common type's simple name"
                + " (Integer, BigDecimal, LocalDate, ...) or a full class name (com.acme.Tier)");
    }

    static Class<?> boxed(Class<?> type) {
        if (!type.isPrimitive()) return type;
        if (type == int.class) return Integer.class;
        if (type == long.class) return Long.class;
        if (type == double.class) return Double.class;
        if (type == boolean.class) return Boolean.class;
        if (type == float.class) return Float.class;
        if (type == short.class) return Short.class;
        if (type == byte.class) return Byte.class;
        if (type == char.class) return Character.class;
        return type;
    }

    private static Class<?> load(String name) {
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        try {
            return Class.forName(name, false, loader != null ? loader : TypeNames.class.getClassLoader());
        } catch (ClassNotFoundException | LinkageError e) {
            return null;
        }
    }
}
