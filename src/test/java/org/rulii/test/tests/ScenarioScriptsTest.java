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
import org.rulii.test.scenario.ScenarioResult;
import org.rulii.test.scenario.ScenarioTable;
import org.rulii.test.scenario.Scenarios;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Expectation scripts: in a value column and in {@code check?}, over the run's bindings, the result, the
 * exception, the violations, the trace and a table's outputs; a false one says what it read.
 */
class ScenarioScriptsTest {

    ScenarioScriptsTest() {
        super();
    }

    private static void allPass(ScenarioTable table) {
        for (ScenarioResult result : table.run()) assertTrue(result.isPassed(), result.report());
    }

    @Test
    void aScriptInAValueColumn() {
        allPass(Scenarios.of(ScenarioRules.SHIPPING).language("jakarta-el").table("""
                | tier   | total | discount?             | reason?                         |
                | SILVER | 500   | = ${discount > 0.04}  | = ${reason.startsWith('big')}   |
                """));
    }

    @Test
    void checkSeesTheResultTheTraceAndTheOutputs() {
        allPass(Scenarios.of(ScenarioRules.SHIPPING).language("jakarta-el").table("""
                | scenario | tier   | total | check?                                      |
                | outputs  | SILVER | 500   | = ${discount > 0.04 && reason == 'big spend'} |
                | result   | GOLD   | 1     | = ${result.matched()}                       |
                | trace    | GOLD   | 1     | = ${trace.getDecisionTableRuns().size() == 1} |
                """));
    }

    @Test
    void checkSeesTheExceptionAndTheViolations() {
        allPass(Scenarios.of(ScenarioRules.DIVIDE).language("jakarta-el").table("""
                | total:Integer | count:Integer | throws?          | check?                                       |
                | 1             | 0             | ArithmeticException | = ${exception.message.contains('Divide')} |
                """));
        allPass(Scenarios.of(ScenarioRules.SIGNUP).language("jakarta-el").table("""
                | age | email | check?                                                     |
                | 12  | a@b   | = ${violations.size() == 1 && violations[0].errorCode == 'age.tooYoung'} |
                """));
    }

    @Test
    void theRunsOwnBindingsComeFirst() {
        allPass(Scenarios.of(ScenarioRules.ANY).language("jakarta-el").given(result -> "mine").table("""
                | a | check?                  |
                | 1 | = ${result == 'mine'}   |
                """));
    }

    @Test
    void scriptsInTheListColumns() {
        allPass(Scenarios.of(ScenarioRules.SIGNUP).language("jakarta-el").table("""
                | age | email | violations?                 |
                | 12  | null  | = ${violations.size() == 2} |
                """));
        allPass(Scenarios.of(ScenarioRules.FLAGS).language("jakarta-el").table("""
                | amount | row?                              |
                | 200000 | = ${result.getMatches().size() == 2} |
                """));
        allPass(Scenarios.of(ScenarioRules.DIVIDE).language("jakarta-el").table("""
                | total:Integer | count:Integer | throws?               |
                | 1             | 0             | = ${exception != null} |
                """));
    }

    @Test
    void aFalseScriptSaysWhatItRead() {
        List<String> failures = Scenarios.of(ScenarioRules.FREE_SHIPPING).language("jakarta-el")
                .given(shipping -> new BigDecimal("4.99"))
                .table("""
                    | total | country | check?                                 |
                    | 10    | UK      | = ${shipping == 0 && country == 'UK'}  |
                    """).run().get(0).getFailures();
        assertEquals(List.of("check?  = ${shipping == 0 && country == 'UK'}  was false; it read shipping = 4.99 (BigDecimal)"), failures);
    }

    @Test
    void aScriptThatFails() {
        List<String> failures = Scenarios.of(ScenarioRules.ANY).language("jakarta-el").table("""
                | a | check?               |
                | 1 | = ${a.noSuchThing()} |
                """).run().get(0).getFailures();
        assertEquals(1, failures.size());
        assertTrue(failures.get(0).startsWith("check?  = ${a.noSuchThing()}  failed: "), failures.get(0));
    }

    @Test
    void javaScriptsToo() {
        allPass(Scenarios.of(ScenarioRules.SHIPPING).language("java").table("""
                | tier   | total | discount?                                                  |
                | SILVER | 500   | = ((java.math.BigDecimal) ctx.discount).signum() > 0       |
                """));
    }
}
