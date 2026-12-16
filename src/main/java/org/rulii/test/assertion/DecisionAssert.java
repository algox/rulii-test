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
package org.rulii.test.assertion;

import org.rulii.decisiontable.Decision;
import org.rulii.decisiontable.Match;
import org.rulii.lib.spring.util.Assert;

import java.util.List;

/**
 * Assertions on the {@link Decision} of a decision table. A row is named by its id ({@code "gold"}), by the name of
 * its rule ({@code "Rate_gold"}), or, for a row without an id, as {@code "row3"} or {@code "Rate_row3"}.
 *
 * @author Max Arulananthan
 * @since 2.4
 */
public final class DecisionAssert {

    private final Decision decision;

    /**
     * Use {@link org.rulii.test.RuliiAssertions#assertThat(Decision)}.
     *
     * @param decision the decision; must not be null.
     */
    public DecisionAssert(Decision decision) {
        super();
        Assert.notNull(decision, "decision cannot be null.");
        this.decision = decision;
    }

    /**
     * Asserts a row matched (the defaults do not count).
     *
     * @return this.
     */
    public DecisionAssert matched() {
        if (!decision.matched()) {
            fail("Expected table [" + decision.getTableName() + "] to match a row, but "
                    + (decision.isDefault() ? "no row matched and the defaults were used" : "no row matched") + ".");
        }
        return this;
    }

    /**
     * Asserts no row matched (the table's defaults may have been used).
     *
     * @return this.
     */
    public DecisionAssert noMatch() {
        if (decision.matched()) {
            fail("Expected table [" + decision.getTableName() + "] to match no row, but it matched "
                    + rows(decision.getMatches()) + ".");
        }
        return this;
    }

    /**
     * Asserts no row matched and the result is the table's defaults.
     *
     * @return this.
     */
    public DecisionAssert usedDefaults() {
        if (!decision.isDefault()) {
            fail("Expected table [" + decision.getTableName() + "] to use its defaults, but "
                    + (decision.matched() ? "it matched " + rows(decision.getMatches())
                    : "it has no defaults and no row matched") + ".");
        }
        return this;
    }

    /**
     * Asserts exactly one row matched, and it is the given one.
     *
     * @param row the row's id or its rule's name.
     * @return this.
     */
    public DecisionAssert matchedRow(String row) {
        matched();
        List<Match> matches = decision.getMatches();
        if (matches.size() > 1) {
            fail("Expected table [" + decision.getTableName() + "] to match row [" + row + "] alone, but it matched "
                    + matches.size() + " rows: " + rows(matches) + ". Use matchedRows(...) for several.");
        }
        if (!is(matches.get(0), row)) {
            fail("Expected table [" + decision.getTableName() + "] to match row [" + row + "], but it matched "
                    + rows(matches) + ".");
        }
        return this;
    }

    /**
     * Asserts exactly these rows matched, in this order ({@code COLLECT}).
     *
     * @param rows the rows' ids or their rules' names.
     * @return this.
     */
    public DecisionAssert matchedRows(String... rows) {
        List<Match> matches = decision.matched() ? decision.getMatches() : List.of();
        boolean same = matches.size() == rows.length;
        for (int i = 0; same && i < rows.length; i++) same = is(matches.get(i), rows[i]);
        if (!same) {
            fail("Expected table [" + decision.getTableName() + "] to match rows " + List.of(rows) + ", but it matched "
                    + (matches.isEmpty() ? "none" : rows(matches)) + ".");
        }
        return this;
    }

    /**
     * Asserts the value of an output of the one match (or of the defaults). Numbers compare by value:
     * {@code output("rate", 3.9)} holds for a {@code BigDecimal} of {@code 3.90}.
     *
     * @param output   the output column's name.
     * @param expected the expected value.
     * @return this.
     */
    public DecisionAssert output(String output, Object expected) {
        List<Match> matches = decision.getMatches();
        if (matches.isEmpty()) {
            fail("Expected output [" + output + "] to be " + Failures.show(expected) + ", but table ["
                    + decision.getTableName() + "] matched no row and has no defaults.");
        }
        if (matches.size() > 1) {
            fail("Table [" + decision.getTableName() + "] matched " + matches.size() + " rows: read the output of "
                    + "each from decision.getMatches().");
        }
        Match match = matches.get(0);
        if (!match.getOutputs().containsKey(output)) {
            fail("Table [" + decision.getTableName() + "] has no output [" + output + "]; its outputs are "
                    + match.getOutputs().keySet() + ".");
        }
        Object actual = match.get(output);
        if (!Failures.same(expected, actual)) {
            fail("Expected output [" + output + "] to be " + Failures.show(expected) + ", but it was "
                    + Failures.show(actual) + " (" + label(match) + ").");
        }
        return this;
    }

    /**
     * @return whether the match is the named row: by its rule's name, its id, or {@code row<n>}.
     */
    private boolean is(Match match, String row) {
        if (match.isDefault() || row == null) return false;
        if (row.equals(match.getRuleName()) || row.equals(match.getRowId())) return true;
        return row.equals("row" + match.getRowNumber())
                || row.equals(decision.getTableName() + "_row" + match.getRowNumber());
    }

    private static String rows(List<Match> matches) {
        return matches.stream().map(DecisionAssert::label).toList().toString();
    }

    private static String label(Match match) {
        if (match.isDefault()) return "the defaults";
        return "row " + (match.getRowId() != null ? match.getRowId() : String.valueOf(match.getRowNumber()));
    }

    private void fail(String message) {
        Failures.fail(message, "Decision", decision);
    }
}
