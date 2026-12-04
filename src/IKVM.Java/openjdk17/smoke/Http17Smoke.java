import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpsConfigurator;
import com.sun.net.httpserver.HttpsServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;

public final class Http17Smoke {
    private static final String LOOPBACK = "127.0.0.1";
    private static final String PAYLOAD = "IKVM HTTP \u03b1";
    private static final Duration TIMEOUT = Duration.ofSeconds(15);

    public static void main(String[] args) throws Exception {
        checkModule(HttpClient.class, "java.net.http");
        checkModule(HttpServer.class, "jdk.httpserver");
        var address = new InetSocketAddress(LOOPBACK, 0);
        checkRoundTrip(HttpServer.create(address, 0), clientBuilder().build(), "http");
        System.out.println("Java 17 HTTP client and server OK");

        if (args.length != 0) {
            checkTls(address, Path.of(args[0]));
            System.out.println("Java 17 HTTPS client and server with TLS 1.3 OK");
        }
    }

    private static void checkModule(Class<?> type, String name) {
        if (type.getModule() != ModuleLayer.boot().findModule(name).orElseThrow()) {
            throw new AssertionError("Unexpected module for " + type.getName());
        }
    }

    private static HttpClient.Builder clientBuilder() {
        return HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .proxy(HttpClient.Builder.NO_PROXY)
                .connectTimeout(TIMEOUT);
    }

    private static void checkTls(InetSocketAddress address, Path keyStorePath) throws Exception {
        char[] password = "ikvm-smoke".toCharArray();
        KeyStore keys = KeyStore.getInstance("PKCS12");
        try (var input = Files.newInputStream(keyStorePath)) {
            keys.load(input, password);
        }
        KeyManagerFactory serverKeys = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        serverKeys.init(keys, password);
        SSLContext serverContext = SSLContext.getInstance("TLSv1.3");
        serverContext.init(serverKeys.getKeyManagers(), null, null);

        KeyStore trust = KeyStore.getInstance("PKCS12");
        trust.load(null, null);
        trust.setCertificateEntry("loopback", keys.getCertificate("loopback"));
        TrustManagerFactory clientTrust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        clientTrust.init(trust);
        SSLContext clientContext = SSLContext.getInstance("TLSv1.3");
        clientContext.init(null, clientTrust.getTrustManagers(), null);

        HttpClient client = clientBuilder().sslContext(clientContext).build();
        var server = HttpsServer.create(address, 0);
        server.setHttpsConfigurator(new HttpsConfigurator(serverContext));
        checkRoundTrip(server, client, "https");
    }

    private static void checkRoundTrip(HttpServer server, HttpClient client, String scheme) throws Exception {
        try {
            server.createContext("/echo", Http17Smoke::echo);
            server.start();
            var uri = URI.create(scheme + "://" + LOOPBACK + ":" + server.getAddress().getPort() + "/echo");
            var request = HttpRequest.newBuilder(uri).timeout(TIMEOUT)
                    .POST(HttpRequest.BodyPublishers.ofString(PAYLOAD)).build();
            checkResponse(client.send(request, HttpResponse.BodyHandlers.ofString()), scheme);
            checkResponse(client.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                    .get(TIMEOUT.toSeconds(), TimeUnit.SECONDS), scheme);
        } finally {
            server.stop(0);
        }
    }

    private static void echo(HttpExchange exchange) throws IOException {
        try (exchange) {
            byte[] body = exchange.getRequestBody().readAllBytes();
            exchange.getResponseHeaders().set("Content-Type", "text/plain; charset=UTF-8");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
        }
    }

    private static void checkResponse(HttpResponse<String> response, String scheme) {
        if (response.statusCode() != 200 || !PAYLOAD.equals(response.body())) {
            throw new AssertionError("Unexpected " + scheme + " response");
        }
        if ("https".equals(scheme) && !"TLSv1.3".equals(response.sslSession().orElseThrow().getProtocol())) {
            throw new AssertionError("Expected TLS 1.3");
        }
    }
}
