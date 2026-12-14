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
import org.febit.libci.engine.model.spec.IncludeSpec;

import static org.junit.jupiter.api.Assertions.*;

class ComponentResourceTest {

    private static final String ADDRESS = "gitlab.example.com/my-group/cicd-components/helm-deploy@1.0.0";
    private static final String TEMPLATE_FILE = "templates/helm-deploy/template.yml";

    @Test
    void parsesAddress() throws Exception {
        var uri = ComponentUri.parse(ADDRESS);

        assertEquals("gitlab.example.com", uri.fqdn());
        assertEquals("my-group/cicd-components", uri.project());
        assertEquals("helm-deploy", uri.name());
        assertEquals("1.0.0", uri.ref());
        assertNull(uri.file());
        assertEquals(TEMPLATE_FILE, uri.resolveFile());
        assertEquals(ADDRESS, uri.toString());
    }

    @Test
    void parsesAddressWithFile() throws Exception {
        var address = ADDRESS + ":ci/custom.yml";
        var uri = ComponentUri.parse(address);

        assertEquals("ci/custom.yml", uri.file());
        assertEquals("ci/custom.yml", uri.resolveFile());
        assertEquals(address, uri.toString());
    }

    @Test
    void normalizesDefaultFile() throws Exception {
        var uri = ComponentUri.parse(ADDRESS + ":" + TEMPLATE_FILE);

        assertNull(uri.file());
        assertEquals(ADDRESS, uri.toString());
    }

    @Test
    void constructorNormalizesDefaultFile() {
        var uri = new ComponentUri(
                "gitlab.example.com", "my-group/cicd-components", "helm-deploy", "1.0.0", TEMPLATE_FILE);

        assertNull(uri.file());
        assertEquals(ADDRESS, uri.toString());
    }

    @Test
    void withFileNormalizesDefault() throws Exception {
        var uri = ComponentUri.parse(ADDRESS + ":ci/custom.yml");

        var normalized = uri.withFile(TEMPLATE_FILE);

        assertEquals(ComponentUri.parse(ADDRESS), normalized);
        assertEquals(ADDRESS, normalized.toString());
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
            gitlab.example.com/my-group/cicd-components/helm-deploy@:ci/custom.yml
            gitlab.example.com/my-group/cicd-components/helm-deploy@1.0.0:
            gitlab.example.com/my-group/cicd-components/helm-deploy@1.0.0:ci/../custom.yml
            gitlab.example.com/my-group/cicd-components/helm-deploy@1.0.0:ci/./custom.yml
            gitlab.example.com/my-group/cicd-components/helm-deploy@1.0.0:ci/custom.yml/
            gitlab.example.com/my-group/cicd-components/helm-deploy@1.0.0:a:b
            ''
            """)
    void rejectsMalformedAddress(String address) {
        assertThrows(ProvisionalException.class, () -> ComponentUri.parse(address));
    }

    @Test
    void idIsUri() throws Exception {
        var uri = ComponentUri.parse(ADDRESS);
        var resource = ComponentResource.builder().uri(uri).build();

        assertEquals(uri, resource.id());
    }

    @Test
    void idTracksFile() throws Exception {
        var withFile = ComponentUri.parse(ADDRESS + ":ci/custom.yml");
        var resource = ComponentResource.from(IncludeSpec.component(withFile.toString()).build());

        assertNotEquals(ComponentUri.parse(ADDRESS), resource.id());
        assertEquals(withFile, resource.id());
    }

    @Test
    void fromWithValidInclude() throws Exception {
        var include = IncludeSpec.builder().component(ADDRESS).build();
        var resource = ComponentResource.from(include);

        assertEquals(ADDRESS, resource.uri().toString());
        assertEquals(TEMPLATE_FILE, resource.path());
        assertEquals(include, resource.include());
    }

    @Test
    void fromWithFile() throws Exception {
        var resource = ComponentResource.from(
                IncludeSpec.component(ADDRESS + ":ci/custom.yml").build());

        assertEquals("ci/custom.yml", resource.path());
        assertEquals(ComponentUri.parse(ADDRESS + ":ci/custom.yml"), resource.id());
    }

    @Test
    void fromWithNullComponent() {
        var include = IncludeSpec.builder().build();

        assertThrows(IllegalArgumentException.class, () -> ComponentResource.from(include));
    }

    @Test
    void withPath() throws Exception {
        var resource = ComponentResource.from(IncludeSpec.component(ADDRESS).build());

        var updated = resource.withPath("other.yml");

        assertEquals("other.yml", updated.path());
        assertNotEquals(resource.id(), updated.id());
        assertEquals(ComponentUri.parse(ADDRESS + ":other.yml"), updated.id());
    }

    @Test
    void withDefaultPathRestoresId() throws Exception {
        var resource = ComponentResource.from(
                IncludeSpec.component(ADDRESS + ":ci/custom.yml").build());

        var restored = resource.withPath(TEMPLATE_FILE);

        assertEquals(ComponentUri.parse(ADDRESS), restored.id());
    }
}
