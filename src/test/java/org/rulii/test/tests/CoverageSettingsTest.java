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

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.rulii.test.coverage.CoverageTesting;
import org.rulii.trace.coverage.Measure;
import org.rulii.trace.coverage.Minimum;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Tests for reading the {@code rulii.coverage.*} settings.
 *
 * @author Max Arulananthan
 * @since 2.4
 */
public class CoverageSettingsTest {

    public CoverageSettingsTest() {
        super();
    }

    @AfterEach
    void clear() {
        CoverageTesting.clear();
    }

    @Test
    void offUnlessEnabledAndNothingElseIsRead() {
        CoverageTesting.Read settings = CoverageTesting.read(Map.of("rulii.coverage.minimum.rows", "not a number"));
        assertFalse(settings.enabled());
        assertNull(settings.targets());
    }

    @Test
    void everySettingIsRead() {
        CoverageTesting.Read settings = CoverageTesting.read(Map.of(
                "rulii.coverage.enabled", "TRUE",
                "rulii.coverage.targets", " com.acme.Targets ",
                "rulii.coverage.minimum.rulesRan", "100",
                "rulii.coverage.minimum.bothOutcomes", "80%",
                "rulii.coverage.minimum.flowBranches", "75.5",
                "rulii.coverage.exclude.tags", "monitoring, audit ,",
                "rulii.coverage.exclude.names", "a",
                "rulii.coverage.exclude.categories", "billing/tax",
                "rulii.coverage.branches", "false",
                "rulii.coverage.output", "build/cov"));
        assertTrue(settings.enabled());
        assertEquals("com.acme.Targets", settings.targets());
        assertEquals(List.of(Minimum.rulesRan(100), Minimum.bothOutcomes(80), Minimum.flowBranches(75.5)),
                settings.minimums());
        assertEquals(List.of("monitoring", "audit"), settings.excludeTags());
        assertEquals(List.of("a"), settings.excludeNames());
        assertEquals(List.of("billing/tax"), settings.excludeCategories());
        assertFalse(settings.branches());
        assertEquals(Path.of("build/cov"), settings.output());
        assertTrue(settings.unknown().isEmpty());
    }

    @Test
    void defaultsWhenEnabled() {
        CoverageTesting.Read settings = CoverageTesting.read(Map.of("rulii.coverage.enabled", "true"));
        assertTrue(settings.branches());
        assertEquals(Path.of("target/rulii-coverage"), settings.output());
        assertTrue(settings.minimums().isEmpty());
    }

    @Test
    void theLongNameOfBothOutcomesIsAccepted() {
        CoverageTesting.Read settings = CoverageTesting.read(Map.of("rulii.coverage.enabled", "true",
                "rulii.coverage.minimum.rulesBothOutcomes", "60"));
        assertEquals(List.of(Minimum.of(Measure.BOTH_OUTCOMES, 60)), settings.minimums());
    }

    @Test
    void badValuesNameTheirKey() {
        assertEquals("rulii.coverage.minimum.rows [lots] is not a number from 0 to 100.",
                assertThrows(IllegalArgumentException.class, () -> CoverageTesting.read(Map.of(
                        "rulii.coverage.enabled", "true", "rulii.coverage.minimum.rows", "lots"))).getMessage());
        assertEquals("rulii.coverage.minimum.rows [120] is not a number from 0 to 100.",
                assertThrows(IllegalArgumentException.class, () -> CoverageTesting.read(Map.of(
                        "rulii.coverage.enabled", "true", "rulii.coverage.minimum.rows", "120"))).getMessage());
        assertEquals("rulii.coverage.enabled [yes] is not true or false.",
                assertThrows(IllegalArgumentException.class, () -> CoverageTesting.read(Map.of(
                        "rulii.coverage.enabled", "yes"))).getMessage());
        assertTrue(assertThrows(IllegalArgumentException.class, () -> CoverageTesting.read(Map.of(
                "rulii.coverage.enabled", "true", "rulii.coverage.minimum.bothOutcomes", "50",
                "rulii.coverage.minimum.rulesBothOutcomes", "60"))).getMessage().contains("second, different minimum"));
    }

    @Test
    void misspeltKeysAreFound() {
        CoverageTesting.Read settings = CoverageTesting.read(Map.of("rulii.coverage.enabled", "true",
                "rulii.coverage.minimum.row", "90", "rulii.coverage.excludes.tags", "x", "other.key", "y"));
        assertEquals(List.of("rulii.coverage.excludes.tags", "rulii.coverage.minimum.row"), settings.unknown());
    }
}
