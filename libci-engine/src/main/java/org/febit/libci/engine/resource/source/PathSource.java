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
import org.febit.libci.engine.resource.GenericPathResource;
import org.febit.libci.engine.resource.SourceId;
import org.febit.libci.engine.util.Resolution;

import java.io.Reader;
import java.util.stream.Stream;

public interface PathSource {

    SourceId id();

    Stream<String> expand(String pattern);

    Resolution<Reader> tryOpen(String path) throws ProvisionalException;

    default GenericPathResource resource(String path) {
        return new GenericPathResource(this, path, null);
    }
}
