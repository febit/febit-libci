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
package org.febit.libci.engine.resource.support;

import org.junit.jupiter.api.Test;
import org.tabletest.junit.TableTest;

import org.febit.libci.engine.exception.MalformedDeclarationException;
import org.febit.libci.engine.exception.MalformedDeclarationException.Kind;
import org.febit.libci.engine.exception.ProvisionalException;
import org.febit.libci.engine.util.Resolution;

import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.*;

class PathMappingTest {

    private static PathMapping<String> mapping() {
        var table = new TreeMap<String, String>();
        table.put("ci.yml", "root");
        table.put("includes/base.yml", "base");
        return PathMapping.of(table);
    }

    @Test
    void mapReturnsReadyForHit() throws Exception {
        var resolution = mapping().map("./ci.yml");

        var ready = assertInstanceOf(Resolution.Ready.class, resolution);
        assertEquals("root", ready.value());
    }

    @Test
    void mapReturnsMissingForMiss() throws Exception {
        assertInstanceOf(Resolution.Missing.class, mapping().map("absent.yml"));
    }

    @TableTest("""
            path
            ../secret.yml
            a/../../x.yml
            C:/secret.yml
            """)
    void mapRejectsInvalidPath(String path) {
        var provisional = assertThrows(ProvisionalException.class, () -> mapping().map(path));

        var ex = assertInstanceOf(MalformedDeclarationException.class, provisional.seal());
        assertEquals(Kind.INCLUDE, ex.kind());
        assertTrue(ex.getMessage().contains(path), ex.getMessage());
    }

    @Test
    void expandMatchesByAntPattern() {
        assertEquals(2, mapping().expand("**").count());
        assertEquals(1, mapping().expand("includes/*.yml").count());
        assertTrue(mapping().expand("nope/**").findAny().isEmpty());
    }

    @Test
    void tableIsImmutable() {
        var table = new TreeMap<String, String>();
        table.put("ci.yml", "root");
        var mapping = PathMapping.of(table);
        table.put("added.yml", "later");

        assertEquals(1, mapping.table().size());
    }
}
