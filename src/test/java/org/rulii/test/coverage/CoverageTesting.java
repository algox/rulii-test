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
import org.rulii.trace.coverage.Minimum;

import java.io.PrintStream;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Test access to the package's internals (test sources only).
 *
 * @author Max Arulananthan
 * @since 2.4
 */
public final class CoverageTesting {

    private CoverageTesting() {
        super();
    }

    /** The settings as read. */
    public record Read(boolean enabled, String targets, List<Minimum> minimums, List<String> excludeNames,
                       List<String> excludeCategories, List<String> excludeTags, boolean branches, Path output,
                       List<String> unknown) {
    }

    public static Read read(Map<String, String> parameters) {
        CoverageSettings settings = CoverageSettings.read(key -> Optional.ofNullable(parameters.get(key)),
                parameters.keySet());
        return new Read(settings.enabled(), settings.targets(), settings.minimums(), settings.excludeNames(),
                settings.excludeCategories(), settings.excludeTags(), settings.branches(), settings.output(),
                settings.unknown());
    }

    public static void planStarted(Map<String, String> parameters, PrintStream out) {
        CoverageSession.planStarted(() -> CoverageSettings.read(key -> Optional.ofNullable(parameters.get(key)),
                parameters.keySet()), out);
    }

    public static void planFinished(PrintStream out) {
        CoverageSession.planFinished(out);
    }

    public static boolean isRunning() {
        CoverageSession session = CoverageSession.current();
        return session != null && session.coverage != null && session.coverage.isRunning();
    }

    public static RuleRegistry registry(String targets) {
        return CoverageSession.registry(targets);
    }

    public static void clear() {
        CoverageSession.clear();
    }
}
