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
import org.junit.jupiter.api.function.Executable;
import org.rulii.bind.Bindings;
import org.rulii.context.RuleContext;
import org.rulii.context.RuleContextOptions;
import org.rulii.rule.Rule;
import org.rulii.ruleset.RuleSet;
import org.rulii.test.ConfiguredRuler;
import org.rulii.trace.record.RuleTrace;
import org.rulii.test.Ruler;
import org.rulii.validation.RuleViolations;
import org.rulii.validation.Severity;
import org.rulii.validation.rules.Validators;
import org.rulii.validation.rules.min.MinValidationRule;
import org.rulii.validation.rules.notnull.NotNullValidationRule;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.rulii.model.action.Actions.action;
import static org.rulii.model.condition.Conditions.condition;
import static org.rulii.test.RuliiAssertions.assertThat;
import static org.rulii.validation.rules.Validators.binding;

/**
 * The helpers: a ruler set up once with options and a fixed clock, and the assertions on what a violation says.
 */
class HelpersTest {

    private static final RuleContextOptions UK = RuleContextOptions.builder().standard()
            .locale(Locale.UK).messageResolver("messages/loan").build();

    private static final Rule IS_TODAY = Rule.builder().name("isToday")
            .given(condition((RuleContext ruleContext, LocalDate expected) -> LocalDate.now(ruleContext.getClock()).equals(expected)))
            .build();

    private static final RuleSet<?> SIGNUP = RuleSet.builder().with("Signup")
            .rule(Validators.notNull(binding("email")).build())
            .rule(Validators.min(binding("age"), 18L).build())
            .build();

    private static String failure(Executable assertion) {
        return assertThrows(AssertionError.class, assertion).getMessage();
    }

    private static void contains(String text, String... parts) {
        for (String part : parts) assertTrue(text.contains(part), "missing [" + part + "] in:\n" + text);
    }

    // The configured ruler and its clock

    @Test
    void aFixedClockReachesTheRules() {
        ConfiguredRuler ruler = Ruler.with(UK).clock("2026-12-16T09:00:00Z");

        assertThat(ruler.run(IS_TODAY, expected -> LocalDate.of(2026, 12, 16))).rule("isToday").passed();
        assertEquals(Instant.parse("2026-12-16T09:00:00Z"), ruler.getOptions().getClock().instant());
        assertEquals(ZoneId.of("UTC"), ruler.getOptions().getClock().getZone());
    }

    @Test
    void theZoneDecidesWhatDayItIs() {
        ConfiguredRuler london = Ruler.with(UK).clock("2026-12-16T23:30:00Z", "Europe/London");
        ConfiguredRuler auckland = Ruler.with(UK).clock("2026-12-16T23:30:00Z", "Pacific/Auckland");

        assertThat(london.run(IS_TODAY, expected -> LocalDate.of(2026, 12, 16))).rule("isToday").passed();
        assertThat(auckland.run(IS_TODAY, expected -> LocalDate.of(2026, 12, 17))).rule("isToday").passed();
    }

    @Test
    void aLocalTimeIsReadInTheZone() {
        ConfiguredRuler ruler = Ruler.with(UK).clock("2026-12-16T09:00", "Europe/Paris");
        assertEquals(Instant.parse("2026-12-16T08:00:00Z"), ruler.getOptions().getClock().instant());

        ConfiguredRuler offset = Ruler.with(UK).clock("2026-12-16T10:00:00+01:00");
        assertEquals(Instant.parse("2026-12-16T09:00:00Z"), offset.getOptions().getClock().instant());
    }

    @Test
    void badClockTextIsRejected() {
        ConfiguredRuler ruler = Ruler.with(UK);
        String time = assertThrows(IllegalArgumentException.class, () -> ruler.clock("16/12/2026")).getMessage();
        contains(time, "Cannot read the time [16/12/2026]", "2026-12-16T09:00:00Z");
        String zone = assertThrows(IllegalArgumentException.class, () -> ruler.clock("2026-12-16T09:00", "Mars/Base")).getMessage();
        contains(zone, "Unknown zone [Mars/Base].");
        assertThrows(IllegalArgumentException.class, () -> Ruler.with(null));
    }

    @Test
    void theClockLeavesTheOtherOptionsAndTheOriginalAlone() {
        ConfiguredRuler original = Ruler.with(UK);
        ConfiguredRuler fixed = original.clock("2026-12-16T09:00:00Z");

        assertNotSame(original, fixed);
        assertSame(UK, original.getOptions());
        assertSame(Locale.UK, fixed.getOptions().getLocale());
        assertSame(UK.getMessageResolver(), fixed.getOptions().getMessageResolver());
    }

    @Test
    void eachRunHasItsOwnBindings() {
        ConfiguredRuler ruler = Ruler.with(UK);
        Rule binds = Rule.builder().name("binds").given(condition(() -> true))
                .then(action((Bindings bindings) -> bindings.bind("seen", true))).build();

        RuleTrace first = ruler.run(binds);
        RuleTrace second = ruler.run(binds);

        assertThat(first).rule("binds").passed();
        assertThat(second).rule("binds").passed().didNotRunOtherwise();
        assertTrue(first.getBindings() != second.getBindings(), "a fresh context for each run");
    }

    @Test
    void aContextForApplicationCode() {
        ConfiguredRuler ruler = Ruler.with(UK).clock("2026-12-16T09:00:00Z");
        RuleContext context = ruler.context(age -> 17);

        assertSame(Locale.UK, context.getLocale());
        assertEquals(17, (int) context.getBindings().getValue("age"));
        Bindings bindings = Bindings.builder().standard();
        bindings.bind("age", 40);
        assertEquals(40, (int) ruler.context(bindings).getBindings().getValue("age"));

        RuleTrace trace = ruler.run(LoanRules.ADULT, bindings);
        assertThat(trace).rule("adult").passed();
    }

    // Violations

    @Test
    void whatAViolationSays() {
        RuleTrace trace = Ruler.with(UK).run(SIGNUP, email -> "ann@example.com", age -> 12L,
                ruleViolations -> new RuleViolations());

        assertThat(trace).violation(MinValidationRule.ERROR_CODE)
                .fromRule("minValidationRule")
                .hasSeverity(Severity.ERROR)
                .hasMessage("Age 12 is below the minimum of 18.")
                .messageContains("minimum of 18")
                .hasParam("min", 18);
    }

    @Test
    void theLocalePicksTheMessage() {
        RuleContextOptions france = RuleContextOptions.builder().with(UK).locale(Locale.FRANCE).build();
        RuleTrace trace = Ruler.with(france).run(SIGNUP, email -> "ann@example.com", age -> 12L,
                ruleViolations -> new RuleViolations());

        assertThat(trace).violation(MinValidationRule.ERROR_CODE).hasMessage("Âge 12 inférieur au minimum de 18.");
    }

    @Test
    void violationFailuresSayWhatTheViolationHas() {
        RuleTrace trace = Ruler.with(UK).run(SIGNUP, email -> "ann@example.com", age -> 12L,
                ruleViolations -> new RuleViolations());
        String code = MinValidationRule.ERROR_CODE;

        contains(failure(() -> assertThat(trace).violation(code).fromRule("other")),
                "Expected violation [" + code + "] to come from rule [other], but it came from rule [minValidationRule].", "Run:");
        contains(failure(() -> assertThat(trace).violation(code).hasSeverity(Severity.WARNING)),
                "to have severity WARNING, but it has ERROR.");
        contains(failure(() -> assertThat(trace).violation(code).hasMessage("Too young")),
                "to have the message \"Too young\", but it has \"Age 12 is below the minimum of 18.\".");
        contains(failure(() -> assertThat(trace).violation(code).messageContains("maximum")), "to contain \"maximum\"");
        contains(failure(() -> assertThat(trace).violation(code).hasParam("min", 21)),
                "Expected parameter [min] of violation [" + code + "] to be 21 (Integer), but it was 18 (Long).");
        contains(failure(() -> assertThat(trace).violation(code).hasParam("max", 1)), "to have a parameter [max], but its parameters are");
        contains(failure(() -> assertThat(trace).violation(NotNullValidationRule.ERROR_CODE)),
                "Expected a violation [" + NotNullValidationRule.ERROR_CODE + "], but there were only [" + code + "].");
    }

    @Test
    void aCodeReportedTwiceIsNamedByNumber() {
        RuleSet<?> twoEmails = RuleSet.builder().with("TwoEmails")
                .rule(Validators.notNull(binding("email")).build())
                .rule(Validators.notNull(binding("backupEmail")).build())
                .build();
        RuleTrace trace = Ruler.run(twoEmails, email -> (String) null, backupEmail -> (String) null,
                ruleViolations -> new RuleViolations());
        String code = NotNullValidationRule.ERROR_CODE;

        contains(failure(() -> assertThat(trace).violation(code)),
                "There are 2 violations [" + code + "]: name one with violation(\"" + code + "\", n).");
        assertThat(trace).violation(code, 1).hasSeverity(Severity.ERROR);
        assertThat(trace).violation(code, 2).hasSeverity(Severity.ERROR);
        contains(failure(() -> assertThat(trace).violation(code, 3)), "There are 2 violations [" + code + "]: there is no number 3.");
    }
}
