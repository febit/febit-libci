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
package org.febit.libci.engine.resource.loader;

import org.febit.libci.engine.exception.MalformedDeclarationException.Kind;
import org.febit.libci.engine.exception.ProvisionalException;
import org.febit.libci.engine.resource.Resource;
import org.febit.libci.engine.resource.ResourceLoader;
import org.febit.libci.engine.resource.TemplateResolver;
import org.febit.libci.engine.resource.TemplateResource;
import org.febit.libci.engine.util.Resolution;

import lombok.RequiredArgsConstructor;

import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Template names are relative to the caller's template set, never URLs or absolute paths.
 */
@RequiredArgsConstructor
public final class TemplateResourceLoader implements ResourceLoader {

    private static final Pattern SCHEME = Pattern.compile("^[A-Za-z][A-Za-z0-9+.-]*:");

    private final TemplateResolver resolver;

    /**
     * Creates a loader backed by the given resolver.
     *
     * @param resolver the template source
     * @return a loader resolving names through the resolver
     */
    public static TemplateResourceLoader of(TemplateResolver resolver) {
        return new TemplateResourceLoader(Objects.requireNonNull(resolver, "resolver"));
    }

    /**
     * Creates a loader over an in-memory set of templates.
     *
     * @param templates name to content mapping, copied on creation
     * @return a loader serving the given templates
     */
    public static TemplateResourceLoader create(Map<String, String> templates) {
        var copy = Map.copyOf(Objects.requireNonNull(templates, "templates"));
        return of(name -> Optional.ofNullable(copy.get(name)).map(StringReader::new));
    }

    private static String requireValidName(TemplateResource template) throws ProvisionalException {
        var name = template.name();
        if (name.isBlank()) {
            throw invalidName(template, "blank");
        }
        if (name.indexOf('\0') >= 0) {
            throw invalidName(template, "NUL character");
        }
        if (name.indexOf('\\') >= 0) {
            throw invalidName(template, "backslash");
        }
        if (name.startsWith("/")) {
            throw invalidName(template, "absolute path");
        }
        if (SCHEME.matcher(name).find()) {
            throw invalidName(template, "URL scheme");
        }
        if (List.of(name.split("/")).contains("..")) {
            throw invalidName(template, "parent segment");
        }
        return name;
    }

    private static ProvisionalException invalidName(TemplateResource template, String reason) {
        return ProvisionalException.malformedDeclaration(
                "Invalid template name (" + reason + "): " + template.id(), Kind.INCLUDE, null);
    }

    @Override
    public Resolution<Stream<Resource>> expand(Resource refer, String pattern) {
        return Resolution.unsupported();
    }

    @Override
    public Resolution<Reader> tryOpen(Resource resource) throws ProvisionalException {
        if (!(resource instanceof TemplateResource template)) {
            return Resolution.unsupported();
        }
        var name = requireValidName(template);
        try {
            return resolver.tryOpen(name)
                    .map(Resolution::<Reader>of)
                    .orElseGet(Resolution::missing);
        } catch (IOException e) {
            throw ProvisionalException.resourceOpenFailed(e, template.id());
        }
    }
}
