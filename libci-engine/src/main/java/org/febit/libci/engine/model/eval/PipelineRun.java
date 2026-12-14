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
package org.febit.libci.engine.model.eval;

import org.febit.libci.engine.model.spec.JobSpec;
import org.febit.libci.engine.model.spec.WorkflowSpec;
import org.febit.libci.engine.util.Immutables;
import org.febit.libci.engine.var.VarsHeap;
import org.febit.libci.engine.var.VarsHeapImpl;

import org.jspecify.annotations.Nullable;

import java.io.Serializable;
import java.util.List;
import java.util.Map;

@lombok.Builder(
        builderClassName = "Builder"
)
public record PipelineRun(
        WorkflowSpec workflow,
        VarsHeap<?> pipelineVars,
        List<String> stages,
        Map<String, JobSpec> jobs
) implements Serializable {

    public PipelineRun {
        stages = Immutables.of(stages);
        jobs = Immutables.of(jobs);
        pipelineVars = pipelineVars.sealed()
                ? pipelineVars
                : pipelineVars.snapshot().seal();
    }

    public static PipelineRun empty(WorkflowSpec workflow) {
        return new PipelineRun(
                workflow,
                VarsHeapImpl.create(),
                List.of(),
                Map.of()
        );
    }

    /**
     * Returns the job with the given name.
     *
     * @param name job name
     * @return the job, or {@code null} if no such job exists
     */
    @Nullable
    public JobSpec job(String name) {
        return jobs.get(name);
    }
}
