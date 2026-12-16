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
import org.rulii.trace.ContextTracer;
import org.rulii.trace.RuliiListener;
import org.rulii.validation.RuleViolations;

/**
 * Runs rules and records what they did, for tests. A test helper: for tracing in production, add a listener to a
 * context's {@link org.rulii.trace.Tracer}.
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

    private final RuleContext ruleContext;
    private final TraceListener listener;
    private boolean stopped;

    private Ruler(RuleContext ruleContext, TraceListener listener) {
        super();
        this.ruleContext = ruleContext;
        this.listener = listener;
    }

    /**
     * Sets up a ruler for many runs: each run gets a fresh context made from the options (a fixed clock, a locale,
     * message bundles, a registry ...).
     *
     * @param options the options, as {@code RuleContextOptions.builder().standard()...build()}; must not be null.
     * @return a configured ruler; never null.
     */
    public static ConfiguredRuler with(RuleContextOptions options) {
        return new ConfiguredRuler(options);
    }

    /**
     * Runs a rule, rule set, decision table or rule flow with the given bindings and records what ran.
     *
     * @param runnable what to run; must not be null.
     * @param params   the bindings, written as lambdas whose parameter name is the binding's name
     *                 ({@code age -> 17}).
     * @return the trace; never null. An exception the run throws is in the trace, not thrown.
     * @see #run(Runnable, RuleContext)
     */
    public static RuleTrace run(Runnable<?> runnable, BindingDeclaration<?>... params) {
        return run(runnable, RuleContext.builder().build(params));
    }

    /**
     * Runs a rule, rule set, decision table or rule flow over the given bindings and records what ran.
     *
     * @param runnable what to run; must not be null.
     * @param bindings the bindings to run with; must not be null.
     * @return the trace; never null. An exception the run throws is in the trace, not thrown.
     * @see #run(Runnable, RuleContext)
     */
    public static RuleTrace run(Runnable<?> runnable, Bindings bindings) {
        Assert.notNull(bindings, "bindings cannot be null.");
        return run(runnable, RuleContext.builder().build(bindings));
    }

    /**
     * Runs a rule, rule set, decision table or rule flow with the given context and records what ran.
     *
     * <p>When nothing is bound as {@value #RULE_VIOLATIONS}, a {@link RuleViolations} is bound under that name in
     * the context's current scope first, so that the violations the run reports can be read from the trace
     * afterwards. Everything run with the context is recorded while this call runs, including work it hands to
     * other threads.
     *
     * @param runnable    what to run; must not be null.
     * @param ruleContext the context to run with; must not be null.
     * @return the trace; never null. An exception the run throws is in the trace, not thrown.
     */
    public static RuleTrace run(Runnable<?> runnable, RuleContext ruleContext) {
        Assert.notNull(runnable, "runnable cannot be null.");
        Assert.notNull(ruleContext, "ruleContext cannot be null.");
        if (!ruleContext.getBindings().contains(RULE_VIOLATIONS)) {
            ruleContext.getBindings().bind(RULE_VIOLATIONS, new RuleViolations());
        }

        Ruler ruler = attach(ruleContext);
        Object result = null;
        Exception exception = null;
        try {
            result = runnable.run(ruleContext);
        } catch (Exception e) {
            exception = e;
        }
        return ruler.finish(result, exception);
    }

    /**
     * Records the rules, rule sets, decision tables and rule flows that run on the calling thread while the work
     * runs, however they are started: by the work itself or by code it calls ({@code rule.run(bindings)} in a
     * service, say). Work the rules hand to other threads (asynchronous steps) is not recorded, and neither is
     * anything other threads run meanwhile, so tests running in parallel do not see each other's rules.
     *
     * @param work the code to run; must not be null.
     * @return the trace; never null. An exception the work throws is in the trace, not thrown.
     */
    public static RuleTrace capture(Work work) {
        Assert.notNull(work, "work cannot be null.");
        TraceListener listener = new TraceListener(Thread.currentThread());
        ContextTracer.addGlobalListener((RuliiListener) listener);
        Exception exception = null;
        try {
            work.run();
        } catch (Exception e) {
            exception = e;
        } finally {
            ContextTracer.removeGlobalListener((RuliiListener) listener);
        }
        return new RuleTrace(listener.getRoots(), null, exception, null, null);
    }

    /**
     * Starts recording everything run with the given context (and its forks, on any thread) until
     * {@link #stop()}.
     *
     * @param ruleContext the context; must not be null.
     * @return the recording; call {@link #stop()} to end it and get the trace.
     */
    public static Ruler attach(RuleContext ruleContext) {
        Assert.notNull(ruleContext, "ruleContext cannot be null.");
        TraceListener listener = new TraceListener(null);
        ruleContext.getTracer().addListener((RuliiListener) listener);
        return new Ruler(ruleContext, listener);
    }

    /**
     * Ends the recording and returns what ran while it was on. The violations are read from the context's
     * {@value #RULE_VIOLATIONS} binding when it holds a {@link RuleViolations}.
     *
     * @return the trace; never null.
     * @throws IllegalStateException when the recording was already stopped.
     */
    public RuleTrace stop() {
        return finish(null, null);
    }

    private synchronized RuleTrace finish(Object result, Exception exception) {
        if (stopped) throw new IllegalStateException("This Ruler was already stopped.");
        stopped = true;
        ruleContext.getTracer().removeListener((RuliiListener) listener);
        RuleViolations violations = ruleContext.getBindings().contains(RULE_VIOLATIONS, RuleViolations.class)
                ? ruleContext.getBindings().getValue(RULE_VIOLATIONS, RuleViolations.class)
                : null;
        return new RuleTrace(listener.getRoots(), result, exception, violations, ruleContext);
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
