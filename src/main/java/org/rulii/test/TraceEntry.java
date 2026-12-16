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

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * One rule, rule set or rule flow that ran, as recorded in a {@link RuleTrace}. Entries form a tree: a rule set or
 * rule flow holds the entries that ran inside it.
 *
 * @author Max Arulananthan
 * @since 2.4
 */
public abstract sealed class TraceEntry permits RuleRun, RuleSetRun, RuleFlowRun {

    private final String name;
    private final String threadName;
    private final long startNanos;
    private TraceEntry parent;
    private final List<TraceEntry> children = new ArrayList<>();
    private long endNanos = -1;
    private Exception exception;

    TraceEntry(String name, String threadName) {
        super();
        this.name = name;
        this.threadName = threadName;
        this.startNanos = System.nanoTime();
    }

    /**
     * @return the name of the rule, rule set or rule flow.
     */
    public String getName() {
        return name;
    }

    /**
     * @return the name of the thread it ran on.
     */
    public String getThreadName() {
        return threadName;
    }

    /**
     * @return the rule set or rule flow it ran inside, or null when it ran at the top of the trace.
     */
    public TraceEntry getParent() {
        return parent;
    }

    /**
     * @return what ran inside it, in the order it started; empty for a rule.
     */
    public List<TraceEntry> getChildren() {
        return Collections.unmodifiableList(children);
    }

    /**
     * @return the exception it failed with, or null.
     */
    public Exception getException() {
        return exception;
    }

    /**
     * @return whether it finished (its end event arrived).
     */
    public boolean isFinished() {
        return endNanos >= 0;
    }

    /**
     * @return how long it ran; null when it did not finish.
     */
    public Duration getDuration() {
        return isFinished() ? Duration.ofNanos(endNanos - startNanos) : null;
    }

    void addChild(TraceEntry child) {
        child.parent = this;
        children.add(child);
    }

    void setException(Exception exception) {
        this.exception = exception;
    }

    void finish() {
        if (endNanos < 0) endNanos = System.nanoTime();
    }

    long getStartNanos() {
        return startNanos;
    }

    /**
     * @return the kind of entry, as the trace prints it: rule, ruleSet or ruleFlow.
     */
    abstract String kind();

    /**
     * @return what the trace prints after the name.
     */
    abstract String details();
}
