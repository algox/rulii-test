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

import org.rulii.bind.NamedScope;
import org.rulii.model.action.Action;
import org.rulii.model.condition.Condition;
import org.rulii.model.function.Function;
import org.rulii.rule.Rule;
import org.rulii.rule.RuleResult;
import org.rulii.ruleflow.RuleFlow;
import org.rulii.ruleflow.command.RuleFlowCommand;
import org.rulii.ruleset.RuleSet;
import org.rulii.ruleset.RuleSetExecutionStatus;
import org.rulii.trace.RuliiListener;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Builds a trace from tracer events. Each thread has its own stack of open entries: an entry that starts goes
 * inside the one open on its thread. An entry that starts on a thread with nothing open (work an async flow step
 * handed to another thread) goes inside the innermost open flow on another thread, the most recently started; with
 * none open it starts a new top-level entry.
 *
 * <p>All state is guarded by the listener itself: events may come from several threads.
 */
final class TraceListener implements RuliiListener {

    private final Thread onlyThread;
    private final List<TraceEntry> roots = new ArrayList<>();
    private final Map<Thread, Deque<TraceEntry>> open = new HashMap<>();
    private int positions;

    /**
     * @param onlyThread the one thread whose events are recorded, or null for all threads.
     */
    TraceListener(Thread onlyThread) {
        super();
        this.onlyThread = onlyThread;
    }

    synchronized List<TraceEntry> getRoots() {
        return new ArrayList<>(roots);
    }

    private boolean ignored() {
        return onlyThread != null && Thread.currentThread() != onlyThread;
    }

    private Deque<TraceEntry> stack() {
        return open.computeIfAbsent(Thread.currentThread(), thread -> new ArrayDeque<>());
    }

    private void start(TraceEntry entry, TraceEntry fallbackParent) {
        Deque<TraceEntry> stack = stack();
        TraceEntry parent = stack.isEmpty() ? fallbackParent : stack.peek();
        if (parent == null) roots.add(entry);
        else parent.addChild(entry);
        stack.push(entry);
    }

    /**
     * Returns the innermost open entry on this thread for the given rule, rule set or flow, or null.
     */
    private TraceEntry current(Object subject) {
        for (TraceEntry entry : stack()) {
            if (subjectOf(entry) == subject) return entry;
        }
        return null;
    }

    /**
     * Closes the innermost open entry for the subject on this thread, and anything left open above it.
     */
    private TraceEntry end(Object subject) {
        Deque<TraceEntry> stack = stack();
        if (current(subject) == null) return null;
        while (!stack.isEmpty()) {
            TraceEntry entry = stack.pop();
            entry.finish();
            if (subjectOf(entry) == subject) return entry;
        }
        return null;
    }

    private static Object subjectOf(TraceEntry entry) {
        if (entry instanceof RuleRun run) return run.getRule();
        if (entry instanceof RuleSetRun run) return run.getRuleSet();
        return ((RuleFlowRun) entry).getRuleFlow();
    }

    /**
     * The innermost open rule flow on another thread, the most recently started if there are several: the likely
     * parent of work an async step started on this thread. Null when no flow is open.
     */
    private RuleFlowRun openFlowElsewhere() {
        RuleFlowRun result = null;
        for (Map.Entry<Thread, Deque<TraceEntry>> entry : open.entrySet()) {
            if (entry.getKey() == Thread.currentThread()) continue;
            for (TraceEntry candidate : entry.getValue()) {
                if (candidate instanceof RuleFlowRun run) {
                    if (result == null || run.getStartNanos() > result.getStartNanos()) result = run;
                    break;
                }
            }
        }
        return result;
    }

    // Rules

    @Override
    public synchronized void onRuleStart(Rule rule) {
        if (ignored()) return;
        RuleRun run = new RuleRun(rule, ++positions, Thread.currentThread().getName());
        start(run, stack().isEmpty() ? openFlowElsewhere() : null);
    }

    @Override
    public synchronized void onPreConditionCheck(Rule rule, Condition condition, boolean result) {
        if (ignored()) return;
        if (current(rule) instanceof RuleRun run) run.setPreCondition(result);
    }

    @Override
    public synchronized void onGiven(Rule rule, Condition condition, boolean result) {
        if (ignored()) return;
        if (current(rule) instanceof RuleRun run) run.setCondition(result);
    }

    @Override
    public synchronized void onThen(Rule rule, Action action) {
        if (ignored()) return;
        if (current(rule) instanceof RuleRun run) run.markThenRun();
    }

    @Override
    public synchronized void onOtherwise(Rule rule, Action action) {
        if (ignored()) return;
        if (current(rule) instanceof RuleRun run) run.markOtherwiseRun();
    }

    @Override
    public synchronized void onRuleError(Rule rule, Exception e) {
        if (ignored()) return;
        if (current(rule) instanceof RuleRun run) run.setException(e);
    }

    @Override
    public synchronized void onRuleEnd(Rule rule, RuleResult result) {
        if (ignored()) return;
        if (current(rule) instanceof RuleRun run && result != null) run.setStatus(result.status());
        end(rule);
    }

    // Rule sets

    @Override
    public synchronized void onRuleSetStart(RuleSet<?> ruleSet, NamedScope ruleSetScope) {
        if (ignored()) return;
        start(new RuleSetRun(ruleSet, Thread.currentThread().getName()), stack().isEmpty() ? openFlowElsewhere() : null);
    }

    @Override
    public synchronized void onRuleSetPreConditionCheck(RuleSet<?> ruleSet, Condition condition, boolean result) {
        if (ignored()) return;
        if (current(ruleSet) instanceof RuleSetRun run) run.setPreCondition(result);
    }

    @Override
    public synchronized void onRuleSetInitializer(RuleSet<?> ruleSet, Action initializer) {
        if (ignored()) return;
        if (current(ruleSet) instanceof RuleSetRun run) run.markInitializerRun();
    }

    @Override
    public synchronized void onRuleSetFinalizer(RuleSet<?> ruleSet, Action finalizer) {
        if (ignored()) return;
        if (current(ruleSet) instanceof RuleSetRun run) run.markFinalizerRun();
    }

    @Override
    public synchronized void onRuleSetResult(RuleSet<?> ruleSet, Function<?> resultExtractor, RuleSetExecutionStatus status) {
        if (ignored()) return;
        if (current(ruleSet) instanceof RuleSetRun run) run.markResultExtracted();
    }

    @Override
    public synchronized void onRuleSetStop(RuleSet<?> ruleSet, Condition stopCondition, RuleSetExecutionStatus status) {
        if (ignored()) return;
        if (current(ruleSet) instanceof RuleSetRun run) {
            List<RuleRun> rules = run.getRuleRuns();
            run.stop(stopCondition, rules.isEmpty() ? null : rules.get(rules.size() - 1));
        }
    }

    @Override
    public synchronized void onRuleSetError(RuleSet<?> ruleSet, RuleSetExecutionStatus status, Exception e) {
        if (ignored()) return;
        if (current(ruleSet) instanceof RuleSetRun run) run.setException(e);
    }

    @Override
    public synchronized void onRuleSetEnd(RuleSet<?> ruleSet, NamedScope ruleSetScope, RuleSetExecutionStatus status) {
        if (ignored()) return;
        if (current(ruleSet) instanceof RuleSetRun run) run.setStatus(status);
        end(ruleSet);
    }

    // Rule flows

    @Override
    public synchronized void onRuleFlowStart(RuleFlow<?> ruleFlow, NamedScope ruleFlowScope) {
        if (ignored()) return;
        start(new RuleFlowRun(ruleFlow, Thread.currentThread().getName()), stack().isEmpty() ? openFlowElsewhere() : null);
    }

    @Override
    public synchronized void onRuleFlowCommandExecuted(RuleFlow<?> ruleFlow, RuleFlowCommand command) {
        if (ignored()) return;
        if (current(ruleFlow) instanceof RuleFlowRun run) run.addCommand(command);
    }

    @Override
    public synchronized void onRuleFlowEarlyExit(RuleFlow<?> ruleFlow, Object result) {
        if (ignored()) return;
        if (current(ruleFlow) instanceof RuleFlowRun run) run.exitEarly(result);
    }

    @Override
    public synchronized void onRuleFlowExceptionHandled(RuleFlow<?> ruleFlow, Exception e, boolean stepLevel) {
        if (ignored()) return;
        RuleFlowRun run = openFlow(ruleFlow);
        if (run != null) run.addHandledException(e);
    }

    @Override
    public synchronized void onRuleFlowFinalizer(RuleFlow<?> ruleFlow, Action finalizer) {
        if (ignored()) return;
        if (current(ruleFlow) instanceof RuleFlowRun run) run.markFinalizerRun();
    }

    @Override
    public synchronized void onRuleFlowResult(RuleFlow<?> ruleFlow, Function<?> resultExtractor) {
        if (ignored()) return;
        if (current(ruleFlow) instanceof RuleFlowRun run) run.markResultExtracted();
    }

    @Override
    public synchronized void onRuleFlowError(RuleFlow<?> ruleFlow, Exception e) {
        if (ignored()) return;
        if (current(ruleFlow) instanceof RuleFlowRun run) run.setException(e);
    }

    @Override
    public synchronized void onRuleFlowEnd(RuleFlow<?> ruleFlow, NamedScope ruleFlowScope) {
        if (ignored()) return;
        end(ruleFlow);
    }

    /**
     * The flow's open entry: on this thread, else on any (an async step's handler runs on the step's thread).
     */
    private RuleFlowRun openFlow(RuleFlow<?> ruleFlow) {
        if (current(ruleFlow) instanceof RuleFlowRun run) return run;
        for (Deque<TraceEntry> stack : open.values()) {
            for (TraceEntry entry : stack) {
                if (entry instanceof RuleFlowRun run && run.getRuleFlow() == ruleFlow) return run;
            }
        }
        return null;
    }
}
