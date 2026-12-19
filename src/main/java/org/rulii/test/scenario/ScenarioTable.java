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
package org.rulii.test.scenario;

import org.rulii.test.scenario.Column.Scenario;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/**
 * A read scenario table, ready to run: every row once, as JUnit dynamic tests ({@link #tests()}), as one check for
 * any framework ({@link #verify()}), or for the results themselves ({@link #run()}). Each call runs the rows again.
 *
 * @author Max Arulananthan
 * @since 2.4
 */
public final class ScenarioTable {

    private static final String NL = System.lineSeparator();

    private final String source;
    private final List<Scenario> scenarios;
    private final RowRunner runner;

    ScenarioTable(String source, List<Scenario> scenarios, RowRunner runner) {
        super();
        this.source = source;
        this.scenarios = List.copyOf(scenarios);
        this.runner = runner;
    }

    /**
     * One JUnit dynamic test per row, named by its {@code scenario} cell and its line; a failing row throws an
     * {@link AssertionError} with its report. Return it from a {@code @TestFactory} method. Needs JUnit Jupiter on
     * the classpath; nothing else here does.
     *
     * @return the tests, in row order.
     */
    public Stream<org.junit.jupiter.api.DynamicTest> tests() {
        return JUnitScenarios.tests(this);
    }

    /**
     * Runs every row and fails if any failed: one {@link AssertionError} listing every failing row's report.
     *
     * @throws AssertionError when a row failed.
     */
    public void verify() {
        List<ScenarioResult> results = run();
        List<ScenarioResult> failed = results.stream().filter(r -> !r.isPassed()).toList();
        if (failed.isEmpty()) return;
        StringBuilder message = new StringBuilder().append(failed.size()).append(" of ").append(results.size())
                .append(results.size() == 1 ? " scenario failed" : " scenarios failed")
                .append(source != null ? " in " + source : "");
        for (ScenarioResult result : failed) message.append(NL).append(NL).append(result.report());
        throw new AssertionError(message.toString());
    }

    /** @return each row's result, in row order. */
    public List<ScenarioResult> run() {
        List<ScenarioResult> results = new ArrayList<>(scenarios.size());
        for (Scenario scenario : scenarios) results.add(runner.run(scenario, source));
        return results;
    }

    /** @return how many rows (scenarios) the table has. */
    public int size() {
        return scenarios.size();
    }

    /** @return the name the text was given (its file); null for inline text. */
    public String getSource() {
        return source;
    }

    List<Scenario> scenarios() {
        return scenarios;
    }

    ScenarioResult run(Scenario scenario) {
        return runner.run(scenario, source);
    }

    @Override
    public String toString() {
        return "ScenarioTable{" + (source != null ? source + ", " : "") + scenarios.size() + " scenarios}";
    }
}
