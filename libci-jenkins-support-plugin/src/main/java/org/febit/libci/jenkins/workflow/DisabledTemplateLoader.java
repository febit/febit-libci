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
package org.febit.libci.jenkins.workflow;

import org.febit.libci.engine.exception.ProvisionalException;
import org.febit.libci.engine.resource.Resource;
import org.febit.libci.engine.resource.ResourceLoader;
import org.febit.libci.engine.resource.TemplateResource;
import org.febit.libci.engine.util.Resolution;

import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;

import java.io.Reader;
import java.util.stream.Stream;

@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
final class DisabledTemplateLoader implements ResourceLoader {

    static final String FEATURE_FLAG = "features.gitlabTemplates";

    private static final String MESSAGE_TEMPLATE = "Template include '%s' is disabled; set "
            + FEATURE_FLAG + ": true to enable bundled GitLab CI templates.";

    static final DisabledTemplateLoader INSTANCE = new DisabledTemplateLoader();

    @Override
    public Resolution<Stream<Resource>> expand(Resource refer, String pattern) {
        return Resolution.unsupported();
    }

    @Override
    public Resolution<Reader> tryOpen(Resource resource) throws ProvisionalException {
        if (!(resource instanceof TemplateResource template)) {
            return Resolution.unsupported();
        }
        var message = MESSAGE_TEMPLATE.formatted(template.name());
        throw ProvisionalException.unavailableResource(message, null, template.id()).track(template.id());
    }
}
