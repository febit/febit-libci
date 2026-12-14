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
package org.febit.libci.gitlab;

import org.febit.libci.engine.resource.TemplateResolver;

import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

/**
 * Resolves GitLab CI templates bundled as classpath resources of this module.
 *
 * <p>Template names are expected to be validated by
 * {@link org.febit.libci.engine.resource.loader.TemplateResourceLoader}.
 */
public final class EmbeddedGitlabTemplates implements TemplateResolver {

    // Keep in sync with RESOURCE_PATH in FetchGitlabTemplates.
    private static final String PREFIX = "org/febit/libci/gitlab/ci/templates/";

    @Override
    public Optional<Reader> tryOpen(String name) {
        var resource = EmbeddedGitlabTemplates.class.getClassLoader().getResourceAsStream(PREFIX + name);
        if (resource == null) {
            return Optional.empty();
        }
        return Optional.of(new InputStreamReader(resource, StandardCharsets.UTF_8));
    }
}
