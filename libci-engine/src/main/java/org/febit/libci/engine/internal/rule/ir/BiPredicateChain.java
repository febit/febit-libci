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
package org.febit.libci.engine.internal.rule.ir;

import org.febit.libci.engine.internal.rule.Context;
import org.febit.libci.engine.internal.rule.MutableRuleEvaluationException;
import org.febit.libci.engine.internal.rule.parser.Token;

import java.io.Serializable;
import java.util.function.BooleanSupplier;

public record BiPredicateChain(
        Token token,
        IPredicate left,
        IPredicate right,
        Operator operator
) implements IPredicate {

    @Override
    public boolean eval(Context context) {
        try {
            return operator.apply(
                    () -> left.eval(context),
                    () -> right.eval(context)
            );
        } catch (MutableRuleEvaluationException ex) {
            throw ex.track(this);
        }
    }

    @Override
    public String toString() {
        return "(" + left
                + ' ' + token.kind().getSymbol()
                + ' ' + right
                + ")";
    }

    @FunctionalInterface
    public interface Operator extends Serializable {

        boolean apply(BooleanSupplier left, BooleanSupplier right);
    }
}
