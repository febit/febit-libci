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

import org.febit.libci.engine.resource.ResourceId;
import org.febit.libci.engine.resource.SourceId;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ProvisionalExceptionTest {

    @Test
    void trackAndSeal() {
        var root = ResourceId.ofGeneric(SourceId.ofIdentity("root"), "a.yml");
        var nested = ResourceId.ofGeneric(SourceId.ofIdentity("root"), "b.yml");
        var provisional = new ProvisionalException("test",
                sources -> new TypeMismatchException("test", "map", "string", null, sources));

        provisional.track(root).track(nested);
        var sealed = (TypeMismatchException) provisional.seal();

        assertEquals(List.of(root, nested), sealed.sources());
        assertEquals(root, sealed.primarySource().orElseThrow());
    }

    @Test
    void duplicateTrailingSourceIgnored() {
        var root = ResourceId.ofGeneric(SourceId.ofIdentity("root"), "a.yml");
        var provisional = new ProvisionalException("test",
                sources -> new TypeMismatchException("test", "map", "string", null, sources));

        assertSame(provisional, provisional.track(root));
        assertSame(provisional, provisional.track(root));

        assertEquals(List.of(root), ((TypeMismatchException) provisional.seal()).sources());
    }

    @Test
    void sourceChainSnapshotIsImmutable() {
        var root = ResourceId.ofGeneric(SourceId.ofIdentity("root"), "a.yml");
        var provisional = new ProvisionalException("test",
                sources -> new TypeMismatchException("test", "map", "string", null, sources));
        provisional.track(root);

        var thrown = ((TypeMismatchException) provisional.seal()).sources();

        assertThrows(UnsupportedOperationException.class, () -> thrown.add(root));
    }

    @Test
    void constructorWithCause() {
        var cause = new RuntimeException("root");
        var provisional = new ProvisionalException("test", cause,
                sources -> new TypeMismatchException("test", "map", "string", null, sources));

        assertEquals(cause, provisional.getCause());
        assertEquals("test", provisional.seal().getMessage());
    }
}
