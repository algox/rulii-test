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
package org.rulii.test.coverage;

import org.rulii.lib.spring.util.Assert;
import org.rulii.trace.coverage.CoverageReport;
import org.rulii.trace.coverage.Minimum;
import org.rulii.trace.coverage.Shortfall;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

/**
 * Rule coverage for tests: the coverage of the whole test run, and a check that fails a test when it is below
 * the minimum.
 *
 * <p><b>A whole test run (JUnit).</b> With rulii-test on the test classpath, a JUnit listener starts a
 * {@link org.rulii.trace.coverage.RuleCoverage} when {@code junit-platform.properties} says so, and at the end of
 * the run writes {@code target/rulii-coverage/coverage.txt} and {@code coverage.json} and prints the summary:
 *
 * <pre>
 * rulii.coverage.enabled=true
 * rulii.coverage.targets=com.acme.rules.CoverageTargets     # implements Supplier&lt;RuleRegistry&gt;
 * rulii.coverage.minimum.rulesRan=100                       # also bothOutcomes, rows, flowSteps, flowBranches
 * rulii.coverage.exclude.tags=monitoring                    # also exclude.names, exclude.categories
 * rulii.coverage.branches=true                              # false: flow steps only
 * rulii.coverage.output=target/rulii-coverage
 * </pre>
 *
 * <p>A JUnit listener cannot fail the build (JUnit logs what a listener throws), so a minimum not met is only
 * printed there. To fail the build, check the minimums after every test has run, from a JUnit suite
 * ({@code org.junit.platform:junit-platform-suite} on the test classpath, and the build told to run the suite):
 *
 * <pre>{@code
 * @Suite
 * @SelectPackages("com.acme")
 * public class AllTests {
 *     @AfterSuite
 *     static void coverage() {
 *         RuliiCoverage.verify();
 *     }
 * }
 * }</pre>
 *
 * <p><b>Any framework.</b> Run a {@link org.rulii.trace.coverage.RuleCoverage} yourself and check its report with
 * {@link #verify(CoverageReport, Minimum...)}.
 *
 * @author Max Arulananthan
 * @since 2.4
 */
public final class RuliiCoverage {

    private RuliiCoverage() {
        super();
    }

    /**
     * Checks the test run's coverage so far against the minimums in {@code junit-platform.properties}, and
     * writes the report files as they stand. Call it once every test has run: from an {@code @AfterSuite} method.
     *
     * @throws AssertionError when a minimum is not met, when the run's coverage is not running (switched off,
     *                        or its settings could not be used), when a {@code rulii.coverage.*} key is not one it
     *                        knows (a misspelt minimum would check nothing), or when no minimum is set; the message
     *                        says which and why.
     */
    public static void verify() {
        CoverageSession session = running();
        knownSettings(session);
        if (session.settings.minimums().isEmpty()) throw new AssertionError("Rule coverage has no minimum to check: "
                + "set " + CoverageSettings.MINIMUM + "<measure> in junit-platform.properties, or call verify(Minimum...).");
        verify(session, session.settings.minimums().toArray(new Minimum[0]));
    }

    /**
     * Checks the test run's coverage so far against the given minimums (instead of those in
     * {@code junit-platform.properties}), and writes the report files as they stand.
     *
     * @param minimums the least coverage wanted.
     * @throws AssertionError when a minimum is not met, when the run's coverage is not running, or when a
     *                        {@code rulii.coverage.*} key is not one it knows.
     */
    public static void verify(Minimum... minimums) {
        Assert.notNull(minimums, "minimums cannot be null.");
        CoverageSession session = running();
        knownSettings(session);
        verify(session, minimums);
    }

    /**
     * Checks a report against minimums: for a {@link org.rulii.trace.coverage.RuleCoverage} run by hand, under any
     * test framework.
     *
     * @param report the report.
     * @param minimums the least coverage wanted.
     * @throws AssertionError when a minimum is not met; the message lists each shortfall and what is missing.
     */
    public static void verify(CoverageReport report, Minimum... minimums) {
        Assert.notNull(report, "report cannot be null.");
        Assert.notNull(minimums, "minimums cannot be null.");
        List<Shortfall> shortfalls = report.check(minimums);
        if (!shortfalls.isEmpty()) throw new AssertionError(message(shortfalls, null));
    }

    /**
     * The test run's coverage so far.
     *
     * @return the report, or empty when the run's coverage is not running.
     */
    public static Optional<CoverageReport> report() {
        CoverageSession session = CoverageSession.current();
        return session != null && session.coverage != null ? Optional.of(session.coverage.snapshot()) : Optional.empty();
    }

    private static void verify(CoverageSession session, Minimum[] minimums) {
        CoverageReport report = session.coverage.snapshot();
        Path text = session.write(report);
        List<Shortfall> shortfalls = report.check(minimums);
        if (!shortfalls.isEmpty()) throw new AssertionError(message(shortfalls, text));
    }

    private static CoverageSession running() {
        CoverageSession session = CoverageSession.current();
        if (session == null) throw new AssertionError("Rule coverage is not running: set "
                + CoverageSettings.ENABLED + "=true (and " + CoverageSettings.TARGETS
                + ") in junit-platform.properties.");
        if (session.coverage == null) throw new AssertionError("Rule coverage did not start: " + session.failure);
        return session;
    }

    /** A misspelt key is a setting that silently does nothing (a minimum, an exclusion): refuse to pass over it. */
    private static void knownSettings(CoverageSession session) {
        if (!session.settings.unknown().isEmpty()) throw new AssertionError("Rule coverage has settings it does not "
                + "know: " + session.settings.unknown() + ". Check the spelling in junit-platform.properties.");
    }

    private static String message(List<Shortfall> shortfalls, Path text) {
        StringBuilder message = new StringBuilder("Rule coverage below the minimum:");
        for (Shortfall shortfall : shortfalls) message.append(System.lineSeparator()).append("  ").append(shortfall);
        if (text != null) message.append(System.lineSeparator()).append("Report: ").append(text);
        return message.toString();
    }
}
