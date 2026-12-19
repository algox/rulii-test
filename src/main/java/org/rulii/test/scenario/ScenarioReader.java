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

import org.rulii.convert.ConverterRegistry;
import org.rulii.decisiontable.CellTest;
import org.rulii.decisiontable.CellValue;
import org.rulii.decisiontable.TableText;
import org.rulii.rule.RuleExecutionStatus;
import org.rulii.test.scenario.Column.Binds;
import org.rulii.test.scenario.Column.Expect;
import org.rulii.test.scenario.Column.ExpectCell;
import org.rulii.test.scenario.Column.Input;
import org.rulii.test.scenario.Column.InputCell;
import org.rulii.test.scenario.Column.Kind;
import org.rulii.test.scenario.Column.Scenario;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Reads a scenario table: sorts the header into columns and reads every cell it can before any row runs, so a
 * mistake in the table fails at once, naming its source and line.
 *
 * @author Max Arulananthan
 * @since 2.4
 */
final class ScenarioReader {

    static final String SCENARIO = "scenario";

    private static final Map<String, Kind> SPECIAL = Map.of(
            "result", Kind.RESULT, "status", Kind.STATUS, "violations", Kind.VIOLATIONS,
            "throws", Kind.THROWS, "row", Kind.ROW, "check", Kind.CHECK);

    private final Target target;
    private final String language;
    private final ConverterRegistry registry;

    ScenarioReader(Target target, String language, ConverterRegistry registry) {
        super();
        this.target = target;
        this.language = language;
        this.registry = registry;
    }

    /** @throws IllegalArgumentException naming the source and line of the mistake. */
    List<Scenario> read(TableText table) {
        List<Column> columns = columns(table);
        if (table.getRows().isEmpty()) {
            throw new IllegalArgumentException(table.where(table.getHeader().line()) + "the table has no scenarios: no row under the header");
        }
        List<Scenario> result = new ArrayList<>(table.getRows().size());
        for (TableText.Row row : table.getRows()) result.add(scenario(table, columns, row));
        return result;
    }

    private List<Column> columns(TableText table) {
        TableText.Row header = table.getHeader();
        List<Column> columns = new ArrayList<>(header.cells().size());
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < header.cells().size(); i++) {
            String text = header.cells().get(i).strip();
            String where = table.where(header.line()) + "column " + (i + 1) + " [" + text + "]: ";
            if (text.isEmpty()) throw new IllegalArgumentException(where + "the header cell is empty");
            Column column = column(i, text, where);
            String key = column instanceof Input input ? input.name()
                    : column instanceof Expect expect ? expect.header().replace(" ", "") : SCENARIO;
            if (!seen.add(key)) throw new IllegalArgumentException(where + "named twice");
            columns.add(column);
        }
        return columns;
    }

    private Column column(int index, String text, String where) {
        if (text.equals(SCENARIO)) return new Column.Name(index, text);
        if (text.endsWith("?")) return expect(index, text, text.substring(0, text.length() - 1).strip(), where);

        int colon = text.indexOf(':');
        String name = colon < 0 ? text : text.substring(0, colon).strip();
        checkName(name, where);
        if (colon >= 0) {
            String typeName = text.substring(colon + 1).strip();
            if (typeName.isEmpty()) throw new IllegalArgumentException(where + "the type after : is missing");
            try {
                return new Input(index, text, name, TypeNames.resolve(typeName), true);
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException(where + e.getMessage(), e);
            }
        }
        Class<?> declared = target.inputType(name);
        return new Input(index, text, name, declared != null ? declared : String.class, declared != null);
    }

    private Expect expect(int index, String text, String name, String where) {
        checkName(name, where);
        Kind special = SPECIAL.get(name);
        if (special != null) {
            switch (special) {
                case STATUS -> {
                    if (target.kind() != Target.Kind.RULE) {
                        throw new IllegalArgumentException(where + "status? is a rule's status, and this table runs a "
                                + target.describe() + "; use check? with a script for anything else");
                    }
                    return new Expect(index, text, special, null, RuleExecutionStatus.class);
                }
                case ROW -> {
                    if (target.kind() != Target.Kind.DECISION_TABLE) {
                        throw new IllegalArgumentException(where + "row? is the row a decision table matched, and this table runs a " + target.describe());
                    }
                    return new Expect(index, text, special, null, null);
                }
                case RESULT -> {
                    if (target.kind() == Target.Kind.DECISION_TABLE) {
                        throw new IllegalArgumentException(where + "a decision table's result is its outputs: write an output's name"
                                + " (discount?) or row?");
                    }
                    return new Expect(index, text, special, null, null);
                }
                default -> {
                    return new Expect(index, text, special, null, null);
                }
            }
        }
        Class<?> output = target.outputType(name);
        if (output != null) return new Expect(index, text, Kind.OUTPUT, name, output);
        return new Expect(index, text, Kind.VALUE, name, null);
    }

    private static void checkName(String name, String where) {
        boolean ok = !name.isEmpty() && Character.isJavaIdentifierStart(name.charAt(0));
        for (int i = 1; ok && i < name.length(); i++) ok = Character.isJavaIdentifierPart(name.charAt(i));
        if (!ok) {
            throw new IllegalArgumentException(where + "[" + name + "] is not a name: letters, digits, _ and $,"
                    + " not starting with a digit");
        }
    }

    private Scenario scenario(TableText table, List<Column> columns, TableText.Row row) {
        if (row.cells().size() != columns.size()) {
            throw new IllegalArgumentException(table.where(row.line()) + "the row has " + row.cells().size()
                    + " cells and the header " + columns.size());
        }
        String name = null;
        List<InputCell> inputs = new ArrayList<>();
        List<ExpectCell> expects = new ArrayList<>();
        for (Column column : columns) {
            String text = row.cells().get(column.index()).strip();
            String where = table.where(row.line()) + "column [" + column.header() + "] cell [" + text + "]: ";
            try {
                if (column instanceof Column.Name) {
                    if (!text.isEmpty()) name = text;
                } else if (column instanceof Input input) {
                    inputs.add(input(input, text));
                } else if (column instanceof Expect expect) {
                    ExpectCell cell = expect(expect, text);
                    if (cell != null) expects.add(cell);
                }
            } catch (RuntimeException e) {
                throw new IllegalArgumentException(where + e.getMessage(), e);
            }
        }
        return new Scenario(name, row.line(), List.copyOf(inputs), List.copyOf(expects));
    }

    private InputCell input(Input column, String text) {
        if (text.isEmpty()) return new InputCell(column, text, Binds.NOTHING, null);
        if (text.equals("null")) return new InputCell(column, text, Binds.NULL, null);
        // a script without a declared type binds its result as it is; a literal without one is text
        Class<?> type = text.startsWith("=") && !column.declared() ? Object.class : column.type();
        return new InputCell(column, text, Binds.VALUE, CellValue.parse(text, type, language, registry));
    }

    private ExpectCell expect(Expect column, String text) {
        if (text.isEmpty()) return null;
        boolean script = text.startsWith("=");
        switch (column.kind()) {
            case CHECK -> {
                if (!script) throw new IllegalArgumentException("check? holds a script: = followed by a test that gives true or false");
                return new ExpectCell(column, text, CellTest.parse(text, Object.class, language, registry));
            }
            case VIOLATIONS, ROW, THROWS -> {
                // lists of names; a script is read now, the names when checked
                return new ExpectCell(column, text, script ? CellTest.parse(text, Object.class, language, registry) : null);
            }
            default -> {
                if (text.equals("-")) return null;
                if (script) return new ExpectCell(column, text, CellTest.parse(text, Object.class, language, registry));
                if (column.knownType() != null) return new ExpectCell(column, text, CellTest.parse(text, column.knownType(), language, registry));
                return new ExpectCell(column, text, null);
            }
        }
    }
}
