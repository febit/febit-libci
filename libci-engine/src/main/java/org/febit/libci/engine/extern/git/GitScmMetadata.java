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
package org.febit.libci.engine.extern.git;

import lombok.extern.jackson.Jacksonized;
import org.jspecify.annotations.Nullable;

import java.io.Serializable;

@Jacksonized
@lombok.Builder(
        builderClassName = "Builder"
)
public record GitScmMetadata(
        @lombok.NonNull Repository repo,
        @lombok.NonNull Project project
) implements Serializable {

    static final String SCHEME_SSH = "ssh";
    static final String WEB_SCHEME = "https";

    private static class Defaults {
        static final Repository REPO = Repository.builder().build();
        static final Project PROJECT = Project.builder().build();
    }

    public static class Builder {
        public Builder() {
            repo(Defaults.REPO);
            project(Defaults.PROJECT);
        }
    }

    @Jacksonized
    @lombok.Builder(
            builderClassName = "Builder"
    )
    public record Repository(
            String url,
            String scheme,
            String serverHost,
            @Nullable String serverPort,
            String serverBaseUrl
    ) implements Serializable {

        @Nullable
        public String serverFqdn() {
            if (serverHost == null) {
                return null;
            }
            return serverPort == null ? serverHost : serverHost + ":" + serverPort;
        }

        @Nullable
        public String serverUrl() {
            var fqdn = serverFqdn();
            if (fqdn == null || scheme == null) {
                return null;
            }
            var webScheme = SCHEME_SSH.equalsIgnoreCase(scheme) ? WEB_SCHEME : scheme;
            return webScheme + "://" + fqdn;
        }
    }

    @Jacksonized
    @lombok.Builder(
            builderClassName = "Builder"
    )
    public record Project(
            String name,
            String namespace,
            String rootNamespace,
            String path,
            String pathSlug,
            String url
    ) implements Serializable {
    }
}
