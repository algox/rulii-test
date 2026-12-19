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

import org.rulii.bind.ReservedBindings;
import org.rulii.decisiontable.DecisionTable;
import org.rulii.decisiontable.InputColumn;
import org.rulii.decisiontable.OutputColumn;
import org.rulii.model.InputParameter;
import org.rulii.model.MethodDefinition;
import org.rulii.model.ParameterDefinition;
import org.rulii.model.Runnable;
import org.rulii.rule.Rule;
import org.rulii.rule.RuleDefinition;
import org.rulii.ruleflow.RuleFlow;
import org.rulii.ruleset.RuleSet;

import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * What a scenario table runs against: its kind, the input types it declares and, for a decision table, its outputs.
 *
 * @author Max Arulananthan
 * @since 2.4
 */
final class Target {

    enum Kind { RULE, RULE_SET, DECISION_TABLE, RULE_FLOW, OTHER }

    private final Runnable<?> runnable;
    private final Kind kind;
    private final Map<String, Class<?>> inputTypes;
    private final Map<String, Class<?>> outputTypes;

    Target(Runnable<?> runnable) {
        super();
        this.runnable = runnable;
        this.kind = kindOf(runnable);
        this.inputTypes = inputTypes(runnable);
        this.outputTypes = outputTypes(runnable);
    }

    Runnable<?> runnable() {
        return runnable;
    }

    Kind kind() {
        return kind;
    }

    /** @return the type the target declares for a binding; null when it declares none. */
    Class<?> inputType(String name) {
        return inputTypes.get(name);
    }

    /** @return the type of a decision table's output; null when the target has no such output. */
    Class<?> outputType(String name) {
        return outputTypes.get(name);
    }

    String describe() {
        return switch (kind) {
            case RULE -> "rule";
            case RULE_SET -> "rule set";
            case DECISION_TABLE -> "decision table";
            case RULE_FLOW -> "rule flow";
            case OTHER -> runnable.getClass().getSimpleName();
        } + " [" + runnable.getName() + "]";
    }

    private static Kind kindOf(Runnable<?> runnable) {
        if (runnable instanceof DecisionTable) return Kind.DECISION_TABLE;
        if (runnable instanceof RuleSet<?>) return Kind.RULE_SET;
        if (runnable instanceof RuleFlow<?>) return Kind.RULE_FLOW;
        if (runnable instanceof Rule) return Kind.RULE;
        return Kind.OTHER;
    }

    private static Map<String, Class<?>> inputTypes(Runnable<?> runnable) {
        Map<String, Class<?>> result = new HashMap<>();
        if (runnable instanceof DecisionTable table) {
            for (InputColumn<?> column : table.getInputs()) {
                if (column.getBinding() != null) result.put(column.getBinding(), column.getType());
            }
        }
        if (runnable instanceof RuleSet<?> ruleSet) params(ruleSet.getInputParameters(), result);
        if (runnable instanceof RuleFlow<?> ruleFlow) params(ruleFlow.getInputParameters(), result);
        if (runnable instanceof Rule rule) ruleParams(rule.getDefinition(), result);
        return result;
    }

    private static void params(List<InputParameter<?>> parameters, Map<String, Class<?>> result) {
        if (parameters == null) return;
        for (InputParameter<?> parameter : parameters) result.putIfAbsent(parameter.name(), parameter.type());
    }

    /** The types a rule's methods give their parameters, by name; a name typed two ways is left out. */
    private static void ruleParams(RuleDefinition definition, Map<String, Class<?>> result) {
        if (definition == null) return;
        List<MethodDefinition> methods = new ArrayList<>();
        methods.add(definition.getPreConditionDefinition());
        methods.add(definition.getConditionDefinition());
        if (definition.getThenActionDefinitions() != null) methods.addAll(definition.getThenActionDefinitions());
        methods.add(definition.getOtherwiseActionDefinition());

        Map<String, Class<?>> found = new LinkedHashMap<>();
        Set<String> conflicting = new HashSet<>();
        for (MethodDefinition method : methods) {
            if (method == null || method.getParameterDefinitions() == null) continue;
            for (ParameterDefinition parameter : method.getParameterDefinitions()) {
                String name = parameter.getName();
                if (name == null || ReservedBindings.isReserved(name)) continue;
                Class<?> type = raw(parameter.isBindingType() ? parameter.getUnderlyingType() : parameter.getType());
                if (type == null || type == Object.class) continue;
                Class<?> earlier = found.putIfAbsent(name, type);
                if (earlier != null && earlier != type) conflicting.add(name);
            }
        }
        conflicting.forEach(found::remove);
        found.forEach(result::putIfAbsent);
    }

    private static Class<?> raw(Type type) {
        if (type instanceof Class<?> c) return c.isPrimitive() ? TypeNames.boxed(c) : c;
        if (type instanceof ParameterizedType p && p.getRawType() instanceof Class<?> c) return c;
        return null;
    }

    private static Map<String, Class<?>> outputTypes(Runnable<?> runnable) {
        Map<String, Class<?>> result = new HashMap<>();
        if (runnable instanceof DecisionTable table) {
            for (OutputColumn<?> column : table.getOutputs()) result.put(column.getName(), column.getType());
        }
        return result;
    }
}
