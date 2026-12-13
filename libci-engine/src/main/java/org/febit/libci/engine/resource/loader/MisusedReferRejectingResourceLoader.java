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
package org.febit.libci.engine.resource.loader;

import org.febit.libci.engine.exception.ProvisionalException;
import org.febit.libci.engine.resource.ComponentResource;
import org.febit.libci.engine.resource.RemoteResource;
import org.febit.libci.engine.resource.Resource;
import org.febit.libci.engine.resource.ResourceLoader;
import org.febit.libci.engine.resource.TemplateResource;

import lombok.RequiredArgsConstructor;

import java.io.Reader;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Rejects {@link TemplateResource}, {@link RemoteResource} and {@link ComponentResource} used as
 * a refer with {@code MisusedResourceException} instead of an empty stream.
 */
@RequiredArgsConstructor
public final class MisusedReferRejectingResourceLoader implements ResourceLoader {

    private static final MisusedReferRejectingResourceLoader INSTANCE = new MisusedReferRejectingResourceLoader();

    public static MisusedReferRejectingResourceLoader get() {
        return INSTANCE;
    }

    @Override
    public Stream<Resource> expand(Resource refer, String pattern) throws ProvisionalException {
        return switch (refer) {
            case TemplateResource r -> throw ProvisionalException.misusedRefer(r, "Template", r.id());
            case RemoteResource r -> throw ProvisionalException.misusedRefer(r, "Remote", r.id());
            case ComponentResource r -> throw ProvisionalException.misusedRefer(r, "Component", r.id());
            default -> Stream.empty();
        };
    }

    @Override
    public Optional<Reader> tryOpen(Resource resource) {
        return Optional.empty();
    }
}
