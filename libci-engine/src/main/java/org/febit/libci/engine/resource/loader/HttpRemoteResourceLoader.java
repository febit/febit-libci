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
package org.febit.libci.engine.resource.loader;

import org.febit.libci.engine.exception.MalformedDeclarationException.Kind;
import org.febit.libci.engine.exception.ProvisionalException;
import org.febit.libci.engine.resource.RemoteResource;
import org.febit.libci.engine.resource.Resource;
import org.febit.libci.engine.resource.ResourceLoader;
import org.febit.libci.engine.util.Resolution;

import lombok.Getter;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.io.StringReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Defaults to https-only with no redirects; {@link Options#getAllowedHosts()} checks only the
 * declared URL, not a redirect target.
 */
public final class HttpRemoteResourceLoader implements ResourceLoader {

    private final HttpClient client;
    private final Options options;

    private HttpRemoteResourceLoader(HttpClient client, Options options) {
        this.client = client;
        this.options = options;
    }

    /**
     * Creates a loader with the default https-only, non-redirecting client.
     *
     * @return a loader with the default content constraints
     */
    public static HttpRemoteResourceLoader create() {
        return new HttpRemoteResourceLoader(Defaults.CLIENT, Options.defaults());
    }

    /**
     * Creates a loader with the given client and default content constraints.
     *
     * @param client owns connect timeout, redirects and other transport settings
     * @return a loader with the default content constraints
     */
    public static HttpRemoteResourceLoader create(HttpClient client) {
        return of(client, Options.defaults());
    }

    /**
     * Creates a loader with the default client and the given constraints.
     *
     * @param options declaration and content constraints
     * @return a loader with the default client
     */
    public static HttpRemoteResourceLoader create(Options options) {
        return of(Defaults.CLIENT, options);
    }

    /**
     * Creates a loader with explicit transport and content settings.
     *
     * @param client owns connect timeout, redirects and other transport settings
     * @param options declaration and content constraints
     * @return a loader using the given client and options
     */
    public static HttpRemoteResourceLoader of(HttpClient client, Options options) {
        return new HttpRemoteResourceLoader(
                Objects.requireNonNull(client, "client"),
                Objects.requireNonNull(options, "options")
        );
    }

    @Override
    public Resolution<Stream<Resource>> expand(Resource refer, String pattern) {
        return Resolution.unsupported();
    }

    @Override
    public Resolution<Reader> tryOpen(Resource resource) throws ProvisionalException {
        if (!(resource instanceof RemoteResource remote)) {
            return Resolution.unsupported();
        }
        var uri = requireUri(remote);
        requireIntegrityDeclaration(remote);
        byte[] bytes;
        try {
            bytes = fetch(uri, remote);
        } catch (IOException e) {
            throw ProvisionalException.resourceOpenFailed(e, remote.id());
        }
        verifyIntegrity(remote, bytes);
        return Resolution.of(new StringReader(new String(bytes, StandardCharsets.UTF_8)));
    }

    private URI requireUri(RemoteResource remote) throws ProvisionalException {
        URI uri;
        try {
            uri = URI.create(remote.url());
        } catch (IllegalArgumentException e) {
            throw ProvisionalException.malformedDeclaration(
                    "Invalid remote include URL: " + remote.id(), e, Kind.INCLUDE, null);
        }
        var scheme = uri.getScheme();
        var https = "https".equalsIgnoreCase(scheme);
        var http = "http".equalsIgnoreCase(scheme);
        if (!https && (!http || options.isRequireHttps())) {
            throw ProvisionalException.malformedDeclaration(
                    "Remote include requires https: " + remote.id(), Kind.INCLUDE, null);
        }
        if (uri.getRawUserInfo() != null || uri.getHost() == null) {
            throw ProvisionalException.malformedDeclaration(
                    "Invalid remote include URL: " + remote.id(), Kind.INCLUDE, null);
        }
        var allowed = options.getAllowedHosts();
        if (!allowed.isEmpty()
                && allowed.stream().noneMatch(host -> host.equalsIgnoreCase(uri.getHost()))) {
            throw ProvisionalException.malformedDeclaration(
                    "Remote include host is not allowed: " + remote.id(), Kind.INCLUDE, null);
        }
        return uri;
    }

    private void requireIntegrityDeclaration(RemoteResource remote) throws ProvisionalException {
        if (options.isRequireIntegrity() && remote.integrity() == null) {
            throw ProvisionalException.malformedDeclaration(
                    "Remote include requires integrity: " + remote.id(), Kind.INCLUDE, null);
        }
    }

    private byte[] fetch(URI uri, RemoteResource remote) throws IOException {
        var requestBuilder = HttpRequest.newBuilder(uri)
                .timeout(options.getRequestTimeout())
                .GET();
        options.getHeaders().forEach(requestBuilder::header);
        HttpResponse<InputStream> response;
        try {
            response = client.send(requestBuilder.build(), HttpResponse.BodyHandlers.ofInputStream());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted while fetching remote resource: " + remote.id(), e);
        }
        try (var body = response.body()) {
            var status = response.statusCode();
            if (status < 200 || status >= 300) {
                throw new IOException("HTTP " + status + " while fetching remote resource: " + remote.id());
            }
            var max = options.getMaxContentLength();
            long declared;
            try {
                declared = response.headers().firstValueAsLong("Content-Length").orElse(-1L);
            } catch (NumberFormatException e) {
                throw new IOException("Invalid Content-Length from remote resource: " + remote.id(), e);
            }
            if (declared > max) {
                throw new IOException("Remote resource exceeds " + max + " bytes: " + remote.id());
            }
            var bytes = body.readNBytes(max);
            if (bytes.length == max && body.read() != -1) {
                throw new IOException("Remote resource exceeds " + max + " bytes: " + remote.id());
            }
            return bytes;
        }
    }

    private void verifyIntegrity(RemoteResource remote, byte[] bytes) throws ProvisionalException {
        var integrity = remote.integrity();
        if (integrity == null) {
            return;
        }
        var dash = integrity.indexOf('-');
        var algorithm = dash > 0 ? integrity.substring(0, dash) : "";
        if (!options.getAlgorithms().contains(algorithm)) {
            throw ProvisionalException.malformedDeclaration(
                    "Unsupported remote integrity: " + remote.id(), Kind.INCLUDE, null);
        }
        byte[] expected;
        try {
            expected = Base64.getDecoder().decode(integrity.substring(dash + 1));
        } catch (IllegalArgumentException e) {
            throw ProvisionalException.malformedDeclaration(
                    "Invalid remote integrity: " + remote.id(), e, Kind.INCLUDE, null);
        }
        byte[] actual;
        try {
            actual = MessageDigest.getInstance(algorithm).digest(bytes);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Unavailable digest algorithm: " + algorithm, e);
        }
        if (!MessageDigest.isEqual(expected, actual)) {
            throw ProvisionalException.integrityMismatch(remote.id(), integrity,
                    algorithm + "-" + Base64.getEncoder().encodeToString(actual));
        }
    }

    private static final class Defaults {

        private static final Duration DEFAULT_CONNECT_TIMEOUT = Duration.ofSeconds(10);
        private static final HttpClient CLIENT = HttpClient.newBuilder()
                .connectTimeout(DEFAULT_CONNECT_TIMEOUT)
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    /**
     * Client-level settings (connect timeout, redirects) belong to the {@code HttpClient};
     * request timeout and content checks belong here.
     */
    @lombok.Builder(builderClassName = "Builder")
    @Getter
    public static final class Options {

        public static final int DEFAULT_MAX_CONTENT_LENGTH = 4 * 1024 * 1024;
        public static final Duration DEFAULT_REQUEST_TIMEOUT = Duration.ofSeconds(30);
        public static final Set<String> DEFAULT_ALGORITHMS = Set.of("sha256", "sha384", "sha512");

        @lombok.Builder.Default
        private final int maxContentLength = DEFAULT_MAX_CONTENT_LENGTH;

        @lombok.NonNull
        @lombok.Builder.Default
        private final Duration requestTimeout = DEFAULT_REQUEST_TIMEOUT;

        @lombok.Builder.Default
        private final boolean requireHttps = true;

        @lombok.Builder.Default
        private final boolean requireIntegrity = false;

        /**
         * Host names without ports; an empty set allows any host.
         */
        @lombok.NonNull
        @lombok.Builder.Default
        private final Set<String> allowedHosts = Set.of();

        @lombok.NonNull
        @lombok.Builder.Default
        private final Map<String, String> headers = Map.of();

        @lombok.NonNull
        @lombok.Builder.Default
        private final Set<String> algorithms = DEFAULT_ALGORITHMS;

        public static Options defaults() {
            return builder().build();
        }
    }
}
