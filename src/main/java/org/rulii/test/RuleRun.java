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

import org.rulii.rule.Rule;
import org.rulii.rule.RuleExecutionStatus;

/**
 * One run of a rule.
 *
 * @author Max Arulananthan
 * @since 2.4
 */
public final class RuleRun extends TraceEntry {

    private final Rule rule;
    private final int position;
    private RuleExecutionStatus status;
    private Boolean preCondition;
    private Boolean condition;
    private boolean thenRun;
    private boolean otherwiseRun;

    RuleRun(Rule rule, int position, String threadName) {
        super(rule.getName(), threadName);
        this.rule = rule;
        this.position = position;
    }

    /**
     * @return the rule.
     */
    public Rule getRule() {
        return rule;
    }

    /**
     * @return where the run started among all rule runs of the trace, counting from 1.
     */
    public int getPosition() {
        return position;
    }

    /**
     * @return how the run ended; null when it did not finish.
     */
    public RuleExecutionStatus getStatus() {
        return status;
    }

    /**
     * @return the pre-condition's result; null when the rule has none or it was not checked.
     */
    public Boolean getPreCondition() {
        return preCondition;
    }

    /**
     * @return the condition's result; null when it was not checked (a skipped or failed run).
     */
    public Boolean getCondition() {
        return condition;
    }

    /**
     * @return whether the rule's then actions ran.
     */
    public boolean isThenRun() {
        return thenRun;
    }

    /**
     * @return whether the rule's otherwise action ran.
     */
    public boolean isOtherwiseRun() {
        return otherwiseRun;
    }

    void setStatus(RuleExecutionStatus status) {
        this.status = status;
    }

    void setPreCondition(boolean preCondition) {
        this.preCondition = preCondition;
    }

    void setCondition(boolean condition) {
        this.condition = condition;
    }

    void markThenRun() {
        this.thenRun = true;
    }

    void markOtherwiseRun() {
        this.otherwiseRun = true;
    }

    @Override
    String kind() {
        return "rule";
    }

    @Override
    String details() {
        StringBuilder result = new StringBuilder();
        if (Boolean.FALSE.equals(preCondition)) append(result, "pre-condition false");
        if (thenRun) append(result, "then ran");
        if (otherwiseRun) append(result, "otherwise ran");
        if (getException() != null) append(result, "error: " + RuleTrace.describe(getException()));
        if (!isFinished()) append(result, "did not finish");
        return result.toString();
    }

    private static void append(StringBuilder text, String detail) {
        if (!text.isEmpty()) text.append(", ");
        text.append(detail);
    }

    @Override
    public String toString() {
        return "RuleRun{" + getName() + " " + status + "}";
    }
}
