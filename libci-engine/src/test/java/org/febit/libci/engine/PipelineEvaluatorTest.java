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

import org.febit.libci.engine.model.Variable;
import org.febit.libci.engine.model.eval.PipelineRun;
import org.febit.libci.engine.model.spec.InheritPolicy;
import org.febit.libci.engine.model.spec.JobSpec;
import org.febit.libci.engine.model.spec.PipelineSpec;
import org.febit.libci.engine.model.spec.RuleChangesSpec;
import org.febit.libci.engine.model.spec.RuleExistsSpec;
import org.febit.libci.engine.model.spec.VariablesSpec;
import org.febit.libci.engine.model.spec.WorkflowSpec;
import org.febit.libci.engine.model.var.GenericVariable;
import org.febit.libci.engine.spi.WorkspaceApi;
import org.febit.libci.engine.var.VarMeta;
import org.febit.libci.engine.var.VarOrigin;
import org.febit.libci.engine.var.VarsHeapImpl;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.*;

class PipelineEvaluatorTest {

    @Test
    void evaluateReturnsEmptyRunWhenWorkflowRuleRejectsPipeline() {
        var spec = new PipelineSpec(
                VariablesSpec.create(),
                WorkflowSpec.builder()
                        .rules(List.of(WorkflowSpec.Rule.NEVER))
                        .build(),
                List.of("build"),
                new TreeMap<>()
        );

        var run = evaluate(spec);

        assertTrue(run.stages().isEmpty());
        assertTrue(run.jobs().isEmpty());
        assertEquals(spec.workflow(), run.workflow());
    }

    @Test
    void evaluateUsesFirstMatchingJobRule() {
        var job = newJob(
                "build",
                List.of(
                        JobSpec.Rule.builder()
                                .when(JobSpec.When.MANUAL)
                                .build(),
                        JobSpec.Rule.builder()
                                .when(JobSpec.When.NEVER)
                                .build()
                )
        );
        var spec = newSpec(job);

        var run = evaluate(spec);

        assertEquals(1, run.jobs().size());
        assertEquals(JobSpec.When.MANUAL, run.job("build").when());
    }

    @Test
    void evaluateMatchesJobRulesExistsAgainstWorkspaceFiles() {
        var workspaceFiles = Set.of(
                "build.gradle",
                "gradle/wrapper/gradle-wrapper.properties"
        );
        WorkspaceApi workspaceApi = new WorkspaceApi() {
            @Override
            public boolean exists(RuleExistsSpec exists) {
                return workspaceFiles.containsAll(exists.paths());
            }

            @Override
            public boolean hasChanges(RuleChangesSpec changes) {
                throw new AssertionError("changes should not be evaluated in this scenario");
            }
        };

        var spec = newSpec(
                newJob("root-gradle-file-exists", List.of(
                        ruleExists("build.gradle")
                )),
                newJob("nested-gradle-file-exists", List.of(
                        ruleExists("gradle/wrapper/gradle-wrapper.properties")
                )),
                newJob("multiple-gradle-files-exist", List.of(
                        ruleExists(
                                "build.gradle",
                                "gradle/wrapper/gradle-wrapper.properties"
                        )
                )),
                newJob("missing-gradle-file-falls-through", List.of(
                        ruleExists("gradle/not-found.properties"),
                        ruleNever()
                )),
                newJob("mixed-gradle-files-fall-through", List.of(
                        ruleExists(
                                "build.gradle",
                                "gradle/not-found.properties"
                        ),
                        ruleNever()
                ))
        );

        var baseVars = VarsHeapImpl.create();
        var run = PipelineEvaluator.builder()
                .spec(spec)
                .baseVars(baseVars)
                .workspaceApi(workspaceApi)
                .evaluate();

        assertEquals(Set.of(
                "root-gradle-file-exists",
                "nested-gradle-file-exists",
                "multiple-gradle-files-exist"
        ), run.jobs().keySet());
        assertFalse(run.jobs().containsKey("missing-gradle-file-falls-through"));
        assertFalse(run.jobs().containsKey("mixed-gradle-files-fall-through"));
    }

    @Test
    void evaluateIncludesJobWhenRegexRuleMatchesBranch() {
        var rule = JobSpec.Rule.builder()
                .if0("$BRANCH =~ /feature/")
                .when(JobSpec.When.ALWAYS)
                .build();
        var fallback = ruleNever();

        var spec = newSpec(
                newJob("feature-job", List.of(rule, fallback))
        );

        // "feature/login-form" contains "feature" -> rule matches -> job included
        var onFeature = evaluate(spec, Map.of("BRANCH", "feature/login-form"));
        assertEquals(Set.of("feature-job"), onFeature.jobs().keySet());

        // "main" does not contain "feature" -> falls through to NEVER -> job excluded
        var onMain = evaluate(spec, Map.of("BRANCH", "main"));
        assertTrue(onMain.jobs().isEmpty());

        // anchored pattern still works: "^feature" only matches the prefix
        var anchoredRule = JobSpec.Rule.builder()
                .if0("$BRANCH =~ /^feature/")
                .when(JobSpec.When.ALWAYS)
                .build();
        var anchoredSpec = newSpec(
                newJob("anchored-job", List.of(anchoredRule, fallback))
        );
        assertEquals(Set.of("anchored-job"),
                evaluate(anchoredSpec, Map.of("BRANCH", "feature/x")).jobs().keySet());
        assertTrue(evaluate(anchoredSpec, Map.of("BRANCH", "x-feature")).jobs().isEmpty());
    }

    @Nested
    class BuilderValidation {

        @Test
        void nullBaseVarsThrows() {
            var spec = new PipelineSpec(
                    VariablesSpec.create(),
                    WorkflowSpec.builder().build(),
                    List.of("build"),
                    new TreeMap<>()
            );
            assertThrows(NullPointerException.class, () ->
                    PipelineEvaluator.builder()
                            .spec(spec)
                            .baseVars(null)
                            .build());
        }
    }

    @Nested
    class FileVariables {

        @Test
        void notAvailableToJobRules() {
            var run = evaluate(newSpec(
                    vars("file-content", true),
                    certJob()
            ));

            assertTrue(run.jobs().isEmpty());
        }

        @Test
        void availableToJobRulesWhenNotFileTyped() {
            var run = evaluate(newSpec(
                    vars("file-content", false),
                    certJob()
            ));

            assertEquals(Set.of("cert-job"), run.jobs().keySet());
        }

        @Test
        void notAvailableToWorkflowRules() {
            var run = evaluate(certWorkflowSpec(vars("file-content", true)));

            assertTrue(run.jobs().isEmpty());
        }

        @Test
        void availableToWorkflowRulesWhenNotFileTyped() {
            var run = evaluate(certWorkflowSpec(vars("file-content", false)));

            assertEquals(Set.of("cert-job"), run.jobs().keySet());
        }

        @Test
        void fileVariableIsNotAvailableAsPresenceCheck() {
            var rule = JobSpec.Rule.builder()
                    .if0("$CERT")
                    .when(JobSpec.When.ALWAYS)
                    .build();
            var job = newJob("cert-job", List.of(rule, ruleNever()));

            assertTrue(evaluate(newSpec(vars("file-content", true), job))
                    .jobs().isEmpty());
            assertEquals(Set.of("cert-job"),
                    evaluate(newSpec(vars("file-content", false), job))
                            .jobs().keySet());
        }

        @Test
        void hiddenVariableMatchesNegativeRule() {
            var rule = JobSpec.Rule.builder()
                    .if0("$CERT != \"file-content\"")
                    .when(JobSpec.When.ALWAYS)
                    .build();
            var job = newJob("cert-job", List.of(rule, ruleNever()));

            assertEquals(Set.of("cert-job"),
                    evaluate(newSpec(vars("file-content", true), job))
                            .jobs().keySet());
        }

        @Test
        void internalVariableIsNotAvailableToJobRules() {
            var vars = VariablesSpec.<Variable>create();
            vars.put("__LIBCI_DEPLOY_KUBE_CONF_FILE",
                    GenericVariable.builder().value("kube").build());

            var job = newJob("cert-job", List.of(
                    JobSpec.Rule.builder()
                            .if0("$__LIBCI_DEPLOY_KUBE_CONF_FILE == \"kube\"")
                            .when(JobSpec.When.ALWAYS)
                            .build(),
                    ruleNever()
            ));

            assertTrue(evaluate(newSpec(vars, job)).jobs().isEmpty());
        }

        private VariablesSpec<Variable> vars(String value, boolean file) {
            var vars = VariablesSpec.<Variable>create();
            vars.put("CERT", file
                    ? new FileVariable(value)
                    : GenericVariable.builder().value(value).build());
            return vars;
        }

        private PipelineSpec certWorkflowSpec(VariablesSpec<Variable> vars) {
            return new PipelineSpec(
                    vars,
                    WorkflowSpec.builder()
                            .rules(List.of(WorkflowSpec.Rule.builder()
                                    .if0("$CERT == \"file-content\"")
                                    .build()))
                            .build(),
                    List.of("build"),
                    new TreeMap<>(Map.of("cert-job", newJob("cert-job", List.of())))
            );
        }

        private JobSpec certJob() {
            return newJob("cert-job", List.of(
                    JobSpec.Rule.builder()
                            .if0("$CERT == \"file-content\"")
                            .when(JobSpec.When.ALWAYS)
                            .build(),
                    ruleNever()
            ));
        }
    }

    private record FileVariable(String value) implements Variable {

        @Override
        public VarMeta meta() {
            return VarMeta.FILE;
        }
    }

    @Nested
    class InheritVariables {

        @Test
        void evaluateUsesJobWithOnlyPolicy() {
            var inherit = new JobSpec.Inherit(
                    InheritPolicy.all(),
                    InheritPolicy.only(List.of("ALLOWED_VAR"))
            );
            var job = jobBuilder("build", List.of())
                    .inherit(inherit)
                    .build();
            var spec = newSpec(job);

            var run = evaluate(spec);

            assertTrue(run.jobs().containsKey("build"));
        }
    }

    private static PipelineRun evaluate(PipelineSpec spec) {
        return evaluate(spec, Map.of());
    }

    private static PipelineRun evaluate(PipelineSpec spec, Map<String, String> predefined) {
        var baseVars = VarsHeapImpl.create();
        var view = baseVars.withOrigin(VarOrigin.PREDEFINED_SYS);
        predefined.forEach(view::direct);
        return PipelineEvaluator.builder()
                .spec(spec)
                .baseVars(baseVars)
                .evaluate();
    }

    private static PipelineSpec newSpec(JobSpec... jobs) {
        return newSpec(VariablesSpec.create(), jobs);
    }

    private static PipelineSpec newSpec(VariablesSpec<Variable> vars, JobSpec... jobs) {
        var jobMapping = new TreeMap<String, JobSpec>();
        for (var job : jobs) {
            jobMapping.put(job.name(), job);
        }
        return new PipelineSpec(
                vars,
                WorkflowSpec.builder().build(),
                List.of("build"),
                jobMapping
        );
    }

    private static JobSpec.Rule ruleExists(String... paths) {
        return JobSpec.Rule.builder()
                .exists(RuleExistsSpec.builder()
                        .paths(List.of(paths))
                        .build())
                .build();
    }

    private static JobSpec.Rule ruleNever() {
        return JobSpec.Rule.builder()
                .when(JobSpec.When.NEVER)
                .build();
    }

    private static JobSpec newJob(String name, List<JobSpec.Rule> rules) {
        return jobBuilder(name, rules).build();
    }

    private static JobSpec.Builder jobBuilder(String name, List<JobSpec.Rule> rules) {
        return JobSpec.builder()
                .name(name)
                .stage("build")
                .image(new JobSpec.Image("alpine", null, null, null, null))
                .services(List.of())
                .tags(List.of())
                .timeout(PeriodDuration.NEVER)
                .retry(new JobSpec.Retry(0, List.of(JobSpec.RetryWhen.ALWAYS), List.of()))
                .idTokens(new JobSpec.IdTokens())
                .beforeScript(List.of())
                .script(List.of("echo build"))
                .afterScript(List.of())
                .hooks(JobSpec.Hooks.NONE)
                .interruptible(false)
                .rules(rules);
    }
}
