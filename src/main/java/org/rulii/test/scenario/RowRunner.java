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

import org.rulii.bind.Binding;
import org.rulii.bind.BindingDeclaration;
import org.rulii.bind.Bindings;
import org.rulii.bind.ReadRecordingBindings;
import org.rulii.bind.ReservedBindings;
import org.rulii.bind.ScopedBindings;
import org.rulii.context.RuleContext;
import org.rulii.context.RuleContextOptions;
import org.rulii.convert.ConverterRegistry;
import org.rulii.decisiontable.CellTest;
import org.rulii.decisiontable.Decision;
import org.rulii.decisiontable.Match;
import org.rulii.test.Ruler;
import org.rulii.test.scenario.Column.Binds;
import org.rulii.test.scenario.Column.ExpectCell;
import org.rulii.test.scenario.Column.InputCell;
import org.rulii.test.scenario.Column.Kind;
import org.rulii.test.scenario.Column.Scenario;
import org.rulii.trace.record.RuleRun;
import org.rulii.trace.record.RuleTrace;
import org.rulii.trace.record.TraceNode;
import org.rulii.trace.record.TraceWatch;
import org.rulii.validation.RuleViolation;

import java.lang.reflect.Type;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Runs one scenario: makes its bindings, runs the target through {@link Ruler}, then checks every expectation, so
 * one failure never hides another.
 *
 * @author Max Arulananthan
 * @since 2.4
 */
final class RowRunner {

    private final Target target;
    private final List<BindingDeclaration<?>> given;
    private final RuleContextOptions options;
    private final String language;
    private final ConverterRegistry registry;

    RowRunner(Target target, List<BindingDeclaration<?>> given, RuleContextOptions options, String language,
              ConverterRegistry registry) {
        super();
        this.target = target;
        this.given = given;
        this.options = options;
        this.language = language;
        this.registry = registry;
    }

    ScenarioResult run(Scenario scenario, String source) {
        Map<String, String> inputs = new LinkedHashMap<>();
        List<ScenarioResult.Line> lines = new ArrayList<>();
        Bindings bindings = Bindings.builder().standard();

        if (!bind(scenario, bindings, inputs, lines)) {
            return new ScenarioResult(scenario.name(), source, scenario.line(), lines, inputs, null);
        }

        RuleTrace trace = options != null ? Ruler.with(options).run(target.runnable(), bindings)
                : Ruler.run(target.runnable(), bindings);

        Checks checks = new Checks(trace);
        boolean throwsChecked = false;
        for (ExpectCell cell : scenario.expects()) {
            if (cell.column().kind() == Kind.THROWS) throwsChecked = true;
            String failure;
            try {
                failure = checks.check(cell);
            } catch (RuntimeException e) {
                failure = "could not be checked: " + Show.exception(e);
            }
            lines.add(failure != null ? new ScenarioResult.Line(cell.column().header(), failure, false)
                    : new ScenarioResult.Line(cell.column().header(), cell.text() + "  ok", true));
        }
        if (!throwsChecked && trace.getException() != null) {
            lines.add(new ScenarioResult.Line(null, "the run threw " + Show.exception(trace.getException()), false));
        }
        return new ScenarioResult(scenario.name(), source, scenario.line(), lines, inputs, trace);
    }

    // ---- inputs

    private boolean bind(Scenario scenario, Bindings bindings, Map<String, String> inputs, List<ScenarioResult.Line> lines) {
        Set<String> bound = new HashSet<>();
        for (InputCell cell : scenario.inputs()) {
            if (cell.binds() != Binds.NOTHING) bound.add(cell.column().name());
        }
        for (BindingDeclaration<?> declaration : given) {
            String name;
            try {
                name = declaration.name();
                if (bound.contains(name)) continue;
                bindings.bind(declaration);
            } catch (RuntimeException e) {
                lines.add(new ScenarioResult.Line(null, "given(...) could not be bound: " + Show.exception(e), false));
                return false;
            }
        }

        RuleContext scriptContext = null;
        for (InputCell cell : scenario.inputs()) {
            String name = cell.column().name();
            switch (cell.binds()) {
                case NOTHING -> inputs.put(name, bindings.contains(name) ? Show.value(bindings.getValue(name)) + " (given)" : "(unbound)");
                case NULL -> {
                    bindings.bind(name, (Type) cell.column().type(), null);
                    inputs.put(name, "null");
                }
                case VALUE -> {
                    Object value;
                    try {
                        if (cell.value().isScript() && scriptContext == null) scriptContext = scriptContext(bindings);
                        value = cell.value().value(scriptContext);
                    } catch (RuntimeException e) {
                        lines.add(new ScenarioResult.Line(cell.column().header(), cell.text() + "  failed: " + Show.exception(e), false));
                        return false;
                    }
                    Type type = cell.column().declared() || value == null ? cell.column().type() : value.getClass();
                    bindings.bind(name, type, value);
                    inputs.put(name, Show.value(value));
                }
            }
        }
        // the given bindings no column names, after the inputs
        Set<String> columns = new HashSet<>();
        for (InputCell cell : scenario.inputs()) columns.add(cell.column().name());
        for (BindingDeclaration<?> declaration : given) {
            String name = declaration.name();
            if (!columns.contains(name) && bindings.contains(name)) inputs.putIfAbsent(name, Show.value(bindings.getValue(name)) + " (given)");
        }
        return true;
    }

    /** A context for input scripts: the row's bindings so far, as a scope over a fresh context. */
    private RuleContext scriptContext(Bindings bindings) {
        RuleContext context = newContext();
        context.getBindings().addScope("scenario", bindings);
        return context;
    }

    private RuleContext newContext() {
        return options != null ? RuleContext.builder().with(options).build() : RuleContext.builder().build();
    }

    // ---- expectations

    private final class Checks {

        private final RuleTrace trace;
        private RuleContext scriptContext;

        Checks(RuleTrace trace) {
            super();
            this.trace = trace;
        }

        /** @return null when the expectation holds; else what is wrong. */
        String check(ExpectCell cell) {
            if (cell.test() != null && cell.test().isScript()) return script(cell);
            return switch (cell.column().kind()) {
                case VALUE -> value(cell);
                case OUTPUT -> output(cell);
                case RESULT -> compare(cell, trace.getResult());
                case STATUS -> status(cell);
                case VIOLATIONS -> violations(cell);
                case THROWS -> exception(cell);
                case ROW -> rows(cell);
                case CHECK -> script(cell);
            };
        }

        private String value(ExpectCell cell) {
            Bindings bindings = trace.getBindings();
            String name = cell.column().name();
            if (bindings == null || !bindings.contains(name)) return "no binding named [" + name + "] after the run";
            return compare(cell, bindings.getValue(name));
        }

        private String output(ExpectCell cell) {
            Decision decision = decision();
            if (decision == null) return "no decision: " + (trace.getException() != null ? "the run threw" : "the table did not decide");
            return compare(cell, decision.get(cell.column().name()));
        }

        private String status(ExpectCell cell) {
            RuleRun run = null;
            for (TraceNode node : trace.getRoots()) {
                if (node instanceof RuleRun ruleRun) {
                    run = ruleRun;
                    break;
                }
            }
            if (run == null) return "the rule did not run";
            return compare(cell, run.getStatus());
        }

        private String compare(ExpectCell cell, Object actual) {
            CellTest test = cell.test();
            if (test == null) {
                // A null has no type to read the cell for; the test's answer for null is the same whichever it is read as.
                List<Class<?>> types = actual != null ? List.of(typeOf(actual)) : List.of(BigDecimal.class, String.class);
                IllegalArgumentException unreadable = null;
                for (int i = 0; test == null && i < types.size(); i++) {
                    try {
                        test = CellTest.parse(cell.text(), types.get(i), language, registry);
                    } catch (IllegalArgumentException e) {
                        unreadable = e;
                    }
                }
                if (test == null) {
                    return "cannot read [" + cell.text() + "] for a " + (actual != null ? types.get(0).getSimpleName() : "null")
                            + " value (" + unreadable.getMessage() + "); the value was " + Show.value(actual)
                            + "; a script (= ...) can test it";
                }
            }
            return test.test(actual, null) ? null : "expected " + cell.text() + "  but was " + Show.value(actual);
        }

        /** The run's violations; empty when it reported none. */
        private List<RuleViolation> violations() {
            return trace.getViolations() == null ? List.of() : trace.getViolations();
        }

        private String violations(ExpectCell cell) {
            List<String> actual = new ArrayList<>();
            for (RuleViolation violation : violations()) actual.add(violation.getErrorCode());
            Set<String> expected = names(cell.text());
            if (expected.equals(new LinkedHashSet<>(actual))) return null;
            return "expected " + (expected.isEmpty() ? "none" : expected) + "  but were " + (actual.isEmpty() ? "none" : actual);
        }

        private String exception(ExpectCell cell) {
            Exception thrown = trace.getException();
            Set<String> expected = names(cell.text());
            if (expected.isEmpty()) return thrown == null ? null : "expected none  but the run threw " + Show.exception(thrown);
            if (thrown == null) return "expected " + cell.text() + "  but the run threw nothing";
            for (String name : expected) if (causedBy(thrown, name)) return null;
            return "expected " + cell.text() + "  but the run threw " + Show.exception(thrown);
        }

        private String rows(ExpectCell cell) {
            Decision decision = decision();
            if (decision == null) return "no decision: " + (trace.getException() != null ? "the run threw" : "the table did not decide");
            List<Match> matches = decision.matched() ? decision.getMatches() : List.of();
            Set<String> expected = names(cell.text());
            List<Match> left = new ArrayList<>(matches);
            boolean same = expected.size() == matches.size();
            for (String name : expected) {
                if (!same) break;
                Match found = null;
                for (Match match : left) {
                    if (isRow(match, name, decision.getTableName())) {
                        found = match;
                        break;
                    }
                }
                if (found == null) same = false;
                else left.remove(found);
            }
            if (same) return null;
            List<String> actual = new ArrayList<>();
            for (Match match : matches) actual.add(match.getRowId() != null ? match.getRowId() : "row" + match.getRowNumber());
            return "expected " + (expected.isEmpty() ? "no row" : expected) + "  but matched " + (actual.isEmpty() ? "no row" : actual);
        }

        private String script(ExpectCell cell) {
            RuleContext context = scriptContext();
            RuleContext recording = context.withReadRecording();
            boolean holds;
            try {
                holds = cell.test().test(null, recording);
            } catch (RuntimeException e) {
                return cell.text() + "  failed: " + Show.exception(e);
            }
            if (holds) return null;
            Map<String, Object> reads = ((ReadRecordingBindings) recording.getBindings()).getReads();
            StringBuilder result = new StringBuilder(cell.text()).append("  was false");
            if (!reads.isEmpty()) {
                result.append("; it read ");
                List<String> parts = new ArrayList<>();
                reads.forEach((name, value) -> parts.add(name + " = " + Show.value(value)));
                result.append(String.join(", ", parts));
            }
            return result.toString();
        }

        /** The run's bindings over result, exception, violations, trace and a table's outputs. */
        private RuleContext scriptContext() {
            if (scriptContext != null) return scriptContext;
            RuleContext context = newContext();
            ScopedBindings bindings = context.getBindings();
            bindTyped(bindings, TraceWatch.RESULT, trace.getResult());
            bindTyped(bindings, TraceWatch.EXCEPTION, trace.getException());
            bindings.bind(TraceWatch.VIOLATIONS, List.class, violations());
            bindings.bind(TraceWatch.TRACE, RuleTrace.class, trace);
            Decision decision = decision();
            if (decision != null && !decision.getMatches().isEmpty()) {
                // the first matching row's outputs, or the defaults
                for (Map.Entry<String, Object> output : decision.getMatches().get(0).getOutputs().entrySet()) {
                    if (!bindings.contains(output.getKey())) bindTyped(bindings, output.getKey(), output.getValue());
                }
            }

            Bindings run = Bindings.builder().standard();
            if (trace.getBindings() != null) {
                for (Binding<?> binding : trace.getBindings()) {
                    if (ReservedBindings.isReserved(binding.getName()) || run.contains(binding.getName())) continue;
                    run.bind(binding.getName(), binding.getType(), binding.getValue());
                }
            }
            bindings.addScope("run", run);
            scriptContext = context;
            return context;
        }

        private Decision decision() {
            return trace.getResult() instanceof Decision decision ? decision : null;
        }
    }

    private static void bindTyped(Bindings bindings, String name, Object value) {
        bindings.bind(name, value != null ? value.getClass() : Object.class, value);
    }

    /** The comma-separated names in a cell; {@code -} is none. */
    private static Set<String> names(String text) {
        Set<String> result = new LinkedHashSet<>();
        if (text.strip().equals("-")) return result;
        for (String part : text.split(",")) {
            String name = part.strip();
            if (!name.isEmpty()) result.add(name);
        }
        return result;
    }

    private static boolean causedBy(Throwable thrown, String name) {
        for (Throwable current = thrown; current != null; current = current.getCause()) {
            for (Class<?> type = current.getClass(); type != null && type != Object.class; type = type.getSuperclass()) {
                if (type.getSimpleName().equals(name) || type.getName().equals(name)) return true;
            }
            if (current.getCause() == current) break;
        }
        return false;
    }

    private static boolean isRow(Match match, String name, String table) {
        if (match.isDefault()) return false;
        return name.equals(match.getRowId()) || name.equals(match.getRuleName())
                || name.equals("row" + match.getRowNumber()) || name.equals(table + "_row" + match.getRowNumber());
    }

    private static Class<?> typeOf(Object value) {
        if (value instanceof Enum<?> e) return e.getDeclaringClass();
        return value.getClass();
    }
}
