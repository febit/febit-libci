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
package org.febit.libci.engine.internal.assemble;

import org.febit.libci.engine.exception.MissingReferenceException;
import org.febit.libci.engine.exception.ProvisionalException;
import org.febit.libci.engine.model.ReferenceSpec;
import org.febit.libci.engine.util.SetUtils;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@RequiredArgsConstructor(
        staticName = "create",
        access = AccessLevel.PRIVATE
)
public class ReferenceResolver {

    private final Map<String, Object> doc;
    private final Map<List<String>, @Nullable Object> cache = new HashMap<>();

    private final Set<Object> processed = SetUtils.newIdentity();
    private final Set<List<String>> processing = new HashSet<>();

    public static void resolve(Map<String, Object> target) throws ProvisionalException {
        create(target).resolve();
    }

    private void resolve() throws ProvisionalException {
        resolveValue(doc);
    }

    @Nullable
    @SuppressWarnings("unchecked")
    private Object resolveValue(@Nullable Object target) throws ProvisionalException {
        if (target == null) {
            return null;
        }
        if (target instanceof ReferenceSpec ref) {
            return lookup(ref);
        }
        if (this.processed.contains(target)) {
            return target;
        }
        this.processed.add(target);

        if (target instanceof List<?> list) {
            var items = (List<Object>) list;
            for (int i = 0; i < items.size(); i++) {
                items.set(i, resolveValue(items.get(i)));
            }
            return target;
        }

        if (target instanceof Map<?, ?> map) {
            for (var entry : ((Map<Object, Object>) map).entrySet()) {
                entry.setValue(resolveValue(entry.getValue()));
            }
            return target;
        }
        return target;
    }

    @Nullable
    private Object lookup(ReferenceSpec ref) throws ProvisionalException {
        var segments = ref.segments();
        if (this.cache.containsKey(segments)) {
            return this.cache.get(segments);
        }
        if (this.processing.contains(segments)) {
            throw ProvisionalException.cyclicRef(String.valueOf(ref), List.copyOf(segments));
        }
        this.processing.add(segments);

        Object found = this.doc;
        for (int i = 0, size = segments.size(); i < size; i++) {
            var segment = segments.get(i);
            if (found instanceof ReferenceSpec nest) {
                found = lookup(nest);
            }
            if (!(found instanceof Map<?, ?> map)) {
                throw ProvisionalException.missingReference(
                        "Cannot resolve reference segment '" + segment + "'"
                                + ", expected a map but got: " + (found == null ? "null" : found.getClass().getName())
                                + ", ref: " + ref,
                        segment, MissingReferenceException.Kind.SEGMENT);
            }
            found = map.get(segment);
            if (found == null && i < size - 1) {
                throw ProvisionalException.missingReference(
                        "Cannot resolve reference segment '" + segment + "'"
                                + ", segment not found in map, ref: " + ref,
                        segment, MissingReferenceException.Kind.SEGMENT);
            }
        }

        found = resolveValue(found);
        this.cache.put(segments, found);
        this.processing.remove(segments);
        return found;
    }
}
