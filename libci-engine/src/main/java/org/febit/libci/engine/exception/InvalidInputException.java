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

public final class InvalidInputException extends SourceTrackedException {

    public enum Constraint {
        REQUIRED,
        OPTION,
        REGEX,
        FORMAT
    }

    private final String input;
    private final Constraint constraint;
    private final @Nullable String expected;

    public InvalidInputException(
            String message,
            String input,
            Constraint constraint,
            @Nullable String expected,
            List<ResourceId> sources
    ) {
        super(message, sources);
        this.input = input;
        this.constraint = constraint;
        this.expected = expected;
    }

    public InvalidInputException(
            String message,
            Throwable cause,
            String input,
            Constraint constraint,
            @Nullable String expected,
            List<ResourceId> sources
    ) {
        super(message, cause, sources);
        this.input = input;
        this.constraint = constraint;
        this.expected = expected;
    }

    public String input() {
        return input;
    }

    public Constraint constraint() {
        return constraint;
    }

    public @Nullable String expected() {
        return expected;
    }
}
