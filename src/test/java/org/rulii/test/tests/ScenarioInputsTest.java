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
import org.rulii.bind.Bindings;
import org.rulii.test.scenario.ScenarioResult;
import org.rulii.test.scenario.Scenarios;

import java.lang.reflect.Type;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Input cells: how each binds, where its type comes from, the given bindings and input scripts.
 */
class ScenarioInputsTest {

    ScenarioInputsTest() {
        super();
    }

    private static Bindings bindingsOf(ScenarioResult result) {
        assertTrue(result.isPassed(), result.report());
        return result.getTrace().getBindings();
    }

    private static Type typeOf(Bindings bindings, String name) {
        return bindings.getBinding(name).getType();
    }

    @Test
    void typesComeFromTheHeaderThenTheTargetThenText() {
        Bindings header = bindingsOf(Scenarios.of(ScenarioRules.ANY).table("""
                | age:Integer | when:LocalDate | tier:org.rulii.test.tests.ScenarioRules.Tier | n:int | plain |
                | 30          | 2026-03-01     | GOLD                                          | 7     | 30    |
                """).run().get(0));
        assertEquals(30, (Integer) header.getValue("age"));
        assertEquals(Integer.class, typeOf(header, "age"));
        assertEquals(LocalDate.of(2026, 3, 1), header.getValue("when"));
        assertEquals(ScenarioRules.Tier.GOLD, header.getValue("tier"), "a nested class written with dots");
        assertEquals(7, (Integer) header.getValue("n"), "a primitive read as its wrapper");
        assertEquals("30", header.getValue("plain"), "no type anywhere: text");

        Bindings declared = bindingsOf(Scenarios.of(ScenarioRules.SIGNUP).table("""
                | age | email |
                | 30  | a@b   |
                """).run().get(0));
        assertEquals(Integer.class, typeOf(declared, "age"), "from the rule set's parameters");

        Bindings table = bindingsOf(Scenarios.of(ScenarioRules.SHIPPING).table("""
                | tier | total |
                | GOLD | 12.5  |
                """).run().get(0));
        assertEquals(new BigDecimal("12.5"), table.getValue("total"), "from the decision table's input column");

        Bindings rule = bindingsOf(Scenarios.of(ScenarioRules.FREE_SHIPPING).given(shipping -> BigDecimal.ONE).table("""
                | total | country |
                | 12.5  | FR      |
                """).run().get(0));
        assertEquals(BigDecimal.class, typeOf(rule, "total"), "from the rule's condition parameter");
    }

    @Test
    void nullBlankAndQuotedText() {
        ScenarioResult result = Scenarios.of(ScenarioRules.ANY).table("""
                | a:Integer | b    | c      | d     |
                | null      |      | "=x@y" | "a,b" |
                """).run().get(0);
        Bindings bindings = bindingsOf(result);
        assertTrue(bindings.contains("a"));
        assertNull(bindings.getValue("a"));
        assertEquals(Integer.class, typeOf(bindings, "a"), "a typed null");
        assertFalse(bindings.contains("b"), "blank: not bound");
        assertEquals("=x@y", bindings.getValue("c"));
        assertEquals("a,b", bindings.getValue("d"));
        assertEquals("null", result.getInputs().get("a"));
        assertEquals("(unbound)", result.getInputs().get("b"));
        assertEquals("\"=x@y\"", result.getInputs().get("c"));
    }

    @Test
    void givenBindingsAreMadeAfreshForEveryRowAndAColumnReplacesThem() {
        List<ScenarioResult> results = Scenarios.of(ScenarioRules.ANY)
                .given(notes -> new ArrayList<String>(), region -> "UK")
                .table("""
                    | scenario | region |
                    | default  |        |
                    | replaced | FR     |
                    """).run();
        Bindings first = bindingsOf(results.get(0));
        Bindings second = bindingsOf(results.get(1));
        assertNotSame(first.getValue("notes"), second.getValue("notes"), "the lambda runs for each row");
        assertEquals("UK", first.getValue("region"), "a blank cell leaves the given value");
        assertEquals("\"UK\" (given)", results.get(0).getInputs().get("region"));
        assertEquals("FR", second.getValue("region"));
    }

    @Test
    void aGivenBindingThatFailsFailsTheRowBeforeTheRun() {
        ScenarioResult result = Scenarios.of(ScenarioRules.ANY)
                .given(boom -> { throw new IllegalStateException("no"); })
                .table("""
                    | a |
                    | 1 |
                    """).run().get(0);
        assertFalse(result.isPassed());
        assertNull(result.getTrace(), "never ran");
        assertTrue(result.getFailures().get(0).startsWith("given(...) could not be bound: "), result.getFailures().toString());
        assertTrue(result.getFailures().get(0).contains("IllegalStateException: no"), result.getFailures().toString());
    }

    @Test
    void inputScriptsSeeTheGivenBindingsAndTheInputsToTheirLeft() {
        ScenarioResult result = Scenarios.of(ScenarioRules.ANY).language("java")
                .given(rate -> new BigDecimal("2"))
                .table("""
                    | base:BigDecimal | doubled                              | label:String             | count:Integer |
                    | 21              | = ctx.base.multiply(ctx.rate)        | = "total " + ctx.doubled | = 1 + 2       |
                    """).run().get(0);
        Bindings bindings = bindingsOf(result);
        assertEquals(new BigDecimal("42"), bindings.getValue("doubled"));
        assertEquals(BigDecimal.class, typeOf(bindings, "doubled"), "no declared type: the result's class");
        assertEquals("total 42", bindings.getValue("label"));
        assertEquals(3, (Integer) bindings.getValue("count"), "a declared type: the result converted");
        assertEquals("42 (BigDecimal)", result.getInputs().get("doubled"));
    }

    @Test
    void anInputScriptThatFailsFailsTheRowBeforeTheRun() {
        ScenarioResult result = Scenarios.of(ScenarioRules.ANY).language("jakarta-el").table("""
                | a                 |
                | = ${missing.size} |
                """).run().get(0);
        assertFalse(result.isPassed());
        assertNull(result.getTrace());
        assertTrue(result.getFailures().get(0).startsWith("a  = ${missing.size}  failed: "), result.getFailures().toString());
    }

    @Test
    void scriptsUseTheOptionsClock() {
        ScenarioResult result = Scenarios.of(ScenarioRules.ANY).language("java").with(ScenarioTargetsTest.FIXED_CLOCK)
                .table("""
                    | today:LocalDate                                                  |
                    | = java.time.LocalDate.now(((org.rulii.context.RuleContext) ctx.ruleContext).getClock()) |
                    """).run().get(0);
        assertEquals(LocalDate.of(2026, 12, 19), bindingsOf(result).getValue("today"));
    }
}
