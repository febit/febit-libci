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

import org.febit.libci.engine.resource.Resource;
import org.febit.libci.engine.resource.ResourceId;

import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

public final class ProvisionalException extends Exception {

    private final List<ResourceId> sourceChain = new ArrayList<>();
    private final Function<List<ResourceId>, LibciException> sealer;

    public ProvisionalException(
            String message,
            Function<List<ResourceId>, LibciException> sealer
    ) {
        super(message);
        this.sealer = sealer;
    }

    public ProvisionalException(
            String message,
            Throwable cause,
            Function<List<ResourceId>, LibciException> sealer
    ) {
        super(message, cause);
        this.sealer = sealer;
    }

    public static ProvisionalException typeMismatch(
            String message, String expected, @Nullable String actual, @Nullable String path
    ) {
        return new ProvisionalException(message,
                sources -> new TypeMismatchException(message, expected, actual, path, sources));
    }

    public static ProvisionalException expectedMap(String subject, Object actual) {
        return typeMismatch("Expected " + subject + " to be a map; got " + actual.getClass(),
                "map", actual.getClass().getName(), subject);
    }

    public static ProvisionalException missingReference(
            String message, String ref, MissingReferenceException.Kind kind
    ) {
        return new ProvisionalException(message,
                sources -> new MissingReferenceException(message, ref, kind, sources));
    }

    public static ProvisionalException extendsJobNotFound(String job) {
        return missingReference("Job '" + job + "' referenced by 'extends' not found.",
                job, MissingReferenceException.Kind.JOB);
    }

    public static ProvisionalException undefinedStage(String job, String stage) {
        return missingReference("Job '" + job + "' references undefined stage: " + stage,
                stage, MissingReferenceException.Kind.STAGE);
    }

    public static ProvisionalException cyclicReference(String message, List<String> chain) {
        return new ProvisionalException(message,
                sources -> new CyclicReferenceException(message, chain, sources));
    }

    public static ProvisionalException cyclicExtends(String job) {
        return cyclicReference("Circular 'extends' reference detected for job: " + job, List.of(job));
    }

    public static ProvisionalException cyclicRef(String ref, List<String> chain) {
        return cyclicReference("Circular reference detected: " + ref, chain);
    }

    public static ProvisionalException unavailableResource(
            String message, @Nullable Throwable cause, ResourceId resource
    ) {
        return cause == null
                ? new ProvisionalException(message,
                sources -> new UnavailableResourceException(message, resource, sources))
                : new ProvisionalException(message, cause,
                sources -> new UnavailableResourceException(message, cause, resource, sources));
    }

    public static ProvisionalException resourceOpenFailed(Throwable cause, ResourceId resource) {
        return unavailableResource("Failed to open resource: " + resource, cause, resource)
                .track(resource);
    }

    public static ProvisionalException resourceLoadFailed(Throwable cause, ResourceId resource) {
        return unavailableResource("Failed to load resource: " + resource, cause, resource)
                .track(resource);
    }

    public static ProvisionalException ambiguousResource(
            String message, ResourceId resource, List<String> loaders
    ) {
        return new ProvisionalException(message,
                sources -> new AmbiguousResourceException(message, resource, loaders, sources))
                .track(resource);
    }

    public static ProvisionalException integrityMismatch(
            ResourceId resource, String expected, String actual
    ) {
        var message = "Integrity mismatch for resource: " + resource
                + "; expected " + expected + " but got " + actual;
        return new ProvisionalException(message,
                sources -> new IntegrityMismatchException(message, resource, expected, actual, sources))
                .track(resource);
    }

    public static ProvisionalException misusedRefer(
            Resource resource, String type, ResourceId contextId
    ) {
        var message = type + " resource cannot be used as a reference: " + resource;
        return new ProvisionalException(message,
                sources -> new MisusedResourceException(
                        message, resource.id(), type, MisusedResourceException.Usage.REFER, sources))
                .track(contextId);
    }

    public static ProvisionalException malformedDeclaration(
            String message, MalformedDeclarationException.Kind kind, @Nullable String detail
    ) {
        return new ProvisionalException(message,
                sources -> new MalformedDeclarationException(message, kind, detail, sources));
    }

    public static ProvisionalException malformedDeclaration(
            String message, @Nullable Throwable cause,
            MalformedDeclarationException.Kind kind, @Nullable String detail
    ) {
        return cause == null
                ? malformedDeclaration(message, kind, detail)
                : new ProvisionalException(message, cause,
                sources -> new MalformedDeclarationException(message, cause, kind, detail, sources));
    }

    public ProvisionalException track(ResourceId id) {
        if (!sourceChain.isEmpty()
                && sourceChain.getLast().equals(id)
        ) {
            return this;
        }
        sourceChain.add(id);
        return this;
    }

    public LibciException seal() {
        return sealer.apply(List.copyOf(sourceChain));
    }
}
