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
package org.febit.libci.engine.resource.support;

import org.febit.libci.engine.exception.MalformedDeclarationException.Kind;
import org.febit.libci.engine.exception.ProvisionalException;
import org.febit.libci.engine.util.Immutables;
import org.febit.libci.engine.util.PathSpecUtils;
import org.febit.libci.engine.util.Resolution;

import java.io.Serializable;
import java.util.SortedMap;
import java.util.stream.Stream;

public record PathMapping<S>(
        SortedMap<String, S> table
) implements Serializable {

    public PathMapping {
        table = Immutables.of(table);
    }

    public static <S> PathMapping<S> of(SortedMap<String, S> mapping) {
        return new PathMapping<>(mapping);
    }

    public Stream<String> expand(String pattern) {
        return table.keySet().stream()
                .filter(path -> PathSpecUtils.antMatch(pattern, path));
    }

    public Resolution<S> map(String path) throws ProvisionalException {
        var normalized = PathSpecUtils.normalize(path);
        if (normalized == null) {
            throw ProvisionalException.malformedDeclaration(
                    "Invalid resource path: " + path, Kind.INCLUDE, path);
        }
        var stub = table.get(normalized);
        return stub == null ? Resolution.missing() : Resolution.of(stub);
    }
}
