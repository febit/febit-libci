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

import java.io.IOException;
import java.io.Reader;
import java.util.Optional;
import java.util.stream.Stream;

public interface ResourceLoader {

    /**
     * An unsupported refer yields an empty stream; a misused refer is reported as an error.
     *
     * @param refer   the resource the pattern resolves against
     * @param pattern file pattern to resolve
     * @return the matching resources, or an empty stream if the refer is unsupported
     * @throws ProvisionalException if the refer cannot be used for expansion
     */
    Stream<Resource> expand(Resource refer, String pattern) throws ProvisionalException;

    /**
     * An unsupported resource yields an empty Optional; an invalid declaration is rejected.
     *
     * @param resource the resource to open
     * @return a reader, or an empty Optional if the resource is unsupported
     * @throws ProvisionalException if the declaration or content is invalid
     */
    Optional<Reader> tryOpen(Resource resource) throws IOException, ProvisionalException;
}
