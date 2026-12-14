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
package org.febit.libci.jenkins.runtime;

import org.febit.lang.PeriodDuration;
import org.junit.jupiter.api.Test;

import org.febit.libci.engine.PipelineEvaluator;
import org.febit.libci.engine.PipelinePlanner;
import org.febit.libci.engine.model.Variable;
import org.febit.libci.engine.model.spec.JobSpec;
import org.febit.libci.engine.model.spec.PipelineSpec;
import org.febit.libci.engine.model.spec.VariablesSpec;
import org.febit.libci.engine.model.spec.WorkflowSpec;
import org.febit.libci.engine.model.var.GenericVariable;
import org.febit.libci.engine.predefined.JobPredefined;
import org.febit.libci.engine.predefined.LibciPredefined;
import org.febit.libci.engine.var.VarMeta;
import org.febit.libci.engine.var.VarsHeapImpl;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.*;

class JobExecutionTest {

    @Test
    void beginAttemptThrowsWhenRetryIsNotPrepared() {
        var exec = newExec(2, List.of(JobSpec.RetryWhen.ALWAYS));
        var retry = exec.retry();

        var ex = assertThrows(IllegalStateException.class, retry::beginAttempt);

        assertEquals("Retry is not prepared", ex.getMessage());
    }

    @Test
    void prepareAndBeginAttemptRecordRetryVarsAndRecoverFailedState() {
        var exec = newExec(2, List.of(JobSpec.RetryWhen.ALWAYS));
        var retry = exec.retry();
        retry.prepare(2);
        fail(exec.job(), JobState.ResultKind.SCRIPT_FAILURE, 1, "boom");

        var attempt = retry.beginAttempt();

        assertEquals(2, retry.max());
        assertEquals(0, attempt);
        assertEquals(0, retry.attempt());
        assertEquals("2", exec.job().vars().get(LibciPredefined.LIBCI_JOB_RETRY_MAX));
        assertEquals("0", exec.job().vars().get(LibciPredefined.LIBCI_JOB_RETRY_ATTEMPT));
        assertEquals(JobState.Status.UNSTARTED, exec.job().status());
        assertEquals(JobState.ResultKind.NONE, exec.job().result().kind());
        assertNull(exec.job().result().code());
        assertNull(exec.job().result().reason());
    }

    @Test
    void afterScriptDecisionCoversEveryResultKind() {
        var expected = Map.of(
                JobState.ResultKind.NONE, true,
                JobState.ResultKind.SUCCESS, true,
                JobState.ResultKind.SCRIPT_FAILURE, true,
                JobState.ResultKind.GENERIC_FAILURE, true,
                JobState.ResultKind.SKIPPED, false,
                JobState.ResultKind.SCRIPT_TIMEOUT, false
        );
        for (var entry : expected.entrySet()) {
            var exec = newExec(0, List.of(JobSpec.RetryWhen.ALWAYS));
            fail(exec.job(), entry.getKey(), 0, null);
            assertEquals(entry.getValue(), exec.shouldRunAfterScript(), entry.getKey().name());
        }
    }

    @Test
    void beginAttemptThrowsWhenRetryAttemptExceedsMaxLimit() {
        var exec = newExec(0, List.of(JobSpec.RetryWhen.ALWAYS));
        var retry = exec.retry();
        retry.prepare(0);

        assertEquals(0, retry.beginAttempt());

        var ex = assertThrows(IllegalStateException.class, retry::beginAttempt);

        assertEquals("Retry attempt exceeds max limit: 0", ex.getMessage());
    }

    @Test
    void needsRetryReturnsFalseWhenJobDidNotFail() {
        var exec = newExec(2, List.of(JobSpec.RetryWhen.ALWAYS));
        var retry = exec.retry();
        retry.prepare(2);
        exec.job().status(JobState.Status.COMPLETED);
        exec.job().result(new JobState.Result(JobState.ResultKind.SUCCESS, 0, null));

        assertFalse(retry.needsRetry());
    }

    @Test
    void needsRetryReturnsTrueWhenAlwaysIsConfigured() {
        var exec = newExec(2, List.of(JobSpec.RetryWhen.ALWAYS));
        var retry = exec.retry();
        retry.prepare(2);
        fail(exec.job(), JobState.ResultKind.GENERIC_FAILURE, 1, "boom");

        assertTrue(retry.needsRetry());
    }

    @Test
    void needsRetryReturnsTrueWhenFailureKindMatchesConfiguredRetryWhen() {
        var exec = newExec(2, List.of(JobSpec.RetryWhen.JOB_EXECUTION_TIMEOUT));
        var retry = exec.retry();
        retry.prepare(2);
        fail(exec.job(), JobState.ResultKind.SCRIPT_TIMEOUT, 124, "timeout");

        assertTrue(retry.needsRetry());
    }

    @Test
    void needsRetryReturnsFalseWhenFailureKindDoesNotMatchConfiguredRetryWhen() {
        var exec = newExec(2, List.of(JobSpec.RetryWhen.SCRIPT_FAILURE));
        var retry = exec.retry();
        retry.prepare(2);
        fail(exec.job(), JobState.ResultKind.GENERIC_FAILURE, 1, "boom");

        assertFalse(retry.needsRetry());
    }

    @Test
    void needsRetryReturnsFalseWhenAttemptLimitIsReached() {
        var exec = newExec(0, List.of(JobSpec.RetryWhen.ALWAYS));
        var retry = exec.retry();
        retry.prepare(0);
        retry.beginAttempt();
        fail(exec.job(), JobState.ResultKind.SCRIPT_FAILURE, 1, "boom");

        assertFalse(retry.needsRetry());
    }

    @Test
    void prepareScheduleCollectsDependenciesAndArtifactNeeds() {
        var spec = newSpec(
                List.of("prepare", "build", "verify"),
                newJob("prepare-env", "prepare", null, null),
                newJob("build-app", "build", null, null),
                newJob(
                        "verify",
                        "verify",
                        List.of(
                                JobSpec.Need.builder().job("prepare-env").build(),
                                JobSpec.Need.builder().job("build-app").artifacts(false).build()
                        ),
                        List.of("build-app")
                )
        );

        var exec = newExec(spec, "verify");
        var decision = exec.prepareSchedule().decide();

        assertEquals(JobExecution.ScheduleDecision.PENDING, decision.decision());
        assertEquals(
                List.of("02_build-app", "01_prepare-env"),
                exec.artifactDependencies()
        );
    }

    @Test
    void prepareScheduleCollectsAllMatrixVariantsWhenNeedsMatrixJob() {
        var spec = newSpec(
                List.of("build", "verify"),
                newJob(
                        "build-app", "build", null, null,
                        JobSpec.Parallel.builder()
                                .matrix(List.of(matrix(
                                        "OS", List.of("linux", "macos"),
                                        "ARCH", List.of("amd64", "arm64")
                                )))
                                .build(),
                        List.of("echo $OS-$ARCH")
                ),
                newJob("verify", "verify",
                        List.of(JobSpec.Need.builder().job("build-app").build()),
                        null)
        );

        var exec = newExec(spec, "verify");
        var decision = exec.prepareSchedule().decide();

        assertEquals(JobExecution.ScheduleDecision.PENDING, decision.decision());
        var deps = exec.artifactDependencies();
        assertEquals(4, deps.size());
        assertTrue(deps.contains("01_build-app"));
        assertTrue(deps.contains("02_build-app"));
        assertTrue(deps.contains("03_build-app"));
        assertTrue(deps.contains("04_build-app"));
    }

    @Test
    void prepareScheduleFiltersMatrixVariantsWhenNeedHasParallel() {
        var spec = newSpec(
                List.of("build", "verify"),
                newJob(
                        "build-app", "build", null, null,
                        JobSpec.Parallel.builder()
                                .matrix(List.of(matrix(
                                        "OS", List.of("linux", "macos"),
                                        "ARCH", List.of("amd64", "arm64")
                                )))
                                .build(),
                        List.of("echo $OS-$ARCH")
                ),
                newJob("verify", "verify",
                        List.of(JobSpec.Need.builder()
                                .job("build-app")
                                .parallel(JobSpec.Parallel.builder()
                                        .matrix(List.of(matrix(
                                                "OS", List.of("linux"),
                                                "ARCH", List.of("amd64", "arm64")
                                        )))
                                        .build())
                                .build()),
                        null)
        );

        var exec = newExec(spec, "verify");
        var decision = exec.prepareSchedule().decide();

        assertEquals(JobExecution.ScheduleDecision.PENDING, decision.decision());
        var deps = exec.artifactDependencies();
        assertEquals(2, deps.size());
        assertTrue(deps.contains("01_build-app")); // linux+amd64
        assertTrue(deps.contains("02_build-app")); // linux+arm64
    }

    @Test
    void prepareScheduleSkipsOptionalNeedWhenMatrixFilterMatchesNoVariant() {
        var spec = newSpec(
                List.of("build", "verify"),
                newJob(
                        "build-app", "build", null, null,
                        JobSpec.Parallel.builder()
                                .matrix(List.of(matrix(
                                        "OS", List.of("linux"),
                                        "ARCH", List.of("amd64")
                                )))
                                .build(),
                        List.of("echo ok")
                ),
                newJob("verify", "verify",
                        List.of(JobSpec.Need.builder()
                                .job("build-app")
                                .optional(true)
                                .parallel(JobSpec.Parallel.builder()
                                        .matrix(List.of(matrix(
                                                "OS", List.of("macos"),
                                                "ARCH", List.of("arm64")
                                        )))
                                        .build())
                                .build()),
                        null)
        );

        var exec = newExec(spec, "verify");
        var decision = exec.prepareSchedule().decide();

        assertEquals(JobExecution.ScheduleDecision.READY, decision.decision());
        assertTrue(exec.artifactDependencies().isEmpty());
    }

    @Test
    void expandUsesMatrixVars() {
        var job = newJob(
                "build",
                "build",
                null,
                null,
                JobSpec.Parallel.builder()
                        .matrix(List.of(matrix(
                                "OS", List.of("linux", "macos"),
                                "ARCH", List.of("amd64", "arm64")
                        )))
                        .build(),
                List.of("echo $OS-$ARCH-$LIBCI_JOB_MATRIX_IID")
        );
        var spec = newSpec(List.of("build"), job);
        var context = newContext(spec);
        var stage = context.states().stages().getFirst();
        var state = context.states().jobsOf(stage).stream()
                .filter(it -> it.plan().matrixIid() == 1)
                .findFirst()
                .orElseThrow();
        var exec = new JobExecution(context, state);
        var vars = state.vars();

        JobPredefined.persisted(vars, exec.unexpandedSpec());
        exec.expand();

        assertEquals(Map.of("OS", "linux", "ARCH", "amd64"), state.plan().matrixVars());
        assertEquals(1, state.plan().matrixIid());
        assertEquals("linux", vars.get("OS"));
        assertEquals("amd64", vars.get("ARCH"));
        assertEquals("1", vars.get(LibciPredefined.LIBCI_JOB_MATRIX_IID));
        assertEquals("linux-amd64-1", vars.expand("$OS-$ARCH-$LIBCI_JOB_MATRIX_IID"));
        assertEquals(List.of("echo $OS-$ARCH-$LIBCI_JOB_MATRIX_IID"), exec.expandedSpec().script());
    }

    @Test
    void resolvesUnexpandedSpecByJobNameInsteadOfRuntimeStateId() {
        var job = newJob(0, List.of(JobSpec.RetryWhen.ALWAYS));
        var exec = newExec(newSpec(job), job.name());
        var state = exec.job();

        assertNotEquals(state.plan().slug(), state.plan().name());
        assertEquals(0, state.plan().matrixIid());
        assertTrue(state.plan().matrixVars().isEmpty());
        assertEquals("build", exec.unexpandedSpec().name());

        exec.expand();

        assertEquals("build", exec.expandedSpec().name());
    }

    @Test
    void keepsMatrixIdsContiguousAcrossMatrixBlocks() {
        var job = newJob(
                "build",
                "build",
                null,
                null,
                JobSpec.Parallel.builder()
                        .matrix(List.of(
                                matrix("OS", List.of("linux", "macos"), "ARCH", List.of("amd64")),
                                matrix("OS", List.of("windows"), "ARCH", List.of("arm64"))
                        ))
                        .build(),
                List.of("echo build")
        );
        var context = newContext(newSpec(List.of("build"), job));
        var stage = context.states().stages().getFirst();
        var states = context.states().jobsOf(stage);

        assertEquals(3, states.size());
        assertEquals(List.of(1, 2, 3), states.stream().map(it -> it.plan().matrixIid()).toList());
        assertEquals(List.of(
                Map.of("OS", "linux", "ARCH", "amd64"),
                Map.of("OS", "macos", "ARCH", "amd64"),
                Map.of("OS", "windows", "ARCH", "arm64")
        ), states.stream().map(it -> it.plan().matrixVars()).toList());
    }

    @Test
    void fileVariableIsNotExpandedInRunPhase() {
        var vars = VariablesSpec.<Variable>create();
        vars.put("CERT", new FileVariable("file-content"));
        vars.put("PLAIN", GenericVariable.builder().value("plain").build());
        var job = jobWithTags("cert-job", List.of("$CERT", "$PLAIN"));

        var exec = newExec(newSpec(vars, job), job.name());
        exec.expand();

        assertEquals(List.of("", "plain"), exec.expandedSpec().tags());
    }

    @Test
    void plainVariableIsExpandedInRunPhase() {
        var vars = VariablesSpec.<Variable>create();
        vars.put("CERT", GenericVariable.builder().value("cert-content").build());
        var job = jobWithTags("cert-job", List.of("$CERT"));

        var exec = newExec(newSpec(vars, job), job.name());
        exec.expand();

        assertEquals(List.of("cert-content"), exec.expandedSpec().tags());
    }

    private record FileVariable(String value) implements Variable {

        @Override
        public VarMeta meta() {
            return VarMeta.FILE;
        }
    }

    private static void fail(JobState state, JobState.ResultKind kind, int code, String message) {
        state.status(JobState.Status.COMPLETED);
        state.result(new JobState.Result(kind, code, message));
    }

    private static JobExecution newExec(int retryMax, List<JobSpec.RetryWhen> retryWhens) {
        var job = newJob(retryMax, retryWhens);
        var spec = newSpec(job);

        return newExec(spec, job.name());
    }

    private static JobExecution newExec(PipelineSpec pipeline, String jobName) {
        var context = newContext(pipeline);
        var state = context.states().findJobsBeforeStage(-1)
                .filter(it -> it.plan().name().equals(jobName))
                .findFirst()
                .orElse(null);
        if (state == null) {
            throw new IllegalStateException("Job not found in context states, job name: " + jobName);
        }
        return new JobExecution(context, state);
    }

    private static PipelineContext newContext(PipelineSpec pipeline) {
        var baseVars = VarsHeapImpl.create();
        var run = PipelineEvaluator.builder()
                .spec(pipeline)
                .baseVars(baseVars)
                .evaluate();
        var plan = PipelinePlanner.create(run, baseVars).plan();
        return PipelineContext.create(plan);
    }

    private static PipelineSpec newSpec(JobSpec job) {
        return newSpec(List.of(job.stage()), job);
    }

    private static PipelineSpec newSpec(List<String> stages, JobSpec... jobs) {
        return newSpec(VariablesSpec.create(), stages, jobs);
    }

    private static PipelineSpec newSpec(VariablesSpec<Variable> vars, JobSpec... jobs) {
        return newSpec(vars, List.of(jobs[0].stage()), jobs);
    }

    private static PipelineSpec newSpec(VariablesSpec<Variable> vars, List<String> stages, JobSpec... jobs) {
        var jobMapping = new TreeMap<String, JobSpec>();
        for (var job : jobs) {
            jobMapping.put(job.name(), job);
        }
        return new PipelineSpec(
                vars,
                WorkflowSpec.builder().build(),
                stages,
                jobMapping
        );
    }

    private static JobSpec jobWithTags(String name, List<String> tags) {
        return JobSpec.builder()
                .name(name)
                .stage("build")
                .image(new JobSpec.Image("alpine", null, null, null, null))
                .services(List.of())
                .tags(tags)
                .timeout(PeriodDuration.NEVER)
                .retry(new JobSpec.Retry(0, List.of(JobSpec.RetryWhen.ALWAYS), List.of()))
                .idTokens(new JobSpec.IdTokens())
                .beforeScript(List.of())
                .script(List.of("echo build"))
                .afterScript(List.of())
                .hooks(JobSpec.Hooks.NONE)
                .interruptible(false)
                .rules(List.of())
                .build();
    }

    private static JobSpec newJob(int retryMax, List<JobSpec.RetryWhen> retryWhens) {
        return JobSpec.builder()
                .name("build")
                .stage("build")
                .image(new JobSpec.Image("alpine", null, null, null, null))
                .services(List.of())
                .tags(List.of())
                .timeout(PeriodDuration.NEVER)
                .retry(new JobSpec.Retry(retryMax, retryWhens, List.of()))
                .idTokens(new JobSpec.IdTokens())
                .beforeScript(List.of())
                .script(List.of("echo build"))
                .afterScript(List.of())
                .hooks(JobSpec.Hooks.NONE)
                .interruptible(false)
                .rules(List.of())
                .build();
    }

    private static JobSpec newJob(
            String name,
            String stage,
            List<JobSpec.Need> needs,
            List<String> dependencies
    ) {
        return newJob(name, stage, needs, dependencies, null, List.of("echo build"));
    }

    private static JobSpec newJob(
            String name,
            String stage,
            List<JobSpec.Need> needs,
            List<String> dependencies,
            JobSpec.Parallel parallel,
            List<String> script
    ) {
        return JobSpec.builder()
                .name(name)
                .stage(stage)
                .image(new JobSpec.Image("alpine", null, null, null, null))
                .parallel(parallel)
                .services(List.of())
                .tags(List.of())
                .timeout(PeriodDuration.NEVER)
                .retry(new JobSpec.Retry(0, List.of(JobSpec.RetryWhen.ALWAYS), List.of()))
                .needs(needs)
                .dependencies(dependencies)
                .idTokens(new JobSpec.IdTokens())
                .beforeScript(List.of())
                .script(script)
                .afterScript(List.of())
                .hooks(JobSpec.Hooks.NONE)
                .interruptible(false)
                .rules(List.of())
                .build();
    }

    private static JobSpec.ParallelMatrix matrix(
            String key1,
            List<String> values1,
            String key2,
            List<String> values2
    ) {
        var matrix = new JobSpec.ParallelMatrix();
        var dimensions = new LinkedHashMap<String, List<String>>();
        dimensions.put(key1, values1);
        dimensions.put(key2, values2);
        matrix.putAll(dimensions);
        return matrix;
    }
}
