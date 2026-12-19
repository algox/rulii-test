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

import org.rulii.decisiontable.Decision;
import org.rulii.test.assertion.DecisionAssert;
import org.rulii.test.assertion.RuleTraceAssert;
import org.rulii.trace.record.RuleTrace;

/**
 * Entry point of the assertions. They throw {@link AssertionError}, so they work with any test framework.
 *
 * <pre>{@code
 * import static org.rulii.test.RuliiAssertions.assertThat;
 *
 * RuleTrace trace = Ruler.run(eligibility, age -> 17);
 * assertThat(trace).rule("adult").failed().ranOtherwise();
 * assertThat(trace).ruleSet("Eligibility").stoppedAfter("adult");
 *
 * Decision decision = Ruler.run(rates, tier -> "GOLD").getResult();
 * assertThat(decision).matchedRow("gold").output("rate", 3.9);
 * }</pre>
 *
 * @author Max Arulananthan
 * @since 2.4
 */
public final class RuliiAssertions {

    private RuliiAssertions() {
        super();
    }

    /**
     * @param trace a trace from {@link Ruler}; must not be null.
     * @return assertions on it.
     */
    public static RuleTraceAssert assertThat(RuleTrace trace) {
        return new RuleTraceAssert(trace);
    }

    /**
     * @param decision a decision table's decision; must not be null.
     * @return assertions on it.
     */
    public static DecisionAssert assertThat(Decision decision) {
        return new DecisionAssert(decision);
    }
}
