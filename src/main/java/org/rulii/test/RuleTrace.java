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
package org.rulii.test;

import org.rulii.context.RuleContext;
import org.rulii.validation.RuleViolation;
import org.rulii.validation.RuleViolations;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * What ran, and how it ended, during a run recorded by {@link Ruler}: a tree of {@link RuleRun}s,
 * {@link RuleSetRun}s and {@link RuleFlowRun}s, with the run's result, the exception it ended with and the
 * violations it reported.
 *
 * <p>{@link #toString()} prints the tree, one line per rule, rule set and rule flow; the assertions in
 * {@link RuliiAssertions} end every failure message with it.
 *
 * @author Max Arulananthan
 * @since 2.4
 */
public final class RuleTrace {

    private final List<TraceEntry> entries;
    private final Object result;
    private final Exception exception;
    private final RuleViolations violations;
    private final RuleContext ruleContext;

    RuleTrace(List<TraceEntry> entries, Object result, Exception exception, RuleViolations violations,
              RuleContext ruleContext) {
        super();
        this.entries = List.copyOf(entries);
        this.result = result;
        this.exception = exception;
        this.violations = violations;
        this.ruleContext = ruleContext;
    }

    /**
     * @return the entries at the top of the tree, in the order they started.
     */
    public List<TraceEntry> getEntries() {
        return entries;
    }

    /**
     * @return every rule run in the trace, at any depth, in the order they started.
     */
    public List<RuleRun> getRuleRuns() {
        return all(RuleRun.class);
    }

    /**
     * @param ruleName a rule's name.
     * @return the runs of that rule, in the order they started; empty when it never ran.
     */
    public List<RuleRun> getRuleRuns(String ruleName) {
        return getRuleRuns().stream().filter(run -> run.getName().equals(ruleName)).toList();
    }

    /**
     * @return every rule set run in the trace, at any depth, in the order they started.
     */
    public List<RuleSetRun> getRuleSetRuns() {
        return all(RuleSetRun.class);
    }

    /**
     * @param ruleSetName a rule set's name.
     * @return the runs of that rule set, in the order they started.
     */
    public List<RuleSetRun> getRuleSetRuns(String ruleSetName) {
        return getRuleSetRuns().stream().filter(run -> run.getName().equals(ruleSetName)).toList();
    }

    /**
     * @return every rule flow run in the trace, at any depth, in the order they started.
     */
    public List<RuleFlowRun> getRuleFlowRuns() {
        return all(RuleFlowRun.class);
    }

    /**
     * @param ruleFlowName a rule flow's name.
     * @return the runs of that rule flow, in the order they started.
     */
    public List<RuleFlowRun> getRuleFlowRuns(String ruleFlowName) {
        return getRuleFlowRuns().stream().filter(run -> run.getName().equals(ruleFlowName)).toList();
    }

    /**
     * Returns what the run returned: a {@code RuleResult} for a rule, the rule set's or flow's result, a
     * {@code Decision} for a decision table. Null for a {@link Ruler#capture capture}, and when the run threw.
     *
     * @param <T> the type the caller expects.
     * @return the result, or null.
     */
    @SuppressWarnings("unchecked")
    public <T> T getResult() {
        return (T) result;
    }

    /**
     * @return the exception the run ended with, or null when it ended normally.
     */
    public Exception getException() {
        return exception;
    }

    /**
     * @return the violations the run reported, read from the {@code ruleViolations} binding after the run; null
     *         when there was none (a {@link Ruler#capture capture}).
     */
    public RuleViolations getViolations() {
        return violations;
    }

    /**
     * @return the context the run used, for reading bindings after it; null for a {@link Ruler#capture capture}.
     */
    public RuleContext getRuleContext() {
        return ruleContext;
    }

    private <T extends TraceEntry> List<T> all(Class<T> type) {
        List<T> result = new ArrayList<>();
        for (TraceEntry entry : entries) collect(entry, type, result);
        if (type == RuleRun.class) {
            // Async work can start rules out of tree order: keep the order they started in.
            result.sort((a, b) -> Integer.compare(((RuleRun) a).getPosition(), ((RuleRun) b).getPosition()));
        }
        return Collections.unmodifiableList(result);
    }

    private static <T extends TraceEntry> void collect(TraceEntry entry, Class<T> type, List<T> result) {
        if (type.isInstance(entry)) result.add(type.cast(entry));
        for (TraceEntry child : entry.getChildren()) collect(child, type, result);
    }

    /**
     * Prints the tree: one line per rule (its position, status and what happened), rule set and rule flow, indented
     * by depth, then the run's exception and violations.
     *
     * @return the trace as text.
     */
    @Override
    public String toString() {
        StringBuilder text = new StringBuilder();
        String mainThread = entries.isEmpty() ? null : entries.get(0).getThreadName();
        if (entries.isEmpty()) text.append("(nothing ran)").append(System.lineSeparator());
        for (TraceEntry entry : entries) print(entry, 0, mainThread, text);
        if (exception != null) {
            text.append("exception: ").append(describe(exception)).append(System.lineSeparator());
        }
        if (violations != null && !violations.isEmpty()) {
            text.append("violations:").append(System.lineSeparator());
            for (RuleViolation violation : violations) {
                text.append("  ").append(violation.getErrorCode()).append(" (").append(violation.getRuleName())
                        .append(")").append(System.lineSeparator());
            }
        }
        return text.toString();
    }

    private static void print(TraceEntry entry, int depth, String mainThread, StringBuilder text) {
        text.append("  ".repeat(depth));
        if (entry instanceof RuleRun run) {
            String status = run.getStatus() == null ? "?" : run.getStatus().name();
            text.append(run.getPosition()).append(' ').append(String.format("%-8s", status)).append(' ')
                    .append(run.getName());
        } else {
            text.append(entry.kind()).append(' ').append(entry.getName());
        }
        String details = entry.details();
        if (!details.isEmpty()) text.append("  (").append(details).append(')');
        if (mainThread != null && !mainThread.equals(entry.getThreadName())) {
            text.append("  [").append(entry.getThreadName()).append(']');
        }
        text.append(System.lineSeparator());
        for (TraceEntry child : entry.getChildren()) print(child, depth + 1, mainThread, text);
    }

    /**
     * @return the exception's class and message, then the same for its root cause when that is another exception.
     */
    static String describe(Throwable e) {
        Throwable root = e;
        while (root.getCause() != null && root.getCause() != root) root = root.getCause();
        String text = e.getClass().getSimpleName() + ": " + firstLine(e.getMessage());
        if (root != e) text += " <- " + root.getClass().getSimpleName() + ": " + firstLine(root.getMessage());
        return text;
    }

    private static String firstLine(String message) {
        if (message == null) return "";
        int end = message.indexOf('\n');
        return (end < 0 ? message : message.substring(0, end)).strip();
    }
}
