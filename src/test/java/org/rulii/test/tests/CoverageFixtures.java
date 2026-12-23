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

import org.junit.jupiter.api.Test;
import org.junit.platform.suite.api.AfterSuite;
import org.junit.platform.suite.api.SelectClasses;
import org.junit.platform.suite.api.Suite;
import org.rulii.registry.RuleRegistry;
import org.rulii.rule.Rule;
import org.rulii.ruleset.RuleSet;
import org.rulii.test.coverage.RuliiCoverage;

import java.util.function.Supplier;

import static org.rulii.model.action.Actions.action;
import static org.rulii.model.condition.Conditions.condition;

/**
 * Rules and test classes for the coverage tests. The test classes here are run only by a JUnit launcher inside
 * {@code CoverageListenerTest}: their names are not ones the build runs on its own.
 *
 * @author Max Arulananthan
 * @since 2.4
 */
public final class CoverageFixtures {

    public static final Rule ADULT = Rule.builder().name("covFixAdult")
            .given(condition((Integer age) -> age >= 18))
            .otherwise(action(() -> {}))
            .build();

    public static final Rule IDLE = Rule.builder().name("covFixIdle").given(condition(() -> true)).build();

    public static final RuleSet<?> CHECKS = RuleSet.builder().with("covFixChecks").rule(ADULT).build();

    public static final RuleRegistry REGISTRY = RuleRegistry.builder().register(CHECKS).register(IDLE).build();

    private CoverageFixtures() {
        super();
    }

    /** What the test run measures, as {@code rulii.coverage.targets} names it. */
    public static class Targets implements Supplier<RuleRegistry> {

        public Targets() {
            super();
        }

        @Override
        public RuleRegistry get() {
            return REGISTRY;
        }
    }

    /** A targets class that supplies the wrong thing. */
    public static class WrongTargets implements Supplier<String> {

        public WrongTargets() {
            super();
        }

        @Override
        public String get() {
            return "registry";
        }
    }

    private static RuleRegistry broken() {
        throw new IllegalStateException("rule [adult] is broken");
    }

    /** A targets class whose own static field fails. */
    public static class FailingFieldTargets implements Supplier<RuleRegistry> {

        private static final RuleRegistry RULES = broken();

        public FailingFieldTargets() {
            super();
        }

        @Override
        public RuleRegistry get() {
            return RULES;
        }
    }

    /** A targets class whose rules are in a class with a static field that fails. */
    public static class FailingRulesTargets implements Supplier<RuleRegistry> {

        private static class Rules {
            private static final RuleRegistry ALL = broken();
        }

        public FailingRulesTargets() {
            super();
        }

        @Override
        public RuleRegistry get() {
            return Rules.ALL;
        }
    }

    /** A test class whose test runs the rule set both ways. */
    public static class FixtureRun {

        public FixtureRun() {
            super();
        }

        @Test
        void runsTheChecks() {
            CHECKS.run(age -> 30);
            CHECKS.run(age -> 10);
        }
    }

    /** A suite over {@link FixtureRun} with the coverage gate after it. */
    @Suite
    @SelectClasses(FixtureRun.class)
    public static class GateSuite {

        public GateSuite() {
            super();
        }

        @AfterSuite
        static void coverage() {
            RuliiCoverage.verify();
        }
    }
}
