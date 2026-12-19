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
package org.rulii.test.assertion;

import org.rulii.trace.record.RuleRun;
import org.rulii.trace.record.RuleTrace;

import java.util.List;

/**
 * Follows {@link RuleTraceAssert#ran(String...)}: the order the rules ran in.
 *
 * @author Max Arulananthan
 * @since 2.4
 */
public final class RunOrderAssert {

    private final List<String> ruleNames;
    private final RuleTrace trace;
    private final RuleTraceAssert parent;

    RunOrderAssert(List<String> ruleNames, RuleTrace trace, RuleTraceAssert parent) {
        super();
        this.ruleNames = List.copyOf(ruleNames);
        this.trace = trace;
        this.parent = parent;
    }

    /**
     * Asserts the rules started in the given order: each one's first run after the previous one's. Other rules may
     * run in between.
     *
     * @return the trace's assertions, to go on.
     */
    public RuleTraceAssert inOrder() {
        int previous = 0;
        String previousName = null;
        for (String name : ruleNames) {
            int position = trace.getRuleRuns(name).stream().mapToInt(RuleRun::getPosition)
                    .filter(p -> p > 0).min().orElse(0);
            if (position <= previous) {
                Failures.fail("Expected rule [" + name + "] to run after rule [" + previousName + "], but it ran "
                        + "before it.", "Run", trace);
            }
            previous = position;
            previousName = name;
        }
        return parent;
    }

    /**
     * @return the trace's assertions, to go on without checking the order.
     */
    public RuleTraceAssert and() {
        return parent;
    }
}
