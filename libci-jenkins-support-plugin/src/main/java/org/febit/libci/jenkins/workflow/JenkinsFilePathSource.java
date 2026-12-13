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

import hudson.FilePath;
import hudson.Util;
import hudson.remoting.VirtualChannel;
import jenkins.agents.ControllerToAgentFileCallable;

import org.febit.libci.engine.exception.ProvisionalException;
import org.febit.libci.engine.resource.ResourceId;
import org.febit.libci.engine.resource.SourceId;
import org.febit.libci.engine.resource.source.PathSource;
import org.febit.libci.engine.resource.support.PathMapping;
import org.febit.libci.engine.util.PathSpecUtils;
import org.febit.libci.engine.util.Resolution;

import org.jspecify.annotations.Nullable;

import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.Serial;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.TreeMap;
import java.util.stream.Stream;

public record JenkinsFilePathSource(
        SourceId id,
        FilePath basedir,
        PathMapping<String> mapping
) implements PathSource {

    public static JenkinsFilePathSource of(FilePath basedir, String includes, @Nullable String excludes)
            throws IOException, InterruptedException {
        var paths = basedir.act(new ListFiles(includes, excludes));
        var map = new TreeMap<String, String>();
        for (var f : paths) {
            var normalized = PathSpecUtils.normalize(f);
            if (normalized == null) {
                continue;
            }
            map.put(normalized, f);
        }
        return new JenkinsFilePathSource(
                SourceId.ofGeneric(basedir),
                basedir,
                PathMapping.of(map)
        );
    }

    private Reader open(String path) throws IOException, InterruptedException {
        var input = basedir.child(path).read();
        return new InputStreamReader(input, StandardCharsets.UTF_8);
    }

    @Override
    public Stream<String> expand(String pattern) {
        return mapping.expand(pattern);
    }

    @Override
    public Resolution<Reader> tryOpen(String path) throws ProvisionalException {
        return switch (mapping.map(path)) {
            case Resolution.Unsupported<?> ignored -> Resolution.unsupported();
            case Resolution.Missing<?> ignored -> Resolution.missing();
            case Resolution.Ready<String> ready -> openMapped(path, ready.value());
        };
    }

    private Resolution<Reader> openMapped(String path, String mapped) throws ProvisionalException {
        var resourceId = ResourceId.ofGeneric(id(), path);
        try {
            return Resolution.of(open(mapped));
        } catch (IOException e) {
            throw ProvisionalException.resourceOpenFailed(e, resourceId);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw ProvisionalException.resourceOpenFailed(e, resourceId);
        }
    }

    private record ListFiles(
            String includes,
            @Nullable String excludes
    ) implements ControllerToAgentFileCallable<List<String>> {
        @Serial
        private static final long serialVersionUID = 1L;

        @Override
        public List<String> invoke(File basedir, VirtualChannel channel) {
            var files = Util.createFileSet(basedir, includes, excludes)
                    .getDirectoryScanner()
                    .getIncludedFiles();
            return List.of(files);
        }
    }
}
