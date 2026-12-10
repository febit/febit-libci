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

import java.util.List;
import java.util.Optional;

public abstract class SourceTrackedException extends LibciException {

    private final List<ResourceId> sources;

    protected SourceTrackedException(String message, List<ResourceId> sources) {
        super(message);
        this.sources = List.copyOf(sources);
    }

    protected SourceTrackedException(String message, Throwable cause, List<ResourceId> sources) {
        super(message, cause);
        this.sources = List.copyOf(sources);
    }

    public final Optional<ResourceId> primarySource() {
        return sources.stream().findFirst();
    }

    public final List<ResourceId> sources() {
        return sources;
    }
}
