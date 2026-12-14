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
package org.febit.libci.engine.test;

import org.febit.libci.engine.resource.TemplateResolver;

import lombok.RequiredArgsConstructor;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

@RequiredArgsConstructor(staticName = "of")
public class LibsTemplateResolver implements TemplateResolver {

    private static final String SUFFIX = ".yml";

    private final Path baseDir;

    @Override
    public Optional<Reader> tryOpen(String name) throws IOException {
        var path = baseDir.resolve(name + SUFFIX);
        if (!Files.isRegularFile(path)) {
            return Optional.empty();
        }
        return Optional.of(Files.newBufferedReader(path, StandardCharsets.UTF_8));
    }
}
