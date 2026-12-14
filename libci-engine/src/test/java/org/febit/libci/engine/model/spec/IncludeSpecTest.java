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
package org.febit.libci.engine.model.spec;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.tabletest.junit.TableTest;

import org.febit.libci.engine.exception.ProvisionalException;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class IncludeSpecTest {

    @Nested
    class Kind_ {

        @Test
        void values() throws ProvisionalException {
            assertEquals(5, IncludeSpec.Kind.values().length);
            assertNotNull(IncludeSpec.Kind.valueOf("COMPONENT"));
            assertNotNull(IncludeSpec.Kind.valueOf("REMOTE"));
            assertNotNull(IncludeSpec.Kind.valueOf("PROJECT"));
            assertNotNull(IncludeSpec.Kind.valueOf("LOCAL"));
            assertNotNull(IncludeSpec.Kind.valueOf("TEMPLATE"));
        }

        @TableTest("""
                value     | isComponent | isRemote | isProject | isLocal | isTemplate
                COMPONENT | true        | false    | false     | false   | false
                REMOTE    | false       | true     | false     | false   | false
                PROJECT   | false       | false    | true      | false   | false
                LOCAL     | false       | false    | false     | true    | false
                TEMPLATE  | false       | false    | false     | false   | true
                """)
        void flags(IncludeSpec.Kind value, boolean isComponent, boolean isRemote,
                   boolean isProject, boolean isLocal, boolean isTemplate) {
            assertEquals(isComponent, value.isComponent());
            assertEquals(isRemote, value.isRemote());
            assertEquals(isProject, value.isProject());
            assertEquals(isLocal, value.isLocal());
            assertEquals(isTemplate, value.isTemplate());
        }
    }

    @Nested
    class StaticFactory {

        @Test
        void component() throws ProvisionalException {
            var builder = IncludeSpec.component("example.com/group/proj/comp@1.0");
            var spec = builder.build();
            assertEquals("example.com/group/proj/comp@1.0", spec.component());
            assertEquals(IncludeSpec.Kind.COMPONENT, spec.kind());
            assertNull(spec.local());
            assertNull(spec.remote());
            assertNull(spec.template());
            assertNull(spec.project());
        }

        @Test
        void local() throws ProvisionalException {
            var builder = IncludeSpec.local("ci/pipeline.yml");
            var spec = builder.build();
            assertEquals("ci/pipeline.yml", spec.local());
            assertEquals(IncludeSpec.Kind.LOCAL, spec.kind());
        }

        @Test
        void project() throws ProvisionalException {
            var builder = IncludeSpec.project("group/project", "main", List.of(".libci.yml"));
            var spec = builder.build();
            assertEquals("group/project", spec.project());
            assertEquals("main", spec.ref());
            assertEquals(List.of(".libci.yml"), spec.file());
            assertEquals(IncludeSpec.Kind.PROJECT, spec.kind());
        }

        @Test
        void projectNoRefNoFiles() throws ProvisionalException {
            var builder = IncludeSpec.project("group/project", null, null);
            var spec = builder.build();
            assertEquals("group/project", spec.project());
            assertNull(spec.ref());
            assertNull(spec.file());
            assertEquals(IncludeSpec.Kind.PROJECT, spec.kind());
        }

        @Test
        void remote() throws ProvisionalException {
            var builder = IncludeSpec.remote("https://example.com/ci.yml");
            var spec = builder.build();
            assertEquals("https://example.com/ci.yml", spec.remote());
            assertEquals(IncludeSpec.Kind.REMOTE, spec.kind());
        }

        @Test
        void template() throws ProvisionalException {
            var builder = IncludeSpec.template("Jobs/Build.gitlab-ci.yml");
            var spec = builder.build();
            assertEquals("Jobs/Build.gitlab-ci.yml", spec.template());
            assertEquals(IncludeSpec.Kind.TEMPLATE, spec.kind());
        }
    }

    @Nested
    class KindResolution {

        @Test
        void component() throws ProvisionalException {
            var spec = IncludeSpec.builder().component("comp@1.0").build();
            assertEquals(IncludeSpec.Kind.COMPONENT, spec.kind());
        }

        @Test
        void local() throws ProvisionalException {
            var spec = IncludeSpec.builder().local("file.yml").build();
            assertEquals(IncludeSpec.Kind.LOCAL, spec.kind());
        }

        @Test
        void template() throws ProvisionalException {
            var spec = IncludeSpec.builder().template("Template.yml").build();
            assertEquals(IncludeSpec.Kind.TEMPLATE, spec.kind());
        }

        @Test
        void remote() throws ProvisionalException {
            var spec = IncludeSpec.builder().remote("https://example.com/ci.yml").build();
            assertEquals(IncludeSpec.Kind.REMOTE, spec.kind());
        }

        @Test
        void project() throws ProvisionalException {
            var spec = IncludeSpec.builder().project("group/proj").build();
            assertEquals(IncludeSpec.Kind.PROJECT, spec.kind());
        }

        @Test
        void throwsOnEmpty() throws ProvisionalException {
            var spec = IncludeSpec.builder().build();
            var ex = assertThrows(ProvisionalException.class, spec::kind);
            assertTrue(ex.getMessage().contains(
                    "one of 'component', 'local', 'template', 'remote' or 'project' is required"));
        }
    }

    @Nested
    class Builder_ {

        @Test
        void defaultRulesAndInputs() throws ProvisionalException {
            var spec = IncludeSpec.builder().local("x.yml").build();
            assertEquals(List.of(), spec.rules());
            assertEquals(Map.of(), spec.inputs());
        }

        @Test
        void withRules() throws ProvisionalException {
            var rule = IncludeSpec.Rule.builder().if0("$CI_COMMIT_BRANCH == \"main\"").build();
            var spec = IncludeSpec.builder().local("x.yml").rule(rule).build();
            assertEquals(1, spec.rules().size());
            assertEquals("$CI_COMMIT_BRANCH == \"main\"", spec.rules().getFirst().if0());
        }

        @Test
        void withInputs() throws ProvisionalException {
            var spec = IncludeSpec.builder().local("x.yml").input("KEY", "val").build();
            assertEquals(Map.of("KEY", "val"), spec.inputs());
        }

        @Test
        void jsonCreatorDelegating() throws ProvisionalException {
            var spec = IncludeSpec.builder().local(".gitlab-ci.yml").build();
            assertEquals(".gitlab-ci.yml", spec.local());
        }
    }

    @Nested
    class Rule_ {

        @Test
        void defaults() throws ProvisionalException {
            var rule = IncludeSpec.Rule.builder().build();
            assertNull(rule.if0());
            assertNotNull(rule.changes());
            assertNotNull(rule.exists());
            assertEquals(RuleChangesSpec.EMPTY, rule.changes());
            assertEquals(RuleExistsSpec.EMPTY, rule.exists());
        }

        @Test
        void withAllFields() throws ProvisionalException {
            var changes = RuleChangesSpec.builder().path("src/*").build();
            var exists = RuleExistsSpec.builder().path("target/*").build();
            var rule = IncludeSpec.Rule.builder()
                    .if0("$CI_PIPELINE_SOURCE == \"merge_request_event\"")
                    .changes(changes)
                    .exists(exists)
                    .build();

            assertEquals("$CI_PIPELINE_SOURCE == \"merge_request_event\"", rule.if0());
            assertEquals(changes, rule.changes());
            assertEquals(exists, rule.exists());
        }
    }

    @Nested
    class CompactConstructor {

        @Test
        void nullFileDefaulted() throws ProvisionalException {
            var spec = IncludeSpec.builder().project("grp/prj").build();
            assertNull(spec.file());
        }

        @Test
        void nullToEmptyCollections() throws ProvisionalException {
            var spec = IncludeSpec.builder()
                    .local("local.yml")
                    .rules(null)
                    .inputs(null)
                    .build();
            assertEquals(List.of(), spec.rules());
            assertEquals(Map.of(), spec.inputs());
        }
    }
}
