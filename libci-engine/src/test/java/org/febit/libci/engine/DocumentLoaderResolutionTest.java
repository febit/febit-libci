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
import org.junit.jupiter.api.io.TempDir;

import org.febit.libci.engine.exception.AmbiguousResourceException;
import org.febit.libci.engine.exception.MalformedDeclarationException;
import org.febit.libci.engine.exception.MalformedDeclarationException.Kind;
import org.febit.libci.engine.exception.ProvisionalException;
import org.febit.libci.engine.exception.UnavailableResourceException;
import org.febit.libci.engine.resource.GenericPathResource;
import org.febit.libci.engine.resource.ProjectResource;
import org.febit.libci.engine.resource.Resource;
import org.febit.libci.engine.resource.ResourceLoader;
import org.febit.libci.engine.resource.loader.GenericPathResourceLoader;
import org.febit.libci.engine.resource.source.FileSystemSource;
import org.febit.libci.engine.resource.source.PathSource;
import org.febit.libci.engine.util.Resolution;

import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DocumentLoaderResolutionTest {

    @TempDir
    Path dir;

    @Test
    void expandWithoutClaimingLoaderFails() throws Exception {
        writeInclude();
        var entry = FileSystemSource.create(dir).resource("ci.yml");

        var ex = assertThrows(UnavailableResourceException.class,
                () -> DocumentLoader.loader()
                        .entry(entry)
                        .withDefaultResourceLoaders(false)
                        .resourceLoader(GenericPathResourceLoader.get())
                        .load());

        assertTrue(ex.getMessage().contains("No resource loader supports pattern expansion"),
                ex.getMessage());
    }

    @Test
    void expandWithMatchingLoaderSucceeds() throws Exception {
        writeInclude();
        var source = FileSystemSource.create(dir);
        var entry = source.resource("ci.yml");

        var doc = DocumentLoader.loader()
                .entry(entry)
                .withDefaultResourceLoaders(false)
                .resourceLoader(expanderOnlyLoader(source))
                .resourceLoader(GenericPathResourceLoader.get())
                .load();

        assertFalse(doc.inlined().isEmpty());
    }

    @Test
    void expandWithMultipleClaimingLoadersFails() throws Exception {
        writeInclude();
        var source = FileSystemSource.create(dir);
        var entry = source.resource("ci.yml");

        var ex = assertThrows(AmbiguousResourceException.class,
                () -> DocumentLoader.loader()
                        .entry(entry)
                        .withDefaultResourceLoaders(false)
                        .resourceLoader(expanderOnlyLoader(source))
                        .resourceLoader(expanderOnlyLoader(source))
                        .resourceLoader(GenericPathResourceLoader.get())
                        .load());

        assertTrue(ex.getMessage().contains("expand"), ex.getMessage());
    }

    @Test
    void openWithNoClaimingLoaderFails() throws Exception {
        Files.writeString(dir.resolve("ci.yml"), ".included-entries_blank: true\n");
        var entry = FileSystemSource.create(dir).resource("ci.yml");

        var ex = assertThrows(UnavailableResourceException.class,
                () -> DocumentLoader.loader()
                        .entry(entry)
                        .withDefaultResourceLoaders(false)
                        .load());

        assertTrue(ex.getMessage().contains("No resource loader supports resource"),
                ex.getMessage());
    }

    @Test
    void openWithMissingClaimReportsNotFound() throws Exception {
        Files.writeString(dir.resolve("ci.yml"), ".included-entries_blank: true\n");
        var entry = FileSystemSource.create(dir).resource("ci.yml");

        var ex = assertThrows(UnavailableResourceException.class,
                () -> DocumentLoader.loader()
                        .entry(entry)
                        .withDefaultResourceLoaders(false)
                        .resourceLoader(missingOnlyLoader())
                        .load());

        assertTrue(ex.getMessage().contains("Resource not found"), ex.getMessage());
    }

    @Test
    void openWithMultipleClaimingLoadersFailsAndClosesReaders() throws Exception {
        Files.writeString(dir.resolve("ci.yml"), ".included-entries_blank: true\n");
        var entry = FileSystemSource.create(dir).resource("ci.yml");
        var closed = new AtomicInteger();

        var ex = assertThrows(AmbiguousResourceException.class,
                () -> DocumentLoader.loader()
                        .entry(entry)
                        .withDefaultResourceLoaders(false)
                        .resourceLoader(openOnlyLoader(closed))
                        .resourceLoader(openOnlyLoader(closed))
                        .load());

        assertTrue(ex.getMessage().contains("open"), ex.getMessage());
        assertEquals(2, closed.get());
    }

    @Test
    void openKeepsReadyWhenLaterLoaderReportsMissing() throws Exception {
        Files.writeString(dir.resolve("ci.yml"), ".included-entries_blank: true\n");
        var entry = FileSystemSource.create(dir).resource("ci.yml");
        var closed = new AtomicInteger();

        var doc = DocumentLoader.loader()
                .entry(entry)
                .withDefaultResourceLoaders(false)
                .resourceLoader(openOnlyLoader(closed, ".included-entries_blank: true\n"))
                .resourceLoader(missingOnlyLoader())
                .load();

        assertFalse(doc.inlined().isEmpty());
    }

    @Test
    void openWithLaterLoaderFailureClosesSelectedReader() throws Exception {
        Files.writeString(dir.resolve("ci.yml"), ".included-entries_blank: true\n");
        var entry = FileSystemSource.create(dir).resource("ci.yml");
        var closed = new AtomicInteger();

        var ex = assertThrows(UnavailableResourceException.class,
                () -> DocumentLoader.loader()
                        .entry(entry)
                        .withDefaultResourceLoaders(false)
                        .resourceLoader(openOnlyLoader(closed))
                        .resourceLoader(throwingOpenLoader())
                        .load());

        assertTrue(ex.getMessage().contains("broken loader"), ex.getMessage());
        assertEquals(1, closed.get());
    }

    @Test
    void closeFailureIsReportedAsResourceLoadFailed() throws Exception {
        Files.writeString(dir.resolve("ci.yml"), ".included-entries_blank: true\n");
        var entry = FileSystemSource.create(dir).resource("ci.yml");

        var ex = assertThrows(UnavailableResourceException.class,
                () -> DocumentLoader.loader()
                        .entry(entry)
                        .withDefaultResourceLoaders(false)
                        .resourceLoader(new ResourceLoader() {
                            @Override
                            public Resolution<Stream<Resource>> expand(Resource refer, String pattern) {
                                return Resolution.unsupported();
                            }

                            @Override
                            public Resolution<Reader> tryOpen(Resource resource) {
                                return Resolution.of(new Reader() {
                                    private final StringReader delegate =
                                            new StringReader(".included-entries_blank: true\n");

                                    @Override
                                    public int read(char[] cbuf, int off, int len) throws IOException {
                                        return delegate.read(cbuf, off, len);
                                    }

                                    @Override
                                    public void close() throws IOException {
                                        throw new IOException("close failed");
                                    }
                                });
                            }
                        })
                        .load());

        assertTrue(ex.getMessage().contains("ci.yml"), ex.getMessage());
    }

    @Test
    void openWithEscapingPathReportsMalformedDeclaration() throws Exception {
        var source = FileSystemSource.create(dir);
        var entry = source.resource("../outside.yml");

        var ex = assertThrows(MalformedDeclarationException.class,
                () -> DocumentLoader.loader()
                        .entry(entry)
                        .withDefaultResourceLoaders(false)
                        .resourceLoader(GenericPathResourceLoader.get())
                        .load());

        assertEquals(Kind.INCLUDE, ex.kind());
        assertTrue(ex.getMessage().contains("Invalid resource path"), ex.getMessage());
    }

    private void writeInclude() throws IOException {
        Files.writeString(dir.resolve("ci.yml"),
                "include:\n  - project: group/shared\n    file: child.yml\n");
        Files.writeString(dir.resolve("child.yml"), ".included-entries_blank: true\n");
    }

    private static ResourceLoader missingOnlyLoader() {
        return new ResourceLoader() {
            @Override
            public Resolution<Stream<Resource>> expand(Resource refer, String pattern) {
                return Resolution.unsupported();
            }

            @Override
            public Resolution<Reader> tryOpen(Resource resource) {
                return Resolution.missing();
            }
        };
    }

    private static ResourceLoader openOnlyLoader(AtomicInteger closed) {
        return openOnlyLoader(closed, "");
    }

    private static ResourceLoader openOnlyLoader(AtomicInteger closed, String content) {
        return new ResourceLoader() {
            @Override
            public Resolution<Stream<Resource>> expand(Resource refer, String pattern) {
                return Resolution.unsupported();
            }

            @Override
            public Resolution<Reader> tryOpen(Resource resource) {
                return Resolution.of(new StringReader(content) {
                    @Override
                    public void close() {
                        closed.incrementAndGet();
                    }
                });
            }
        };
    }

    private static ResourceLoader throwingOpenLoader() {
        return new ResourceLoader() {
            @Override
            public Resolution<Stream<Resource>> expand(Resource refer, String pattern) {
                return Resolution.unsupported();
            }

            @Override
            public Resolution<Reader> tryOpen(Resource resource) throws ProvisionalException {
                throw ProvisionalException.unavailableResource(
                        "broken loader", null, resource.id());
            }
        };
    }

    private static ResourceLoader expanderOnlyLoader(PathSource source) {
        return new ResourceLoader() {
            @Override
            public Resolution<Stream<Resource>> expand(Resource refer, String pattern) {
                if (refer instanceof ProjectResource) {
                    return Resolution.of(Stream.of(GenericPathResource.builder()
                            .source(source)
                            .path(pattern)
                            .build()));
                }
                return Resolution.unsupported();
            }

            @Override
            public Resolution<Reader> tryOpen(Resource resource) {
                return Resolution.unsupported();
            }
        };
    }
}
