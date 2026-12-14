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

import org.febit.lang.PeriodDuration;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import org.febit.libci.engine.model.plan.PipelinePlan;
import org.febit.libci.engine.model.spec.InheritPolicy;
import org.febit.libci.engine.model.spec.JobSpec;
import org.febit.libci.engine.model.spec.PipelineSpec;
import org.febit.libci.engine.model.spec.VariablesSpec;
import org.febit.libci.engine.model.spec.WorkflowSpec;
import org.febit.libci.engine.var.VarsHeapImpl;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.*;

class PipelinePlannerTest {

    @Nested
    class BasicStructure {

        @Test
        void createsCorrectStagesFromProfile() {
            var spec = newSpec(
                    List.of("prepare", "build", "verify"),
                    newJob("prepare-env", "prepare", null, null),
                    newJob("build-app", "build", null, null),
                    newJob("verify", "verify", null, null)
            );

            var plan = plan(spec);

            assertEquals(3, plan.stages().size());
            assertEquals("prepare", plan.stages().getFirst().name());
            assertEquals(1, plan.stages().getFirst().iid());
            assertEquals("01_prepare", plan.stages().getFirst().slug());
            assertEquals("build", plan.stages().get(1).name());
            assertEquals(2, plan.stages().get(1).iid());
            assertEquals("02_build", plan.stages().get(1).slug());
            assertEquals("verify", plan.stages().get(2).name());
            assertEquals(3, plan.stages().get(2).iid());
            assertEquals("03_verify", plan.stages().get(2).slug());
        }

        @Test
        void stagesWithoutJobsDoNotBreakPlanning() {
            var spec = newSpec(
                    List.of("prepare", "empty", "build"),
                    newJob("build-app", "build", null, null)
            );

            var plan = plan(spec);

            assertDoesNotThrow(() -> plan(spec));
            assertEquals(1, plan.stages().size());
            assertEquals(1, plan.jobs().size());
            assertEquals("build", plan.stages().getFirst().name());
        }

        @Test
        void assignsSequentialJobIidsAcrossStages() {
            var spec = newSpec(
                    List.of("prepare", "build", "verify"),
                    newJob("prepare-env", "prepare", null, null),
                    newJob("build-app", "build", null, null),
                    newJob("build-lib", "build", null, null),
                    newJob("verify", "verify", null, null)
            );

            var plan = plan(spec);

            assertEquals(4, plan.jobs().size());
            assertEquals(1, plan.jobs().getFirst().iid());
            assertEquals("prepare-env", plan.jobs().getFirst().name());
            assertEquals(1, plan.jobs().getFirst().stageIid());

            assertEquals(2, plan.jobs().get(1).iid());
            assertEquals("build-app", plan.jobs().get(1).name());
            assertEquals(2, plan.jobs().get(1).stageIid());

            assertEquals(3, plan.jobs().get(2).iid());
            assertEquals("build-lib", plan.jobs().get(2).name());
            assertEquals(2, plan.jobs().get(2).stageIid());

            assertEquals(4, plan.jobs().get(3).iid());
            assertEquals("verify", plan.jobs().get(3).name());
            assertEquals(3, plan.jobs().get(3).stageIid());
        }

        @Test
        void generatesJobSlugsWithIidPrefix() {
            var spec = newSpec(
                    List.of("build"),
                    newJob("build-app", "build", null, null),
                    newJob("build-lib", "build", null, null)
            );

            var plan = plan(spec);

            assertEquals("01_build-app", plan.jobs().get(0).slug());
            assertEquals("02_build-lib", plan.jobs().get(1).slug());
        }

        @Test
        void producesEmptyRelationsWhenNoDependencies() {
            var spec = newSpec(
                    List.of("build", "verify"),
                    newJob("build-app", "build", null, null),
                    newJob("verify", "verify", null, null)
            );

            var plan = plan(spec);

            assertTrue(plan.relations().isEmpty());
        }
    }

    @Nested
    class MatrixExpansion {

        @Test
        void expandsMatrixToMultipleJobsWithCorrectMatrixIids() {
            var spec = newSpec(
                    List.of("build"),
                    newJob("build-app", "build", null, null,
                            JobSpec.Parallel.builder()
                                    .matrix(List.of(matrix(
                                            "OS", List.of("linux", "macos"),
                                            "ARCH", List.of("amd64", "arm64")
                                    )))
                                    .build(),
                            List.of("echo ok"))
            );

            var plan = plan(spec);

            assertEquals(4, plan.jobs().size());
            assertEquals(1, plan.jobs().getFirst().iid());
            assertEquals(1, plan.jobs().getFirst().matrixIid());
            assertEquals(Map.of("OS", "linux", "ARCH", "amd64"), plan.jobs().getFirst().matrixVars());

            assertEquals(2, plan.jobs().get(1).iid());
            assertEquals(2, plan.jobs().get(1).matrixIid());
            assertEquals(Map.of("OS", "linux", "ARCH", "arm64"), plan.jobs().get(1).matrixVars());

            assertEquals(3, plan.jobs().get(2).iid());
            assertEquals(3, plan.jobs().get(2).matrixIid());
            assertEquals(Map.of("OS", "macos", "ARCH", "amd64"), plan.jobs().get(2).matrixVars());

            assertEquals(4, plan.jobs().get(3).iid());
            assertEquals(4, plan.jobs().get(3).matrixIid());
            assertEquals(Map.of("OS", "macos", "ARCH", "arm64"), plan.jobs().get(3).matrixVars());
        }

        @Test
        void setsMatrixIidZeroWhenNoMatrixSpecified() {
            var spec = newSpec(
                    List.of("build"),
                    newJob("build-app", "build", null, null)
            );

            var plan = plan(spec);

            assertEquals(1, plan.jobs().size());
            assertEquals(0, plan.jobs().getFirst().matrixIid());
            assertTrue(plan.jobs().getFirst().matrixVars().isEmpty());
        }
    }

    @Nested
    class DependenciesSpec {

        @Test
        void createsRelationsFromDependenciesSpec() {
            var spec = newSpec(
                    List.of("prepare", "build"),
                    newJob("prepare-env", "prepare", null, null),
                    newJob("build-app", "build", null, List.of("prepare-env"))
            );

            var plan = plan(spec);

            assertEquals(1, plan.relations().size());
            var rel = plan.relations().getFirst();
            assertEquals(2, rel.job());           // build-app
            assertEquals(1, rel.dependsOn());    // prepare-env
            assertFalse(rel.optional());
            assertTrue(rel.artifacts());           // dependencies run always requests artifacts
        }

        @Test
        void notFindsSameStageJobWhenDependenciesUsesEarlierStage() {
            // dependencies -> EARLIER_STAGE scope; same-stage job won't match
            var spec = newSpec(
                    List.of("build"),
                    newJob("build-app", "build", null, null),
                    newJob("build-lib", "build", null, List.of("build-app"))
            );

            assertThatThrownBy(() -> plan(spec))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Required dependency has no matching planned job");
        }

        @Test
        void findsEarlierStageJobFromDependenciesSpec() {
            var spec = newSpec(
                    List.of("prepare", "build", "verify"),
                    newJob("prepare-env", "prepare", null, null),
                    newJob("build-app", "build", null, List.of("prepare-env")),
                    newJob("verify", "verify", null, List.of("build-app", "prepare-env"))
            );

            var plan = plan(spec);

            // verify depends on build-app and prepare-env
            var verifyRels = plan.relationsOfJob(3);
            assertEquals(2, verifyRels.size());
            assertTrue(verifyRels.stream().anyMatch(r -> r.dependsOn() == 2));
            assertTrue(verifyRels.stream().anyMatch(r -> r.dependsOn() == 1));
        }
    }

    @Nested
    class NeedsSpec {

        @Test
        void createsRelationsFromNeedsWithSameStage() {
            // needs -> SAME_OR_EARLIER_STAGE scope, so same-stage job CAN match
            var spec = newSpec(
                    List.of("build"),
                    newJob("build-app", "build", null, null),
                    newJob("build-lib", "build",
                            List.of(JobSpec.Need.builder()
                                    .job("build-app")
                                    .build()),
                            null)
            );

            var plan = plan(spec);

            assertEquals(1, plan.relations().size());
            var rel = plan.relations().getFirst();
            assertEquals(2, rel.job());           // build-lib
            assertEquals(1, rel.dependsOn());    // build-app
            assertFalse(rel.optional());
            assertTrue(rel.artifacts());          // needs default artifacts=true
        }

        @Test
        void createsRelationsFromNeedsToEarlierStage() {
            var spec = newSpec(
                    List.of("prepare", "build"),
                    newJob("prepare-env", "prepare", null, null),
                    newJob("build-app", "build",
                            List.of(JobSpec.Need.builder()
                                    .job("prepare-env")
                                    .build()),
                            null)
            );

            var plan = plan(spec);

            assertEquals(1, plan.relations().size());
            var rel = plan.relations().getFirst();
            assertEquals(2, rel.job());
            assertEquals(1, rel.dependsOn());
        }

        @Test
        void createsRelationsWithArtifactsFalse() {
            var spec = newSpec(
                    List.of("prepare", "build"),
                    newJob("prepare-env", "prepare", null, null),
                    newJob("build-app", "build",
                            List.of(JobSpec.Need.builder()
                                    .job("prepare-env")
                                    .artifacts(false)
                                    .build()),
                            null)
            );

            var plan = plan(spec);

            assertEquals(1, plan.relations().size());
            assertFalse(plan.relations().getFirst().artifacts());
        }

        @Test
        void createsRelationsWithOptionalTrue() {
            var spec = newSpec(
                    List.of("prepare", "build"),
                    newJob("prepare-env", "prepare", null, null),
                    newJob("build-app", "build",
                            List.of(JobSpec.Need.builder()
                                    .job("prepare-env")
                                    .optional(true)
                                    .build()),
                            null)
            );

            var plan = plan(spec);

            assertEquals(1, plan.relations().size());
            assertTrue(plan.relations().getFirst().optional());
        }
    }

    @Nested
    class ScopeErrors {

        @Test
        void throwsWhenDependencyScopeIsProject() {
            var spec = newSpec(
                    List.of("build"),
                    newJob("verify", "build",
                            List.of(JobSpec.Need.builder()
                                    .project("group/project")
                                    .job("build")
                                    .build()),
                            null)
            );

            assertThatThrownBy(() -> plan(spec))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Unsupported dependency scope")
                    .hasMessageContaining("PROJECT")
                    .hasMessageContaining("01_verify");
        }

        @Test
        void throwsWhenDependencyScopeIsPipeline() {
            var spec = newSpec(
                    List.of("build"),
                    newJob("verify", "build",
                            List.of(JobSpec.Need.builder()
                                    .pipeline("some-pipeline")
                                    .job("build")
                                    .build()),
                            null)
            );

            assertThatThrownBy(() -> plan(spec))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Unsupported dependency scope")
                    .hasMessageContaining("PIPELINE")
                    .hasMessageContaining("01_verify");
        }

        @Test
        void throwsWhenRequiredDependencyMatrixFilterMatchesNoVariant() {
            var spec = newSpec(
                    List.of("build", "verify"),
                    newJob("build-app", "build", null, null,
                            JobSpec.Parallel.builder()
                                    .matrix(List.of(matrix(
                                            "OS", List.of("linux"),
                                            "ARCH", List.of("amd64")
                                    )))
                                    .build(),
                            List.of("echo ok")),
                    newJob("verify", "verify",
                            List.of(JobSpec.Need.builder()
                                    .job("build-app")
                                    .parallel(JobSpec.Parallel.builder()
                                            .matrix(List.of(matrix(
                                                    "OS", List.of("macos"),
                                                    "ARCH", List.of("arm64")
                                            )))
                                            .build())
                                    .build()),
                            null)
            );

            assertThatThrownBy(() -> plan(spec))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Required dependency has no matching planned job");
        }

        @Test
        void notThrowsWhenOptionalDependencyMatrixFilterMatchesNoVariant() {
            var spec = newSpec(
                    List.of("build", "verify"),
                    newJob("build-app", "build", null, null,
                            JobSpec.Parallel.builder()
                                    .matrix(List.of(matrix(
                                            "OS", List.of("linux"),
                                            "ARCH", List.of("amd64")
                                    )))
                                    .build(),
                            List.of("echo ok")),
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

            var pipelinePlan = plan(spec);
            // Optional dependency with no matching variant should not fail;
            // no relation should be created.
            var jobs = pipelinePlan.jobs();
            var relations = pipelinePlan.relationsOfJob(jobs.getLast().iid());
            assertTrue(relations.isEmpty());
        }
    }

    @Nested
    class CycleDetection {

        @Test
        void throwsWhenDependencyCycleDetected() {
            // A needs B and B needs A within the same stage → cycle
            var spec = newSpec(
                    List.of("build"),
                    newJob("job-a", "build",
                            List.of(JobSpec.Need.builder().job("job-b").build()),
                            null),
                    newJob("job-b", "build",
                            List.of(JobSpec.Need.builder().job("job-a").build()),
                            null)
            );

            assertThatThrownBy(() -> plan(spec))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("cycle");
        }

        @Test
        void notThrowsWhenNoCycleInLinearChain() {
            var spec = newSpec(
                    List.of("build", "verify", "deploy"),
                    newJob("build-app", "build", null, null),
                    newJob("verify", "verify",
                            List.of(JobSpec.Need.builder().job("build-app").build()),
                            null),
                    newJob("deploy", "deploy",
                            List.of(JobSpec.Need.builder().job("verify").build()),
                            null)
            );

            var plan = plan(spec);

            // Linear chain: 0→1→2
            assertEquals(2, plan.relations().size());
        }
    }

    @Nested
    class MatrixDependencyRelations {

        @Test
        void createsRelationsForAllMatrixVariantsWhenNeedHasNoParallelFilter() {
            var spec = newSpec(
                    List.of("build", "verify"),
                    newJob("build-app", "build", null, null,
                            JobSpec.Parallel.builder()
                                    .matrix(List.of(matrix(
                                            "OS", List.of("linux", "macos"),
                                            "ARCH", List.of("amd64", "arm64")
                                    )))
                                    .build(),
                            List.of("echo ok")),
                    newJob("verify", "verify",
                            List.of(JobSpec.Need.builder()
                                    .job("build-app")
                                    .build()),
                            null)
            );

            var plan = plan(spec);
            var verify = plan.jobs().get(4); // iid 4, after build-app x4
            var rels = plan.relationsOfJob(verify.iid());

            assertEquals(4, rels.size());
            for (int i = 0; i < 4; i++) {
                int finalI = i + 1;
                assertTrue(rels.stream().anyMatch(r -> r.dependsOn() == finalI));
            }
        }

        @Test
        void createsFilteredRelationsWhenNeedHasParallelMatrix() {
            var spec = newSpec(
                    List.of("build", "verify"),
                    newJob("build-app", "build", null, null,
                            JobSpec.Parallel.builder()
                                    .matrix(List.of(matrix(
                                            "OS", List.of("linux", "macos"),
                                            "ARCH", List.of("amd64", "arm64")
                                    )))
                                    .build(),
                            List.of("echo ok")),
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

            var plan = plan(spec);
            var verify = plan.jobs().get(4);
            var rels = plan.relationsOfJob(verify.iid());

            assertEquals(2, rels.size());
            // linux+amd64 → iid 0, linux+arm64 → iid 1
            assertTrue(rels.stream().anyMatch(r -> r.dependsOn() == 1));
            assertTrue(rels.stream().anyMatch(r -> r.dependsOn() == 2));
        }

        @Test
        void createsRelationPerVariantForEachNeedInSameJob() {
            var spec = newSpec(
                    List.of("build", "verify"),
                    newJob("build-app", "build", null, null,
                            JobSpec.Parallel.builder()
                                    .matrix(List.of(matrix(
                                            "OS", List.of("linux"),
                                            "ARCH", List.of("amd64", "arm64")
                                    )))
                                    .build(),
                            List.of("echo ok")),
                    newJob("build-lib", "build", null, null,
                            JobSpec.Parallel.builder()
                                    .matrix(List.of(matrix(
                                            "OS", List.of("linux"),
                                            "ARCH", List.of("amd64", "arm64")
                                    )))
                                    .build(),
                            List.of("echo ok")),
                    newJob("verify", "verify",
                            List.of(
                                    JobSpec.Need.builder().job("build-app").build(),
                                    JobSpec.Need.builder().job("build-lib").build()
                            ),
                            null)
            );

            var plan = plan(spec);
            var verify = plan.jobs().get(4); // iid 4
            var rels = plan.relationsOfJob(verify.iid());

            // 2 variants of build-app + 2 variants of build-lib = 4 relations
            assertEquals(4, rels.size());
        }
    }

    @Nested
    class CombinedDependencies {

        @Test
        void createsRelationsFromBothDependenciesAndNeeds() {
            var spec = newSpec(
                    List.of("prepare", "build", "verify"),
                    newJob("prepare-env", "prepare", null, null),
                    newJob("build-app", "build", null, null),
                    newJob("verify", "verify",
                            List.of(JobSpec.Need.builder().job("prepare-env").build()),
                            List.of("build-app"))
            );

            var plan = plan(spec);
            var verify = plan.jobs().get(2);
            var rels = plan.relationsOfJob(verify.iid());

            assertEquals(2, rels.size());
            assertTrue(rels.stream().anyMatch(r -> r.dependsOn() == 1 && r.artifacts()));
            assertTrue(rels.stream().anyMatch(r -> r.dependsOn() == 2 && r.artifacts()));
        }
    }

    @Nested
    class MissingDependency {

        @Test
        void throwsWhenRequiredDependencyJobNameNotFound() {
            var spec = newSpec(
                    List.of("build"),
                    newJob("build-app", "build",
                            List.of(JobSpec.Need.builder()
                                    .job("nonexistent-job")
                                    .build()),
                            null)
            );

            assertThatThrownBy(() -> plan(spec))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("Required dependency has no matching planned job");
        }

        @Test
        void notThrowsWhenOptionalDependencyJobNameNotFound() {
            var spec = newSpec(
                    List.of("build"),
                    newJob("build-app", "build",
                            List.of(JobSpec.Need.builder()
                                    .job("nonexistent-job")
                                    .optional(true)
                                    .build()),
                            null)
            );

            var plan = plan(spec);

            assertTrue(plan.relations().isEmpty());
        }
    }

    @Nested
    class SlugTruncation {

        @Test
        void truncatesWhenNameExceedsMaxSize() {
            var longName = "a-very-long-job-name-that-exceeds-the-maximum-slug-size-limit-48-chars";
            assertTrue(longName.length() > 48);

            var spec = newSpec(
                    List.of("build"),
                    newJob(longName, "build", null, null)
            );

            var plan = plan(spec);

            assertEquals(1, plan.jobs().size());
            var slug = plan.jobs().getFirst().slug();
            assertTrue(slug.length() <= 48);
            assertTrue(slug.startsWith("01_"));
        }
    }

    @Nested
    class InheritVariables {

        @Test
        void handlesInheritNone() {
            var inherit = new JobSpec.Inherit(
                    InheritPolicy.all(),
                    InheritPolicy.none()
            );
            var spec = newSpec(
                    List.of("build"),
                    newJob("build-app", "build", null, null, inherit)
            );

            var plan = plan(spec);

            assertEquals(1, plan.jobs().size());
            assertEquals("build-app", plan.jobs().getFirst().name());
        }

        @Test
        void handlesInheritOnly() {
            var inherit = new JobSpec.Inherit(
                    InheritPolicy.all(),
                    InheritPolicy.only(List.of("ALLOWED"))
            );
            var spec = newSpec(
                    List.of("build"),
                    newJob("build-app", "build", null, null, inherit)
            );

            var plan = plan(spec);

            assertEquals(1, plan.jobs().size());
            assertEquals("build-app", plan.jobs().getFirst().name());
        }
    }

    private static PipelinePlan plan(PipelineSpec pipeline) {
        var baseVars = VarsHeapImpl.create();
        var run = PipelineEvaluator.builder()
                .spec(pipeline)
                .baseVars(baseVars)
                .evaluate();
        return PipelinePlanner.create(run, baseVars).plan();
    }

    private static PipelineSpec newSpec(List<String> stages, JobSpec... jobs) {
        var jobMapping = new TreeMap<String, JobSpec>();
        for (var job : jobs) {
            jobMapping.put(job.name(), job);
        }
        return new PipelineSpec(
                VariablesSpec.create(),
                WorkflowSpec.builder().build(),
                stages,
                jobMapping
        );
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
            JobSpec.Inherit inherit
    ) {
        return JobSpec.builder()
                .name(name)
                .stage(stage)
                .image(new JobSpec.Image("alpine", null, null, null, null))
                .services(List.of())
                .tags(List.of())
                .timeout(PeriodDuration.NEVER)
                .retry(new JobSpec.Retry(0, List.of(JobSpec.RetryWhen.ALWAYS), List.of()))
                .needs(needs)
                .dependencies(dependencies)
                .inherit(inherit)
                .idTokens(new JobSpec.IdTokens())
                .beforeScript(List.of())
                .script(List.of("echo build"))
                .afterScript(List.of())
                .hooks(JobSpec.Hooks.NONE)
                .interruptible(false)
                .rules(List.of())
                .build();
    }

    private static JobSpec.ParallelMatrix matrix(
            String key1, List<String> values1,
            String key2, List<String> values2
    ) {
        var m = new JobSpec.ParallelMatrix();
        var dimensions = new LinkedHashMap<String, List<String>>();
        dimensions.put(key1, values1);
        dimensions.put(key2, values2);
        m.putAll(dimensions);
        return m;
    }
}
