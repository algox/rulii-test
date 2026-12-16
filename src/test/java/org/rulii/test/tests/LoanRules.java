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
package org.rulii.test.tests;

import org.rulii.bind.Bindings;
import org.rulii.decisiontable.DecisionTable;
import org.rulii.decisiontable.HitPolicy;
import org.rulii.rule.Rule;
import org.rulii.ruleset.RuleSet;
import org.rulii.ruleset.RuleSetConditions;

import java.math.BigDecimal;
import java.util.List;

import static org.rulii.model.action.Actions.action;
import static org.rulii.model.condition.Conditions.condition;

/**
 * Rules the tests run: a loan application checked by a rule set, and decision tables for the rate.
 */
final class LoanRules {

    static final Rule HAS_NAME = Rule.builder().name("hasName")
            .given(condition((String name) -> name != null && !name.isBlank()))
            .build();

    static final Rule ADULT = Rule.builder().name("adult")
            .given(condition((Integer age) -> age >= 18))
            .otherwise(action((List<String> notes) -> notes.add("too young")))
            .build();

    static final Rule VIP = Rule.builder().name("vip")
            .preCondition(condition((String tier) -> !tier.isEmpty()))
            .given(condition((String tier) -> tier.equals("GOLD")))
            .then(action((Bindings bindings) -> bindings.setValue("fastTrack", true)))
            .build();

    static final RuleSet<?> ELIGIBILITY = RuleSet.builder().with("Eligibility")
            .rule(HAS_NAME).rule(ADULT).rule(VIP)
            .stopCondition(RuleSetConditions.stopWhenOneFails())
            .build();

    static final DecisionTable RATE = DecisionTable.builder().with("Rate")
            .input("tier", String.class)
            .input("amount", BigDecimal.class)
            .output("rate", BigDecimal.class)
            .rows("""
                | id     | tier   | amount    | rate |
                | gold   | GOLD   | -         | 3.9  |
                | big    | -      | >= 100000 | 4.5  |
                | normal | SILVER | -         | 5.2  |
                """)
            .build();

    static final DecisionTable RATE_WITH_DEFAULT = DecisionTable.builder().with("RateWithDefault")
            .input("tier", String.class)
            .output("rate", BigDecimal.class, "6.0")
            .rows("""
                | tier | rate |
                | GOLD | 3.9  |
                """)
            .build();

    static final DecisionTable FLAGS = DecisionTable.builder().with("Flags")
            .hitPolicy(HitPolicy.COLLECT)
            .input("amount", BigDecimal.class)
            .output("flag", String.class)
            .rows("""
                | amount     | flag   |
                | > 1000     | review |
                | > 100000   | board  |
                | < 0        | refund |
                """)
            .build();

    private LoanRules() {
        super();
    }
}
