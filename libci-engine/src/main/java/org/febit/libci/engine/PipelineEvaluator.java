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

import org.febit.libci.engine.model.JobSpec;
import org.febit.libci.engine.model.PipelineRun;
import org.febit.libci.engine.model.PipelineSpec;
import org.febit.libci.engine.model.WorkflowSpec;
import org.febit.libci.engine.predefined.JobPredefined;
import org.febit.libci.engine.rule.RuleEvaluator;
import org.febit.libci.engine.spi.WorkspaceApi;
import org.febit.libci.engine.var.VarDefinedPhase;
import org.febit.libci.engine.var.VarsHeap;
import org.febit.libci.engine.var.VarsHeapImpl;

import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Optional;
import java.util.stream.Collectors;

import static org.febit.libci.engine.predefined.Predefined.CI_PIPELINE_NAME;
import static org.febit.libci.engine.util.Defaults.nvl;

@Slf4j
public class PipelineEvaluator {

    private final PipelineSpec spec;
    private final RuleEvaluator ruleEvaluator;

    private final VarsHeap<?> varsForWorkflowRules;
    private final VarsHeap<?> varsForJobRules;

    @lombok.Builder(
            builderClassName = "Builder"
    )
    private PipelineEvaluator(
            @lombok.NonNull PipelineSpec spec,
            @lombok.NonNull VarsHeap<?> baseVars,
            @Nullable WorkspaceApi workspaceApi
    ) {
        this.spec = spec;
        this.varsForWorkflowRules = baseVars.snapshot()
                .set(VarDefinedPhase.DEFINED_DOCUMENT, spec.variables())
                .seal();
        this.varsForJobRules = varsForWorkflowRules.snapshot();
        this.ruleEvaluator = RuleEvaluator.create(
                nvl(workspaceApi, WorkspaceApi::ofUnsupported)
        );
    }

    public static class Builder {

        public PipelineRun evaluate() {
            return build().evaluate();
        }
    }

    public PipelineRun evaluate() {
        var workflowRule = selectWorkflowRule();

        var pipelineVars = VarsHeapImpl.create();
        pipelineVars.set(VarDefinedPhase.DEFINED_DOCUMENT, spec.variables());
        CI_PIPELINE_NAME.set(pipelineVars, spec.workflow().name());
        pipelineVars.withPhase(VarDefinedPhase.DEFINED_WORKFLOW)
                .set(workflowRule.variables());

        if (!workflowRule.when().isAlways()) {
            return PipelineRun.empty(spec.workflow());
        }

        varsForJobRules
                .set(VarDefinedPhase.DEFINED_WORKFLOW, workflowRule.variables())
                .seal();

        var establishedJobs = spec.jobs().values().stream()
                .map(this::establish)
                .flatMap(Optional::stream)
                .sorted(Comparator.comparing(JobSpec::name))
                .toList();

        var jobMap = LinkedHashMap.<String, JobSpec>newLinkedHashMap(establishedJobs.size());
        for (var job : establishedJobs) {
            jobMap.put(job.name(), job);
        }

        var groupedByStage = establishedJobs.stream()
                .map(JobSpec::stage)
                .collect(Collectors.toUnmodifiableSet());

        var effectiveStages = spec.stages().stream()
                .filter(groupedByStage::contains)
                .toList();

        pipelineVars.seal();
        return PipelineRun.builder()
                .workflow(spec.workflow())
                .stages(effectiveStages)
                .jobs(jobMap)
                .pipelineVars(pipelineVars)
                .build();
    }

    private WorkflowSpec.Rule selectWorkflowRule() {
        var rules = spec.workflow().rules();
        if (rules.isEmpty()) {
            return WorkflowSpec.Rule.ALWAYS;
        }
        var ruleVars = varsForWorkflowRules.expandableView();
        return rules.stream()
                .filter(r -> ruleEvaluator.matches(r, ruleVars))
                .findFirst()
                .orElse(WorkflowSpec.Rule.NEVER);
    }

    private Optional<JobSpec> establish(JobSpec job) {
        if (job.rules().isEmpty()) {
            return Optional.of(job);
        }

        VarsHeap<?> vars;

        var inheritPolicy = job.inherit().variables();
        if (inheritPolicy.kind().isAll()) {
            vars = varsForJobRules.snapshot();
        } else {
            vars = VarsHeapImpl.create();
            vars.imports(varsForJobRules,
                    e -> e.isNotPipelineDefined()
                            || inheritPolicy.isAllowed(e.name())
            );
        }

        JobPredefined.persisted(vars, job);
        // XXX: Rules are evaluated against the unexpanded job deployment.
        JobPredefined.deployment(vars, job);
        // XXX: Rules are evaluated against unexpanded job variables.
        vars.setAsDirect(VarDefinedPhase.DEFINED_JOB, job.variables());

        var ruleVars = vars.expandableView();
        var rule = job.rules().stream()
                .filter(r -> ruleEvaluator.matches(r, ruleVars))
                .findFirst()
                .orElse(null);

        if (rule == null
                || rule.when().isNever()) {
            return Optional.empty();
        }

        return Optional.of(
                job.merge(rule)
        );
    }
}
