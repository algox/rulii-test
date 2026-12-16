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

import org.rulii.model.condition.Condition;
import org.rulii.ruleset.RuleSet;
import org.rulii.ruleset.RuleSetExecutionStatus;

import java.util.List;

/**
 * One run of a rule set (a decision table is a rule set too).
 *
 * @author Max Arulananthan
 * @since 2.4
 */
public final class RuleSetRun extends TraceEntry {

    private final RuleSet<?> ruleSet;
    private Boolean preCondition;
    private Condition stopCondition;
    private RuleRun stoppedAfter;
    private RuleSetExecutionStatus status;
    private boolean initializerRun;
    private boolean finalizerRun;
    private boolean resultExtracted;

    RuleSetRun(RuleSet<?> ruleSet, String threadName) {
        super(ruleSet.getName(), threadName);
        this.ruleSet = ruleSet;
    }

    /**
     * @return the rule set.
     */
    public RuleSet<?> getRuleSet() {
        return ruleSet;
    }

    /**
     * @return the pre-condition's result; null when the rule set has none or it was not checked.
     */
    public Boolean getPreCondition() {
        return preCondition;
    }

    /**
     * @return whether the stop condition stopped the rule set before its last rule.
     */
    public boolean isStopped() {
        return stopCondition != null;
    }

    /**
     * @return the stop condition that stopped the rule set, or null.
     */
    public Condition getStopCondition() {
        return stopCondition;
    }

    /**
     * @return the run of the rule after which the rule set stopped, or null when it did not stop.
     */
    public RuleRun getStoppedAfter() {
        return stoppedAfter;
    }

    /**
     * @return the rule set's execution status at its end; null when it did not finish.
     */
    public RuleSetExecutionStatus getStatus() {
        return status;
    }

    /**
     * @return whether the rule set's initializer ran and finished (false when it has none, or it threw).
     */
    public boolean isInitializerRun() {
        return initializerRun;
    }

    /**
     * @return whether the rule set's finalizer ran and finished (false when it has none, or it threw).
     */
    public boolean isFinalizerRun() {
        return finalizerRun;
    }

    /**
     * @return whether the rule set's result extractor ran and finished.
     */
    public boolean isResultExtracted() {
        return resultExtracted;
    }

    /**
     * @return the runs of the rule set's own rules, in order (not those of rule sets run inside it).
     */
    public List<RuleRun> getRuleRuns() {
        return getChildren().stream().filter(RuleRun.class::isInstance).map(RuleRun.class::cast).toList();
    }

    void setPreCondition(boolean preCondition) {
        this.preCondition = preCondition;
    }

    void stop(Condition stopCondition, RuleRun stoppedAfter) {
        this.stopCondition = stopCondition;
        this.stoppedAfter = stoppedAfter;
    }

    void setStatus(RuleSetExecutionStatus status) {
        this.status = status;
    }

    void markInitializerRun() {
        this.initializerRun = true;
    }

    void markFinalizerRun() {
        this.finalizerRun = true;
    }

    void markResultExtracted() {
        this.resultExtracted = true;
    }

    @Override
    String kind() {
        return "ruleSet";
    }

    @Override
    String details() {
        StringBuilder result = new StringBuilder();
        if (Boolean.FALSE.equals(preCondition)) result.append("pre-condition false");
        if (initializerRun) result.append(result.isEmpty() ? "" : ", ").append("initializer ran");
        if (stoppedAfter != null) result.append(result.isEmpty() ? "" : ", ").append("stopped after ").append(stoppedAfter.getName());
        if (finalizerRun) result.append(result.isEmpty() ? "" : ", ").append("finalizer ran");
        if (getException() != null) result.append(result.isEmpty() ? "" : ", ").append("error: ").append(RuleTrace.describe(getException()));
        if (!isFinished()) result.append(result.isEmpty() ? "" : ", ").append("did not finish");
        return result.toString();
    }

    @Override
    public String toString() {
        return "RuleSetRun{" + getName() + "}";
    }
}
