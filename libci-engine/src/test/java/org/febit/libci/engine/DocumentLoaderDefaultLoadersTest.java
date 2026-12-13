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
package org.febit.libci.engine;

import org.junit.jupiter.api.Test;

import org.febit.libci.engine.exception.UnavailableResourceException;
import org.febit.libci.engine.resource.loader.GenericPathResourceLoader;
import org.febit.libci.engine.resource.source.FileSystemSource;

import java.io.IOException;

import static org.febit.libci.engine.test.TestSupport.PROFILES_DIR;
import static org.junit.jupiter.api.Assertions.*;

class DocumentLoaderDefaultLoadersTest {

    final FileSystemSource source;

    DocumentLoaderDefaultLoadersTest() throws IOException {
        source = FileSystemSource.create(PROFILES_DIR.resolve("cases"));
    }

    @Test
    void defaultLoadersLoadLocalFile() {
        var doc = DocumentLoader.loader()
                .entry(source.resource("blank.yml"))
                .load();

        assertFalse(doc.inlined().isEmpty());
    }

    @Test
    void explicitDefaultLoaderDoesNotDuplicate() {
        var doc = DocumentLoader.loader()
                .entry(source.resource("blank.yml"))
                .resourceLoader(GenericPathResourceLoader.get())
                .load();

        assertFalse(doc.inlined().isEmpty());
    }

    @Test
    void disabledDefaultsLeaveNoLoader() {
        var ex = assertThrows(UnavailableResourceException.class,
                () -> DocumentLoader.loader()
                        .entry(source.resource("blank.yml"))
                        .withDefaultResourceLoaders(false)
                        .load());

        assertTrue(ex.getMessage().contains("No resource loader supports resource"));
    }
}
