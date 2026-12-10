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

import org.febit.libci.engine.exception.LibciException;

import java.util.List;
import java.util.Optional;

public final class RuleEvaluationException extends LibciException {

    private final List<String> expressions;

    public RuleEvaluationException(String message, List<String> expressions) {
        super(message);
        this.expressions = List.copyOf(expressions);
    }

    public Optional<String> primaryExpression() {
        return expressions.stream().findFirst();
    }

    public List<String> expressions() {
        return expressions;
    }
}
