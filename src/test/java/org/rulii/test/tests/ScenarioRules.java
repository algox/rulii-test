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

import org.rulii.bind.Binding;
import org.rulii.context.RuleContext;
import org.rulii.decisiontable.DecisionTable;
import org.rulii.decisiontable.HitPolicy;
import org.rulii.decisiontable.NoMatchPolicy;
import org.rulii.rule.Rule;
import org.rulii.ruleflow.RuleFlow;
import org.rulii.ruleset.RuleSet;
import org.rulii.test.scenario.Scenarios;
import org.rulii.validation.RuleViolations;
import org.rulii.validation.rules.Validators;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.rulii.model.action.Actions.action;
import static org.rulii.model.condition.Conditions.condition;
import static org.rulii.model.function.Functions.function;
import static org.rulii.validation.rules.Validators.binding;

/**
 * What the scenario tests run: a rule, a rule set of validators, decision tables and a rule flow.
 */
final class ScenarioRules {

    enum Tier { BRONZE, SILVER, GOLD }

    enum Renewal { RENEW, LAPSED, NONE }

    /** Free shipping in the UK from 50: sets the caller's {@code shipping} to zero. */
    static final Rule FREE_SHIPPING = Rule.builder().name("FreeShipping")
            .given(condition((BigDecimal total, String country) -> total.compareTo(new BigDecimal("50")) >= 0 && "UK".equals(country)))
            .then(action((Binding<BigDecimal> shipping) -> shipping.setValue(BigDecimal.ZERO)))
            .build();

    static final RuleSet<?> SIGNUP = RuleSet.builder().with("Signup")
            .param("age", Integer.class)
            .param("email", String.class)
            .rule(Validators.min(binding("age"), 18L).errorCode("age.tooYoung").build())
            .rule(Validators.notNull(binding("email")).errorCode("email.missing").build())
            .build();

    /** {@link #SIGNUP} with the violations its validators report to, made afresh for each row. */
    static Scenarios signup() {
        return Scenarios.of(SIGNUP).given(ruleViolations -> new RuleViolations());
    }

    static final DecisionTable SHIPPING = DecisionTable.builder().with("Shipping")
            .input("tier", String.class)
            .input("total", BigDecimal.class)
            .output("discount", BigDecimal.class)
            .output("reason", String.class)
            .noMatch(NoMatchPolicy.ERROR)
            .rows("""
                | id     | tier   | total  | discount | reason    |
                | gold   | GOLD   | -      | 0.10     | gold tier |
                | bigSpd | SILVER | >= 500 | 0.05     | big spend |
                | silver | SILVER | < 500  | 0.02     | silver    |
                """)
            .build();

    static final DecisionTable FLAGS = DecisionTable.builder().with("Flags")
            .hitPolicy(HitPolicy.COLLECT)
            .input("amount", BigDecimal.class)
            .output("flag", String.class)
            .rows("""
                | amount   | flag   |
                | > 1000   | review |
                | > 100000 | board  |
                """)
            .build();

    /** Renewal: what to do about a plan that expires on a date, as of the context's clock; sets the caller's {@code notice}. */
    static final RuleFlow<Renewal> RENEWAL = RuleFlow.builder().name("Renewal")
            .param("expires", LocalDate.class)
            .bind("decision", Renewal.NONE)
            .execute(action((LocalDate expires, Binding<Renewal> decision, Binding<String> notice, RuleContext ruleContext) -> {
                LocalDate today = LocalDate.now(ruleContext.getClock());
                if (expires.isBefore(today)) {
                    decision.setValue(Renewal.LAPSED);
                    notice.setValue("expired notice");
                } else if (!expires.isAfter(today.plusDays(30))) {
                    decision.setValue(Renewal.RENEW);
                    notice.setValue("30-day notice");
                } else {
                    decision.setValue(Renewal.NONE);
                }
            }))
            .returning(function((Renewal decision) -> decision))
            .build();

    /** Always passes and touches nothing: for looking at the bindings a row made. */
    static final Rule ANY = Rule.builder().name("Any").given(condition(() -> true)).build();

    static final Rule DIVIDE = Rule.builder().name("Divide")
            .given(condition((Integer total, Integer count) -> total / count > 0))
            .build();

    private ScenarioRules() {
        super();
    }
}
