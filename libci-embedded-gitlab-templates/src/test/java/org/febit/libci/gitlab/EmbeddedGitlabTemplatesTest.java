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
package org.febit.libci.gitlab;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import org.febit.libci.engine.DocumentLoader;
import org.febit.libci.engine.resource.TemplateResource;
import org.febit.libci.engine.resource.loader.TemplateResourceLoader;
import org.febit.libci.engine.resource.source.FileSystemSource;
import org.febit.libci.engine.util.Resolution;

import java.io.BufferedReader;
import java.io.Reader;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class EmbeddedGitlabTemplatesTest {

    private final EmbeddedGitlabTemplates resolver = new EmbeddedGitlabTemplates();

    @Test
    void resolvesEmbeddedTemplate() throws Exception {
        var resolved = resolver.tryOpen("Bash.gitlab-ci.yml");

        assertTrue(resolved.isPresent());
        try (Reader reader = resolved.orElseThrow()) {
            assertTrue(new BufferedReader(reader).lines().anyMatch(line -> line.contains("image:")));
        }
    }

    @Test
    void loadsNestedTemplateThroughLoader() throws Exception {
        var loader = TemplateResourceLoader.of(resolver);
        var resource = TemplateResource.builder()
                .name("Jobs/Build.gitlab-ci.yml")
                .build();

        var ready = assertInstanceOf(Resolution.Ready.class, loader.tryOpen(resource));
        try (Reader reader = assertInstanceOf(Reader.class, ready.value())) {
            assertTrue(new BufferedReader(reader).lines().anyMatch(line -> !line.isBlank()));
        }
    }

    @Test
    void resolvesTemplateInclude(@TempDir Path repo) throws Exception {
        Files.writeString(repo.resolve(".libci.yml"), """
                include:
                  - template: Bash.gitlab-ci.yml
                stages:
                  - build
                """);
        var source = FileSystemSource.create(repo);
        var doc = DocumentLoader.loader()
                .entry(source.resource(".libci.yml"))
                .resourceLoader(TemplateResourceLoader.of(resolver))
                .load();

        assertFalse(doc.inlined().isEmpty());
    }

    @Test
    void missingTemplateYieldsEmpty() {
        assertTrue(resolver.tryOpen("no-such-template.gitlab-ci.yml").isEmpty());
    }

    @Test
    void excludesNonTemplateFiles() throws Exception {
        assertTrue(resolver.tryOpen("index.md").isEmpty());
        assertTrue(resolver.tryOpen(".yamllint").isEmpty());

        var url = EmbeddedGitlabTemplates.class.getClassLoader()
                .getResource("org/febit/libci/gitlab/ci/templates");
        assertNotNull(url);
        var root = Path.of(URI.create(url.toString()));
        try (var paths = Files.walk(root)) {
            List<Path> files = paths.filter(Files::isRegularFile).toList();
            assertFalse(files.isEmpty());
            assertTrue(files.stream().allMatch(path -> path.getFileName().toString().endsWith(".gitlab-ci.yml")));
            assertTrue(files.stream().anyMatch(path -> root.relativize(path)
                    .equals(Path.of("Jobs", "Build.gitlab-ci.yml"))));
        }
    }

    @Test
    void bundlesGitlabLicense() throws Exception {
        try (var license = EmbeddedGitlabTemplatesTest.class.getClassLoader()
                .getResourceAsStream("META-INF/licenses/gitlab-ci-templates/LICENSE")) {
            assertNotNull(license);
            var text = new String(license.readAllBytes(), StandardCharsets.UTF_8);
            assertTrue(text.contains("MIT Expat"));
        }
    }
}
