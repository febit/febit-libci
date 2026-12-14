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
import org.febit.libci.engine.model.spec.IncludeSpec;
import org.febit.libci.engine.model.var.ExpandPhase;
import org.febit.libci.engine.resource.ComponentResource;
import org.febit.libci.engine.resource.ProjectResource;
import org.febit.libci.engine.resource.RemoteResource;
import org.febit.libci.engine.resource.Resource;
import org.febit.libci.engine.resource.ResourceId;
import org.febit.libci.engine.resource.ResourceLoader;
import org.febit.libci.engine.resource.TemplateResource;
import org.febit.libci.engine.resource.loader.GenericPathResourceLoader;
import org.febit.libci.engine.resource.loader.MisusedReferRejectingResourceLoader;
import org.febit.libci.engine.util.Immutables;
import org.febit.libci.engine.util.Resolution;
import org.febit.libci.engine.var.VarExpander;
import org.febit.libci.engine.var.VarSupplier;
import org.febit.libci.engine.var.VarsHeapImpl;

import lombok.Singular;
import lombok.experimental.UtilityClass;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.io.Reader;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;

@Slf4j
@UtilityClass
public class DocumentLoader {

    @FunctionalInterface
    private interface ResourceConsumer {
        void accept(Resource resource) throws ProvisionalException;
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
            builderClassName = "Builder",
            builderMethodName = "loader",
            buildMethodName = "load"
    )
    private static Document load0(
            @lombok.NonNull Resource entry,
            @Nullable VarSupplier vars,
            @Nullable Boolean withDefaultResourceLoaders,
            @Singular(ignoreNullCollections = true)
            List<ResourceLoader> resourceLoaders,
            @Singular(ignoreNullCollections = true)
            Map<String, Object> inputs
    ) {
        if (vars == null) {
            vars = VarsHeapImpl.create();
        }
        if (withDefaultResourceLoaders == null) {
            withDefaultResourceLoaders = true;
        }

        var includeMerger = DocumentMerger.create(entry);
        var builder = RootLoaderContext.builder()
                .entry(entry)
                .vars(vars)
                .inputs(inputs)
                .documentMerger(includeMerger)
                .loadedEntries(new HashSet<>());

        if (withDefaultResourceLoaders) {
            if (resourceLoaders.stream().noneMatch(MisusedReferRejectingResourceLoader.class::isInstance)) {
                builder.resourceLoader(MisusedReferRejectingResourceLoader.get());
            }
            if (resourceLoaders.stream().noneMatch(GenericPathResourceLoader.class::isInstance)) {
                builder.resourceLoader(GenericPathResourceLoader.get());
            }
        }

        builder.resourceLoaders(resourceLoaders);

        var context = builder.build();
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

        var doc = loadYaml(context);
        context.documentMerger().add(doc);

        var includes = doc.evaluateIncludes();
        var expander = VarExpander.of(context.vars(), ExpandPhase.PARSE);
        try {
            for (var include : includes) {
                var expanded = expander.expand(include);
                resources(context, expanded, res -> include(context, res, expanded.inputs()));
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

        var nestedMerger = DocumentMerger.create(entry);
        var nested = NestLoaderContext.builder()
                .parent(parent)
                .entry(entry)
                .inputs(inputs)
                .documentMerger(nestedMerger)
                .build();

        try {
            load(nested);
        } catch (ProvisionalException ex) {
            ex.track(nestedMerger.get().resource().id());
            throw ex;
        }

        parent.documentMerger().add(nestedMerger.get());
    }

    private static void resources(
            LoaderContext context, IncludeSpec include, ResourceConsumer consumer
    ) throws ProvisionalException {
        switch (include.kind()) {
            case COMPONENT -> consumer.accept(ComponentResource.from(include));
            case REMOTE -> consumer.accept(RemoteResource.from(include));
            case TEMPLATE -> consumer.accept(TemplateResource.from(include));
            case LOCAL -> loadLocalResources(context, include, consumer);
            case PROJECT -> loadProjectResources(context, include, consumer);
        }
    }

    private static void loadLocalResources(
            LoaderContext context, IncludeSpec include, ResourceConsumer consumer
    ) throws ProvisionalException {
        var pattern = include.local();
        Objects.requireNonNull(pattern, "Local include requires a file pattern: " + include);
        resources(context, context.entry(), pattern,
                res -> consumer.accept(res.withInclude(include)));
    }

    private static void loadProjectResources(
            LoaderContext context, IncludeSpec include, ResourceConsumer consumer
    ) throws ProvisionalException {
        var project = include.project();
        Objects.requireNonNull(project, "Project include requires a project name: " + include);
        var patterns = include.file();
        if (patterns == null || patterns.isEmpty()) {
            return;
        }
        var refer = ProjectResource.builder()
                .include(include)
                .project(project)
                .ref(include.ref())
                .path(".refer")
                .build();
        for (var pattern : patterns) {
            resources(context, refer, pattern, consumer);
        }
    }

    private static void resources(
            LoaderContext context, Resource refer, String pattern, ResourceConsumer consumer
    ) throws ProvisionalException {
        Resolution<Stream<Resource>> chosen = Resolution.unsupported();
        for (var loader : context.resourceLoaders()) {
            Resolution<Stream<Resource>> resolution;
            try {
                resolution = loader.expand(refer, pattern);
            } catch (ProvisionalException ex) {
                ex.track(context.entry().id());
                throw ex;
            }
            chosen = switch (resolution) {
                case Resolution.Ready<Stream<Resource>> ready -> {
                    if (chosen instanceof Resolution.Ready<Stream<Resource>>) {
                        throw ambiguousResource(context, refer.id(), "expand");
                    }
                    yield ready;
                }
                case Resolution.Missing<?> ignored -> chosen;
                case Resolution.Unsupported<?> ignored -> chosen;
            };
        }
        if (!(chosen instanceof Resolution.Ready<Stream<Resource>>(var stream))) {
            throw ProvisionalException.unavailableResource(
                    "No resource loader supports pattern expansion: " + refer.id(), null, refer.id())
                    .track(context.entry().id());
        }
        var iter = stream.iterator();
        while (iter.hasNext()) {
            consumer.accept(iter.next());
        }
    }

    private static Document loadYaml(LoaderContext context) throws ProvisionalException {
        var entry = context.entry();
        try (var reader = openReader(context)) {
            var data = YamlUtils.loader()
                    .inputs(context.inputs())
                    .vars(context.vars())
                    .resource(entry)
                    .source(reader)
                    .load();
            return Document.builder()
                    .resource(entry)
                    .raw(data)
                    .build();
        } catch (IOException e) {
            throw ProvisionalException.resourceLoadFailed(e, entry.id());
        }
    }

    private static Reader openReader(LoaderContext context) throws ProvisionalException {
        var entry = context.entry();
        Resolution<Reader> chosen = Resolution.unsupported();
        for (var loader : context.resourceLoaders()) {
            Resolution<Reader> resolution;
            try {
                resolution = loader.tryOpen(entry);
            } catch (ProvisionalException e) {
                if (chosen instanceof Resolution.Ready<Reader>(var reader)) {
                    closeReader(reader);
                }
                throw e;
            }
            chosen = switch (resolution) {
                case Resolution.Ready<Reader> ready -> {
                    if (chosen instanceof Resolution.Ready<Reader> previous) {
                        throw rejectAmbiguous(context, previous.value(), ready.value());
                    }
                    yield ready;
                }
                case Resolution.Missing<?> ignored ->
                        chosen instanceof Resolution.Unsupported<?> ? Resolution.missing() : chosen;
                case Resolution.Unsupported<?> ignored -> chosen;
            };
        }
        return switch (chosen) {
            case Resolution.Ready<Reader> ready -> ready.value();
            case Resolution.Missing<?> ignored -> throw ProvisionalException.unavailableResource(
                    "Resource not found: " + entry, null, entry.id())
                    .track(entry.id());
            case Resolution.Unsupported<?> ignored -> throw ProvisionalException.unavailableResource(
                    "No resource loader supports resource: " + entry, null, entry.id())
                    .track(entry.id());
        };
    }

    private static ProvisionalException rejectAmbiguous(
            LoaderContext context, Reader first, Reader second
    ) {
        closeReader(first);
        closeReader(second);
        return ambiguousResource(context, context.entry().id(), "open");
    }

    private static ProvisionalException ambiguousResource(
            LoaderContext context, ResourceId resourceId, String action
    ) {
        var loaderNames = context.resourceLoaders().stream()
                .map(loader -> loader.getClass().getName())
                .toList();
        return ProvisionalException.ambiguousResource(
                "Multiple resource loaders can " + action + " resource: " + resourceId,
                resourceId, loaderNames);
    }

    private static void closeReader(Reader reader) {
        try {
            reader.close();
        } catch (IOException e) {
            log.warn("Failed to close an unconsumed reader", e);
        }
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
        public VarSupplier vars() {
            return parent.vars();
        }

        @Override
        public List<ResourceLoader> resourceLoaders() {
            return parent.resourceLoaders();
        }

        @Override
        public void addLoaded(ResourceId resourceId, Map<String, Object> inputs) {
            parent.addLoaded(resourceId, inputs);
        }

        @Override
        public boolean isLoaded(ResourceId resourceId, Map<String, Object> inputs) {
            return parent.isLoaded(resourceId, inputs);
        }
    }
}
