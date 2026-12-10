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

public final class MalformedDeclarationException extends SourceTrackedException {

    public enum Kind {
        PATTERN,
        FUNCTION,
        REGEX_FLAG,
        INCLUDE
    }

    private final Kind kind;
    private final @Nullable String detail;

    public MalformedDeclarationException(
            String message,
            Kind kind,
            @Nullable String detail,
            List<ResourceId> sources
    ) {
        super(message, sources);
        this.kind = kind;
        this.detail = detail;
    }

    public MalformedDeclarationException(
            String message,
            Throwable cause,
            Kind kind,
            @Nullable String detail,
            List<ResourceId> sources
    ) {
        super(message, cause, sources);
        this.kind = kind;
        this.detail = detail;
    }

    public Kind kind() {
        return kind;
    }

    public @Nullable String detail() {
        return detail;
    }
}
