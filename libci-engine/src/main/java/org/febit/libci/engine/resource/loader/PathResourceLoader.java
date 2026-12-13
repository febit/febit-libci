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
import org.febit.libci.engine.resource.PathResource;
import org.febit.libci.engine.resource.Resource;
import org.febit.libci.engine.resource.ResourceLoader;
import org.febit.libci.engine.resource.source.PathSource;
import org.febit.libci.engine.util.PathSpecUtils;
import org.febit.libci.engine.util.Resolution;

import java.io.Reader;
import java.util.stream.Stream;

public interface PathResourceLoader extends ResourceLoader {

    Resolution<PathSource> source(PathResource resource);

    @Override
    default Resolution<Stream<Resource>> expand(Resource refer, String pattern) {
        if (!(refer instanceof PathResource src)) {
            return Resolution.unsupported();
        }
        return switch (source(src)) {
            case Resolution.Unsupported<?> ignored -> Resolution.unsupported();
            case Resolution.Missing<?> ignored -> Resolution.of(Stream.empty());
            case Resolution.Ready<PathSource> ready -> expandFrom(src, ready.value(), pattern);
        };
    }

    @Override
    default Resolution<Reader> tryOpen(Resource resource) throws ProvisionalException {
        if (!(resource instanceof PathResource src)) {
            return Resolution.unsupported();
        }
        return switch (source(src)) {
            case Resolution.Unsupported<?> ignored -> Resolution.unsupported();
            case Resolution.Missing<?> ignored -> Resolution.missing();
            case Resolution.Ready<PathSource> ready -> openWith(src, ready.value());
        };
    }

    private Resolution<Stream<Resource>> expandFrom(
            PathResource src, PathSource source, String pattern
    ) {
        var normalizedPattern = PathSpecUtils.sibling(src.path(), pattern);
        if (normalizedPattern == null) {
            return Resolution.of(Stream.empty());
        }
        return Resolution.of(source.expand(normalizedPattern).map(src::withPath));
    }

    private Resolution<Reader> openWith(PathResource src, PathSource source)
            throws ProvisionalException {
        try {
            return source.tryOpen(src.path());
        } catch (ProvisionalException e) {
            throw e.track(src.id());
        }
    }
}
