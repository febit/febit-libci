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

import org.junit.jupiter.api.Test;
import org.tabletest.junit.TableTest;

import org.febit.libci.engine.exception.ProvisionalException;
import org.febit.libci.engine.model.IncludeSpec;

import static org.junit.jupiter.api.Assertions.*;

class ComponentResourceTest {

    private static final String ADDRESS = "gitlab.example.com/my-group/cicd-components/helm-deploy@1.0.0";

    @Test
    void parsesAddress() throws Exception {
        var uri = ComponentUri.parse(ADDRESS);

        assertEquals("gitlab.example.com", uri.fqdn());
        assertEquals("my-group/cicd-components", uri.project());
        assertEquals("helm-deploy", uri.name());
        assertEquals("1.0.0", uri.ref());
        assertEquals(ADDRESS, uri.toString());
    }

    @Test
    void parsesAddressWithoutGroup() throws Exception {
        var uri = ComponentUri.parse("gitlab.example.com/cicd-components/helm-deploy@1.0.0");

        assertEquals("cicd-components", uri.project());
    }

    @Test
    void parsesAddressWithPortInFqdn() throws Exception {
        var address = "gitlab.example.com:8443/my-group/cicd-components/helm-deploy@1.0.0";
        var uri = ComponentUri.parse(address);

        assertEquals("gitlab.example.com:8443", uri.fqdn());
        assertEquals("my-group/cicd-components", uri.project());
        assertEquals("helm-deploy", uri.name());
        assertEquals(address, uri.toString());
    }

    @Test
    void parsesLatestRef() throws Exception {
        var uri = ComponentUri.parse("gitlab.example.com/my-group/cicd-components/helm-deploy@~latest");

        assertEquals("~latest", uri.ref());
    }

    @TableTest("""
            address
            gitlab.example.com/cicd-components/helm-deploy
            gitlab.example.com//cicd-components/helm-deploy@1.0.0
            gitlab.example.com/my-group/../helm-deploy@1.0.0
            gitlab.example.com/my-group/cicd-components/helm-deploy@
            gitlab.example.com/my-group/cicd-components/helm-deploy@1.0@2.0
            ''
            """)
    void rejectsMalformedAddress(String address) {
        assertThrows(ProvisionalException.class, () -> ComponentUri.parse(address));
    }

    @Test
    void id() throws Exception {
        var resource = ComponentResource.builder()
                .uri(ComponentUri.parse(ADDRESS))
                .path("templates/helm-deploy/template.yml")
                .build();
        var impl = (ResourceId.GenericImpl) resource.id();

        assertEquals(ADDRESS, impl.key());
    }

    @Test
    void fromWithValidInclude() throws Exception {
        var include = IncludeSpec.builder().component(ADDRESS).build();
        var resource = ComponentResource.from(include);

        assertEquals(ADDRESS, resource.uri().toString());
        assertEquals("templates/helm-deploy/template.yml", resource.path());
        assertEquals(include, resource.include());
    }

    @Test
    void fromWithNullComponent() {
        var include = IncludeSpec.builder().build();

        assertThrows(IllegalArgumentException.class, () -> ComponentResource.from(include));
    }

    @Test
    void withPath() throws Exception {
        var resource = ComponentResource.from(IncludeSpec.builder().component(ADDRESS).build());

        assertEquals("other.yml", resource.withPath("other.yml").path());
    }
}
