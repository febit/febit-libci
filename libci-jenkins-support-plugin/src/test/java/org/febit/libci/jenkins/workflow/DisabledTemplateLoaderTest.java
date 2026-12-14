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

import org.junit.jupiter.api.Test;

import org.febit.libci.engine.exception.ProvisionalException;
import org.febit.libci.engine.resource.Resource;
import org.febit.libci.engine.resource.TemplateResource;
import org.febit.libci.engine.util.Resolution;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

class DisabledTemplateLoaderTest {

    @Test
    void reportsConfigForTemplateInclude() {
        var resource = TemplateResource.builder()
                .name("Bash.gitlab-ci.yml")
                .build();

        var ex = assertThrows(ProvisionalException.class,
                () -> DisabledTemplateLoader.INSTANCE.tryOpen(resource));

        assertTrue(ex.seal().getMessage().contains(DisabledTemplateLoader.FEATURE_FLAG + ": true"));
    }

    @Test
    void ignoresOtherResources() throws Exception {
        var resolution = DisabledTemplateLoader.INSTANCE.tryOpen(mock(Resource.class));

        assertInstanceOf(Resolution.Unsupported.class, resolution);
    }
}
