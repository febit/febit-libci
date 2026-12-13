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
package org.febit.libci.engine.resource.source;

import org.junit.jupiter.api.Test;

import org.febit.libci.engine.exception.MalformedDeclarationException;
import org.febit.libci.engine.exception.MalformedDeclarationException.Kind;
import org.febit.libci.engine.exception.ProvisionalException;
import org.febit.libci.engine.util.Resolution;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.stream.Collectors;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.*;

class ArchiveSourceTest {

    private static <T> T readyValue(Resolution<T> resolution) {
        return switch (resolution) {
            case Resolution.Ready<T> ready -> ready.value();
            case Resolution.Missing<?> ignored -> fail("expected a ready resolution");
            case Resolution.Unsupported<?> ignored -> fail("unexpected unsupported resolution");
        };
    }

    private byte[] createZipWithContent() throws IOException {
        var baos = new ByteArrayOutputStream();
        try (var zos = new ZipOutputStream(baos)) {
            zos.putNextEntry(new ZipEntry("profiles/production.yml"));
            zos.write("name: production-profile\nstage: deploy\n".getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();

            zos.putNextEntry(new ZipEntry("includes/base.yaml"));
            zos.write("include:\n  - local: child.yml\n".getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();

            zos.putNextEntry(new ZipEntry("directory/"));
            zos.closeEntry();

            zos.putNextEntry(new ZipEntry("readme.txt"));
            zos.write("This is not a YAML file\n".getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
        }
        return baos.toByteArray();
    }

    private ArchiveSource source() throws IOException {
        return ArchiveSource.loadZip(new ByteArrayInputStream(createZipWithContent()));
    }

    @Test
    void loadZipExtractsYamlFilesOnly() throws Exception {
        var source = source();

        assertNotNull(source);
        assertEquals(2, source.mapping().table().size());
        assertTrue(readyValue(source.mapping().map("profiles/production.yml"))
                .contains("production-profile"));
        assertTrue(readyValue(source.mapping().map("includes/base.yaml"))
                .contains("child.yml"));
        assertInstanceOf(Resolution.Missing.class, source.mapping().map("readme.txt"));
    }

    @Test
    void expandReturnsMatchingPaths() throws IOException {
        var source = source();

        var allPaths = source.expand("**").toList();
        assertTrue(allPaths.contains("profiles/production.yml"));
        assertTrue(allPaths.contains("includes/base.yaml"));
    }

    @Test
    void tryOpenReturnsReaderForExistingPath() throws Exception {
        var source = source();

        try (var reader = new BufferedReader(readyValue(source.tryOpen("profiles/production.yml")))) {
            var content = reader.lines().collect(Collectors.joining("\n"));
            assertTrue(content.contains("production-profile"));
        }
    }

    @Test
    void tryOpenReturnsMissingForAbsentPath() throws Exception {
        var source = source();

        assertInstanceOf(Resolution.Missing.class, source.tryOpen("nonexistent/path.yml"));
    }

    @Test
    void mapRejectsEscapingPath() throws Exception {
        var source = source();

        var ex = assertThrows(ProvisionalException.class,
                () -> source.mapping().map("../secret.yml"));
        var malformed = assertInstanceOf(MalformedDeclarationException.class, ex.seal());
        assertEquals(Kind.INCLUDE, malformed.kind());
    }

    @Test
    void tryOpenRejectsEscapingPath() throws Exception {
        var source = source();

        var ex = assertThrows(ProvisionalException.class,
                () -> source.tryOpen("a/../../secret.yml"));
        assertInstanceOf(MalformedDeclarationException.class, ex.seal());
    }

    @Test
    void sourceIdIsUnnamedArchive() throws IOException {
        var source = source();

        assertEquals("UnnamedArchive", source.id().toString());
    }

    @Test
    void resourceMethodReturnsPathResource() throws IOException {
        var source = source();

        assertNotNull(source.resource("profiles/production.yml"));
    }
}
