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
package org.febit.libci.engine.extern.jgit;

import org.junit.jupiter.api.Test;

import org.febit.libci.engine.exception.MalformedDeclarationException;
import org.febit.libci.engine.model.IncludeSpec;
import org.febit.libci.engine.resource.ComponentResource;
import org.febit.libci.engine.resource.ProjectResource;
import org.febit.libci.engine.test.jgit.JgitTestSshServer;
import org.febit.libci.engine.test.jgit.JgitTestUtils;
import org.febit.libci.engine.util.Resolution;

import java.io.Reader;
import java.io.StringWriter;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

class JgitRepositoryResourceLoaderTest {

    @Test
    void rejectsLatestRefWhenFetching() throws Exception {
        var resource = ComponentResource.from(
                IncludeSpec.component(
                        "gitlab.example.com/my-group/cicd-components/helm-deploy@~latest")
                        .build()
        );
        try (var loader = JgitRepositoryResourceLoader.builder()
                .repoUrlResolver((project, ref) -> "unused")
                .build()
        ) {
            assertThrows(MalformedDeclarationException.class, () -> loader.tryOpen(resource));
        }
    }

    @Test
    void tryOpenWithSshPrivateKey() throws Exception {
        var files = Map.of(
                ".libci.yml", "include:\n  - local: path/to/other.yml\n",
                "path/to/other.yml", "stages:\n  - build\n"
        );

        try (var repo = JgitTestUtils.createBareRepoInTmpDir(JgitTestUtils.MAIN, files);
             var server = new JgitTestSshServer(repo);
             var loader = JgitRepositoryResourceLoader.builder()
                     .repoUrlResolver((project, ref) -> server.getBaseUrl())
                     .sshPrivateKey(
                             JgitTestUtils.encodePrivateKey(server.getTestKey()),
                             "test-key.pem",
                             server.getTestUser(),
                             null
                     )
                     .build()
        ) {
            var resource = ProjectResource.builder()
                    .project("sample")
                    .ref(null)
                    .path(".libci.yml")
                    .build();

            var resolution = loader.tryOpen(resource);

            assertThat(resolution).isInstanceOf(Resolution.Ready.class);
            try (var reader = (Reader) ((Resolution.Ready<?>) resolution).value()) {
                var writer = new StringWriter();
                reader.transferTo(writer);
                assertThat(writer.toString())
                        .contains("include:")
                        .contains("path/to/other.yml");
            }
        }
    }
}
