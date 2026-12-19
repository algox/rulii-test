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
import org.rulii.trace.record.RuleTrace;

import java.time.Clock;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;

/**
 * A {@link Ruler} set up once with {@link RuleContextOptions} (a fixed clock, a locale, message bundles, a registry)
 * and used for many runs: each run gets a fresh context made from the options, so tests do not share bindings.
 * Immutable: {@link #clock(String)} returns a new one. Obtained from {@link Ruler#with(RuleContextOptions)}.
 *
 * <pre>{@code
 * static final ConfiguredRuler RULER = Ruler.with(RuleContextOptions.builder().standard()
 *                 .locale(Locale.UK).messageResolver("messages/loan").build())
 *         .clock("2026-12-16T09:00", "Europe/London");
 *
 * RuleTrace trace = RULER.run(eligibility, age -> 17);
 * }</pre>
 *
 * @author Max Arulananthan
 * @since 2.4
 */
public final class ConfiguredRuler {

    private final RuleContextOptions options;

    ConfiguredRuler(RuleContextOptions options) {
        super();
        Assert.notNull(options, "options cannot be null.");
        this.options = options;
    }

    /**
     * @return the options each run's context is made from.
     */
    public RuleContextOptions getOptions() {
        return options;
    }

    /**
     * Returns a ruler whose clock stands still at the given instant, in UTC.
     *
     * @param instant an instant with its offset, as {@code 2026-12-16T09:00:00Z} or {@code 2026-12-16T10:00:00+01:00}.
     * @return a new ruler with that clock; the other options are kept.
     * @throws IllegalArgumentException when the text is not such an instant.
     */
    public ConfiguredRuler clock(String instant) {
        return clock(instant, "UTC");
    }

    /**
     * Returns a ruler whose clock stands still at the given time, in the given zone. The zone is what a rule turning
     * the clock into a date or a time of day sees (its "today").
     *
     * @param time an instant with its offset ({@code 2026-12-16T09:00:00Z}), or a local date-time in the zone
     *             ({@code 2026-12-16T09:00}).
     * @param zone a zone id, as {@code Europe/London} or {@code UTC}.
     * @return a new ruler with that clock; the other options are kept.
     * @throws IllegalArgumentException when the time or the zone cannot be read.
     */
    public ConfiguredRuler clock(String time, String zone) {
        Assert.notNull(time, "time cannot be null.");
        Assert.notNull(zone, "zone cannot be null.");
        ZoneId zoneId;
        try {
            zoneId = ZoneId.of(zone);
        } catch (DateTimeException e) {
            throw new IllegalArgumentException("Unknown zone [" + zone + "].", e);
        }
        Clock clock = Clock.fixed(instant(time, zoneId), zoneId);
        return new ConfiguredRuler(RuleContextOptions.builder().with(options).clock(clock).build());
    }

    private static Instant instant(String time, ZoneId zone) {
        try {
            return OffsetDateTime.parse(time).toInstant();
        } catch (DateTimeException notOffset) {
            try {
                return LocalDateTime.parse(time).atZone(zone).toInstant();
            } catch (DateTimeException notLocal) {
                throw new IllegalArgumentException("Cannot read the time [" + time + "]: write an instant "
                        + "(2026-12-16T09:00:00Z) or a local date-time (2026-12-16T09:00).", notLocal);
            }
        }
    }

    /**
     * Runs a rule, rule set, decision table or rule flow with a fresh context made from the options, and records
     * what ran.
     *
     * @param runnable what to run; must not be null.
     * @param params   the bindings, written as lambdas whose parameter name is the binding's name.
     * @return the trace; never null. An exception the run throws is in the trace, not thrown.
     * @see Ruler#run(Runnable, RuleContext)
     */
    public RuleTrace run(Runnable<?> runnable, BindingDeclaration<?>... params) {
        return Ruler.run(runnable, context(params));
    }

    /**
     * Runs a rule, rule set, decision table or rule flow with a fresh context made from the options over the given
     * bindings, and records what ran.
     *
     * @param runnable what to run; must not be null.
     * @param bindings the bindings to run with; must not be null.
     * @return the trace; never null. An exception the run throws is in the trace, not thrown.
     * @see Ruler#run(Runnable, RuleContext)
     */
    public RuleTrace run(Runnable<?> runnable, Bindings bindings) {
        return Ruler.run(runnable, context(bindings));
    }

    /**
     * Makes a fresh context from the options, for tests that hand it to application code (and may record it with
     * {@link Ruler#attach(RuleContext)}).
     *
     * @param params the bindings, written as lambdas.
     * @return a new context; never null.
     */
    public RuleContext context(BindingDeclaration<?>... params) {
        Bindings bindings = Bindings.builder().standard();
        if (params != null) bindings.bind(params);
        return context(bindings);
    }

    /**
     * Makes a fresh context from the options over the given bindings.
     *
     * @param bindings the bindings; must not be null.
     * @return a new context; never null.
     */
    public RuleContext context(Bindings bindings) {
        Assert.notNull(bindings, "bindings cannot be null.");
        return RuleContext.builder().with(options).bindings(bindings).build();
    }

    @Override
    public String toString() {
        return "ConfiguredRuler{" + options + "}";
    }
}
