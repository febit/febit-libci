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

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.io.TempDirDeletionStrategy;

import org.febit.libci.engine.exception.MissingReferenceException;
import org.febit.libci.engine.exception.ProvisionalException;
import org.febit.libci.engine.exception.TypeMismatchException;
import org.febit.libci.engine.internal.load.yaml.YamlUtils;
import org.febit.libci.engine.resource.RemoteResource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class PipelineAssemblerTest {

    private static Document docFromMap(Map<String, Object> raw) {
        var resource = new RemoteResource("file:///test/ci.yml", null, null);
        return Document.builder()
                .resource(resource)
                .raw(new LinkedHashMap<>(raw))
                .build();
    }

    private static Map<String, Object> loadYaml(Path yamlFile) throws IOException, ProvisionalException {
        try (var reader = Files.newBufferedReader(yamlFile)) {
            return YamlUtils.loader().source(reader).load();
        }
    }

    @Nested
    class Compilation {

        @Test
        void minimalProfile(
                @TempDir(deletionStrategy = TempDirDeletionStrategy.IgnoreFailures.class)
                Path tmp
        ) throws Exception {
            var yaml = """
                    stages:
                      - build
                    build-job:
                      stage: build
                      script: echo hello
                    """;
            var yamlFile = tmp.resolve("ci.yml");
            Files.writeString(yamlFile, yaml);

            var raw = loadYaml(yamlFile);
            var doc = docFromMap(raw);
            var spec = PipelineAssembler.assemble(doc);

            assertNotNull(spec);
            assertEquals(1, spec.jobs().size());
            assertTrue(spec.jobs().containsKey("build-job"));
        }

        @Test
        void multipleJobs(
                @TempDir(deletionStrategy = TempDirDeletionStrategy.IgnoreFailures.class)
                Path tmp
        ) throws Exception {
            var yaml = """
                    stages:
                      - build
                      - test
                    build-job:
                      stage: build
                      script: echo build
                    test-job:
                      stage: test
                      script: echo test
                    """;
            var yamlFile = tmp.resolve("ci.yml");
            Files.writeString(yamlFile, yaml);

            var raw = loadYaml(yamlFile);
            var doc = docFromMap(raw);
            var spec = PipelineAssembler.assemble(doc);

            assertEquals(2, spec.jobs().size());
            assertTrue(spec.jobs().containsKey("build-job"));
            assertTrue(spec.jobs().containsKey("test-job"));
        }

        @Test
        void withWorkflow(
                @TempDir(deletionStrategy = TempDirDeletionStrategy.IgnoreFailures.class)
                Path tmp
        ) throws Exception {
            var yaml = """
                    stages:
                      - build
                    workflow:
                      rules:
                        - if: '$CI_PIPELINE_SOURCE == "push"'
                    build-job:
                      stage: build
                      script: echo build
                    """;
            var yamlFile = tmp.resolve("ci.yml");
            Files.writeString(yamlFile, yaml);

            var raw = loadYaml(yamlFile);
            var doc = docFromMap(raw);
            var spec = PipelineAssembler.assemble(doc);

            assertNotNull(spec.workflow());
            assertEquals(1, spec.workflow().rules().size());
        }

        @Test
        void withVariables(
                @TempDir(deletionStrategy = TempDirDeletionStrategy.IgnoreFailures.class)
                Path tmp
        ) throws Exception {
            var yaml = """
                    stages:
                      - build
                    variables:
                      DEPLOY_ENV: production
                      MAX_RETRIES: 3
                    build-job:
                      stage: build
                      script: echo build
                    """;
            var yamlFile = tmp.resolve("ci.yml");
            Files.writeString(yamlFile, yaml);

            var raw = loadYaml(yamlFile);
            var doc = docFromMap(raw);
            var spec = PipelineAssembler.assemble(doc);

            assertNotNull(spec.variables());
            assertEquals(2, spec.variables().size());
        }

        @Test
        void withDefaultSection(
                @TempDir(deletionStrategy = TempDirDeletionStrategy.IgnoreFailures.class)
                Path tmp
        ) throws Exception {
            var yaml = """
                    stages:
                      - build
                    default:
                      tags:
                        - docker
                      interruptible: true
                    build-job:
                      stage: build
                      script: echo build
                    """;
            var yamlFile = tmp.resolve("ci.yml");
            Files.writeString(yamlFile, yaml);

            var raw = loadYaml(yamlFile);
            var doc = docFromMap(raw);
            var spec = PipelineAssembler.assemble(doc);

            assertNotNull(spec);
            var job = spec.jobs().get("build-job");
            assertNotNull(job);
            assertEquals(List.of("docker"), job.tags());
        }

        @Test
        void withoutDefaultSection(
                @TempDir(deletionStrategy = TempDirDeletionStrategy.IgnoreFailures.class)
                Path tmp
        ) throws Exception {
            var yaml = """
                    stages:
                      - build
                    build-job:
                      stage: build
                      script: echo build
                    """;
            var yamlFile = tmp.resolve("ci.yml");
            Files.writeString(yamlFile, yaml);

            var raw = loadYaml(yamlFile);
            var doc = docFromMap(raw);
            var spec = PipelineAssembler.assemble(doc);

            assertNotNull(spec);
        }

        @Test
        void withoutStages(
                @TempDir(deletionStrategy = TempDirDeletionStrategy.IgnoreFailures.class)
                Path tmp
        ) throws Exception {
            var yaml = """
                    build-job:
                      stage: build
                      script: echo build
                    """;
            var yamlFile = tmp.resolve("ci.yml");
            Files.writeString(yamlFile, yaml);

            var raw = loadYaml(yamlFile);
            var doc = docFromMap(raw);
            var spec = PipelineAssembler.assemble(doc);

            assertNotNull(spec);
        }

        @Test
        void defaultSectionWithUnsupportedKeys(
                @TempDir(deletionStrategy = TempDirDeletionStrategy.IgnoreFailures.class)
                Path tmp
        ) throws Exception {
            var yaml = """
                    stages:
                      - build
                    default:
                      tags:
                        - docker
                      unsupported_key: should-be-ignored
                    build-job:
                      stage: build
                      script: echo build
                    """;
            var yamlFile = tmp.resolve("ci.yml");
            Files.writeString(yamlFile, yaml);

            var raw = loadYaml(yamlFile);
            var doc = docFromMap(raw);
            var spec = PipelineAssembler.assemble(doc);

            assertNotNull(spec);
        }
    }

    @Nested
    class ErrorCases {

        @Test
        void variablesNotAMap(
                @TempDir(deletionStrategy = TempDirDeletionStrategy.IgnoreFailures.class)
                Path tmp
        ) throws Exception {
            var yaml = """
                    stages:
                      - build
                    variables: "not a map"
                    build-job:
                      stage: build
                      script: echo build
                    """;
            var yamlFile = tmp.resolve("ci.yml");
            Files.writeString(yamlFile, yaml);

            var raw = loadYaml(yamlFile);
            var doc = docFromMap(raw);
            assertThrows(TypeMismatchException.class, () -> PipelineAssembler.assemble(doc));
        }

        @Test
        void defaultSectionNotAMap(
                @TempDir(deletionStrategy = TempDirDeletionStrategy.IgnoreFailures.class)
                Path tmp
        ) throws Exception {
            var yaml = """
                    stages:
                      - build
                    default: "not a map"
                    build-job:
                      stage: build
                      script: echo build
                    """;
            var yamlFile = tmp.resolve("ci.yml");
            Files.writeString(yamlFile, yaml);

            var raw = loadYaml(yamlFile);
            var doc = docFromMap(raw);
            assertThrows(TypeMismatchException.class, () -> PipelineAssembler.assemble(doc));
        }

        @Test
        void jobWithUndefinedStage(
                @TempDir(deletionStrategy = TempDirDeletionStrategy.IgnoreFailures.class)
                Path tmp
        ) throws Exception {
            var yaml = """
                    stages:
                      - build
                    bad-job:
                      stage: nonexistent
                      script: echo bad
                    """;
            var yamlFile = tmp.resolve("ci.yml");
            Files.writeString(yamlFile, yaml);

            var raw = loadYaml(yamlFile);
            var doc = docFromMap(raw);
            var ex = assertThrows(MissingReferenceException.class, () -> PipelineAssembler.assemble(doc));
            assertTrue(ex.getMessage().contains("nonexistent"));
        }

        @Test
        void jobIsNull(
                @TempDir(deletionStrategy = TempDirDeletionStrategy.IgnoreFailures.class)
                Path tmp
        ) throws Exception {
            var yaml = """
                    stages:
                      - build
                    null-job: null
                    """;
            var yamlFile = tmp.resolve("ci.yml");
            Files.writeString(yamlFile, yaml);

            var raw = loadYaml(yamlFile);
            var doc = docFromMap(raw);
            assertThrows(MissingReferenceException.class, () -> PipelineAssembler.assemble(doc));
        }

        @Test
        void jobIsNotAMap(
                @TempDir(deletionStrategy = TempDirDeletionStrategy.IgnoreFailures.class)
                Path tmp
        ) throws Exception {
            var yaml = """
                    stages:
                      - build
                    bad-job: "not a map"
                    """;
            var yamlFile = tmp.resolve("ci.yml");
            Files.writeString(yamlFile, yaml);

            var raw = loadYaml(yamlFile);
            var doc = docFromMap(raw);
            assertThrows(TypeMismatchException.class, () -> PipelineAssembler.assemble(doc));
        }

        @Test
        void exceptionCarriesSource(
                @TempDir(deletionStrategy = TempDirDeletionStrategy.IgnoreFailures.class)
                Path tmp
        ) throws Exception {
            var yaml = """
                    stages:
                      - build
                    bad-job:
                      stage: nonexistent
                      script: echo bad
                    """;
            var yamlFile = tmp.resolve("ci.yml");
            Files.writeString(yamlFile, yaml);

            var raw = loadYaml(yamlFile);
            var doc = docFromMap(raw);
            var ex = assertThrows(MissingReferenceException.class, () -> PipelineAssembler.assemble(doc));
            assertTrue(ex.primarySource().isPresent());
        }
    }

    @Nested
    class Inheritance {

        @Test
        void customInheritLimitingDefaults(
                @TempDir(deletionStrategy = TempDirDeletionStrategy.IgnoreFailures.class)
                Path tmp
        ) throws Exception {
            var yaml = """
                    stages:
                      - build
                    default:
                      tags:
                        - docker
                      interruptible: true
                      timeout: 2h
                    build-job:
                      stage: build
                      script: echo build
                      inherit:
                        default:
                          - tags
                    """;
            var yamlFile = tmp.resolve("ci.yml");
            Files.writeString(yamlFile, yaml);

            var raw = loadYaml(yamlFile);
            var doc = docFromMap(raw);
            var spec = PipelineAssembler.assemble(doc);

            assertNotNull(spec);
            var job = spec.jobs().get("build-job");
            assertNotNull(job);
            assertEquals(List.of("docker"), job.tags());
        }
    }
}
