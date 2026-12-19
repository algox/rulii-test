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

import org.rulii.trace.record.RuleTrace;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The outcome of one scenario: whether every expectation held, what failed, the inputs it ran with and the run's
 * trace.
 *
 * @author Max Arulananthan
 * @since 2.4
 */
public final class ScenarioResult {

    private static final String NL = System.lineSeparator();

    private final String name;
    private final String source;
    private final int line;
    private final List<Line> lines;
    private final Map<String, String> inputs;
    private final RuleTrace trace;

    /**
     * One line of a report: an expectation and how it went, or a failure of the row itself.
     *
     * @param label the column ({@code discount?}); null for a line about the row (the run threw, an input failed to bind).
     * @param text  what happened.
     * @param held  whether it held.
     */
    record Line(String label, String text, boolean held) {

        String format() {
            return label != null ? label + "  " + text : text;
        }
    }

    ScenarioResult(String name, String source, int line, List<Line> lines, Map<String, String> inputs, RuleTrace trace) {
        super();
        this.name = name;
        this.source = source;
        this.line = line;
        this.lines = List.copyOf(lines);
        this.inputs = Collections.unmodifiableMap(new LinkedHashMap<>(inputs));
        this.trace = trace;
    }

    /** @return the {@code scenario} cell; null when the row has none. */
    public String getName() {
        return name;
    }

    /** @return the row's line. */
    public int getLine() {
        return line;
    }

    /** @return the name the table's text was given (its file); null for inline text. */
    public String getSource() {
        return source;
    }

    /** @return the row's name and place, as tests are named: {@code gold [line 3]} or {@code [pricing.md:3]}. */
    public String getDisplayName() {
        return displayName(name, source, line);
    }

    static String displayName(String name, String source, int line) {
        String place = "[" + (source != null ? source + ":" + line : "line " + line) + "]";
        return name != null ? name + " " + place : place;
    }

    /** @return whether every expectation held (and the run threw nothing unexpected). */
    public boolean isPassed() {
        return lines.stream().allMatch(Line::held);
    }

    /** @return each failed expectation (the column, then what was wrong) and any failure of the row itself; empty when the scenario passed. */
    public List<String> getFailures() {
        return lines.stream().filter(l -> !l.held()).map(Line::format).toList();
    }

    /** @return every expectation checked, in column order, held ({@code shipping?  0  ok}) or not, and any failure of the row itself. */
    public List<String> getChecks() {
        return lines.stream().map(Line::format).toList();
    }

    /**
     * @return each input column's binding as it was made, in column order, then the given bindings no column names,
     *         as text; a given value is marked {@code (given)}.
     */
    public Map<String, String> getInputs() {
        return inputs;
    }

    /** @return the run's trace; null when the row failed before the run (an input script failed). */
    public RuleTrace getTrace() {
        return trace;
    }

    /** @return the report of this scenario: what failed, the inputs and the trace. */
    public String report() {
        StringBuilder result = new StringBuilder("Scenario ").append(getDisplayName())
                .append(isPassed() ? " passed" : " failed").append(lines.isEmpty() ? "" : ":");
        int width = 0;
        for (Line l : lines) if (l.label() != null) width = Math.max(width, l.label().length());
        for (Line l : lines) {
            result.append(NL).append("  ");
            if (l.label() != null) result.append(l.label()).append(" ".repeat(width - l.label().length() + 2));
            result.append(l.text());
        }
        if (!inputs.isEmpty()) {
            result.append(NL).append("Inputs: ");
            boolean first = true;
            for (Map.Entry<String, String> input : inputs.entrySet()) {
                if (!first) result.append(", ");
                result.append(input.getKey()).append(" = ").append(input.getValue());
                first = false;
            }
        }
        if (trace != null) result.append(NL).append("Trace:").append(NL).append(trace);
        return result.toString();
    }

    @Override
    public String toString() {
        return getDisplayName() + (isPassed() ? " passed" : " failed " + getFailures());
    }
}
