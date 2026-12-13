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
import org.febit.libci.engine.util.Resolution;

import java.io.Reader;
import java.util.stream.Stream;

public interface ResourceLoader {

    /**
     * Expands a pattern against a refer. An unsupported refer yields
     * {@link Resolution.Unsupported}; a claimed refer with no matches yields
     * {@link Resolution.Ready} holding an empty stream.
     *
     * @param refer   the resource the pattern resolves against
     * @param pattern file pattern to resolve
     * @return the disposition, never null
     * @throws ProvisionalException if the refer cannot be used for expansion
     */
    Resolution<Stream<Resource>> expand(Resource refer, String pattern) throws ProvisionalException;

    /**
     * Opens a resource. An unsupported type yields {@link Resolution.Unsupported}; a claimed
     * type with no such resource yields {@link Resolution.Missing}.
     *
     * @param resource the resource to open
     * @return the disposition, never null
     * @throws ProvisionalException if the declaration or IO fails
     */
    Resolution<Reader> tryOpen(Resource resource) throws ProvisionalException;
}
