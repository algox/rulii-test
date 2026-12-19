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

import org.rulii.decisiontable.CellTest;
import org.rulii.decisiontable.CellValue;

/**
 * A column of a scenario table, read from its header, and the cells under it.
 *
 * @author Max Arulananthan
 * @since 2.4
 */
sealed interface Column permits Column.Name, Column.Input, Column.Expect {

    /** @return the column's place in the row. */
    int index();

    /** @return the header cell as written. */
    String header();

    /** The {@code scenario} column: each row's name. */
    record Name(int index, String header) implements Column { }

    /**
     * An input: a binding each row makes before the run.
     *
     * @param name     the binding's name.
     * @param type     the type its cells are read into: the header's, else the target's, else String (Object for a
     *                 script cell, which binds its result with the result's class).
     * @param declared whether the type came from the header or the target.
     */
    record Input(int index, String header, String name, Class<?> type, boolean declared) implements Column { }

    /**
     * An expectation, checked after the run.
     *
     * @param kind      what it reads.
     * @param name      the binding or output read ({@link Kind#VALUE}, {@link Kind#OUTPUT}); else null.
     * @param knownType the type the cells are read into when known before the run (an output's, a status); else null,
     *                  and a cell is read into the type of the value found.
     */
    record Expect(int index, String header, Kind kind, String name, Class<?> knownType) implements Column { }

    /** What an expectation reads. */
    enum Kind {
        /** A binding after the run: {@code name?}. */
        VALUE,
        /** A decision table's output: {@code name?} naming an output column. */
        OUTPUT,
        /** The run's result: {@code result?}. */
        RESULT,
        /** A rule's status: {@code status?}. */
        STATUS,
        /** The violation codes: {@code violations?}. */
        VIOLATIONS,
        /** The exception: {@code throws?}. */
        THROWS,
        /** A decision table's matched rows: {@code row?}. */
        ROW,
        /** A free script check: {@code check?}. */
        CHECK
    }

    /** How an input cell binds. */
    enum Binds {
        /** Blank: no binding (or the given one stays). */
        NOTHING,
        /** {@code null}: a binding holding null. */
        NULL,
        /** A literal or a script: a binding holding its value. */
        VALUE
    }

    /**
     * An input cell.
     *
     * @param value the cell read for the column's type; null unless it binds a value.
     */
    record InputCell(Input column, String text, Binds binds, CellValue value) { }

    /**
     * An expectation cell; blank cells are left out.
     *
     * @param test the cell read before the run when its type is known or it is a script; else null, read after the run.
     */
    record ExpectCell(Expect column, String text, CellTest test) { }

    /**
     * One row: a scenario.
     *
     * @param name the {@code scenario} cell; null when there is none or it is blank.
     * @param line the line it is on.
     */
    record Scenario(String name, int line, java.util.List<InputCell> inputs, java.util.List<ExpectCell> expects) { }
}
