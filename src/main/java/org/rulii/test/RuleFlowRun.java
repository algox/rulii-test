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

import org.rulii.ruleflow.RuleFlow;
import org.rulii.ruleflow.command.RuleFlowCommand;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * One run of a rule flow.
 *
 * @author Max Arulananthan
 * @since 2.4
 */
public final class RuleFlowRun extends TraceEntry {

    private final RuleFlow<?> ruleFlow;
    private final List<RuleFlowCommand> commands = new ArrayList<>();
    private final List<Exception> handledExceptions = new ArrayList<>();
    private boolean earlyExit;
    private Object earlyExitResult;
    private boolean finalizerRun;
    private boolean resultExtracted;

    RuleFlowRun(RuleFlow<?> ruleFlow, String threadName) {
        super(ruleFlow.getName(), threadName);
        this.ruleFlow = ruleFlow;
    }

    /**
     * @return the rule flow.
     */
    public RuleFlow<?> getRuleFlow() {
        return ruleFlow;
    }

    /**
     * @return the commands the flow ran, in order.
     */
    public List<RuleFlowCommand> getCommands() {
        return Collections.unmodifiableList(commands);
    }

    /**
     * @return the exceptions the flow's handlers dealt with, in order.
     */
    public List<Exception> getHandledExceptions() {
        return Collections.unmodifiableList(handledExceptions);
    }

    /**
     * @return whether the flow left early through an exit.
     */
    public boolean isEarlyExit() {
        return earlyExit;
    }

    /**
     * @return the result the flow exited early with, or null.
     */
    public Object getEarlyExitResult() {
        return earlyExitResult;
    }

    /**
     * @return whether the flow's finalizer ran and finished (false when it has none, or it threw).
     */
    public boolean isFinalizerRun() {
        return finalizerRun;
    }

    /**
     * @return whether the flow's result extractor ran and finished (false when it has none).
     */
    public boolean isResultExtracted() {
        return resultExtracted;
    }

    void markFinalizerRun() {
        this.finalizerRun = true;
    }

    void markResultExtracted() {
        this.resultExtracted = true;
    }

    void addCommand(RuleFlowCommand command) {
        commands.add(command);
    }

    void addHandledException(Exception e) {
        handledExceptions.add(e);
    }

    void exitEarly(Object result) {
        this.earlyExit = true;
        this.earlyExitResult = result;
    }

    @Override
    String kind() {
        return "ruleFlow";
    }

    @Override
    String details() {
        StringBuilder result = new StringBuilder();
        if (earlyExit) result.append("exited early");
        if (finalizerRun) result.append(result.isEmpty() ? "" : ", ").append("finalizer ran");
        if (!handledExceptions.isEmpty()) result.append(result.isEmpty() ? "" : ", ").append("handled ").append(handledExceptions.size()).append(handledExceptions.size() == 1 ? " exception" : " exceptions");
        if (getException() != null) result.append(result.isEmpty() ? "" : ", ").append("error: ").append(RuleTrace.describe(getException()));
        if (!isFinished()) result.append(result.isEmpty() ? "" : ", ").append("did not finish");
        return result.toString();
    }

    @Override
    public String toString() {
        return "RuleFlowRun{" + getName() + "}";
    }
}
