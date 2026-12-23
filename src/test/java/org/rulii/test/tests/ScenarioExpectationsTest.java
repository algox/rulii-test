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
import org.rulii.convert.ConverterRegistry;
import org.rulii.decisiontable.CellTest;
import org.rulii.model.function.Function;
import org.rulii.rule.Rule;
import org.rulii.ruleset.RuleSet;
import org.rulii.test.scenario.ScenarioResult;
import org.rulii.test.scenario.ScenarioTable;
import org.rulii.test.scenario.Scenarios;
import org.rulii.validation.rules.Validators;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.rulii.model.condition.Conditions.condition;

/**
 * Expectations that do not hold: each kind fails its row with a message saying what was expected and found, and
 * every expectation of a row is checked.
 */
class ScenarioExpectationsTest {

    ScenarioExpectationsTest() {
        super();
    }

    private static List<String> failures(ScenarioTable table) {
        List<ScenarioResult> results = table.run();
        assertEquals(1, results.size());
        assertFalse(results.get(0).isPassed(), "expected the row to fail");
        return results.get(0).getFailures();
    }

    @Test
    void aValueThatDiffersSaysBoth() {
        List<String> failures = failures(Scenarios.of(ScenarioRules.SHIPPING).table("""
                | tier   | total | discount? | reason? |
                | SILVER | 500   | 0.02      | silver  |
                """));
        assertEquals(List.of("discount?  expected 0.02  but was 0.05 (BigDecimal)",
                "reason?  expected silver  but was \"big spend\""), failures, "both checked");
    }

    @Test
    void comparisonsRangesListsAndNot() {
        List<String> failures = failures(Scenarios.of(ScenarioRules.SHIPPING).table("""
                | tier   | total | discount?    | reason?            | row?           |
                | SILVER | 500   | [0.06..0.09] | gold tier, silver  | gold           |
                """));
        assertEquals(List.of("discount?  expected [0.06..0.09]  but was 0.05 (BigDecimal)",
                "reason?  expected gold tier, silver  but was \"big spend\"",
                "row?  expected [gold]  but matched [bigSpd]"), failures);
        assertTrue(Scenarios.of(ScenarioRules.SHIPPING).table("""
                | tier   | total | discount? | reason?         |
                | SILVER | 500   | < 0.06    | not(gold tier)  |
                """).run().get(0).isPassed());
    }

    @Test
    void aBindingThatIsNotThereAfterTheRun() {
        List<String> failures = failures(Scenarios.of(ScenarioRules.FREE_SHIPPING).given(shipping -> BigDecimal.ONE).table("""
                | total | country | shiping? |
                | 60    | UK      | 0        |
                """));
        assertEquals(List.of("shiping?  no binding named [shiping] after the run"), failures);
    }

    @Test
    void nullExpectedAndFound() {
        ScenarioTable table = Scenarios.of(ScenarioRules.FREE_SHIPPING).given(shipping -> (BigDecimal) null).table("""
                | scenario  | total | country | shipping? |
                | is null   | 10    | UK      | null      |
                | expected  | 10    | UK      | 4.99      |
                | not null  | 10    | UK      | not(null) |
                """);
        List<ScenarioResult> results = table.run();
        assertTrue(results.get(0).isPassed(), results.get(0).report());
        assertEquals(List.of("shipping?  expected 4.99  but was null"), results.get(1).getFailures());
        assertEquals(List.of("shipping?  expected not(null)  but was null"), results.get(2).getFailures());
    }

    @Test
    void aCellThatCannotBeReadForTheValueFound() {
        List<String> failures = failures(Scenarios.of(ScenarioRules.FREE_SHIPPING).given(shipping -> BigDecimal.ONE).table("""
                | total | country | shipping? |
                | 10    | UK      | lots      |
                """));
        assertEquals(1, failures.size());
        assertTrue(failures.get(0).startsWith("shipping?  cannot read [lots] for a BigDecimal value ("), failures.get(0));
        assertTrue(failures.get(0).endsWith("the value was 1 (BigDecimal); a script (= ...) can test it"), failures.get(0));
    }

    @Test
    void aRulesStatus() {
        List<String> failures = failures(Scenarios.of(ScenarioRules.FREE_SHIPPING).given(shipping -> BigDecimal.ONE).table("""
                | total | country | status? |
                | 10    | UK      | PASS    |
                """));
        assertEquals(List.of("status?  expected PASS  but was FAIL"), failures);
        assertTrue(Scenarios.of(ScenarioRules.FREE_SHIPPING).given(shipping -> BigDecimal.ONE).table("""
                | total | country | status?        |
                | 10    | UK      | FAIL, SKIPPED  |
                """).run().get(0).isPassed(), "a list: any of");
    }

    @Test
    void aNullValueIsTestedAsADecisionTableTestsIt() {
        Function<Object> nothing = Function.builder().with((Integer a) -> (Object) null).build();
        ConverterRegistry registry = ConverterRegistry.builder().build();
        Map<String, Class<?>> cells = new LinkedHashMap<>();
        for (String cell : List.of("null", "0", "> 5", "[1..5]", "not(0)", "not(null)", "null, 0", "0, null", "1, 2",
                "not(> 5)", "not([9..10])")) cells.put(cell, Integer.class);
        for (String cell : List.of("GOLD", "not(GOLD)", "GOLD, null", "GOLD, SILVER")) cells.put(cell, String.class);

        cells.forEach((cell, type) -> {
            ScenarioResult result = Scenarios.of(nothing).table("| a | result? |\n| 1 | " + cell + " |").run().get(0);
            assertEquals(CellTest.parse(cell, type, null, registry).test(null, null), result.isPassed(), cell + ": " + result.report());
            if (!result.isPassed()) assertEquals(List.of("result?  expected " + cell + "  but was null"), result.getFailures());
        });
    }

    @Test
    void aValidatingRuleSetNeedsNoRuleViolationsBinding() {
        RuleSet<?> signup = RuleSet.builder().with("Validating")
                .rule(Validators.notNull(Validators.binding("email")).errorCode("email.missing").build())
                .validating()
                .build();
        for (ScenarioResult result : Scenarios.of(signup).table("""
                | email:String | violations?   | throws?             |
                | a@b          | -             | -                   |
                | null         | email.missing | ValidationException |
                """).run()) assertTrue(result.isPassed(), result.report());
    }

    @Test
    void violationsCompareAsSets() {
        ScenarioTable table = ScenarioRules.signup().table("""
                | scenario | age | email | violations?   |
                | missing  | 30  | null  | -             |
                | extra    | 12  | null  | age.tooYoung  |
                | none     | 30  | a@b   | age.tooYoung  |
                """);
        List<ScenarioResult> results = table.run();
        assertEquals(List.of("violations?  expected none  but were [email.missing]"), results.get(0).getFailures());
        assertEquals(List.of("violations?  expected [age.tooYoung]  but were [age.tooYoung, email.missing]"), results.get(1).getFailures());
        assertEquals(List.of("violations?  expected [age.tooYoung]  but were none"), results.get(2).getFailures());
    }

    @Test
    void exceptions() {
        ScenarioTable table = Scenarios.of(ScenarioRules.DIVIDE).table("""
                | scenario     | total:Integer | count:Integer | throws?                 |
                | by cause     | 1             | 0             | ArithmeticException     |
                | by full name | 1             | 0             | java.lang.ArithmeticException |
                | superclass   | 1             | 0             | RuntimeException        |
                | any of       | 1             | 0             | IllegalStateException, ArithmeticException |
                | wrong type   | 1             | 0             | IllegalStateException   |
                | expected one | 4             | 2             | ArithmeticException     |
                | expected none| 1             | 0             | -                       |
                | not checked  | 4             | 2             |                         |
                """);
        List<ScenarioResult> results = table.run();
        for (int i = 0; i < 4; i++) assertTrue(results.get(i).isPassed(), results.get(i).report());
        assertTrue(results.get(4).getFailures().get(0).startsWith("throws?  expected IllegalStateException  but the run threw org.rulii.model.UnrulyException: Rule(Divide) Condition failed."),
                results.get(4).getFailures().toString());
        assertEquals(List.of("throws?  expected ArithmeticException  but the run threw nothing"), results.get(5).getFailures());
        assertTrue(results.get(6).getFailures().get(0).startsWith("throws?  expected none  but the run threw "), results.get(6).getFailures().toString());
        assertTrue(results.get(7).isPassed());
    }

    @Test
    void aRunThatThrowsUnexpectedlyFails() {
        List<String> failures = failures(Scenarios.of(ScenarioRules.DIVIDE).table("""
                | total:Integer | count:Integer |
                | 1             | 0             |
                """));
        assertEquals(1, failures.size());
        assertTrue(failures.get(0).startsWith("the run threw org.rulii.model.UnrulyException: Rule(Divide) Condition failed."), failures.get(0));
    }

    @Test
    void theRowsOfATable() {
        ScenarioTable table = Scenarios.of(ScenarioRules.FLAGS).table("""
                | scenario  | amount | row?             |
                | too few   | 200000 | row1             |
                | none      | 10     | row1             |
                | not none  | 5000   | -                |
                | rule name | 5000   | Flags_row1       |
                """);
        List<ScenarioResult> results = table.run();
        assertEquals(List.of("row?  expected [row1]  but matched [row1, row2]"), results.get(0).getFailures());
        assertEquals(List.of("row?  expected [row1]  but matched no row"), results.get(1).getFailures());
        assertEquals(List.of("row?  expected no row  but matched [row1]"), results.get(2).getFailures());
        assertTrue(results.get(3).isPassed());
    }

    @Test
    void outputsAreMissingWhenTheTableThrew() {
        List<String> failures = failures(Scenarios.of(ScenarioRules.SHIPPING).table("""
                | tier   | total | discount? | row? | throws?                |
                | BRONZE | 1     | 0.1       | gold | DecisionTableException |
                """));
        assertEquals(List.of("discount?  no decision: the run threw", "row?  no decision: the run threw"), failures);
    }

    @Test
    void theRunsResult() {
        ScenarioTable table = Scenarios.of(ScenarioRules.RENEWAL).with(ScenarioTargetsTest.FIXED_CLOCK).given(notice -> "").table("""
                | expires    | result? |
                | 2027-01-18 | LAPSED  |
                """);
        assertEquals(List.of("result?  expected LAPSED  but was RENEW"), table.run().get(0).getFailures());
    }

    @Test
    void verifyListsEveryFailingRow() {
        ScenarioTable table = Scenarios.of(ScenarioRules.SHIPPING).table("""
                | scenario | tier   | total | discount? |
                | ok       | GOLD   | 1     | 0.1       |
                | wrong    | SILVER | 1     | 0.5       |
                | wronger  | SILVER | 900   | 0.5       |
                """);
        AssertionError e = assertThrows(AssertionError.class, table::verify);
        String message = e.getMessage();
        assertTrue(message.startsWith("2 of 3 scenarios failed"), message);
        assertTrue(message.contains("Scenario wrong [line 3] failed:"), message);
        assertTrue(message.contains("Scenario wronger [line 4] failed:"), message);
        assertFalse(message.contains("Scenario ok"), message);
        assertTrue(message.contains("Inputs: tier = \"SILVER\", total = 900 (BigDecimal)"), message);
        assertTrue(message.contains("Trace:"), message);
    }

    @Test
    void aFailingDynamicTestThrowsTheReport() throws Throwable {
        var test = Scenarios.of(ScenarioRules.SHIPPING).table("""
                | scenario | tier   | total | discount? |
                | wrong    | SILVER | 1     | 0.5       |
                """).tests().findFirst().orElseThrow();
        assertEquals("wrong [line 2]", test.getDisplayName());
        AssertionError e = assertThrows(AssertionError.class, () -> test.getExecutable().execute());
        assertTrue(e.getMessage().startsWith("Scenario wrong [line 2] failed:"), e.getMessage());
    }

    @Test
    void theReportListsEveryCheckLinedUpAndTheGivenBindings() {
        ScenarioResult result = Scenarios.of(ScenarioRules.FREE_SHIPPING).given(shipping -> new BigDecimal("4.99")).table("""
                | scenario | total | country | status? | shipping? |
                | UK 60    | 60    | UK      | FAIL    | 0         |
                """).run().get(0);
        assertEquals(List.of("status?  expected FAIL  but was PASS"), result.getFailures());
        assertEquals(List.of("status?  expected FAIL  but was PASS", "shipping?  0  ok"), result.getChecks());
        String nl = System.lineSeparator();
        assertTrue(result.report().startsWith("Scenario UK 60 [line 2] failed:" + nl
                + "  status?    expected FAIL  but was PASS" + nl
                + "  shipping?  0  ok" + nl
                + "Inputs: total = 60 (BigDecimal), country = \"UK\", shipping = 4.99 (BigDecimal) (given)" + nl), result.report());
    }

    @Test
    void unlabelledLinesAreNotPadded() {
        ScenarioResult result = Scenarios.of(ScenarioRules.DIVIDE).table("""
                | total:Integer | count:Integer | result? |
                | 1             | 0             | null    |
                """).run().get(0);
        String nl = System.lineSeparator();
        assertTrue(result.report().contains(nl + "  result?  null  ok" + nl + "  the run threw org.rulii.model.UnrulyException"), result.report());
        assertEquals(1, result.getFailures().size());
    }

    @Test
    void resultsDescribeThemselves() {
        ScenarioResult result = Scenarios.of(ScenarioRules.SHIPPING).table("""
                | tier | total | discount? |
                | GOLD | 1     | 0.1       |
                """).run().get(0);
        assertNull(result.getName());
        assertNull(result.getSource());
        assertEquals(2, result.getLine());
        assertEquals("[line 2]", result.getDisplayName());
        assertEquals("[line 2] passed", result.toString());
        assertTrue(result.report().startsWith("Scenario [line 2] passed:" + System.lineSeparator() + "  discount?  0.1  ok"), result.report());
    }

    @Test
    void aCircularCauseIsSearchedOnce() {
        RuntimeException a = new RuntimeException("a");
        a.initCause(new RuntimeException("b", a));
        Rule circular = Rule.builder().name("circular").given(condition(() -> { throw a; })).build();
        ScenarioTable table = Scenarios.of(circular).table("""
                | scenario | throws?               |
                | in it    | RuntimeException      |
                | not      | IllegalStateException |
                """);

        List<ScenarioResult> results = assertTimeoutPreemptively(Duration.ofSeconds(5), table::run);
        assertEquals(List.of(), results.get(0).getFailures());
        assertTrue(results.get(1).getFailures().get(0).startsWith("throws?  expected IllegalStateException  but the run threw "),
                results.get(1).getFailures().toString());
    }
}
