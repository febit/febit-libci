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
package org.febit.libci.engine.resource;

import org.febit.libci.engine.exception.ProvisionalException;
import org.febit.libci.engine.model.IncludeSpec;

import lombok.With;
import org.jspecify.annotations.Nullable;

@lombok.Builder(
        builderClassName = "Builder",
        toBuilder = true
)
public record ComponentResource(
        @lombok.NonNull ComponentUri uri,
        @With @lombok.NonNull String path,
        @With @Nullable IncludeSpec include
) implements PathResource {

    private static final String TEMPLATE_PATH = "templates/%s/template.yml";

    private static final SourceId SOURCE_ID = SourceId.ofGeneric(IncludeSpec.Kind.COMPONENT);

    @Override
    public ResourceId id() {
        return ResourceId.ofGeneric(SOURCE_ID, uri.toString());
    }

    public static ComponentResource from(IncludeSpec include) throws ProvisionalException {
        var raw = include.component();
        if (raw == null) {
            throw new IllegalArgumentException("Invalid include: 'component' is required.");
        }
        var uri = ComponentUri.parse(raw);
        return ComponentResource.builder()
                .uri(uri)
                .path(TEMPLATE_PATH.formatted(uri.name()))
                .include(include)
                .build();
    }
}
