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
import org.junit.jupiter.api.io.TempDir;
import org.junit.platform.launcher.Launcher;
import org.junit.platform.launcher.LauncherDiscoveryRequest;
import org.junit.platform.launcher.core.LauncherDiscoveryRequestBuilder;
import org.junit.platform.launcher.core.LauncherFactory;
import org.junit.platform.launcher.listeners.SummaryGeneratingListener;
import org.junit.platform.launcher.listeners.TestExecutionSummary;
import org.rulii.test.coverage.CoverageTesting;
import org.rulii.test.coverage.RuliiCoverage;
import org.rulii.trace.coverage.CoverageReport;
import org.rulii.trace.coverage.Minimum;
import org.rulii.trace.coverage.RuleCoverage;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.platform.engine.discovery.DiscoverySelectors.selectClass;

/**
 * Tests for the test run's coverage: the session the JUnit listener starts, the report files, and the gate.
 *
 * @author Max Arulananthan
 * @since 2.4
 */
public class CoverageListenerTest {

    @TempDir
    Path folder;

    public CoverageListenerTest() {
        super();
    }

    @AfterEach
    void clear() {
        CoverageTesting.clear();
    }

    private Map<String, String> enabled(String... more) {
        Map<String, String> result = new HashMap<>();
        result.put("rulii.coverage.enabled", "true");
        result.put("rulii.coverage.targets", CoverageFixtures.Targets.class.getName());
        result.put("rulii.coverage.output", folder.toString());
        for (int i = 0; i < more.length; i += 2) result.put(more[i], more[i + 1]);
        return result;
    }

    private static PrintStream print(ByteArrayOutputStream bytes) {
        return new PrintStream(bytes, true, StandardCharsets.UTF_8);
    }

    // ------------------------------------------------------------------ the session

    @Test
    void aRunsCoverageCountsAcrossPlansAndWritesItsReport() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        CoverageTesting.planStarted(enabled(), print(out));
        assertTrue(CoverageTesting.isRunning());
        CoverageFixtures.CHECKS.run(age -> 30);
        CoverageTesting.planFinished(print(out));

        CoverageTesting.planStarted(enabled(), print(out));     // a second plan in the same JVM: keeps counting
        CoverageFixtures.CHECKS.run(age -> 10);
        CoverageTesting.planFinished(print(out));

        CoverageReport report = RuliiCoverage.report().orElseThrow();
        assertEquals(2, report.getRuleSets().get(0).runs());
        String text = Files.readString(folder.resolve("coverage.txt"));
        assertTrue(text.contains("covFixChecks.covFixAdult"), text);
        assertTrue(text.contains("covered"), "the second plan's report has both outcomes: " + text);
        assertTrue(Files.readString(folder.resolve("coverage.json")).startsWith("{\"format\":\"rulii-coverage/1\""));
        String printed = out.toString(StandardCharsets.UTF_8);
        assertTrue(printed.contains("[rulii coverage]"), printed);
        assertTrue(printed.contains("rules ran"), printed);
    }

    @Test
    void aMinimumNotMetIsPrintedAtThePlansEnd() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        CoverageTesting.planStarted(enabled("rulii.coverage.minimum.rulesRan", "100"), print(out));
        CoverageFixtures.CHECKS.run(age -> 30);
        CoverageTesting.planFinished(print(out));

        String printed = out.toString(StandardCharsets.UTF_8);
        assertTrue(printed.contains("below the minimum: rules ran 50% (minimum 100%)  missing: covFixIdle"), printed);
    }

    @Test
    void nothingRunsUnlessEnabled() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        CoverageTesting.planStarted(Map.of(), print(out));
        assertFalse(CoverageTesting.isRunning());
        assertTrue(RuliiCoverage.report().isEmpty());
        CoverageTesting.planFinished(print(out));
        assertEquals("", out.toString(StandardCharsets.UTF_8));

        AssertionError error = assertThrows(AssertionError.class, RuliiCoverage::verify);
        assertTrue(error.getMessage().startsWith("Rule coverage is not running: set rulii.coverage.enabled=true"),
                error.getMessage());
    }

    @Test
    void settingsThatCannotBeUsedArePrintedAndReportedByTheGate() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        CoverageTesting.planStarted(enabled("rulii.coverage.targets", "com.acme.Missing"), print(out));
        assertFalse(CoverageTesting.isRunning());
        assertTrue(out.toString(StandardCharsets.UTF_8)
                .contains("[rulii coverage] not started: rulii.coverage.targets [com.acme.Missing]: no such class."));

        AssertionError error = assertThrows(AssertionError.class, RuliiCoverage::verify);
        assertEquals("Rule coverage did not start: rulii.coverage.targets [com.acme.Missing]: no such class.",
                error.getMessage());
    }

    @Test
    void anUnknownSettingIsPrintedAndFailsTheGate() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        CoverageTesting.planStarted(enabled("rulii.coverage.minimum.rulesran", "90",
                "rulii.coverage.minimum.rulesRan", "50"), print(out));
        assertTrue(out.toString(StandardCharsets.UTF_8)
                .contains("unknown setting [rulii.coverage.minimum.rulesran]: RuliiCoverage.verify() will fail."));
        assertTrue(CoverageTesting.isRunning());
        CoverageFixtures.CHECKS.run(age -> 30);

        AssertionError error = assertThrows(AssertionError.class, RuliiCoverage::verify);
        assertEquals("Rule coverage has settings it does not know: [rulii.coverage.minimum.rulesran]. Check the "
                + "spelling in junit-platform.properties.", error.getMessage());
        assertThrows(AssertionError.class, () -> RuliiCoverage.verify(Minimum.rulesRan(50)));
        CoverageTesting.planFinished(print(out));
        assertTrue(Files.exists(folder.resolve("coverage.txt")), "the report is still written");
    }

    @Test
    void theGateWithNoMinimumFails() {
        CoverageTesting.planStarted(enabled(), print(new ByteArrayOutputStream()));
        CoverageFixtures.CHECKS.run(age -> 30);

        AssertionError error = assertThrows(AssertionError.class, RuliiCoverage::verify);
        assertEquals("Rule coverage has no minimum to check: set rulii.coverage.minimum.<measure> in "
                + "junit-platform.properties, or call verify(Minimum...).", error.getMessage());
        assertDoesNotThrow(() -> RuliiCoverage.verify(Minimum.rulesRan(50)));
    }

    @Test
    void aStaticFieldThatFailsIsWhyCoverageDidNotStart() {
        Map.of(CoverageFixtures.FailingFieldTargets.class, "could not be created",
                CoverageFixtures.FailingRulesTargets.class, "failed").forEach((targets, what) -> {
            CoverageTesting.clear();
            CoverageTesting.planStarted(Map.of("rulii.coverage.enabled", "true",
                    "rulii.coverage.targets", targets.getName()), new PrintStream(new ByteArrayOutputStream()));
            assertEquals("Rule coverage did not start: rulii.coverage.targets [" + targets.getName() + "] " + what
                            + ": java.lang.IllegalStateException: rule [adult] is broken",
                    assertThrows(AssertionError.class, RuliiCoverage::verify).getMessage());
        });
    }

    @Test
    void theTargetsClassMustSupplyARegistry() {
        assertTrue(assertThrows(IllegalArgumentException.class, () -> CoverageTesting.registry(null))
                .getMessage().startsWith("rulii.coverage.targets is not set"));
        assertTrue(assertThrows(IllegalArgumentException.class,
                () -> CoverageTesting.registry(CoverageFixtures.WrongTargets.class.getName()))
                .getMessage().endsWith("supplied a java.lang.String, not a RuleRegistry."));
        assertTrue(assertThrows(IllegalArgumentException.class, () -> CoverageTesting.registry(String.class.getName()))
                .getMessage().endsWith("does not implement Supplier<RuleRegistry>."));
        assertTrue(assertThrows(IllegalArgumentException.class, () -> CoverageTesting.registry(Integer.class.getName()))
                .getMessage().endsWith("needs a public no-argument constructor."));
    }

    // ------------------------------------------------------------------ the gate

    @Test
    void theGateChecksTheConfiguredMinimumsAndWritesTheReport() {
        CoverageTesting.planStarted(enabled("rulii.coverage.minimum.rulesRan", "50"), print(new ByteArrayOutputStream()));
        CoverageFixtures.CHECKS.run(age -> 30);
        assertDoesNotThrow(() -> RuliiCoverage.verify());
        assertTrue(Files.exists(folder.resolve("coverage.txt")), "verify writes the report");

        AssertionError error = assertThrows(AssertionError.class, () -> RuliiCoverage.verify(Minimum.rulesRan(100),
                Minimum.bothOutcomes(100)));
        assertTrue(error.getMessage().startsWith("Rule coverage below the minimum:"), error.getMessage());
        assertTrue(error.getMessage().contains("rules ran 50% (minimum 100%)  missing: covFixIdle"), error.getMessage());
        assertTrue(error.getMessage().contains("rules both outcomes 0% (minimum 100%)"), error.getMessage());
        assertTrue(error.getMessage().contains("Report: " + folder.resolve("coverage.txt")), error.getMessage());
    }

    @Test
    void aReportCanBeCheckedUnderAnyFramework() {
        try (RuleCoverage coverage = RuleCoverage.builder().measure(CoverageFixtures.REGISTRY).start()) {
            CoverageFixtures.CHECKS.run(age -> 30);
            CoverageFixtures.CHECKS.run(age -> 10);
            CoverageFixtures.IDLE.run(org.rulii.context.RuleContext.builder().build());
            CoverageReport report = coverage.stop();

            assertDoesNotThrow(() -> RuliiCoverage.verify(report, Minimum.rulesRan(100)));
            AssertionError error = assertThrows(AssertionError.class,
                    () -> RuliiCoverage.verify(report, Minimum.bothOutcomes(100)));
            assertEquals("Rule coverage below the minimum:" + System.lineSeparator()
                    + "  rules both outcomes 50% (minimum 100%)  missing: covFixIdle never failed", error.getMessage());
        }
    }

    // ------------------------------------------------------------------ through a real JUnit launch

    private TestExecutionSummary launch(Class<?> testClass, Map<String, String> parameters) {
        LauncherDiscoveryRequest request = LauncherDiscoveryRequestBuilder.request()
                .selectors(selectClass(testClass))
                .configurationParameters(parameters)
                .build();
        Launcher launcher = LauncherFactory.create();
        SummaryGeneratingListener summary = new SummaryGeneratingListener();
        launcher.execute(request, summary);
        return summary.getSummary();
    }

    @Test
    void theListenerIsFoundThroughServiceLoaderAndWritesTheReport() throws Exception {
        TestExecutionSummary summary = launch(CoverageFixtures.FixtureRun.class, enabled());

        assertEquals(1, summary.getTestsSucceededCount());
        assertTrue(CoverageTesting.isRunning());
        String text = Files.readString(folder.resolve("coverage.txt"));
        assertTrue(text.contains("covFixChecks.covFixAdult"), text);
        assertEquals(2, RuliiCoverage.report().orElseThrow().getRuleSets().get(0).runs());
    }

    @Test
    void aGateInAnAfterSuiteFailsTheSuite() {
        TestExecutionSummary summary = launch(CoverageFixtures.GateSuite.class,
                enabled("rulii.coverage.minimum.rulesRan", "100"));

        assertEquals(1, summary.getTestsSucceededCount(), "the tests themselves passed");
        assertEquals(1, summary.getTotalFailureCount(), "the gate failed the suite");
        Throwable failure = summary.getFailures().get(0).getException();
        assertTrue(failure instanceof AssertionError, String.valueOf(failure));
        assertTrue(failure.getMessage().contains("missing: covFixIdle"), failure.getMessage());
    }

    @Test
    void aGateThatIsMetLetsTheSuitePass() {
        TestExecutionSummary summary = launch(CoverageFixtures.GateSuite.class,
                enabled("rulii.coverage.minimum.bothOutcomes", "50"));

        assertEquals(1, summary.getTestsSucceededCount());
        assertEquals(0, summary.getTotalFailureCount());
    }
}
