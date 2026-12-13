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

import org.febit.libci.engine.exception.ProvisionalException;
import org.febit.libci.engine.exception.UnavailableResourceException;
import org.febit.libci.engine.resource.GenericPathResource;
import org.febit.libci.engine.resource.RemoteResource;
import org.febit.libci.engine.resource.ResourceId;
import org.febit.libci.engine.resource.SourceId;
import org.febit.libci.engine.resource.source.PathSource;
import org.febit.libci.engine.util.Resolution;

import java.io.Reader;
import java.io.StringReader;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class PathResourceLoaderTest {

    private static final SourceId SOURCE_ID = SourceId.ofGeneric("test-source");

    private static final class StubSource implements PathSource {

        private final Stream<String> expanded;
        private final Resolution<Reader> opened;
        private final ProvisionalException failure;

        private StubSource(
                Stream<String> expanded, Resolution<Reader> opened, ProvisionalException failure
        ) {
            this.expanded = expanded;
            this.opened = opened;
            this.failure = failure;
        }

        @Override
        public SourceId id() {
            return SOURCE_ID;
        }

        @Override
        public Stream<String> expand(String pattern) {
            return expanded;
        }

        @Override
        public Resolution<Reader> tryOpen(String path) throws ProvisionalException {
            if (failure != null) {
                throw failure;
            }
            return opened;
        }
    }

    private static StubSource source(Stream<String> expanded, Resolution<Reader> opened) {
        return new StubSource(expanded, opened, null);
    }

    private static StubSource failingSource(ProvisionalException failure) {
        return new StubSource(Stream.empty(), Resolution.unsupported(), failure);
    }

    private static GenericPathResource refer(PathSource source, String path) {
        return GenericPathResource.builder().source(source).path(path).build();
    }

    private static PathResourceLoader loader(Resolution<PathSource> resolution) {
        return resource -> resolution;
    }

    @Test
    void expandRejectsNonPathRefer() {
        var other = RemoteResource.builder().url("https://example.com/ci.yml").build();

        assertInstanceOf(Resolution.Unsupported.class,
                loader(Resolution.unsupported()).expand(other, "*"));
    }

    @Test
    void expandPropagatesUnsupportedSource() {
        assertInstanceOf(Resolution.Unsupported.class,
                loader(Resolution.unsupported()).expand(refer(source(Stream.empty(), Resolution.missing()), "ci.yml"), "*"));
    }

    @Test
    void expandYieldsEmptyStreamForMissingSource() {
        var resolution = loader(Resolution.missing())
                .expand(refer(source(Stream.empty(), Resolution.missing()), "ci.yml"), "*");

        var ready = assertInstanceOf(Resolution.Ready.class, resolution);
        assertEquals(0, ((Stream<?>) ready.value()).count());
    }

    @Test
    void expandYieldsEmptyStreamForInvalidPattern() {
        var src = source(Stream.of("child.yml"), Resolution.missing());

        var resolution = loader(Resolution.of(src))
                .expand(refer(src, "ci.yml"), "../outside.yml");

        var ready = assertInstanceOf(Resolution.Ready.class, resolution);
        assertEquals(0, ((Stream<?>) ready.value()).count());
    }

    @Test
    @SuppressWarnings("unchecked")
    void expandMapsMatchedPathsOntoRefer() {
        var src = source(Stream.of("includes/child.yml"), Resolution.missing());

        var resolution = loader(Resolution.of(src))
                .expand(refer(src, "ci.yml"), "**/child.yml");

        var ready = assertInstanceOf(Resolution.Ready.class, resolution);
        var paths = ((Stream<GenericPathResource>) ready.value())
                .map(GenericPathResource::path).toList();
        assertEquals(List.of("includes/child.yml"), paths);
    }

    @Test
    void tryOpenRejectsNonPathResource() throws Exception {
        var other = RemoteResource.builder().url("https://example.com/ci.yml").build();

        assertInstanceOf(Resolution.Unsupported.class,
                loader(Resolution.unsupported()).tryOpen(other));
    }

    @Test
    void tryOpenPropagatesUnsupportedSource() throws Exception {
        assertInstanceOf(Resolution.Unsupported.class,
                loader(Resolution.unsupported()).tryOpen(refer(source(Stream.empty(), Resolution.missing()), "ci.yml")));
    }

    @Test
    void tryOpenReturnsMissingForMissingSource() throws Exception {
        assertInstanceOf(Resolution.Missing.class,
                loader(Resolution.missing()).tryOpen(refer(source(Stream.empty(), Resolution.missing()), "ci.yml")));
    }

    @Test
    void tryOpenPassesThroughSourceResolution() throws Exception {
        var src = source(Stream.empty(), Resolution.of(new StringReader("content")));

        var resolution = loader(Resolution.of(src)).tryOpen(refer(src, "ci.yml"));

        assertInstanceOf(Resolution.Ready.class, resolution);
    }

    @Test
    void tryOpenTracksSourceOnFailure() {
        var ref = refer(failingSource(ProvisionalException.unavailableResource(
                "boom", null, ResourceId.ofGeneric(SOURCE_ID, "fail.yml"))), "fail.yml");

        var provisional = assertThrows(ProvisionalException.class,
                () -> loader(Resolution.of(ref.source())).tryOpen(ref));
        var ex = assertInstanceOf(UnavailableResourceException.class, provisional.seal());
        assertEquals(ref.id(), ex.sources().getLast());
    }
}
