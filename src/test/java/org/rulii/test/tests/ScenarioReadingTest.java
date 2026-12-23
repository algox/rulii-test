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

import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;
import org.junit.jupiter.api.io.TempDir;
import org.rulii.test.scenario.ScenarioResult;
import org.rulii.test.scenario.ScenarioTable;
import org.rulii.test.scenario.Scenarios;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Reading a scenario table: from files, and every mistake failing when the table is read, naming the line.
 */
class ScenarioReadingTest {

    ScenarioReadingTest() {
        super();
    }

    private static String refused(Runnable read) {
        return assertThrows(IllegalArgumentException.class, read::run).getMessage();
    }

    // ---- files

    @TestFactory
    Stream<DynamicTest> aMarkdownFileOnTheClasspath() {
        return Scenarios.of(ScenarioRules.SHIPPING).file("classpath:scenarios/shipping.md").tests();
    }

    @TestFactory
    Stream<DynamicTest> aCsvFileOnTheClasspath() {
        return ScenarioRules.signup().file("classpath:/scenarios/signup.csv").tests();
    }

    @Test
    void filesNameTheirRowsByFileAndLine() {
        ScenarioTable table = Scenarios.of(ScenarioRules.SHIPPING).file("classpath:scenarios/shipping.md");
        assertEquals("scenarios/shipping.md", table.getSource());
        assertEquals(2, table.size());
        List<ScenarioResult> results = table.run();
        assertEquals("gold [scenarios/shipping.md:7]", results.get(0).getDisplayName());
        assertTrue(results.get(1).isPassed(), results.get(1).report());
        assertEquals("young; no email [scenarios/signup.csv:3]",
                ScenarioRules.signup().file("classpath:scenarios/signup.csv").run().get(1).getDisplayName());
    }

    @Test
    void aFileOnDisk(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("gold.md");
        Files.writeString(file, "| tier | total | discount? |\n| GOLD | 1 | 0.1 |\n");
        Scenarios.of(ScenarioRules.SHIPPING).file(file.toString()).verify();
        Scenarios.of(ScenarioRules.SHIPPING).file("file:" + file).verify();

        Path wrong = dir.resolve("wrong.md");
        Files.writeString(wrong, "| tier | total | discount? |\n| GOLD | 1 | 0.5 |\n");
        AssertionError e = assertThrows(AssertionError.class, () -> Scenarios.of(ScenarioRules.SHIPPING).file(wrong.toString()).verify());
        assertTrue(e.getMessage().startsWith("1 of 1 scenario failed in " + wrong), e.getMessage());
    }

    @Test
    void aMissingFile() {
        assertEquals("No scenario file [scenarios/none.md] on the classpath.",
                refused(() -> Scenarios.of(ScenarioRules.ANY).file("classpath:scenarios/none.md")));
        assertTrue(refused(() -> Scenarios.of(ScenarioRules.ANY).file("no/such/file.md")).startsWith("No scenario file at ["));
    }

    @Test
    void inlineCsv() {
        Scenarios.of(ScenarioRules.SHIPPING).csv("tier,total,discount?\nGOLD,1,0.1\n\"SILVER\",900,0.05\n").verify();
    }

    // ---- mistakes

    @Test
    void headerMistakes() {
        assertEquals("[line 1] column 2 []: the header cell is empty",
                refused(() -> Scenarios.of(ScenarioRules.ANY).table("| a | | b |\n| 1 | 2 | 3 |")));
        assertEquals("[line 1] column 2 [a]: named twice",
                refused(() -> Scenarios.of(ScenarioRules.ANY).table("| a | a |\n| 1 | 2 |")));
        assertEquals("[line 1] column 2 [x ?]: named twice",
                refused(() -> Scenarios.of(ScenarioRules.ANY).table("| x? | x ? |\n| 1 | 2 |")));
        assertEquals("[line 1] column 1 [2nd]: [2nd] is not a name: letters, digits, _ and $, not starting with a digit",
                refused(() -> Scenarios.of(ScenarioRules.ANY).table("| 2nd |\n| 1 |")));
        assertEquals("[line 1] column 1 [a:]: the type after : is missing",
                refused(() -> Scenarios.of(ScenarioRules.ANY).table("| a: |\n| 1 |")));
        assertTrue(refused(() -> Scenarios.of(ScenarioRules.ANY).table("| a:Money |\n| 1 |"))
                .startsWith("[line 1] column 1 [a:Money]: unknown type [Money]; write a common type's simple name"));
    }

    @Test
    void expectationsThatDoNotFitTheTarget() {
        assertTrue(refused(() -> Scenarios.of(ScenarioRules.SIGNUP).table("| age | status? |\n| 1 | PASS |"))
                .startsWith("[line 1] column 2 [status?]: status? is a rule's status, and this table runs a rule set [Signup]"));
        assertEquals("[line 1] column 2 [row?]: row? is the row a decision table matched, and this table runs a rule [Any]",
                refused(() -> Scenarios.of(ScenarioRules.ANY).table("| a | row? |\n| 1 | x |")));
        assertEquals("[line 1] column 3 [result?]: a decision table's result is its outputs: write an output's name (discount?) or row?",
                refused(() -> Scenarios.of(ScenarioRules.SHIPPING).table("| tier | total | result? |\n| GOLD | 1 | x |")));
    }

    @Test
    void rowMistakes() {
        assertEquals("[line 1] the table has no scenarios: no row under the header",
                refused(() -> Scenarios.of(ScenarioRules.ANY).table("| a |")));
        assertEquals("[line 3] the row has 1 cells and the header 2",
                refused(() -> Scenarios.of(ScenarioRules.ANY).table("| a | b |\n| 1 | 2 |\n| 1 |")));
        assertEquals("[line 2] column [age:Integer] cell [ten]: [ten] is not a Integer",
                refused(() -> Scenarios.of(ScenarioRules.ANY).table("| age:Integer |\n| ten |")));
        assertEquals("[line 2] column [check?] cell [true]: check? holds a script: = followed by a test that gives true or false",
                refused(() -> Scenarios.of(ScenarioRules.ANY).table("| a | check? |\n| 1 | true |")));
    }

    @Test
    void cellsOfAKnownTypeAreReadBeforeTheRun() {
        assertTrue(refused(() -> Scenarios.of(ScenarioRules.FREE_SHIPPING).table("| total | country | status? |\n| 1 | UK | PASSED |"))
                .startsWith("[line 2] column [status?] cell [PASSED]: "));
        assertEquals("[line 2] column [discount?] cell [[0.3..0.1]]: the range [[0.3..0.1]] starts above its end",
                refused(() -> Scenarios.of(ScenarioRules.SHIPPING).table("| tier | total | discount? |\n| GOLD | 1 | [0.3..0.1] |")));
    }

    @Test
    void aScriptWithNoLanguage() {
        String message = assertThrows(RuntimeException.class,
                () -> Scenarios.of(ScenarioRules.ANY).table("| a |\n| = 1 |")).getMessage();
        assertTrue(message.startsWith("[line 2] column [a] cell [= 1]: "), message);
    }

    @Test
    void theApiDescribesItself() {
        Scenarios scenarios = Scenarios.of(ScenarioRules.ANY).language("java").given(a -> 1);
        assertEquals("Scenarios{target=Any, language=java, given=1}", scenarios.toString());
        assertEquals("ScenarioTable{1 scenarios}", scenarios.table("| b |\n| 1 |").toString());
        assertEquals("ScenarioTable{scenarios/shipping.md, 2 scenarios}",
                Scenarios.of(ScenarioRules.SHIPPING).file("classpath:scenarios/shipping.md").toString());
    }

    @Test
    void aFileUrlNamesAFile(@TempDir Path folder) throws IOException {
        Path file = Files.createDirectory(folder.resolve("with space")).resolve("shipping.csv");
        Files.writeString(file, "a:Integer,status?\n1,PASS\n");
        String slashes = file.toString().replace('\\', '/');
        String path = slashes.startsWith("/") ? slashes : "/" + slashes;

        for (String location : List.of(file.toUri().toString(), "file:" + path, "file://" + path)) {
            ScenarioTable table = Scenarios.of(ScenarioRules.ANY).file(location);
            table.verify();
            assertEquals(file.toString(), table.getSource(), location);
        }

        String missing = file.resolveSibling("none.csv").toUri().toString();
        assertTrue(refused(() -> Scenarios.of(ScenarioRules.ANY).file(missing)).startsWith("No scenario file at ["));
    }
}
