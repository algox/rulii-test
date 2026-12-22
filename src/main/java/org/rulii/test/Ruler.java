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
package org.rulii.test;

import org.rulii.bind.BindingDeclaration;
import org.rulii.bind.Bindings;
import org.rulii.context.RuleContext;
import org.rulii.context.RuleContextOptions;
import org.rulii.lib.spring.util.Assert;
import org.rulii.model.Runnable;
import org.rulii.trace.record.Recording;
import org.rulii.trace.record.RuleTrace;
import org.rulii.trace.record.TraceRecorder;
import org.rulii.validation.RuleViolations;

/**
 * Runs rules and records what they did, for tests: a front for core's {@link TraceRecorder}, set to record values
 * and keep references (so assertions can read arguments, results and bindings as objects). The trace is core's
 * {@link RuleTrace}; for recording outside tests use {@link TraceRecorder} directly.
 *
 * <pre>{@code
 * // Run a rule, rule set, decision table or rule flow and get its trace
 * RuleTrace trace = Ruler.run(eligibility, age -> 17, name -> "Tom");
 * assertThat(trace).rule("adult").failed().ranOtherwise();
 *
 * // Record the rules your own code runs
 * RuleTrace trace = Ruler.capture(() -> orderService.price(order));
 *
 * // Set up once (clock, locale, bundles, registry), run many times
 * ConfiguredRuler ruler = Ruler.with(options).clock("2026-12-16T09:00", "Europe/London");
 * RuleTrace trace = ruler.run(eligibility, age -> 17);
 *
 * // Record everything run with a context you manage
 * Ruler ruler = Ruler.attach(context);
 * ...
 * RuleTrace trace = ruler.stop();
 * }</pre>
 *
 * @author Max Arulananthan
 * @since 2.4
 */
public final class Ruler {

    /** The binding {@link #run(Runnable, RuleContext) run} reads violations from, binding one when there is none. */
    public static final String RULE_VIOLATIONS = "ruleViolations";

    /** How the test kit records: values on, references kept. */
    private static final TraceRecorder RECORDER = TraceRecorder.builder().standard().references(true).build();

    private final Recording recording;

    private Ruler(Recording recording) {
        super();
        this.recording = recording;
    }

    /**
     * Starts a set-up used by many runs: each run gets a fresh context built from the options.
     *
     * @param options the options (clock, locale, message bundles, registry ...); must not be null.
     * @return the configured ruler.
     */
    public static ConfiguredRuler with(RuleContextOptions options) {
        return new ConfiguredRuler(options);
    }

    /**
     * Runs a rule, rule set, decision table or rule flow with the given bindings and records it.
     *
     * @param runnable what to run; must not be null.
     * @param params the bindings, written as lambdas whose parameter name is the binding's name ({@code age -> 17}).
     * @return the trace; never null. An exception the run throws is in the trace, not thrown.
     */
    public static RuleTrace run(Runnable<?> runnable, BindingDeclaration<?>... params) {
        return run(runnable, RuleContext.builder().build(params));
    }

    /**
     * Runs a rule, rule set, decision table or rule flow over the given bindings and records it.
     *
     * @param runnable what to run; must not be null.
     * @param bindings the bindings; must not be null.
     * @return the trace; never null. An exception the run throws is in the trace, not thrown.
     */
    public static RuleTrace run(Runnable<?> runnable, Bindings bindings) {
        Assert.notNull(bindings, "bindings cannot be null.");
        return run(runnable, RuleContext.builder().build(bindings));
    }

    /**
     * Runs a rule, rule set, decision table or rule flow with the given context and records it. When the context
     * has no {@value #RULE_VIOLATIONS} binding, an empty one is bound first, so the trace always holds the run's
     * violations.
     *
     * @param runnable what to run; must not be null.
     * @param ruleContext the context; must not be null.
     * @return the trace; never null. An exception the run throws is in the trace, not thrown.
     */
    public static RuleTrace run(Runnable<?> runnable, RuleContext ruleContext) {
        Assert.notNull(runnable, "runnable cannot be null.");
        Assert.notNull(ruleContext, "ruleContext cannot be null.");
        if (!ruleContext.getBindings().contains(RULE_VIOLATIONS)) {
            ruleContext.getBindings().bind(RULE_VIOLATIONS, new RuleViolations());
        }
        return RECORDER.run(runnable, ruleContext);
    }

    /**
     * Records the rules, rule sets, decision tables and rule flows your code runs on the calling thread, however
     * they are started, and the work they hand to other threads. A captured trace has no result or bindings: there
     * is no one context to read them from; its violations are those the recorded rules added.
     *
     * @param work the code to run; must not be null.
     * @return the trace; never null. An exception the work throws is in the trace, not thrown.
     */
    public static RuleTrace capture(Work work) {
        Assert.notNull(work, "work cannot be null.");
        return RECORDER.capture(work::run);
    }

    /**
     * Starts recording everything run with the given context (and its forks, on any thread) until {@link #stop()}.
     *
     * @param ruleContext the context; must not be null.
     * @return the ruler; stop it to get the trace.
     */
    public static Ruler attach(RuleContext ruleContext) {
        Assert.notNull(ruleContext, "ruleContext cannot be null.");
        return new Ruler(RECORDER.attach(ruleContext));
    }

    /**
     * Stops recording and returns what ran while it was on.
     *
     * @return the trace; never null.
     * @throws IllegalStateException when this ruler was already stopped.
     */
    public RuleTrace stop() {
        try {
            return recording.stop();
        } catch (IllegalStateException e) {
            throw new IllegalStateException("This Ruler was already stopped.", e);
        }
    }

    /**
     * Code for {@link #capture(Work)}: may throw.
     */
    @FunctionalInterface
    public interface Work {

        /**
         * Runs the code.
         *
         * @throws Exception anything the code throws; it is recorded in the trace.
         */
        void run() throws Exception;
    }
}
