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

import org.rulii.registry.RuleRegistry;
import org.rulii.trace.coverage.CoverageReport;
import org.rulii.trace.coverage.Metric;
import org.rulii.trace.coverage.RuleCoverage;
import org.rulii.trace.coverage.RuleCoverageBuilder;
import org.rulii.trace.coverage.Shortfall;

import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

/**
 * The coverage of a test run: one per JVM, started by the first test plan that has
 * {@code rulii.coverage.enabled=true} and counting across every plan after it (a build tool may run several plans
 * in one JVM). Each plan's end writes the report so far; the coverage is never stopped, so the last report
 * written is the run's.
 *
 * @author Max Arulananthan
 * @since 2.4
 */
final class CoverageSession {

    static final String TEXT_FILE = "coverage.txt";
    static final String JSON_FILE = "coverage.json";
    private static final String NL = System.lineSeparator();

    private static CoverageSession current;

    final CoverageSettings settings;
    final RuleCoverage coverage;
    final String failure;

    private CoverageSession(CoverageSettings settings, RuleCoverage coverage, String failure) {
        super();
        this.settings = settings;
        this.coverage = coverage;
        this.failure = failure;
    }

    /**
     * A test plan starts: starts the coverage when it is enabled and not yet running. Never throws: a JUnit
     * listener cannot fail the run, so a setting that cannot be used is printed, and kept for
     * {@link RuliiCoverage#verify()} to report.
     */
    static synchronized void planStarted(Settings settings, PrintStream out) {
        if (current != null) return;
        CoverageSettings read;
        try {
            read = settings.read();
        } catch (RuntimeException e) {
            current = new CoverageSession(null, null, e.getMessage());
            out.println("[rulii coverage] not started: " + e.getMessage());
            return;
        }
        if (!read.enabled()) return;
        for (String key : read.unknown()) out.println("[rulii coverage] unknown setting [" + key + "]: RuliiCoverage.verify() will fail.");
        try {
            current = new CoverageSession(read, start(read), null);
        } catch (RuntimeException e) {
            current = new CoverageSession(read, null, e.getMessage());
            out.println("[rulii coverage] not started: " + e.getMessage());
        }
    }

    /** A test plan has finished: writes the report so far and prints its summary and any shortfall. */
    static synchronized void planFinished(PrintStream out) {
        if (current == null || current.coverage == null) return;
        CoverageReport report = current.coverage.snapshot();
        Path text;
        try {
            text = current.write(report);
        } catch (UncheckedIOException e) {
            out.println("[rulii coverage] could not write the report: " + e.getMessage());
            return;
        }
        out.print(summary(report, current.settings.minimums().isEmpty() ? List.of()
                : report.check(current.settings.minimums().toArray(new org.rulii.trace.coverage.Minimum[0])), text));
    }

    static synchronized CoverageSession current() {
        return current;
    }

    /** Stops and forgets the session (tests only: a real run's session lasts as long as its JVM). */
    static synchronized void clear() {
        if (current != null && current.coverage != null) current.coverage.stop();
        current = null;
    }

    /** Writes the report's text and JSON files. */
    Path write(CoverageReport report) {
        try {
            Files.createDirectories(settings.output());
            Path text = settings.output().resolve(TEXT_FILE);
            Files.writeString(text, report.toString(), StandardCharsets.UTF_8);
            Files.writeString(settings.output().resolve(JSON_FILE), report.toJson(), StandardCharsets.UTF_8);
            return text;
        } catch (IOException e) {
            throw new UncheckedIOException("cannot write to [" + settings.output().toAbsolutePath() + "]: " + e.getMessage(), e);
        }
    }

    private static RuleCoverage start(CoverageSettings settings) {
        RuleRegistry registry = registry(settings.targets());
        RuleCoverageBuilder builder = RuleCoverage.builder().measure(registry).branches(settings.branches())
                .name("tests");
        if (!settings.excludeNames().isEmpty()) builder.excludeNames(settings.excludeNames().toArray(new String[0]));
        if (!settings.excludeCategories().isEmpty())
            builder.excludeCategories(settings.excludeCategories().toArray(new String[0]));
        if (!settings.excludeTags().isEmpty()) builder.excludeTags(settings.excludeTags().toArray(new String[0]));
        return builder.start();
    }

    /** The registry the targets class supplies. */
    static RuleRegistry registry(String targets) {
        if (targets == null) throw new IllegalArgumentException(CoverageSettings.TARGETS + " is not set: name a class "
                + "that implements Supplier<RuleRegistry>, with a public no-argument constructor.");
        Object supplier;
        try {
            ClassLoader loader = Thread.currentThread().getContextClassLoader();
            Class<?> type = Class.forName(targets, true, loader != null ? loader : CoverageSession.class.getClassLoader());
            supplier = type.getConstructor().newInstance();
        } catch (ClassNotFoundException e) {
            throw new IllegalArgumentException(CoverageSettings.TARGETS + " [" + targets + "]: no such class.");
        } catch (NoSuchMethodException e) {
            throw new IllegalArgumentException(CoverageSettings.TARGETS + " [" + targets
                    + "]: needs a public no-argument constructor.");
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            // a LinkageError is how Java reports a static field that fails (a registry built in one)
            Throwable cause = e.getCause() != null ? e.getCause() : e;
            throw new IllegalArgumentException(CoverageSettings.TARGETS + " [" + targets + "] could not be created: "
                    + cause, e);
        }
        if (!(supplier instanceof Supplier<?> source))
            throw new IllegalArgumentException(CoverageSettings.TARGETS + " [" + targets
                    + "] does not implement Supplier<RuleRegistry>.");
        Object registry;
        try {
            registry = source.get();
        } catch (RuntimeException | LinkageError e) {
            Throwable cause = e instanceof LinkageError && e.getCause() != null ? e.getCause() : e;
            throw new IllegalArgumentException(CoverageSettings.TARGETS + " [" + targets + "] failed: " + cause, e);
        }
        if (!(registry instanceof RuleRegistry result))
            throw new IllegalArgumentException(CoverageSettings.TARGETS + " [" + targets + "] supplied "
                    + (registry == null ? "null" : "a " + registry.getClass().getName()) + ", not a RuleRegistry.");
        return result;
    }

    static String summary(CoverageReport report, List<Shortfall> shortfalls, Path text) {
        StringBuilder result = new StringBuilder();
        result.append("[rulii coverage] ").append(report.getRunsSeen()).append(" runs seen; report: ")
                .append(text).append(NL);
        int width = report.getMetrics().values().stream().mapToInt(m -> m.measure().getLabel().length()).max().orElse(0);
        for (Metric metric : report.getMetrics().values()) {
            String counts = metric.covered() + " / " + metric.total();
            result.append(String.format(Locale.ROOT, "  %-" + width + "s  %9s  %s", metric.measure().getLabel(), counts,
                    metric.isEmpty() ? "-" : (long) Math.floor(metric.percent()) + "%")).append(NL);
        }
        for (Shortfall shortfall : shortfalls) {
            result.append("  below the minimum: ").append(shortfall).append(NL);
        }
        if (report.getNotMeasured() > 0) {
            result.append("  not measured: ").append(report.getNotMeasured()).append(" runs (")
                    .append(String.join(", ", report.getNotMeasuredNames())).append(")").append(NL);
        }
        return result.toString();
    }

    /** Where the settings come from; lets reading them fail inside {@link #planStarted}. */
    @FunctionalInterface
    interface Settings {
        CoverageSettings read();
    }
}
