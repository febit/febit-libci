/*
 * Copyright 2025-present febit.org (support@febit.org)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.febit.libci.engine.rule;

import org.febit.libci.engine.internal.rule.ContextImpl;
import org.febit.libci.engine.internal.rule.MutableRuleEvaluationException;
import org.febit.libci.engine.internal.rule.PredicateCompiler;
import org.febit.libci.engine.internal.rule.ir.Predicate;
import org.febit.libci.engine.model.RuleSpec;
import org.febit.libci.engine.spi.WorkspaceApi;
import org.febit.libci.engine.var.VarSupplier;

import lombok.RequiredArgsConstructor;

import java.util.HashMap;
import java.util.Map;

@RequiredArgsConstructor(staticName = "create")
public class RuleEvaluator {

    private final Map<String, Predicate> compiled = new HashMap<>();

    private final WorkspaceApi workspaceApi;

    public boolean matches(RuleSpec rule, VarSupplier vars) {
        var if0 = rule.if0();
        if (if0 != null && !eval(if0, vars)) {
            return false;
        }

        var changes = rule.changes();
        if (!changes.paths().isEmpty()
                && !workspaceApi.hasChanges(changes)) {
            return false;
        }

        var exists = rule.exists();
        if (!exists.paths().isEmpty()
                && !workspaceApi.exists(exists)) {
            return false;
        }
        return true;
    }

    @SuppressWarnings({
            "BooleanMethodIsAlwaysInverted"
    })
    private boolean eval(String expr, VarSupplier vars) {
        var predicate = compiled.computeIfAbsent(expr, PredicateCompiler::compile);
        var context = ContextImpl.builder()
                .vars(vars)
                .build();
        try {
            return predicate.eval(context);
        } catch (MutableRuleEvaluationException ex) {
            throw ex.freeze();
        }
    }

}
