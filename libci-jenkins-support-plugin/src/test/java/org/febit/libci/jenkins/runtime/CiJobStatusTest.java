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
package org.febit.libci.jenkins.runtime;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.tabletest.junit.TableTest;

import static org.junit.jupiter.api.Assertions.*;

class CiJobStatusTest {

    @Test
    void allStatusesDefined() {
        Assertions.assertEquals(6, CiJobStatus.values().length);
    }

    @TableTest("""
            status   | value
            UNKNOWN  | __UNKNOWN__
            PENDING  | pending
            RUNNING  | running
            CANCELED | canceled
            SUCCESS  | success
            FAILED   | failed
            """)
    void value(CiJobStatus status, String value) {
        assertEquals(value, status.value());
    }

    @Test
    void valueOfRoundTrip() {
        for (var status : CiJobStatus.values()) {
            assertSame(status, CiJobStatus.valueOf(status.name()));
        }
    }
}
