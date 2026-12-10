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
package org.febit.libci.engine.exception;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LibciExceptionTest {

    @Test
    void constructorWithMessage() {
        var ex = new TestLibciException("test error");
        assertEquals("test error", ex.getMessage());
        assertInstanceOf(RuntimeException.class, ex);
    }

    @Test
    void constructorWithMessageAndCause() {
        var cause = new RuntimeException("root cause");
        var ex = new TestLibciException("test error", cause);
        assertEquals("test error", ex.getMessage());
        assertEquals(cause, ex.getCause());
    }

    private static class TestLibciException extends LibciException {
        TestLibciException(String message) {
            super(message);
        }

        TestLibciException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
