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
package org.febit.libci.engine.extern.http;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.febit.libci.engine.DocumentLoader;
import org.febit.libci.engine.exception.IntegrityMismatchException;
import org.febit.libci.engine.exception.MalformedDeclarationException;
import org.febit.libci.engine.exception.ProvisionalException;
import org.febit.libci.engine.exception.UnavailableResourceException;
import org.febit.libci.engine.resource.ComponentResource;
import org.febit.libci.engine.resource.ComponentUri;
import org.febit.libci.engine.resource.RemoteResource;
import org.febit.libci.engine.resource.Resource;
import org.febit.libci.engine.resource.loader.HttpRemoteResourceLoader;
import org.febit.libci.engine.util.Resolution;

import java.io.IOException;
import java.io.Reader;
import java.io.StringWriter;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class HttpRemoteResourceLoaderTest {

    private static final String CONTENT = ".included-entries_blank: true\n";

    private HttpServer server;
    private AtomicInteger hits;
    private String baseUrl;

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        hits = new AtomicInteger();
        server.createContext("/ci.yml", exchange -> {
            hits.incrementAndGet();
            respond(exchange, 200, CONTENT.getBytes(StandardCharsets.UTF_8));
        });
        server.createContext("/large", exchange -> {
            hits.incrementAndGet();
            respond(exchange, 200, "x".repeat(64).getBytes(StandardCharsets.UTF_8));
        });
        server.createContext("/missing", exchange -> {
            hits.incrementAndGet();
            respond(exchange, 404, "not found".getBytes(StandardCharsets.UTF_8));
        });
        server.createContext("/redirect", exchange -> {
            exchange.getResponseHeaders().set("Location", "/ci.yml");
            respond(exchange, 302, new byte[0]);
        });
        server.start();
        baseUrl = "http://" + InetAddress.getLoopbackAddress().getHostAddress()
                + ":" + server.getAddress().getPort();
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    @Test
    void readsContent() throws Exception {
        var content = open(loader(), resource("/ci.yml"));

        assertEquals(CONTENT.strip(), content);
    }

    @Test
    void fetchesOnEveryOpen() throws Exception {
        var loader = loader();
        var resource = resource("/ci.yml");

        open(loader, resource);
        open(loader, resource);

        assertEquals(2, hits.get());
    }

    @Test
    void acceptsMatchingIntegrity() throws Exception {
        var resource = RemoteResource.builder()
                .url(baseUrl + "/ci.yml")
                .integrity(sha256())
                .build();

        assertEquals(CONTENT.strip(), open(loader(), resource));
    }

    @Test
    void rejectsMismatchedIntegrity() {
        var resource = RemoteResource.builder()
                .url(baseUrl + "/ci.yml")
                .integrity("sha256-AAAA")
                .build();

        var provisional = assertThrows(ProvisionalException.class,
                () -> loader().tryOpen(resource));
        var ex = assertInstanceOf(IntegrityMismatchException.class, provisional.seal());
        assertEquals("sha256-AAAA", ex.expected());
    }

    @Test
    void rejectsHttpByDefault() {
        var provisional = assertThrows(ProvisionalException.class,
                () -> HttpRemoteResourceLoader.create().tryOpen(resource("/ci.yml")));

        assertInstanceOf(MalformedDeclarationException.class, provisional.seal());
        assertEquals(0, hits.get());
    }

    @Test
    void rejectsDisallowedHost() {
        var loader = HttpRemoteResourceLoader.create(HttpRemoteResourceLoader.Options.builder()
                .requireHttps(false)
                .allowedHosts(Set.of("example.com"))
                .build());

        var provisional = assertThrows(ProvisionalException.class,
                () -> loader.tryOpen(resource("/ci.yml")));

        assertInstanceOf(MalformedDeclarationException.class, provisional.seal());
    }

    @Test
    void requiresIntegrityWhenConfigured() {
        var loader = HttpRemoteResourceLoader.create(HttpRemoteResourceLoader.Options.builder()
                .requireHttps(false)
                .requireIntegrity(true)
                .build());

        var provisional = assertThrows(ProvisionalException.class,
                () -> loader.tryOpen(resource("/ci.yml")));

        assertInstanceOf(MalformedDeclarationException.class, provisional.seal());
    }

    @Test
    void rejectsUnsupportedScheme() {
        var resource = RemoteResource.builder().url("file:///tmp/ci.yml").build();

        var provisional = assertThrows(ProvisionalException.class,
                () -> loader().tryOpen(resource));

        assertInstanceOf(MalformedDeclarationException.class, provisional.seal());
    }

    @Test
    void rejectsUserInfoInUrl() {
        var url = "http://user:password@" + InetAddress.getLoopbackAddress().getHostAddress()
                + ":" + server.getAddress().getPort() + "/ci.yml";
        var resource = RemoteResource.builder().url(url).build();

        var provisional = assertThrows(ProvisionalException.class,
                () -> loader().tryOpen(resource));

        assertInstanceOf(MalformedDeclarationException.class, provisional.seal());
        assertEquals(0, hits.get());
    }

    @Test
    void failsOnNotFound() {
        var provisional = assertThrows(ProvisionalException.class,
                () -> loader().tryOpen(resource("/missing")));
        assertInstanceOf(UnavailableResourceException.class, provisional.seal());
    }

    @Test
    void failsWhenContentExceedsLimit() {
        var loader = HttpRemoteResourceLoader.create(HttpRemoteResourceLoader.Options.builder()
                .requireHttps(false)
                .maxContentLength(4)
                .build());

        var provisional = assertThrows(ProvisionalException.class,
                () -> loader.tryOpen(resource("/large")));
        assertInstanceOf(UnavailableResourceException.class, provisional.seal());
    }

    @Test
    void sendsConfiguredHeaders() throws Exception {
        var seen = new AtomicReference<String>();
        server.createContext("/headers", exchange -> {
            seen.set(exchange.getRequestHeaders().getFirst("X-Token"));
            respond(exchange, 200, CONTENT.getBytes(StandardCharsets.UTF_8));
        });
        var loader = HttpRemoteResourceLoader.create(HttpRemoteResourceLoader.Options.builder()
                .requireHttps(false)
                .headers(Map.of("X-Token", "secret"))
                .build());

        open(loader, resource("/headers"));

        assertEquals("secret", seen.get());
    }

    @Test
    void reportsActualDigest() {
        var resource = RemoteResource.builder()
                .url(baseUrl + "/ci.yml")
                .integrity("sha256-AAAA")
                .build();

        var provisional = assertThrows(ProvisionalException.class,
                () -> loader().tryOpen(resource));
        var ex = assertInstanceOf(IntegrityMismatchException.class, provisional.seal());

        assertEquals(sha256(), ex.actual());
    }

    @Test
    void rejectsUnsupportedIntegrityAlgorithm() {
        var resource = RemoteResource.builder()
                .url(baseUrl + "/ci.yml")
                .integrity("md5-AAAA")
                .build();

        var provisional = assertThrows(ProvisionalException.class,
                () -> loader().tryOpen(resource));

        assertInstanceOf(MalformedDeclarationException.class, provisional.seal());
    }

    @Test
    void rejectsMalformedIntegrityEncoding() {
        var resource = RemoteResource.builder()
                .url(baseUrl + "/ci.yml")
                .integrity("sha256-not-base64!!")
                .build();

        var provisional = assertThrows(ProvisionalException.class,
                () -> loader().tryOpen(resource));

        assertInstanceOf(MalformedDeclarationException.class, provisional.seal());
    }

    @Test
    void acceptsSha512Integrity() throws Exception {
        var digest = MessageDigest.getInstance("sha512").digest(CONTENT.getBytes(StandardCharsets.UTF_8));
        var resource = RemoteResource.builder()
                .url(baseUrl + "/ci.yml")
                .integrity("sha512-" + Base64.getEncoder().encodeToString(digest))
                .build();

        assertEquals(CONTENT.strip(), open(loader(), resource));
    }

    @Test
    void acceptsContentAtSizeLimit() throws Exception {
        var max = CONTENT.getBytes(StandardCharsets.UTF_8).length;
        var loader = HttpRemoteResourceLoader.create(HttpRemoteResourceLoader.Options.builder()
                .requireHttps(false)
                .maxContentLength(max)
                .build());

        assertEquals(CONTENT.strip(), open(loader, resource("/ci.yml")));
    }

    @Test
    void doesNotFollowRedirectByDefault() {
        var provisional = assertThrows(ProvisionalException.class,
                () -> loader().tryOpen(resource("/redirect")));
        assertInstanceOf(UnavailableResourceException.class, provisional.seal());
    }

    @Test
    void usesConfiguredRequestTimeout() throws Exception {
        server.createContext("/slow", exchange -> {
            try {
                Thread.sleep(300);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            respond(exchange, 200, CONTENT.getBytes(StandardCharsets.UTF_8));
        });
        var loader = HttpRemoteResourceLoader.create(HttpRemoteResourceLoader.Options.builder()
                .requireHttps(false)
                .requestTimeout(Duration.ofMillis(50))
                .build());

        var provisional = assertThrows(ProvisionalException.class,
                () -> loader.tryOpen(resource("/slow")));
        assertInstanceOf(UnavailableResourceException.class, provisional.seal());
    }

    @Test
    void restrictsConfiguredAlgorithms() throws Exception {
        var digest = MessageDigest.getInstance("sha512").digest(CONTENT.getBytes(StandardCharsets.UTF_8));
        var resource = RemoteResource.builder()
                .url(baseUrl + "/ci.yml")
                .integrity("sha512-" + Base64.getEncoder().encodeToString(digest))
                .build();
        var loader = HttpRemoteResourceLoader.create(HttpRemoteResourceLoader.Options.builder()
                .requireHttps(false)
                .algorithms(Set.of("sha256"))
                .build());

        var provisional = assertThrows(ProvisionalException.class,
                () -> loader.tryOpen(resource));
        assertInstanceOf(MalformedDeclarationException.class, provisional.seal());
    }

    @Test
    void ignoresOtherResources() throws Exception {
        var other = ComponentResource.builder()
                .uri(ComponentUri.parse(
                        "gitlab.example.com/my-group/cicd-components/helm-deploy@1.0.0"))
                .path("templates/helm-deploy/template.yml")
                .build();

        assertInstanceOf(Resolution.Unsupported.class, loader().tryOpen(other));
    }

    @Test
    void doesNotExpandReferences() {
        assertInstanceOf(Resolution.Unsupported.class, loader().expand(resource("/ci.yml"), "*"));
    }

    @Test
    void documentLoaderLoadsRemoteEntry() {
        var doc = DocumentLoader.loader()
                .entry(resource("/ci.yml"))
                .resourceLoader(loader())
                .load();

        assertFalse(doc.inlined().isEmpty());
    }

    private HttpRemoteResourceLoader loader() {
        return HttpRemoteResourceLoader.create(HttpRemoteResourceLoader.Options.builder()
                .requireHttps(false)
                .build());
    }

    private RemoteResource resource(String path) {
        return RemoteResource.builder().url(baseUrl + path).build();
    }

    private static String open(HttpRemoteResourceLoader loader, Resource resource) throws Exception {
        var resolution = loader.tryOpen(resource);
        var ready = assertInstanceOf(Resolution.Ready.class, resolution);
        try (var reader = (Reader) ready.value()) {
            var writer = new StringWriter();
            reader.transferTo(writer);
            return writer.toString().strip();
        }
    }

    private static void respond(
            HttpExchange exchange, int status, byte[] body
    ) throws IOException {
        exchange.sendResponseHeaders(status, body.length);
        try (var output = exchange.getResponseBody()) {
            output.write(body);
        }
    }

    private static String sha256() {
        try {
            var digest = MessageDigest.getInstance("sha256").digest(CONTENT.getBytes(StandardCharsets.UTF_8));
            return "sha256-" + Base64.getEncoder().encodeToString(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
