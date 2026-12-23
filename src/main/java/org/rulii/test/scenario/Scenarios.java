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

import org.rulii.bind.BindingDeclaration;
import org.rulii.context.RuleContext;
import org.rulii.context.RuleContextOptions;
import org.rulii.convert.ConverterRegistry;
import org.rulii.decisiontable.TableText;
import org.rulii.lib.spring.util.Assert;
import org.rulii.model.Runnable;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Scenario tables: one rule, rule set, decision table or rule flow run once per row of a table, each row giving the
 * inputs and what is expected.
 *
 * <pre>{@code
 * @TestFactory
 * Stream<DynamicTest> discounts() {
 *     return Scenarios.of(discountTable).table("""
 *         | scenario | tier   | total  | discount?    | row?   |
 *         |----------|--------|--------|--------------|--------|
 *         | gold     | GOLD   | 1      | 0.10         | gold   |
 *         | silver   | SILVER | 499.99 | [0.01..0.03] | silver |
 *         """).tests();
 * }
 * }</pre>
 *
 * <p><b>The header.</b> {@code scenario} names the row. A plain name is an input: a binding the row makes, read
 * into the type written after a colon ({@code age:Integer}: a common type's simple name, a primitive, or a full
 * class name), else the type the target declares (a rule set's or flow's input parameters, a decision table's
 * input columns, a rule's method parameters), else text. A name ending in {@code ?} is an expectation:
 * {@code result?} the run's result, {@code status?} a rule's status, {@code violations?} the violation codes,
 * {@code throws?} the exception, {@code row?} the rows a decision table matched, {@code check?} a free script,
 * and any other name a decision table's output or a binding after the run (what the caller sees: a binding made
 * inside a rule set's or flow's own scope is gone once it ends).</p>
 *
 * <p><b>Input cells.</b> A literal, read as a decision table reads an output cell (quoted when it holds a comma
 * or a pipe or starts with {@code =}); {@code null}, a binding holding null; blank, no binding (or the
 * {@link #given given} one stays); or {@code = script}, whose result is the value: it sees the given bindings and
 * the row's inputs to its left.</p>
 *
 * <p><b>Expectation cells.</b> Blank is not checked. Otherwise a decision table's input-cell test, read into the
 * type of the value found (numbers compare by value): a literal, {@code < <= > >=}, a range ({@code [1..5)}), a
 * comma list (any of), {@code not(...)}, {@code null}, {@code -} (anything), or {@code = script} giving true or
 * false. {@code violations?}, {@code row?} and {@code throws?} take a comma list of names: violation codes and
 * rows compare as sets, {@code throws?} matches the exception or a cause by its class's simple or full name or a
 * superclass's, and in all three {@code -} means none. A row that throws fails unless {@code throws?} expects it.
 * An expectation script sees the run's bindings and, under them, {@code result}, {@code exception},
 * {@code violations}, {@code trace} (the {@link org.rulii.trace.record.RuleTrace}) and a decision table's outputs;
 * a false one reports the bindings it read.</p>
 *
 * <p>Every row runs on its own: fresh bindings, a fresh context, its own trace (through
 * {@link org.rulii.test.Ruler}). A mistake in the table fails when the table is read, naming the line (a cell of
 * an expectation column with no type is read when its row runs, as the value it checks is known only then).</p>
 *
 * @author Max Arulananthan
 * @since 2.4
 */
public final class Scenarios {

    private static final String CLASSPATH = "classpath:";
    private static final String FILE = "file:";

    private final Runnable<?> target;
    private final List<BindingDeclaration<?>> given;
    private final RuleContextOptions options;
    private final String language;

    private Scenarios(Runnable<?> target, List<BindingDeclaration<?>> given, RuleContextOptions options, String language) {
        super();
        this.target = target;
        this.given = List.copyOf(given);
        this.options = options;
        this.language = language;
    }

    /**
     * @param target the rule, rule set, decision table or rule flow every row runs; however it was made (in Java,
     *               from a {@code @Rule} class, from rulii-spring files, from a registry).
     * @return scenarios for it.
     */
    public static Scenarios of(Runnable<?> target) {
        Assert.notNull(target, "target cannot be null.");
        return new Scenarios(target, List.of(), null, null);
    }

    /**
     * Bindings every row starts with, made afresh for each row (the lambda runs again). An input column of the same
     * name replaces one in the rows where its cell is not blank.
     *
     * @param bindings the bindings, as {@code name -> value} lambdas.
     * @return a copy with these bindings added.
     */
    public Scenarios given(BindingDeclaration<?>... bindings) {
        Assert.notNull(bindings, "bindings cannot be null.");
        List<BindingDeclaration<?>> all = new ArrayList<>(given);
        all.addAll(Arrays.asList(bindings));
        return new Scenarios(target, all, options, language);
    }

    /**
     * @param options the options every row's context is built with (a fixed clock, a locale, converters), as
     *                {@link org.rulii.test.Ruler#with(RuleContextOptions)} uses them.
     * @return a copy using them.
     */
    public Scenarios with(RuleContextOptions options) {
        Assert.notNull(options, "options cannot be null.");
        return new Scenarios(target, given, options, language);
    }

    /**
     * @param language the language of {@code = script} cells; the default script language unless set.
     * @return a copy using it.
     */
    public Scenarios language(String language) {
        Assert.notNull(language, "language cannot be null.");
        return new Scenarios(target, given, options, language);
    }

    /**
     * Reads a table written as a pipe grid in the code; text before the grid is ignored.
     *
     * @param grid the table.
     * @return the table, read.
     * @throws IllegalArgumentException when the table has a mistake; the message names the line.
     */
    public ScenarioTable table(String grid) {
        Assert.notNull(grid, "grid cannot be null.");
        return read(TableText.pipes(grid));
    }

    /**
     * Reads a table written as CSV in the code.
     *
     * @param csv the table.
     * @return the table, read.
     * @throws IllegalArgumentException when the table has a mistake; the message names the line.
     */
    public ScenarioTable csv(String csv) {
        Assert.notNull(csv, "csv cannot be null.");
        return read(TableText.csv(csv));
    }

    /**
     * Reads a table from a file: {@code classpath:scenarios/pricing.md}, {@code file:/path/pricing.csv}, or a path.
     * One starting with {@code file:/} is a URL, as {@code path.toUri()} gives it.
     * A {@code .csv} file is CSV; anything else is a pipe grid (a {@code .md} file, with any text before the grid).
     *
     * @param location where the file is.
     * @return the table, read.
     * @throws IllegalArgumentException when the file is not found or the table has a mistake; the message names the
     *                                  file and line.
     */
    public ScenarioTable file(String location) {
        Assert.notNull(location, "location cannot be null.");
        String source;
        String text;
        if (location.startsWith(CLASSPATH)) {
            source = location.substring(CLASSPATH.length());
            text = resource(source);
        } else {
            if (location.startsWith(FILE + "/")) {
                source = Path.of(URI.create(location.replace(" ", "%20"))).toString();
            } else {
                source = location.startsWith(FILE) ? location.substring(FILE.length()) : location;
            }
            Path path = Path.of(source);
            if (!Files.isRegularFile(path)) throw new IllegalArgumentException("No scenario file at [" + path.toAbsolutePath() + "].");
            try {
                text = Files.readString(path, StandardCharsets.UTF_8);
            } catch (IOException e) {
                throw new UncheckedIOException("Cannot read the scenario file [" + path + "].", e);
            }
        }
        boolean csv = source.toLowerCase(java.util.Locale.ROOT).endsWith(".csv");
        return read(csv ? TableText.csv(text, source, 1) : TableText.pipes(text, source, 1));
    }

    private static String resource(String name) {
        String path = name.startsWith("/") ? name.substring(1) : name;
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        if (loader == null) loader = Scenarios.class.getClassLoader();
        try (InputStream in = loader.getResourceAsStream(path)) {
            if (in == null) throw new IllegalArgumentException("No scenario file [" + name + "] on the classpath.");
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read the scenario file [" + name + "].", e);
        }
    }

    private ScenarioTable read(TableText text) {
        Target runTarget = new Target(target);
        ConverterRegistry registry = (options != null ? RuleContext.builder().with(options).build()
                : RuleContext.builder().build()).getConverterRegistry();
        ScenarioReader reader = new ScenarioReader(runTarget, language, registry);
        return new ScenarioTable(text.getSource(), reader.read(text),
                new RowRunner(runTarget, given, options, language, registry));
    }

    @Override
    public String toString() {
        return "Scenarios{target=" + target.getName() + (language != null ? ", language=" + language : "")
                + (given.isEmpty() ? "" : ", given=" + given.size()) + "}";
    }
}
