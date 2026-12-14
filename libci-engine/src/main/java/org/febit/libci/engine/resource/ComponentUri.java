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

import org.febit.libci.engine.exception.MalformedDeclarationException.Kind;
import org.febit.libci.engine.exception.ProvisionalException;

import lombok.With;
import org.jspecify.annotations.Nullable;

import java.util.Arrays;

/**
 * A component address of the form {@code <fqdn>/<project>/<name>@<ref>[:<file>]}.
 *
 * <p>{@code project} is the full project path, including its group segments.
 *
 * <p>{@code file} is a repository-relative YAML file; when absent, the component's default template is used.
 * An explicitly declared default is normalized to {@code null}.
 */
public record ComponentUri(
        String fqdn,
        String project,
        String name,
        String ref,
        @Nullable @With String file
) implements ResourceId {

    public static final String LATEST_REF = "~latest";

    private static final String TEMPLATE_FILE = "templates/%s/template.yml";

    public ComponentUri {
        if (defaultFile(name).equals(file)) {
            file = null;
        }
    }

    public static ComponentUri parse(String raw) throws ProvisionalException {
        var at = raw.indexOf('@');
        if (at <= 0 || at != raw.lastIndexOf('@') || at == raw.length() - 1) {
            throw invalid(raw);
        }
        var segments = raw.substring(0, at).split("/", -1);
        if (segments.length < 3) {
            throw invalid(raw);
        }
        rejectInvalidSegments(segments, raw);

        var tail = raw.substring(at + 1);
        var colon = tail.indexOf(':');
        var ref = colon < 0 ? tail : tail.substring(0, colon);
        var file = colon < 0 ? null : tail.substring(colon + 1);
        if (file != null && (ref.isEmpty() || file.isEmpty() || tail.indexOf(':', colon + 1) >= 0)) {
            throw invalid(raw);
        }
        if (file != null) {
            rejectInvalidSegments(file.split("/", -1), raw);
        }

        var project = String.join("/", Arrays.copyOfRange(segments, 1, segments.length - 1));
        return new ComponentUri(segments[0], project, segments[segments.length - 1], ref, file);
    }

    /**
     * @return the declared file, or the component's default template when none is declared
     */
    public String resolveFile() {
        return file == null ? defaultFile(name) : file;
    }

    private static String defaultFile(String name) {
        return TEMPLATE_FILE.formatted(name);
    }

    private static void rejectInvalidSegments(String[] segments, String raw)
            throws ProvisionalException {
        for (var segment : segments) {
            if (segment.isEmpty() || ".".equals(segment) || "..".equals(segment)) {
                throw invalid(raw);
            }
        }
    }

    private static ProvisionalException invalid(String raw) {
        return ProvisionalException.malformedDeclaration(
                "Invalid component address: " + raw, Kind.INCLUDE, null);
    }

    @Override
    public String toString() {
        var address = fqdn + "/" + project + "/" + name + "@" + ref;
        return file == null ? address : address + ":" + file;
    }
}
