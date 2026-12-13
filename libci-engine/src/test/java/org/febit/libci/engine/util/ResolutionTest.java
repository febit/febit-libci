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
package org.febit.libci.engine.util;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ResolutionTest {

    @Test
    void factoriesProduceDistinctVariants() {
        assertInstanceOf(Resolution.Unsupported.class, Resolution.unsupported());
        assertInstanceOf(Resolution.Missing.class, Resolution.missing());

        var ready = assertInstanceOf(Resolution.Ready.class, Resolution.of("value"));
        assertEquals("value", ready.value());
    }

    @Test
    void statelessVariantsAreEqual() {
        assertEquals(Resolution.unsupported(), Resolution.unsupported());
        assertEquals(Resolution.missing(), Resolution.missing());
        assertNotEquals(Resolution.unsupported(), Resolution.missing());
    }

    @Test
    void readyEqualityFollowsValue() {
        assertEquals(Resolution.of("a"), Resolution.of("a"));
        assertNotEquals(Resolution.of("a"), Resolution.of("b"));
        assertNotEquals(Resolution.of("a"), Resolution.missing());
    }

    @Test
    void readyRejectsNullValue() {
        assertThrows(NullPointerException.class, () -> Resolution.of(null));
    }
}
