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

import org.junit.platform.engine.ConfigurationParameters;
import org.junit.platform.launcher.TestExecutionListener;
import org.junit.platform.launcher.TestPlan;

/**
 * Starts the test run's rule coverage and writes its report: registered with the JUnit launcher through
 * {@code META-INF/services}, so having rulii-test on the test classpath is enough. Does nothing unless
 * {@code rulii.coverage.enabled=true}; see {@link RuliiCoverage} for the settings. JUnit's own
 * {@code junit.platform.execution.listeners.deactivate} switches it off altogether.
 *
 * @author Max Arulananthan
 * @since 2.4
 */
public class CoverageListener implements TestExecutionListener {

    public CoverageListener() {
        super();
    }

    @Override
    public void testPlanExecutionStarted(TestPlan testPlan) {
        ConfigurationParameters parameters = testPlan.getConfigurationParameters();
        CoverageSession.planStarted(() -> CoverageSettings.read(parameters::get, parameters.keySet()), System.out);
    }

    @Override
    public void testPlanExecutionFinished(TestPlan testPlan) {
        CoverageSession.planFinished(System.out);
    }
}
