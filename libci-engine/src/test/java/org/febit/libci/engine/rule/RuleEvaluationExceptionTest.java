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

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RuleEvaluationExceptionTest {

    @Test
    void constructorWithMessage() {
        var ex = new RuleEvaluationException("rule error", List.of());
        assertEquals("rule error", ex.getMessage());
    }

    @Test
    void primaryExpressionEmpty() {
        var ex = new RuleEvaluationException("test", List.of());
        assertTrue(ex.primaryExpression().isEmpty());
        assertTrue(ex.expressions().isEmpty());
    }

    @Test
    void expressions() {
        var ex = new RuleEvaluationException("test", List.of("a", "b"));

        assertEquals("a", ex.primaryExpression().orElseThrow());
        assertEquals(List.of("a", "b"), ex.expressions());
    }

    @Test
    void expressionsUnmodifiable() {
        var ex = new RuleEvaluationException("test", List.of("a"));
        var expressions = ex.expressions();
        assertThrows(UnsupportedOperationException.class,
                () -> expressions.add("b"));
    }

    @Test
    void copiesInputList() {
        var source = new ArrayList<String>();
        source.add("a");
        var ex = new RuleEvaluationException("test", source);
        source.add("b");

        assertEquals(List.of("a"), ex.expressions());
    }
}
