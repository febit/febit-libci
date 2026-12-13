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
package org.febit.libci.engine.resource.loader;

import org.junit.jupiter.api.Test;
import org.tabletest.junit.TableTest;

import org.febit.libci.engine.DocumentLoader;
import org.febit.libci.engine.exception.MalformedDeclarationException;
import org.febit.libci.engine.exception.MisusedResourceException;
import org.febit.libci.engine.exception.ProvisionalException;
import org.febit.libci.engine.exception.UnavailableResourceException;
import org.febit.libci.engine.resource.RemoteResource;
import org.febit.libci.engine.resource.TemplateResource;
import org.febit.libci.engine.util.Resolution;

import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.io.StringWriter;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class TemplateResourceLoaderTest {

    private static final String CONTENT = ".included-entries_blank: true\n";

    @Test
    void readsFromMap() throws Exception {
        var loader = TemplateResourceLoader.create(Map.of("common.yml", CONTENT));

        assertEquals(CONTENT.strip(), open(loader, template("common.yml")));
    }

    @Test
    void snapshotsTemplates() throws Exception {
        var templates = new HashMap<String, String>();
        templates.put("common.yml", CONTENT);
        var loader = TemplateResourceLoader.create(templates);
        templates.put("common.yml", "changed");

        assertEquals(CONTENT.strip(), open(loader, template("common.yml")));
    }

    @Test
    void rejectsNullResolver() {
        assertThrows(NullPointerException.class, () -> TemplateResourceLoader.of(null));
    }

    @Test
    void fetchesOnEveryOpen() throws Exception {
        var calls = new AtomicInteger();
        var loader = TemplateResourceLoader.of(name -> {
            calls.incrementAndGet();
            return Optional.of(new StringReader(CONTENT));
        });

        open(loader, template("common.yml"));
        open(loader, template("common.yml"));

        assertEquals(2, calls.get());
    }

    @TableTest("""
            name              | reason
            ../secret.yml     | parent segment
            a/../secret.yml   | parent segment
            /etc/passwd       | absolute path
            C:/secret.yml     | URL scheme
            http://host/x.yml | URL scheme
            a\\b.yml          | backslash
            ''                | blank
            """)
    void rejectsInvalidName(String name, String reason) {
        var provisional = assertThrows(ProvisionalException.class,
                () -> TemplateResourceLoader.create(Map.of()).tryOpen(template(name)));

        var ex = assertInstanceOf(MalformedDeclarationException.class, provisional.seal());
        assertTrue(ex.getMessage().contains(reason));
    }

    @Test
    void rejectsNullCharacter() {
        var provisional = assertThrows(ProvisionalException.class,
                () -> TemplateResourceLoader.create(Map.of()).tryOpen(template("a\0b.yml")));

        assertInstanceOf(MalformedDeclarationException.class, provisional.seal());
    }

    @Test
    void reportsMissingWhenTemplateMissing() throws Exception {
        var resolution = TemplateResourceLoader.create(Map.of()).tryOpen(template("missing.yml"));

        assertInstanceOf(Resolution.Missing.class, resolution);
    }

    @Test
    void convertsResolverFailureToProvisional() {
        var loader = TemplateResourceLoader.of(name -> {
            throw new IOException("source down");
        });

        var provisional = assertThrows(ProvisionalException.class,
                () -> loader.tryOpen(template("common.yml")));
        assertInstanceOf(UnavailableResourceException.class, provisional.seal());
    }

    @Test
    void ignoresOtherResources() throws Exception {
        var other = RemoteResource.builder().url("https://example.com/ci.yml").build();

        assertInstanceOf(Resolution.Unsupported.class,
                TemplateResourceLoader.create(Map.of()).tryOpen(other));
    }

    @Test
    void doesNotExpandReferences() {
        assertInstanceOf(Resolution.Unsupported.class,
                TemplateResourceLoader.create(Map.of()).expand(template("common.yml"), "*"));
    }

    @Test
    void rejectsLocalIncludeInsideTemplate() {
        var content = "include:\n  - local: child.yml\n";

        var ex = assertThrows(MisusedResourceException.class,
                () -> DocumentLoader.loader()
                        .entry(template("common.yml"))
                        .resourceLoader(TemplateResourceLoader.create(Map.of("common.yml", content)))
                        .load());

        assertEquals(template("common.yml").id(), ex.resource());
    }

    @Test
    void documentLoaderLoadsTemplate() {
        var doc = DocumentLoader.loader()
                .entry(template("common.yml"))
                .resourceLoader(TemplateResourceLoader.create(Map.of("common.yml", CONTENT)))
                .load();

        assertFalse(doc.inlined().isEmpty());
    }

    private static TemplateResource template(String name) {
        return TemplateResource.builder().name(name).build();
    }

    private static String open(TemplateResourceLoader loader, TemplateResource resource) throws Exception {
        var resolution = loader.tryOpen(resource);
        var ready = assertInstanceOf(Resolution.Ready.class, resolution);
        try (Reader reader = (Reader) ready.value()) {
            var writer = new StringWriter();
            reader.transferTo(writer);
            return writer.toString().strip();
        }
    }
}
