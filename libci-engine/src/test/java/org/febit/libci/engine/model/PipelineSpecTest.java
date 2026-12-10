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
package org.febit.libci.engine.model;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import org.febit.libci.engine.exception.ProvisionalException;
import org.febit.libci.engine.internal.load.yaml.YamlUtils;
import org.febit.libci.engine.model.variable.IVariable;
import org.febit.libci.engine.model.variable.JobVariable;
import org.febit.libci.engine.util.SpecMapper;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PipelineSpecTest {

    private static String jobYaml(String name) {
        return """
                name: %s
                image: alpine:latest
                services: []
                tags: []
                timeout: 1h
                retry: 0
                id_tokens: {}
                before_script: []
                after_script: []
                hooks: {}
                interruptible: false
                rules: []
                stage: build
                """.formatted(name);
    }

    @Test
    void builder() throws ProvisionalException {
        var variables = VariablesSpec.<IVariable>create();
        var workflow = WorkflowSpec.builder().build();
        var raw = YamlUtils.loader().source(jobYaml("build")).load();
        var job = SpecMapper.toBean(raw, JobSpec.class);

        var spec = PipelineSpec.builder()
                .variables(variables)
                .workflow(workflow)
                .stages(List.of("build", "test", "deploy"))
                .job("build", job)
                .build();

        assertEquals(List.of("build", "test", "deploy"), spec.stages());
        assertEquals(1, spec.jobs().size());
        assertEquals(job, spec.jobs().get("build"));
    }

    @Test
    void stagesImmutability() {
        var spec = PipelineSpec.builder()
                .variables(VariablesSpec.<IVariable>create())
                .workflow(WorkflowSpec.builder().build())
                .stages(List.of("build"))
                .build();
        assertThrows(UnsupportedOperationException.class,
                () -> spec.stages().add("extra"));
    }

    @Test
    void jobsImmutability() throws ProvisionalException {
        var raw = YamlUtils.loader().source(jobYaml("build")).load();
        var job = SpecMapper.toBean(raw, JobSpec.class);
        var spec = PipelineSpec.builder()
                .variables(VariablesSpec.<IVariable>create())
                .workflow(WorkflowSpec.builder().build())
                .stages(List.of("build"))
                .job("build", job)
                .build();
        assertThrows(UnsupportedOperationException.class,
                () -> spec.jobs().put("extra", job));
    }

    @Test
    void emptyJobs() {
        var spec = PipelineSpec.builder()
                .variables(VariablesSpec.<IVariable>create())
                .workflow(WorkflowSpec.builder().build())
                .stages(List.of())
                .build();
        assertTrue(spec.jobs().isEmpty());
    }

    @Test
    void varsAndWorkflow() {
        var vars = VariablesSpec.<IVariable>create();
        vars.put("KEY", JobVariable.of("val"));
        var wf = WorkflowSpec.builder()
                .rules(List.of())
                .build();
        var spec = PipelineSpec.builder()
                .variables(vars)
                .workflow(wf)
                .stages(List.of("deploy"))
                .build();

        assertEquals(vars, spec.variables());
        assertEquals(wf, spec.workflow());
    }

    @Nested
    class NullValidation {

        @Test
        void nullVariablesThrows() {
            var workflow = WorkflowSpec.builder().build();
            assertThrows(NullPointerException.class, () ->
                    PipelineSpec.builder()
                            .variables(null)
                            .workflow(workflow)
                            .stages(List.of("build"))
                            .build());
        }

        @Test
        void nullWorkflowThrows() {
            var variables = VariablesSpec.<IVariable>create();
            assertThrows(NullPointerException.class, () ->
                    PipelineSpec.builder()
                            .variables(variables)
                            .workflow(null)
                            .stages(List.of("build"))
                            .build());
        }

        @Test
        void nullStagesThrows() {
            var variables = VariablesSpec.<IVariable>create();
            var workflow = WorkflowSpec.builder().build();
            assertThrows(NullPointerException.class, () ->
                    PipelineSpec.builder()
                            .variables(variables)
                            .workflow(workflow)
                            .stages(null)
                            .build());
        }
    }
}
