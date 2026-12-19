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

import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.rulii.context.RuleContextOptions;
import org.rulii.test.scenario.ScenarioResult;
import org.rulii.test.scenario.ScenarioTable;
import org.rulii.test.scenario.Scenarios;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Scenario tables against each kind of target, every expectation holding: run as JUnit dynamic tests (as a user
 * writes them), and checked through {@code run()} so a table that silently checks nothing would fail here.
 */
class ScenarioTargetsTest {

    static final RuleContextOptions FIXED_CLOCK = RuleContextOptions.builder().standard()
            .clock(Clock.fixed(Instant.parse("2026-12-19T09:00:00Z"), ZoneOffset.UTC)).build();

    ScenarioTargetsTest() {
        super();
    }

    private static ScenarioTable freeShipping() {
        return Scenarios.of(ScenarioRules.FREE_SHIPPING)
                .given(shipping -> new BigDecimal("4.99"))
                .table("""
                    | scenario              | total | country | status? | shipping? |
                    |-----------------------|-------|---------|---------|-----------|
                    | UK over the threshold | 50.00 | UK      | PASS    | 0         |
                    | UK under              | 49.99 | UK      | FAIL    | 4.99      |
                    | not UK                | 120   | FR      | FAIL    | 4.99      |
                    """);
    }

    private static ScenarioTable signup() {
        return Scenarios.of(ScenarioRules.SIGNUP).table("""
                | scenario      | age | email          | violations?                 |
                |---------------|-----|----------------|-----------------------------|
                | valid         | 30  | jo@example.com | -                           |
                | too young     | 16  | jo@example.com | age.tooYoung                |
                | email null    | 30  | null           | email.missing               |
                | both          | 12  | null           | email.missing, age.tooYoung |
                """);
    }

    private static ScenarioTable shipping() {
        return Scenarios.of(ScenarioRules.SHIPPING).table("""
                | scenario          | tier   | total  | discount?    | reason?   | row?   | throws?                |
                |-------------------|--------|--------|--------------|-----------|--------|------------------------|
                | gold any total    | GOLD   | 1      | 0.1          | gold tier | gold   | -                      |
                | silver at 500     | SILVER | 500    | >= 0.05      | big spend | bigSpd |                        |
                | silver just under | SILVER | 499.99 | [0.01..0.03] | not(null) | silver |                        |
                | bronze: no row    | BRONZE | 10     |              |           |        | DecisionTableException |
                """);
    }

    private static ScenarioTable flags() {
        return Scenarios.of(ScenarioRules.FLAGS).table("""
                | scenario | amount | row?                 |
                | small    | 10     | -                    |
                | big      | 5000   | row1                 |
                | huge     | 200000 | Flags_row2, row1     |
                """);
    }

    private static ScenarioTable renewal() {
        return Scenarios.of(ScenarioRules.RENEWAL)
                .with(FIXED_CLOCK)
                .given(notice -> "")
                .table("""
                    | scenario         | expires    | result? | notice?        |
                    |------------------|------------|---------|----------------|
                    | due in 30 days   | 2027-01-18 | RENEW   | 30-day notice  |
                    | already expired  | 2026-12-01 | LAPSED  | expired notice |
                    | not due          | 2027-03-01 | NONE    | ""             |
                    """);
    }

    @TestFactory
    Stream<DynamicTest> aRule() {
        return freeShipping().tests();
    }

    @TestFactory
    Stream<DynamicTest> aValidatingRuleSet() {
        return signup().tests();
    }

    @TestFactory
    Stream<DynamicTest> aDecisionTable() {
        return shipping().tests();
    }

    @TestFactory
    Stream<DynamicTest> aCollectTable() {
        return flags().tests();
    }

    @TestFactory
    Stream<DynamicTest> aRuleFlowWithAFixedClock() {
        return renewal().tests();
    }

    @Test
    void everyTablePassesAndChecksWhatItSays() {
        for (ScenarioTable table : List.of(freeShipping(), signup(), shipping(), flags(), renewal())) {
            List<ScenarioResult> results = table.run();
            assertEquals(table.size(), results.size());
            for (ScenarioResult result : results) assertTrue(result.isPassed(), result.report());
            table.verify();
        }
    }

    @Test
    void testsAreNamedByScenarioAndLine() {
        List<String> names = freeShipping().tests().map(DynamicTest::getDisplayName).toList();
        assertEquals(List.of("UK over the threshold [line 3]", "UK under [line 4]", "not UK [line 5]"), names);
    }

    @Test
    void eachRowHasItsOwnTrace() {
        List<ScenarioResult> results = freeShipping().run();
        assertTrue(results.get(0).getTrace().toString().contains("FreeShipping"), results.get(0).getTrace().toString());
        assertTrue(results.get(0).getTrace() != results.get(1).getTrace());
        assertEquals("50.00 (BigDecimal)", results.get(0).getInputs().get("total"), "typed by the rule's own parameter");
        assertEquals("\"UK\"", results.get(0).getInputs().get("country"));
    }
}
