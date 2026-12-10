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
package org.febit.libci.engine;

import org.febit.libci.engine.exception.ProvisionalException;
import org.febit.libci.engine.internal.load.DocumentMerger;
import org.febit.libci.engine.internal.load.yaml.YamlUtils;
import org.febit.libci.engine.model.ExpandPhase;
import org.febit.libci.engine.model.IncludeSpec;
import org.febit.libci.engine.resource.ComponentResource;
import org.febit.libci.engine.resource.ProjectResource;
import org.febit.libci.engine.resource.RemoteResource;
import org.febit.libci.engine.resource.Resource;
import org.febit.libci.engine.resource.ResourceId;
import org.febit.libci.engine.resource.ResourceLoader;
import org.febit.libci.engine.resource.TemplateResource;
import org.febit.libci.engine.util.Immutables;
import org.febit.libci.engine.var.VarExpander;
import org.febit.libci.engine.var.VarSupplier;
import org.febit.libci.engine.var.VarsHeapImpl;

import lombok.Singular;
import lombok.experimental.UtilityClass;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

@Slf4j
@UtilityClass
public class DocumentLoader {

    @lombok.Builder(
            builderClassName = "Builder",
            builderMethodName = "loader",
            buildMethodName = "load"
    )
    private static Document load0(
            @lombok.NonNull Resource entry,
            @Nullable VarSupplier vars,
            @Singular(ignoreNullCollections = true)
            List<ResourceLoader> resourceLoaders,
            @Singular(ignoreNullCollections = true)
            Map<String, Object> inputs
    ) {
        if (vars == null) {
            vars = VarsHeapImpl.create();
        }

        var includeMerger = DocumentMerger.create(entry);
        var context = RootLoaderContext.builder()
                .entry(entry)
                .vars(vars)
                .inputs(inputs)
                .resourceLoaders(resourceLoaders)
                .documentMerger(includeMerger)
                .loadedEntries(new HashSet<>())
                .build();

        context.addLoaded(entry.id(), context.inputs());
        try {
            load(context);
        } catch (ProvisionalException ex) {
            ex.track(includeMerger.get().resource().id());
            throw ex.seal();
        }
        return includeMerger.get();
    }

    private static void load(LoaderContext context) throws ProvisionalException {
        log.debug("Loading document: {}", context.entry().id());

        var rawOpt = tryLoadYaml(context);
        if (rawOpt.isEmpty()) {
            return;
        }

        var doc = rawOpt.get();
        context.documentMerger().add(doc);

        var includes = doc.evaluateIncludes();
        var expander = VarExpander.of(context.vars(), ExpandPhase.PARSE);
        try {
            for (var include : includes) {
                var expanded = expander.expand(include);
                var iterator = resources(context, expanded).iterator();
                while (iterator.hasNext()) {
                    include(context, iterator.next(), expanded.inputs());
                }
            }
        } catch (ProvisionalException ex) {
            ex.track(doc.resource().id());
            throw ex;
        }
        doc.clearIncludes();
    }

    private static void include(LoaderContext parent, Resource entry, Map<String, Object> inputs) throws ProvisionalException {
        var resId = entry.id();
        if (parent.isLoaded(resId, inputs)) {
            log.debug("Resource already loaded, skipping: {}", resId);
            return;
        }
        parent.addLoaded(resId, inputs);

        var linker = DocumentMerger.create(entry);
        var nested = NestLoaderContext.builder()
                .parent(parent)
                .entry(entry)
                .inputs(inputs)
                .documentMerger(linker)
                .build();

        try {
            load(nested);
        } catch (ProvisionalException ex) {
            ex.track(linker.get().resource().id());
            throw ex;
        }

        if (linker.isPresent()) {
            var doc = linker.get();
            parent.documentMerger().add(doc);
        }
    }

    private static Stream<Resource> resources(LoaderContext context, IncludeSpec include) throws ProvisionalException {
        var kind = include.kind();
        return switch (kind) {
            case COMPONENT -> Stream.of(ComponentResource.from(include));
            case REMOTE -> Stream.of(RemoteResource.from(include));
            case TEMPLATE -> Stream.of(TemplateResource.from(include));
            case LOCAL -> {
                var pattern = include.local();
                Objects.requireNonNull(pattern, "Local include requires a file pattern: " + include);
                yield resources(context, context.entry(), pattern)
                        .map(res -> res.withInclude(include));
            }
            case PROJECT -> {
                var project = include.project();
                Objects.requireNonNull(project, "Project include requires a project name: " + include);
                var patterns = include.file();
                if (patterns == null || patterns.isEmpty()) {
                    yield Stream.empty();
                }
                var refer = ProjectResource.builder()
                        .include(include)
                        .project(project)
                        .ref(include.ref())
                        .path(".refer")
                        .build();
                var collected = new ArrayList<Resource>();
                for (var pattern : patterns) {
                    resources(context, refer, pattern).forEach(collected::add);
                }
                yield collected.stream();
            }
        };
    }

    private static Stream<Resource> resources(LoaderContext context, Resource refer, String pattern)
            throws ProvisionalException {
        switch (refer) {
            case TemplateResource r -> throw ProvisionalException.misusedRefer(r, "Template", context.entry().id());
            case RemoteResource r -> throw ProvisionalException.misusedRefer(r, "Remote", context.entry().id());
            case ComponentResource r -> throw ProvisionalException.misusedRefer(r, "Component", context.entry().id());
            default -> {
                // Only path-based resources support pattern expansion.
            }
        }
        return context.resourceLoaders().stream()
                .flatMap(loader -> loader.expand(refer, pattern));
    }

    private static Optional<Document> tryLoadYaml(
            LoaderContext context
    ) throws ProvisionalException {
        var entry = context.entry();
        Optional<Reader> readerOpt = Optional.empty();
        for (var loader : context.resourceLoaders()) {
            Optional<Reader> opened;
            try {
                opened = loader.tryOpen(entry);
            } catch (IOException e) {
                throw ProvisionalException.resourceOpenFailed(e, entry.id());
            }
            if (opened.isEmpty()) {
                continue;
            }
            if (readerOpt.isPresent()) {
                var loaderNames = context.resourceLoaders().stream()
                        .map(l -> l.getClass().getName())
                        .toList();
                throw ProvisionalException.ambiguousResource(
                        "Multiple resource loaders can open resource: " + entry,
                        entry.id(), loaderNames);
            }
            readerOpt = opened;
        }

        if (readerOpt.isEmpty()) {
            return Optional.empty();
        }

        var yamlLoader = YamlUtils.loader()
                .inputs(context.inputs())
                .vars(context.vars());

        try (var reader = readerOpt.get()) {
            var data = yamlLoader
                    .resource(entry)
                    .source(reader)
                    .load();
            var doc = Document.builder()
                    .resource(entry)
                    .raw(data)
                    .build();
            return Optional.of(doc);
        } catch (IOException e) {
            throw ProvisionalException.resourceLoadFailed(e, entry.id());
        }

    }

    private sealed interface LoaderContext permits RootLoaderContext, NestLoaderContext {

        VarSupplier vars();

        Resource entry();

        List<ResourceLoader> resourceLoaders();

        void addLoaded(ResourceId resourceId, Map<String, Object> inputs);

        boolean isLoaded(ResourceId resourceId, Map<String, Object> inputs);

        DocumentMerger documentMerger();

        Map<String, Object> inputs();
    }

    @lombok.Builder(
            builderClassName = "Builder"
    )
    private record RootLoaderContext(
            @lombok.NonNull VarSupplier vars,
            @lombok.NonNull Resource entry,
            @lombok.NonNull DocumentMerger documentMerger,
            @lombok.NonNull Map<String, Object> inputs,
            @lombok.NonNull Set<LoadedEntry> loadedEntries,
            @Singular List<ResourceLoader> resourceLoaders
    ) implements LoaderContext {

        public RootLoaderContext {
            inputs = Immutables.of(inputs);
            resourceLoaders = Immutables.of(resourceLoaders);
        }

        @Override
        public void addLoaded(ResourceId resourceId, Map<String, Object> inputs) {
            loadedEntries.add(new LoadedEntry(resourceId, inputs));
        }

        @Override
        public boolean isLoaded(ResourceId resourceId, Map<String, Object> inputs) {
            return loadedEntries.contains(new LoadedEntry(resourceId, inputs));
        }

        public record LoadedEntry(
                ResourceId resourceId,
                Map<String, Object> inputs
        ) {
        }
    }

    @lombok.Builder(
            builderClassName = "Builder"
    )
    private record NestLoaderContext(
            @lombok.NonNull DocumentLoader.LoaderContext parent,
            @lombok.NonNull Resource entry,
            @lombok.NonNull DocumentMerger documentMerger,
            @lombok.NonNull Map<String, Object> inputs
    ) implements LoaderContext {

        public NestLoaderContext {
            inputs = Immutables.of(inputs);
        }

        @Override
        public boolean isLoaded(ResourceId resourceId, Map<String, Object> inputs) {
            return parent.isLoaded(resourceId, inputs);
        }

        @Override
        public void addLoaded(ResourceId resourceId, Map<String, Object> inputs) {
            parent.addLoaded(resourceId, inputs);
        }

        @Override
        public VarSupplier vars() {
            return parent.vars();
        }

        @Override
        public List<ResourceLoader> resourceLoaders() {
            return parent.resourceLoaders();
        }
    }
}
