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
package org.febit.libci.engine.var;

import org.febit.libci.engine.dotenv.DotenvEntry;
import org.febit.libci.engine.model.VariablesSpec;
import org.febit.libci.engine.model.variable.Variable;
import org.febit.libci.engine.util.SpecMapper;

import org.jspecify.annotations.Nullable;

import java.io.Serial;
import java.io.Serializable;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.febit.libci.engine.util.Defaults.nvl;

@SuppressWarnings({
        "UnusedReturnValue"
})
public interface VarsHeap<H extends VarsHeap<H>> extends VarSupplier {

    @FunctionalInterface
    interface Filter extends Serializable {

        boolean filter(Entry entry);
    }

    interface OriginView<H extends VarsHeap<H>> extends Serializable {

        H heap();

        VarOrigin origin();

        VarMeta meta();

        /**
         * Returns a view carrying {@code meta}; the current view is unchanged.
         */
        default OriginView<H> meta(VarMeta meta) {
            return new OriginViewImpl<>(heap(), origin(), meta);
        }

        default OriginView<H> set(@Nullable VariablesSpec<?> vars) {
            heap().set(origin(), vars, meta());
            return this;
        }

        default OriginView<H> direct(String name, @Nullable String value) {
            heap().set(origin(), name, null, value, meta());
            return this;
        }

        default OriginView<H> direct(String name, @Nullable Boolean value) {
            direct(name, value == null ? null : value.toString());
            return this;
        }

        default OriginView<H> directMulti(@Nullable Map<String, String> vars) {
            if (vars != null) {
                vars.forEach(this::direct);
            }
            return this;
        }

        default OriginView<H> pattern(String name, @Nullable String pattern) {
            heap().set(origin(), name, pattern, heap().expand(pattern), meta());
            return this;
        }

        default OriginView<H> patternMulti(@Nullable Map<String, String> vars) {
            if (vars != null) {
                vars.forEach(this::pattern);
            }
            return this;
        }
    }

    int size();

    /**
     * Returns the entry named {@code name}, or {@code null} if absent.
     */
    @Nullable
    default Entry find(String name) {
        for (var entry : entries()) {
            if (entry.name().equals(name)) {
                return entry;
            }
        }
        return null;
    }

    /**
     * Returns a read-only view for interpolation and rule evaluation, in which file
     * typed and internal variables read as absent; a negative rule like
     * {@code $VAR != "x"} therefore still matches.
     *
     * <p>Filtering is opt-in: {@link #get(String)} and {@link #expand(String)} keep
     * reading raw values, so that a consumer decides where the markers apply.
     * Masked variables stay resolvable, masking only affects how values are
     * displayed.
     */
    default VarSupplier expandableView() {
        return name -> {
            var entry = find(name);
            if (entry == null
                    || entry.meta().file()
                    || entry.isInternal()) {
                return null;
            }
            return entry.expanded();
        };
    }

    /**
     * Set a variable in the heap; the variable is direct when {@code pattern} is null.
     *
     * <p>{@code meta} is stored as given; an overriding definition replaces the
     * previous markers as a whole.
     *
     * @throws IllegalStateException if the heap is sealed
     */
    H set(
            VarOrigin origin,
            String name,
            @Nullable String pattern,
            @Nullable String expanded,
            VarMeta meta
    );

    default H set(VarOrigin origin, String name, @Nullable String pattern, @Nullable String expanded) {
        return set(origin, name, pattern, expanded, VarMeta.NONE);
    }

    default H set(IDefined defined, @Nullable String pattern, @Nullable String expanded) {
        return set(defined.origin(), defined.name(), pattern, expanded, defined.meta());
    }

    H snapshot();

    Collection<Entry> entries();

    OriginView<H> withOrigin(VarOrigin origin);

    /**
     * Seals the heap; later modifications throw {@link IllegalStateException}.
     */
    H seal();

    boolean sealed();

    @SuppressWarnings("unchecked")
    default H me() {
        return (H) this;
    }

    /** Set a variable, with the markers of its own definition. */
    default H set(VarOrigin origin, String name, Variable variable) {
        return set(origin, name, variable, VarMeta.NONE);
    }

    /**
     * Set a variable; the markers of {@code variable} are kept, {@code meta} only
     * fills the ones it does not define.
     *
     * <p>A file typed variable is always stored verbatim.
     */
    default H set(VarOrigin origin, String name, Variable variable, VarMeta meta) {
        var merged = variable.meta().merge(meta);
        return Boolean.FALSE.equals(variable.expand()) || merged.file()
                ? direct(origin, name, variable.value(), merged)
                : pattern(origin, name, variable.value(), merged);
    }

    default H set(IDefined defined, Variable variable) {
        return set(defined.origin(), defined.name(), variable, defined.meta());
    }

    default H set(VarOrigin origin, @Nullable VariablesSpec<?> vars) {
        return set(origin, vars, VarMeta.NONE);
    }

    default H set(VarOrigin origin, @Nullable VariablesSpec<?> vars, VarMeta meta) {
        if (vars == null) {
            return me();
        }
        vars.forEach((k, v) -> set(origin, k, v, meta));
        return me();
    }

    /**
     * Set variables as direct (non-expand).
     */
    default H setAsDirect(VarOrigin origin, @Nullable VariablesSpec<?> vars) {
        if (vars == null) {
            return me();
        }
        vars.forEach((k, v) -> direct(origin, k, v.value(), v.meta()));
        return me();
    }

    default H direct(VarOrigin origin, String name, @Nullable String value) {
        return set(origin, name, null, value);
    }

    default H direct(VarOrigin origin, String name, @Nullable String value, VarMeta meta) {
        return set(origin, name, null, value, meta);
    }

    default H direct(IDefined defined, @Nullable String value) {
        return set(defined.origin(), defined.name(), null, value, defined.meta());
    }

    default void setNull(IDefined defined) {
        direct(defined, "");
    }

    default H pattern(VarOrigin origin, String name, @Nullable String pattern) {
        return set(origin, name, pattern, expand(pattern));
    }

    default H pattern(VarOrigin origin, String name, @Nullable String pattern, VarMeta meta) {
        return set(origin, name, pattern, expand(pattern), meta);
    }

    default H pattern(IDefined defined, @Nullable String pattern) {
        return set(defined.origin(), defined.name(), pattern, expand(pattern), defined.meta());
    }

    /**
     * Copy a variable, markers included.
     */
    default H imports(Entry entry) {
        var meta = entry.meta();
        var pattern = entry.pattern();
        if (pattern == null) {
            return direct(entry.origin(), entry.name(), entry.expanded(), meta);
        }
        return pattern(entry.origin(), entry.name(), pattern, meta);
    }

    default H imports(VarsHeap<?> from) {
        from.entries().forEach(this::imports);
        return me();
    }

    default H imports(VarsHeap<?> from, Filter filter) {
        from.entries().stream()
                .filter(filter::filter)
                .forEach(this::imports);
        return me();
    }

    default H importsDotenv(List<DotenvEntry> dotenv) {
        dotenv.forEach(e ->
                direct(VarOrigin.JOB_REPORT_DOTENV, e.key(), e.value())
        );
        return me();
    }

    default void exportExpanded(Map<String, String> target) {
        entries().forEach(e -> target.put(e.name(), e.expanded()));
    }

    default Map<String, String> exportExpanded() {
        var map = LinkedHashMap.<String, String>newLinkedHashMap(entries().size());
        exportExpanded(map);
        return map;
    }

    default String jsonify(boolean pretty) {
        return SpecMapper.jsonify(exportExpanded(), pretty);
    }

    record OriginViewImpl<H extends VarsHeap<H>>(
            H heap,
            VarOrigin origin,
            VarMeta meta
    ) implements OriginView<H> {

        public OriginViewImpl(H heap, VarOrigin origin) {
            this(heap, origin, VarMeta.NONE);
        }
    }

    @lombok.Builder(
            builderClassName = "Builder"
    )
    record Entry(
            @lombok.NonNull VarOrigin origin,
            @lombok.NonNull String name,
            @Nullable String pattern,
            String expanded,
            VarMeta meta
    ) implements Serializable {

        @Serial
        private static final long serialVersionUID = 1L;

        public Entry {
            meta = nvl(meta, VarMeta.NONE);
            expanded = nvl(expanded, "");
        }

        public boolean isInternal() {
            return meta.isInternal(name);
        }

        public boolean isRuntimeEnv() {
            return origin == VarOrigin.RUNTIME_ENV;
        }

        public boolean isNotPipelineDefined() {
            return origin != VarOrigin.DEFINED_WORKFLOW
                    && origin != VarOrigin.DEFINED_DOCUMENT;
        }
    }
}
