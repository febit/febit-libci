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
package org.febit.libci.engine.resource.source;

import org.febit.libci.engine.exception.ProvisionalException;
import org.febit.libci.engine.resource.ResourceId;
import org.febit.libci.engine.resource.SourceId;
import org.febit.libci.engine.resource.support.PathMapping;
import org.febit.libci.engine.util.PathSpecUtils;
import org.febit.libci.engine.util.Resolution;

import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.TreeMap;
import java.util.stream.Stream;

public record FileSystemSource(
        SourceId id,
        Path baseDir,
        PathMapping<String> mapping
) implements PathSource {

    private static final int MAX_DEPTH = 100;

    public record Id(String path) implements SourceId {
    }

    public static FileSystemSource create(Path baseDir) throws IOException {
        baseDir = baseDir.toAbsolutePath().normalize();
        var id = new Id(baseDir.toString());

        var map = new TreeMap<String, String>();
        try (var files = Files.walk(baseDir, MAX_DEPTH)) {
            files.filter(path -> PathSpecUtils.isYamlFile(path.toString()))
                    .map(Path::toAbsolutePath)
                    .map(Path::normalize)
                    .map(baseDir::relativize)
                    .map(Path::toString)
                    .forEach(path -> {
                        var normalized = PathSpecUtils.normalize(path);
                        if (normalized != null) {
                            map.put(normalized, path);
                        }
                    });
        }
        return new FileSystemSource(
                id, baseDir,
                PathMapping.of(map)
        );
    }

    @Override
    public Stream<String> expand(String pattern) {
        return mapping.expand(pattern);
    }

    @Override
    public Resolution<Reader> tryOpen(String path) throws ProvisionalException {
        return switch (mapping.map(path)) {
            case Resolution.Unsupported<?> ignored -> Resolution.unsupported();
            case Resolution.Missing<?> ignored -> Resolution.missing();
            case Resolution.Ready<String> ready -> openMapped(path, ready.value());
        };
    }

    private Resolution<Reader> openMapped(String path, String mapped) throws ProvisionalException {
        var file = findFile(mapped);
        if (file == null) {
            return Resolution.missing();
        }
        try {
            return Resolution.of(open(file));
        } catch (IOException e) {
            throw ProvisionalException.resourceOpenFailed(e, ResourceId.ofGeneric(id(), path));
        }
    }

    private Reader open(Path path) throws IOException {
        return Files.newBufferedReader(path, StandardCharsets.UTF_8);
    }

    @Nullable
    private Path findFile(String path) {
        var normalized = PathSpecUtils.normalize(path);
        if (normalized == null) {
            return null;
        }

        var file = baseDir.resolve(normalized);
        return Files.isRegularFile(file) ? file : null;
    }
}
