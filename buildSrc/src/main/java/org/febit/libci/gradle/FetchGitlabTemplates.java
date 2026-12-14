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
package org.febit.libci.gradle;

import org.gradle.api.DefaultTask;
import org.gradle.api.GradleException;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.provider.Property;
import org.gradle.api.tasks.Input;
import org.gradle.api.tasks.OutputDirectory;
import org.gradle.api.tasks.TaskAction;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.Comparator;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public abstract class FetchGitlabTemplates extends DefaultTask {

    private static final String DEFAULT_REPO = "https://gitlab.com/gitlab-org/gitlab";

    private static final String DEFAULT_TEMPLATES_PATH = "lib/gitlab/ci/templates";
    private static final String RESOURCE_PATH = "org/febit/libci/gitlab/ci/templates";

    private static final String TEMPLATE_SUFFIX = ".gitlab-ci.yml";
    private static final String LICENSE_DIR = "META-INF/licenses/gitlab-ci-templates";

    private static final Pattern TEMPLATE_PATH_SEGMENT = Pattern.compile("[A-Za-z0-9._-]+");
    private static final Pattern TAG_NAME = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._+-]*");

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(30);
    private static final Duration REQUEST_TIMEOUT = Duration.ofMinutes(5);
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(CONNECT_TIMEOUT)
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    public FetchGitlabTemplates() {
        getRepo().convention(DEFAULT_REPO);
        getTemplatesPath().convention(DEFAULT_TEMPLATES_PATH);
    }

    @Input
    public abstract Property<String> getRepo();

    @Input
    public abstract Property<String> getTemplatesPath();

    @Input
    public abstract Property<String> getTag();

    @OutputDirectory
    public abstract DirectoryProperty getOutputDirectory();

    @TaskAction
    public void fetch() throws IOException {
        var repo = normalizeRepo(getRepo().get());
        var templatesPath = normalizeTemplatesPath(getTemplatesPath().get());
        var tag = normalizeTag(getTag().get());
        var out = getOutputDirectory().get().getAsFile().toPath();
        var zip = new File(getTemporaryDir(), "gitlab-templates.zip").toPath();
        var archiveName = archiveName(repo, tag);

        prepare(out);
        download(archiveUrl(repo, templatesPath, tag, archiveName), zip);
        extract(zip, out, archiveName, templatesPath);
        writeLicense(out.resolve(LICENSE_DIR), repo, tag);
    }

    private static String normalizeRepo(String repo) {
        var value = repo.trim();
        while (value.endsWith("/")) {
            value = value.substring(0, value.length() - 1);
        }
        if (value.isEmpty()) {
            throw new GradleException("GitLab repository URL must not be blank");
        }
        URI uri;
        try {
            uri = URI.create(value);
        } catch (IllegalArgumentException e) {
            throw new GradleException("Invalid GitLab repository URL: " + repo, e);
        }
        var scheme = uri.getScheme();
        if (scheme == null
                || !("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))
                || uri.getHost() == null) {
            throw new GradleException("Invalid GitLab repository URL: " + repo);
        }
        if (uri.getRawQuery() != null || uri.getRawFragment() != null) {
            throw new GradleException("GitLab repository URL must not include query or fragment: " + repo);
        }
        return value;
    }

    private static String normalizeTemplatesPath(String templatesPath) {
        var value = templatesPath.trim();
        int start = 0;
        int end = value.length();
        while (start < end && value.charAt(start) == '/') {
            start++;
        }
        while (end > start && value.charAt(end - 1) == '/') {
            end--;
        }
        value = value.substring(start, end);
        if (value.isEmpty()) {
            throw new GradleException("GitLab templates path must not be blank");
        }
        for (var segment : value.split("/", -1)) {
            if (!TEMPLATE_PATH_SEGMENT.matcher(segment).matches()
                    || ".".equals(segment)
                    || "..".equals(segment)) {
                throw new GradleException("Invalid GitLab templates path: " + templatesPath);
            }
        }
        return value;
    }

    private static String normalizeTag(String tag) {
        var value = tag.trim();
        if (value.isEmpty()) {
            throw new GradleException("GitLab templates tag must not be blank");
        }
        if (!TAG_NAME.matcher(value).matches()) {
            throw new GradleException("Invalid GitLab templates tag (expected a URL-safe single segment): " + tag);
        }
        return value;
    }

    private static void prepare(Path out) throws IOException {
        Files.createDirectories(out);
        try (var paths = Files.walk(out)) {
            for (var path : paths.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(path);
            }
        }
    }

    private static void download(String url, Path target) throws IOException {
        var response = send(url, HttpResponse.BodyHandlers.ofInputStream());
        try (var body = response.body()) {
            requireOk(url, response.statusCode());
            Files.copy(body, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static String downloadText(String url) throws IOException {
        var response = send(url, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        requireOk(url, response.statusCode());
        return response.body();
    }

    private static <T> HttpResponse<T> send(String url, HttpResponse.BodyHandler<T> handler) throws IOException {
        try {
            var request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(REQUEST_TIMEOUT)
                    .GET()
                    .build();
            return HTTP.send(request, handler);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted while downloading: " + url, e);
        }
    }

    private static void requireOk(String url, int status) {
        if (status != 200) {
            throw new GradleException("GET " + url + " failed with HTTP " + status);
        }
    }

    private static void extract(Path zip, Path out, String archiveName, String templatesPath) throws IOException {
        var prefix = archiveName + "-" + templatesPath.replace('/', '-')
                + "/" + templatesPath + "/";
        var base = out.resolve(RESOURCE_PATH).normalize();
        int count = 0;
        try (var zis = new ZipInputStream(Files.newInputStream(zip))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                if (entry.isDirectory() || !entry.getName().startsWith(prefix)) {
                    continue;
                }
                var name = entry.getName().substring(prefix.length());
                if (!isTemplate(name)) {
                    continue;
                }
                var target = base.resolve(name).normalize();
                if (!target.startsWith(base)) {
                    throw new GradleException("Template escapes resource directory: " + entry.getName());
                }
                Files.createDirectories(target.getParent());
                Files.copy(zis, target, StandardCopyOption.REPLACE_EXISTING);
                count++;
            }
        }
        if (count == 0) {
            throw new GradleException("No templates found in archive under: " + prefix);
        }
    }

    private static boolean isTemplate(String name) {
        return name.endsWith(TEMPLATE_SUFFIX) && name.length() > TEMPLATE_SUFFIX.length();
    }

    private static void writeLicense(Path dir, String repo, String tag) throws IOException {
        var text = downloadText(repo + "/-/raw/" + tag + "/LICENSE?ref_type=tags");
        if (!text.contains("MIT Expat") || !text.contains("Permission is hereby granted")) {
            throw new GradleException("Unexpected LICENSE content from GitLab: " + repo);
        }
        Files.createDirectories(dir);
        Files.writeString(dir.resolve("LICENSE"), text, StandardCharsets.UTF_8);
    }

    private static String archiveUrl(String repo, String templatesPath, String tag, String archiveName) {
        return repo + "/-/archive/" + tag + "/" + archiveName +
                ".zip?ref_type=tags&path=" + templatesPath;
    }

    private static String archiveName(String repo, String tag) {
        var base = repo.substring(repo.lastIndexOf('/') + 1);
        if (base.endsWith(".git")) {
            base = base.substring(0, base.length() - 4);
        }
        if (base.isEmpty()) {
            throw new GradleException("GitLab repository URL must include a repository name: " + repo);
        }
        return base + "-" + tag;
    }
}
