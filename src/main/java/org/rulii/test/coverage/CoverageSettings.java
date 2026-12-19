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
package org.rulii.test.coverage;

import org.rulii.trace.coverage.Measure;
import org.rulii.trace.coverage.Minimum;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;

/**
 * The {@code rulii.coverage.*} settings of a test run, read from the JUnit configuration parameters
 * ({@code junit-platform.properties}, or {@code -D} system properties):
 *
 * <pre>
 * rulii.coverage.enabled=true
 * rulii.coverage.targets=com.acme.rules.CoverageTargets     # a Supplier&lt;RuleRegistry&gt;
 * rulii.coverage.minimum.rulesRan=100                       # also bothOutcomes, rows, flowSteps, flowBranches
 * rulii.coverage.exclude.tags=monitoring                    # also exclude.names, exclude.categories
 * rulii.coverage.branches=true
 * rulii.coverage.output=target/rulii-coverage
 * </pre>
 *
 * @param enabled whether coverage runs.
 * @param targets the class that supplies the registry to measure, or null.
 * @param minimums the least coverage wanted, in {@link Measure} order.
 * @param excludeNames names to leave out.
 * @param excludeCategories categories to leave out.
 * @param excludeTags tags to leave out.
 * @param branches whether flow branches are measured.
 * @param output the folder the report files go in.
 * @param unknown keys under {@code rulii.coverage.} that mean nothing (a misspelt key, most likely).
 * @author Max Arulananthan
 * @since 2.4
 */
record CoverageSettings(boolean enabled, String targets, List<Minimum> minimums, List<String> excludeNames,
                        List<String> excludeCategories, List<String> excludeTags, boolean branches, Path output,
                        List<String> unknown) {

    static final String PREFIX = "rulii.coverage.";
    static final String ENABLED = PREFIX + "enabled";
    static final String TARGETS = PREFIX + "targets";
    static final String MINIMUM = PREFIX + "minimum.";
    static final String EXCLUDE_NAMES = PREFIX + "exclude.names";
    static final String EXCLUDE_CATEGORIES = PREFIX + "exclude.categories";
    static final String EXCLUDE_TAGS = PREFIX + "exclude.tags";
    static final String BRANCHES = PREFIX + "branches";
    static final String OUTPUT = PREFIX + "output";
    static final String DEFAULT_OUTPUT = "target/rulii-coverage";

    /** The minimum keys, by the name after {@code rulii.coverage.minimum.}. */
    static final Map<String, Measure> MINIMUM_KEYS = minimumKeys();

    CoverageSettings {
        minimums = List.copyOf(minimums);
        excludeNames = List.copyOf(excludeNames);
        excludeCategories = List.copyOf(excludeCategories);
        excludeTags = List.copyOf(excludeTags);
        unknown = List.copyOf(unknown);
    }

    /**
     * Reads the settings.
     *
     * @param parameters the value of a key, if set.
     * @param keys every key set (to find misspelt ones); may be empty.
     * @return the settings.
     * @throws IllegalArgumentException when a value cannot be read; the message names the key.
     */
    static CoverageSettings read(Function<String, Optional<String>> parameters, Set<String> keys) {
        boolean enabled = bool(parameters, ENABLED, false);
        // Switched off: nothing else is read, so a setting left behind cannot fail a run that does not use it.
        if (!enabled) return new CoverageSettings(false, null, List.of(), List.of(), List.of(), List.of(), true,
                Path.of(DEFAULT_OUTPUT), List.of());
        String targets = parameters.apply(TARGETS).map(String::strip).filter(s -> !s.isEmpty()).orElse(null);

        List<Minimum> minimums = new ArrayList<>();
        Map<Measure, Double> byMeasure = new LinkedHashMap<>();
        for (Map.Entry<String, Measure> entry : MINIMUM_KEYS.entrySet()) {
            String key = MINIMUM + entry.getKey();
            Optional<String> value = parameters.apply(key).map(String::strip).filter(s -> !s.isEmpty());
            if (value.isEmpty()) continue;
            double percent;
            try {
                percent = Double.parseDouble(value.get().endsWith("%")
                        ? value.get().substring(0, value.get().length() - 1).strip() : value.get());
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException(key + " [" + value.get() + "] is not a number from 0 to 100.");
            }
            if (percent < 0 || percent > 100)
                throw new IllegalArgumentException(key + " [" + value.get() + "] is not a number from 0 to 100.");
            Double earlier = byMeasure.put(entry.getValue(), percent);
            if (earlier != null && earlier != percent)
                throw new IllegalArgumentException(key + " sets a second, different minimum for "
                        + entry.getValue().getLabel() + ".");
        }
        for (Measure measure : Measure.values()) {
            if (byMeasure.containsKey(measure)) minimums.add(Minimum.of(measure, byMeasure.get(measure)));
        }

        List<String> unknown = new ArrayList<>();
        Set<String> known = new TreeSet<>(List.of(ENABLED, TARGETS, EXCLUDE_NAMES, EXCLUDE_CATEGORIES, EXCLUDE_TAGS,
                BRANCHES, OUTPUT));
        MINIMUM_KEYS.keySet().forEach(k -> known.add(MINIMUM + k));
        for (String key : new TreeSet<>(keys)) {
            if (key.startsWith(PREFIX) && !known.contains(key)) unknown.add(key);
        }

        return new CoverageSettings(enabled, targets, minimums, list(parameters, EXCLUDE_NAMES),
                list(parameters, EXCLUDE_CATEGORIES), list(parameters, EXCLUDE_TAGS),
                bool(parameters, BRANCHES, true),
                Path.of(parameters.apply(OUTPUT).map(String::strip).filter(s -> !s.isEmpty()).orElse(DEFAULT_OUTPUT)),
                unknown);
    }

    private static boolean bool(Function<String, Optional<String>> parameters, String key, boolean otherwise) {
        Optional<String> value = parameters.apply(key).map(String::strip).filter(s -> !s.isEmpty());
        if (value.isEmpty()) return otherwise;
        if (value.get().equalsIgnoreCase("true")) return true;
        if (value.get().equalsIgnoreCase("false")) return false;
        throw new IllegalArgumentException(key + " [" + value.get() + "] is not true or false.");
    }

    private static List<String> list(Function<String, Optional<String>> parameters, String key) {
        return parameters.apply(key)
                .map(v -> Arrays.stream(v.split(",")).map(String::strip).filter(s -> !s.isEmpty()).toList())
                .orElse(List.of());
    }

    private static Map<String, Measure> minimumKeys() {
        Map<String, Measure> result = new LinkedHashMap<>();
        result.put("rulesRan", Measure.RULES_RAN);
        result.put("bothOutcomes", Measure.BOTH_OUTCOMES);
        result.put("rulesBothOutcomes", Measure.BOTH_OUTCOMES);
        result.put("rows", Measure.ROWS);
        result.put("flowSteps", Measure.FLOW_STEPS);
        result.put("flowBranches", Measure.FLOW_BRANCHES);
        return result;
    }
}
