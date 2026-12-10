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
package org.febit.libci.engine.exception;

import org.febit.libci.engine.resource.ResourceId;

import org.jspecify.annotations.Nullable;

import java.util.List;
import java.util.Optional;

public final class TypeMismatchException extends SourceTrackedException {

    private final String expected;
    private final @Nullable String actual;
    private final @Nullable String path;

    public TypeMismatchException(
            String message,
            String expected,
            @Nullable String actual,
            @Nullable String path,
            List<ResourceId> sources
    ) {
        super(message, sources);
        this.expected = expected;
        this.actual = actual;
        this.path = path;
    }

    public String expected() {
        return expected;
    }

    public Optional<String> actual() {
        return Optional.ofNullable(actual);
    }

    public Optional<String> path() {
        return Optional.ofNullable(path);
    }
}
