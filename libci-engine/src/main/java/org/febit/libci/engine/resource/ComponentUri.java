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

import java.util.Arrays;

/**
 * A component address of the form {@code <fqdn>/<project>/<name>@<ref>}.
 *
 * <p>{@code project} is the full project path, including its group segments.
 */
public record ComponentUri(
        String fqdn,
        String project,
        String name,
        String ref
) {

    public static final String LATEST_REF = "~latest";

    /**
     * @param raw component address declared in {@code include:component}
     * @return the parsed address
     * @throws ProvisionalException if the address is malformed
     */
    public static ComponentUri parse(String raw) throws ProvisionalException {
        var at = raw.indexOf('@');
        if (at <= 0 || at != raw.lastIndexOf('@') || at == raw.length() - 1) {
            throw invalid(raw);
        }
        var ref = raw.substring(at + 1);
        var path = raw.substring(0, at);
        var segments = path.split("/", -1);
        if (segments.length < 3) {
            throw invalid(raw);
        }
        for (var segment : segments) {
            if (segment.isEmpty() || ".".equals(segment) || "..".equals(segment)) {
                throw invalid(raw);
            }
        }
        var project = String.join("/", Arrays.copyOfRange(segments, 1, segments.length - 1));
        return new ComponentUri(segments[0], project, segments[segments.length - 1], ref);
    }

    private static ProvisionalException invalid(String raw) {
        return ProvisionalException.malformedDeclaration(
                "Invalid component address: " + raw, Kind.INCLUDE, null);
    }

    @Override
    public String toString() {
        return fqdn + "/" + project + "/" + name + "@" + ref;
    }
}
