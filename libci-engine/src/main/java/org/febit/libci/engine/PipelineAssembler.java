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

import org.febit.lang.jackson.JacksonTypes;
import org.febit.lang.util.Logs;
import tools.jackson.databind.JavaType;

import org.febit.libci.engine.exception.ProvisionalException;
import org.febit.libci.engine.internal.load.DocumentUtils;
import org.febit.libci.engine.model.DefaultSpec;
import org.febit.libci.engine.model.InheritPolicy;
import org.febit.libci.engine.model.JobSpec;
import org.febit.libci.engine.model.Keywords;
import org.febit.libci.engine.model.PipelineSpec;
import org.febit.libci.engine.model.Stages;
import org.febit.libci.engine.model.VariablesSpec;
import org.febit.libci.engine.model.WorkflowSpec;
import org.febit.libci.engine.model.variable.GenericVariable;
import org.febit.libci.engine.model.variable.IVariable;
import org.febit.libci.engine.util.Computed;
import org.febit.libci.engine.util.SpecMapper;

import lombok.RequiredArgsConstructor;
import lombok.experimental.UtilityClass;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@RequiredArgsConstructor(staticName = "create")
public class PipelineAssembler {

    private static final JavaType TYPE_GENERIC_VARS = JacksonTypes.FACTORY.constructParametricType(
            VariablesSpec.class, GenericVariable.class);

    private final Document doc;

    private final PipelineSpec.Builder builder = PipelineSpec.builder();
    private final Computed<HashSet<String>> resolvedStages = Computed.of();
    private final Computed<HashMap<String, Object>> defaults = Computed.of();

    @UtilityClass
    private static class JobDefaultsFallback {
        private static final HashMap<String, Object> FALLBACK;

        static {
            FALLBACK = SpecMapper.toNamedMap(DefaultSpec.builder().build());
        }
    }

    public static PipelineSpec assemble(Document doc) {
        return create(doc).assemble0();
    }

    private static HashMap<String, Object> jobDefaultsFallback() {
        return JobDefaultsFallback.FALLBACK;
    }

    private PipelineSpec assemble0() {
        try {
            return assemble();
        } catch (ProvisionalException ex) {
            ex.track(doc.resource().id());
            throw ex.seal();
        }
    }

    private PipelineSpec assemble() throws ProvisionalException {
        stages();
        vars();
        workflow();
        defaultSection();
        jobs();
        return builder.build();
    }

    private void stages() {
        var stages = SpecMapper.toStringList(
                this.doc.inlined().getOrDefault(Keywords.STAGES, List.of())
        );
        var normalized = Stages.normalize(stages);
        builder.stages(normalized);
        resolvedStages.set(new HashSet<>(normalized));
    }

    private void vars() throws ProvisionalException {
        var raw = doc.inlined().get(Keywords.VARIABLES);
        if (raw == null) {
            builder.variables(VariablesSpec.create());
            return;
        }
        if (!(raw instanceof Map)) {
            throw ProvisionalException.expectedMap("'variables' section", raw);
        }
        VariablesSpec<IVariable> vars = SpecMapper.toBean(raw, TYPE_GENERIC_VARS);
        builder.variables(vars);
    }

    private void workflow() {
        var workflow = SpecMapper.toBean(
                doc.inlined().getOrDefault(Keywords.WORKFLOW, Map.of()),
                WorkflowSpec.class
        );
        builder.workflow(workflow);
    }

    private void defaultSection() throws ProvisionalException {
        var raw = doc.inlined().get(Keywords.DEFAULT);
        if (raw == null) {
            raw = Map.of();
        }
        if (!(raw instanceof Map<?, ?> map)) {
            throw ProvisionalException.expectedMap("'default' section", raw);
        }

        var unsupportedKeys = map.keySet().stream()
                .filter(String.class::isInstance)
                .map(String.class::cast)
                .filter(k -> !Keywords.isPropsOfDefaultSection(k))
                .toList();

        if (!unsupportedKeys.isEmpty()) {
            log.warn("Found {} unsupported keys in 'default' section: {}",
                    unsupportedKeys.size(), Logs.json(unsupportedKeys));
        }

        var spec = SpecMapper.toBean(raw, DefaultSpec.class);
        defaults.set(SpecMapper.toNamedMap(spec));
    }

    private void jobs() throws ProvisionalException {
        for (var entry : doc.inlined().entrySet()) {
            if (Keywords.isRegularJob(entry.getKey())) {
                job(entry.getKey(), entry.getValue());
            }
        }
    }

    private JobSpec.Inherit jobInherit(@Nullable Object raw) {
        if (raw == null) {
            return JobSpec.Defaults.INHERIT;
        }
        return SpecMapper.toBean(raw, JobSpec.Inherit.class);
    }

    private void job(String name, @Nullable Object raw) throws ProvisionalException {
        var data = copyRawJob(name, raw);

        var inherit = jobInherit(data.get(Keywords.INHERIT));
        DocumentUtils.inherit(data, this.defaults.get(), inherit.default0());

        if (!inherit.default0().kind().isAll()) {
            // If the job does not inherit all default values,
            //    NON-NULLABLE fields in JobSpec may be missing,
            //    so we need to fall back to the hardcoded defaults.
            DocumentUtils.inherit(data, jobDefaultsFallback(), InheritPolicy.all());
        }

        data.put("name", name);
        var job = SpecMapper.toBean(data, JobSpec.class);
        if (!resolvedStages.get().contains(job.stage())) {
            throw ProvisionalException.undefinedStage(name, job.stage());
        }
        builder.job(name, job);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> copyRawJob(String name, @Nullable Object raw) throws ProvisionalException {
        if (raw == null) {
            return new LinkedHashMap<>();
        }
        if (raw instanceof Map<?, ?> map) {
            return DocumentUtils.copy((Map<String, Object>) map);
        }
        throw ProvisionalException.expectedMap("job '" + name + "'", raw);
    }

}
