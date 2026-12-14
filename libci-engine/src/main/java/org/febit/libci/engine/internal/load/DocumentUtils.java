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
package org.febit.libci.engine.internal.load;

import org.febit.libci.engine.exception.ProvisionalException;
import org.febit.libci.engine.model.spec.InheritPolicy;
import org.febit.libci.engine.util.SetUtils;

import lombok.experimental.UtilityClass;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.UnaryOperator;

@UtilityClass
public class DocumentUtils {

    public static final int FLAT_MAX_DEPTH = 16;

    public static <T> T copy(T source) {
        return copyDeep(source, new IdentityHashMap<>());
    }

    @SuppressWarnings("unchecked")
    private static <T> T copyDeep(T source, IdentityHashMap<Object, Object> processed) {
        var copied = processed.get(source);
        if (copied != null) {
            return (T) copied;
        }
        if (source instanceof List<?> list) {
            var dump = new ArrayList<Object>(list);
            processed.put(source, dump);
            dump.replaceAll(v -> copyDeep(v, processed));
            return (T) dump;
        }
        if (source instanceof Map<?, ?> map) {
            var dump = new LinkedHashMap<String, Object>((Map<String, ?>) map);
            processed.put(source, dump);
            dump.replaceAll((k, v) -> copyDeep(v, processed));
            return (T) dump;
        }
        return source;
    }

    public static <T> T flatten(T raw) throws ProvisionalException {
        T result = flattenDeep(raw, new IdentityHashMap<>());
        Objects.requireNonNull(result);
        return result;
    }

    @Nullable
    @SuppressWarnings({
            "unchecked",
    })
    private static <T> T flattenDeep(@Nullable T target, IdentityHashMap<Object, Object> processed)
            throws ProvisionalException {
        if (target == null) {
            return null;
        }

        var flat = processed.get(target);
        if (flat != null) {
            return (T) flat;
        }

        if (target instanceof Map<?, ?> map) {
            processed.put(target, target);
            var entries = (Map<Object, Object>) map;
            for (var entry : entries.entrySet()) {
                entry.setValue(flattenDeep(entry.getValue(), processed));
            }
            return target;
        }

        if (!(target instanceof List<?> list)) {
            return target;
        }

        var withoutNested = list.stream().noneMatch(
                List.class::isInstance
        );
        if (withoutNested) {
            processed.put(target, target);
            var items = (List<Object>) list;
            for (int i = 0; i < items.size(); i++) {
                items.set(i, flattenDeep(items.get(i), processed));
            }
            return target;
        }

        var copy = new ArrayList<>();
        collectFlatten(target, copy, processed, 0);
        return (T) copy;
    }

    private static void collectFlatten(
            @Nullable Object target,
            List<Object> sink,
            IdentityHashMap<Object, Object> processed,
            int depth
    ) throws ProvisionalException {
        if (depth > FLAT_MAX_DEPTH) {
            throw ProvisionalException.typeMismatch(
                    "List nesting is too deep; max depth: " + FLAT_MAX_DEPTH,
                    "depth <= " + FLAT_MAX_DEPTH, String.valueOf(depth), null);
        }
        if (!(target instanceof List<?> list)) {
            sink.add(flattenDeep(target, processed));
            return;
        }
        depth++;
        for (var item : list) {
            collectFlatten(item, sink, processed, depth);
        }
    }

    public static <T> T replace(T target, UnaryOperator<@Nullable Object> replacer) {
        return replaceDeep(target, replacer, new IdentityHashMap<>());
    }

    @SuppressWarnings("unchecked")
    private static <T> T replaceDeep(
            T target,
            UnaryOperator<Object> replacer,
            IdentityHashMap<Object, Object> processed
    ) {
        var p = processed.get(target);
        if (p != null) {
            return (T) p;
        }
        var replaced = (T) replacer.apply(target);
        processed.put(target, replaced);
        if (replaced instanceof List<?> list) {
            ((List<Object>) list).replaceAll(v -> replaceDeep(v, replacer, processed));
            return (T) list;
        }
        if (replaced instanceof Map<?, ?> map) {
            ((Map<Object, Object>) map).replaceAll((k, v) -> replaceDeep(v, replacer, processed));
            return (T) map;
        }
        return replaced;
    }

    public static void inherit(Map<String, Object> base, @Nullable Map<String, Object> from) {
        inheritDeep(base, from, SetUtils.newIdentity(), InheritPolicy.all());
    }

    public static void inherit(Map<String, Object> base, @Nullable Map<String, Object> from, InheritPolicy policy) {
        inheritDeep(base, from, SetUtils.newIdentity(), policy);
    }

    @SuppressWarnings("unchecked")
    private static void inheritDeep(
            Map<String, Object> base,
            @Nullable Map<String, Object> from,
            Set<Object> processed,
            InheritPolicy policy
    ) {
        if (policy.kind().isNone()) {
            return;
        }
        if (processed.contains(base)) {
            return;
        }
        processed.add(base);

        if (from == null) {
            return;
        }

        for (var entry : base.entrySet()) {
            if (!policy.isAllowed(entry.getKey())) {
                continue;
            }
            var source = from.get(entry.getKey());
            if (!(entry.getValue() instanceof Map<?, ?> rawValue)
                    || !(source instanceof Map<?, ?> rawSource)) {
                continue;
            }
            inheritDeep(
                    (Map<String, Object>) rawValue,
                    (Map<String, Object>) rawSource,
                    processed,
                    InheritPolicy.all()
            );
        }

        for (var entry : from.entrySet()) {
            if (!policy.isAllowed(entry.getKey())) {
                continue;
            }
            base.putIfAbsent(entry.getKey(), entry.getValue());
        }
    }
}
