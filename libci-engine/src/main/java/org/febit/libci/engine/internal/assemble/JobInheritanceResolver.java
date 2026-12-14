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
package org.febit.libci.engine.internal.assemble;

import org.febit.lang.util.Logs;

import org.febit.libci.engine.exception.ProvisionalException;
import org.febit.libci.engine.internal.load.DocumentUtils;
import org.febit.libci.engine.model.spec.Keywords;
import org.febit.libci.engine.util.SetUtils;
import org.febit.libci.engine.util.SpecMapper;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Map;
import java.util.Set;

@RequiredArgsConstructor(
        staticName = "create",
        access = AccessLevel.PRIVATE
)
public class JobInheritanceResolver {

    private final Map<String, Object> doc;

    private final Set<Object> processing = SetUtils.newIdentity();
    private final Set<Object> extended = SetUtils.newIdentity();

    public static void resolve(Map<String, Object> doc) throws ProvisionalException {
        create(doc).resolve();
    }

    public void resolve() throws ProvisionalException {
        for (var entry : doc.entrySet()) {
            resolveSection(entry.getKey(), entry.getValue());
        }
    }

    @SuppressWarnings("unchecked")
    private void resolveSection(final String name, final Object section) throws ProvisionalException {
        if (!(section instanceof Map<?, ?> rawJob)) {
            return;
        }
        if (!Keywords.isJob(name)) {
            return;
        }
        if (extended.contains(section)) {
            return;
        }
        if (processing.contains(section)) {
            throw ProvisionalException.cyclicExtends(name);
        }
        processing.add(section);

        var job = (Map<String, Object>) rawJob;
        var fromList = resolveExtends(job);

        for (String from : fromList) {
            if (from == null) {
                continue;
            }
            var fromJob = find(from);
            resolveSection(from, fromJob);
            DocumentUtils.inherit(job, fromJob);
        }

        processing.remove(section);
        extended.add(section);
    }

    private static List<@Nullable String> resolveExtends(Map<String, Object> job) throws ProvisionalException {
        var raw = job.get(Keywords.EXTENDS);
        if (raw == null) {
            return List.of();
        }
        raw = DocumentUtils.flatten(raw);
        return SpecMapper.toStringList(raw);
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> find(String name) throws ProvisionalException {
        if (!Keywords.isJob(name)) {
            throw ProvisionalException.typeMismatch(
                    "Invalid extends target: '" + name + "', expected a job name but got " + Logs.json(name),
                    "job name", String.valueOf(Logs.json(name)), null);
        }
        var raw = doc.get(name);
        if (raw == null) {
            throw ProvisionalException.extendsJobNotFound(name);
        }
        if (!(raw instanceof Map<?, ?> job)) {
            throw ProvisionalException.expectedMap("job '" + name + "'", raw);
        }
        return (Map<String, Object>) job;
    }
}
