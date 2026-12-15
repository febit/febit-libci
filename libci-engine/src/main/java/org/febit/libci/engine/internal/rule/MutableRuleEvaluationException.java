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
package org.febit.libci.engine.internal.rule;

import org.febit.libci.engine.exception.LibciException;
import org.febit.libci.engine.internal.rule.ir.Expr;
import org.febit.libci.engine.rule.RuleEvaluationException;

import java.util.ArrayList;
import java.util.List;

public class MutableRuleEvaluationException extends LibciException {

    private final List<Expr> stack = new ArrayList<>();

    public MutableRuleEvaluationException(String message) {
        super(message);
    }

    public MutableRuleEvaluationException track(Expr expr) {
        stack.add(expr);
        return this;
    }

    public RuleEvaluationException freeze() {
        var expressions = new ArrayList<String>(stack.size());
        for (var expr : stack) {
            var text = expr.toString();
            if (expressions.isEmpty()
                    || !expressions.get(expressions.size() - 1).equals(text)
            ) {
                expressions.add(text);
            }
        }
        return new RuleEvaluationException(getMessage(), List.copyOf(expressions));
    }
}
