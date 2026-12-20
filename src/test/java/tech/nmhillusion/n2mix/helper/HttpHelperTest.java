package tech.nmhillusion.n2mix.helper;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import tech.nmhillusion.n2mix.constant.OkHttpContentType;
import tech.nmhillusion.n2mix.helper.http.HttpHelper;
import tech.nmhillusion.n2mix.helper.http.RequestHttpBuilder;
import tech.nmhillusion.n2mix.helper.log.LogHelper;
import tech.nmhillusion.n2mix.type.ChainMap;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Executors;

import static org.junit.jupiter.api.Assertions.*;

class HttpHelperTest {

    HttpHelper httpHelper = new HttpHelper();

    @Test
    void get() {
        assertDoesNotThrow(() -> {
            final byte[] bytes = httpHelper.get(
                    new RequestHttpBuilder()
                            .setUrl("https://google.com")
            );
            LogHelper.getLogger(this).info("Content of get Google homepage: " + new String(bytes));
        });
    }

    @Test
    void post() {
        assertDoesNotThrow(() -> {
            LogHelper.getLogger(this).info("start post data");

            final byte[] binPostData = httpHelper.post(new RequestHttpBuilder()
                    .setUrl("https://httpbin.org/post")
                    .addHeader("token", "very-secret-token")
                    .addHeader("second-header", "my-test-second-header")
                    .setBody(new ChainMap<String, Object>()
                                    .chainPut("orderId", "KB-1902")
                                    .chainPut("itemName", "Keyboard K89"),
                            OkHttpContentType.JSON)
            );

            LogHelper.getLogger(this).info("binPostData: " + new String(binPostData));
        });
    }

    @Test
    void newCallerCanSetTimeoutAndGetLocalServer() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/ok", exchange -> {
            byte[] body = "ok".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(body);
            }
        });
        server.setExecutor(Executors.newSingleThreadExecutor());
        server.start();
        try {
            String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/ok";
            byte[] bytes = httpHelper.newCaller()
                    .setTimeout(Duration.ofSeconds(2))
                    .get(new RequestHttpBuilder().setUrl(url));
            assertEquals("ok", new String(bytes, StandardCharsets.UTF_8));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void newCallerTimeoutAppliesOnDelayedResponse() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/slow", exchange -> {
            try {
                Thread.sleep(1500);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            byte[] body = "slow".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(body);
            }
        });
        server.setExecutor(Executors.newSingleThreadExecutor());
        server.start();
        try {
            String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/slow";
            assertThrows(Exception.class, () -> httpHelper.newCaller()
                    .setTimeout(Duration.ofMillis(200))
                    .get(new RequestHttpBuilder().setUrl(url)));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void httpExecuteSupportsPutWithJsonBody() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/put", exchange -> {
            byte[] requestBody = exchange.getRequestBody().readAllBytes();
            byte[] responseBody = ("PUT:" + new String(requestBody, StandardCharsets.UTF_8)).getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("X-Method", exchange.getRequestMethod());
            exchange.sendResponseHeaders(200, responseBody.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(responseBody);
            }
        });
        server.setExecutor(Executors.newSingleThreadExecutor());
        server.start();
        try {
            String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/put";
            Map<String, Object> body = new HashMap<>();
            body.put("name", "n2mix");
            byte[] bytes = httpHelper.httpExecute(new RequestHttpBuilder()
                    .setUrl(url)
                    .setBody(body, OkHttpContentType.JSON), HttpMethod.PUT, false);
            assertEquals("PUT:{\"name\":\"n2mix\"}", new String(bytes, StandardCharsets.UTF_8));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void httpExecuteSupportsDelete() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/delete", exchange -> {
            byte[] responseBody = exchange.getRequestMethod().getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, responseBody.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(responseBody);
            }
        });
        server.setExecutor(Executors.newSingleThreadExecutor());
        server.start();
        try {
            String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/delete";
            byte[] bytes = httpHelper.httpExecute(new RequestHttpBuilder().setUrl(url), HttpMethod.DELETE, false);
            assertEquals("DELETE", new String(bytes, StandardCharsets.UTF_8));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void httpExecuteSupportsHeadReturnsEmptyBodyOnSuccess() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/head", exchange -> {
            exchange.getResponseHeaders().add("X-Method", exchange.getRequestMethod());
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        server.setExecutor(Executors.newSingleThreadExecutor());
        server.start();
        try {
            String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/head";
            byte[] bytes = httpHelper.httpExecute(new RequestHttpBuilder().setUrl(url), HttpMethod.HEAD, false);
            assertNotNull(bytes);
            assertEquals(0, bytes.length);
        } finally {
            server.stop(0);
        }
    }

    @Test
    void httpExecuteSupportsOptions() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/options", exchange -> {
            byte[] responseBody = exchange.getRequestMethod().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Allow", "GET,HEAD,OPTIONS");
            exchange.sendResponseHeaders(200, responseBody.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(responseBody);
            }
        });
        server.setExecutor(Executors.newSingleThreadExecutor());
        server.start();
        try {
            String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/options";
            byte[] bytes = httpHelper.httpExecute(new RequestHttpBuilder().setUrl(url), HttpMethod.OPTIONS, false);
            assertEquals("OPTIONS", new String(bytes, StandardCharsets.UTF_8));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void postFormUrlEncodedSendsActualValues() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        final String[] receivedBody = new String[1];
        server.createContext("/form", exchange -> {
            receivedBody[0] = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            byte[] responseBody = "ok".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, responseBody.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(responseBody);
            }
        });
        server.setExecutor(Executors.newSingleThreadExecutor());
        server.start();
        try {
            String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/form";
            Map<String, Object> body = new HashMap<>();
            body.put("orderId", "KB-1902");
            body.put("note", "67=c=d;e");
            byte[] bytes = httpHelper.post(new RequestHttpBuilder()
                    .setUrl(url)
                    .setBody(body, OkHttpContentType.X_WWW_FORM_URLENCODED));
            assertEquals("ok", new String(bytes, StandardCharsets.UTF_8));
            assertNotNull(receivedBody[0]);
            assertTrue(receivedBody[0].contains("orderId=KB-1902"), "actual: " + receivedBody[0]);
            assertTrue(receivedBody[0].contains("note=67%3Dc%3Dd%3Be"), "actual: " + receivedBody[0]);
            assertFalse(receivedBody[0].contains("orderId=orderId"), "actual: " + receivedBody[0]);
            assertFalse(receivedBody[0].contains("note=note"), "actual: " + receivedBody[0]);
        } finally {
            server.stop(0);
        }
    }

    @Test
    void httpExecuteStreamSupportsRangeAndReadFirstByte() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        final String[] receivedRange = new String[1];
        server.createContext("/range", exchange -> {
            receivedRange[0] = exchange.getRequestHeaders().getFirst("Range");
            byte[] responseBody = new byte[]{'A'};
            exchange.sendResponseHeaders(206, responseBody.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(responseBody);
            }
        });
        server.setExecutor(Executors.newSingleThreadExecutor());
        server.start();
        try {
            String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/range";
            try (InputStream stream = httpHelper.httpExecuteStream(new RequestHttpBuilder()
                    .setUrl(url)
                    .addHeader("Range", "bytes=0-0"), HttpMethod.GET, false)) {
                int first = stream.read();
                assertEquals('A', first);
            }
            assertEquals("bytes=0-0", receivedRange[0]);
        } finally {
            server.stop(0);
        }
    }
}
