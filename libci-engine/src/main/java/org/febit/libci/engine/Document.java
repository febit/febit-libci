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

import org.febit.lang.Lazy;

import org.febit.libci.engine.exception.ProvisionalException;
import org.febit.libci.engine.internal.assemble.JobInheritanceResolver;
import org.febit.libci.engine.internal.assemble.ReferenceResolver;
import org.febit.libci.engine.internal.load.DocumentUtils;
import org.febit.libci.engine.model.spec.IncludeSpec;
import org.febit.libci.engine.model.spec.Keywords;
import org.febit.libci.engine.resource.Resource;
import org.febit.libci.engine.util.SpecMapper;

import lombok.Getter;
import lombok.experimental.Accessors;

import java.io.Serializable;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@lombok.Builder(
        builderClassName = "Builder"
)
@Accessors(fluent = true)
public class Document implements Serializable {

    @Getter
    @lombok.NonNull
    private final Resource resource;

    @lombok.NonNull
    @lombok.Builder.Default
    private final LinkedHashMap<String, Object> raw = new LinkedHashMap<>();

    private final Set<Resource> inherited = new LinkedHashSet<>();
    private final Lazy<Map<String, Object>> inlined = Lazy.of(this::inline);

    public static Document ofEmpty(Resource resource) {
        return Document.builder()
                .resource(resource)
                .build();
    }

    public Map<String, Object> inlined() {
        return this.inlined.get();
    }

    private Map<String, Object> inline() {
        try {
            var copy = DocumentUtils.copy(this.raw);
            ReferenceResolver.resolve(copy);
            DocumentUtils.flatten(copy);
            JobInheritanceResolver.resolve(copy);
            return copy;
        } catch (ProvisionalException ex) {
            ex.track(this.resource.id());
            throw ex.seal();
        }
    }

    public void inherit(Document other) {
        this.inlined.reset();
        DocumentUtils.inherit(this.raw, other.raw);
        this.inherited.add(other.resource());
        this.inherited.addAll(other.inherited);
    }

    public List<IncludeSpec> evaluateIncludes() throws ProvisionalException {
        var includes = this.raw.get(Keywords.INCLUDE);
        if (includes == null) {
            return List.of();
        }
        var flatten = DocumentUtils.flatten(DocumentUtils.copy(includes));
        return SpecMapper.toBeanList(flatten, IncludeSpec.class);
    }

    public void clearIncludes() {
        this.raw.remove(Keywords.INCLUDE);
        this.inlined.reset();
    }

}
