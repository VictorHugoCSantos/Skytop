package dev.heartbrokxn.skytop.core.net;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Locale;
import java.util.Set;

/**
 * The only HTTP client Skytop uses. Guarantees:
 * <ul>
 *   <li>HTTPS only; plain HTTP is refused.</li>
 *   <li>Only hosts on the allowlist (see PRIVACY.md); redirects are re-checked and never leave it.</li>
 *   <li>The JDK default TLS configuration is used, so certificate and host name validation stay on.</li>
 *   <li>No cookies, no credentials, no custom headers other than a plain User-Agent.</li>
 *   <li>Hard limits on time and response size.</li>
 * </ul>
 */
public final class SecureHttp implements HttpFetcher {

    public static final int MAX_BYTES = 8 * 1024 * 1024;
    /** Absolute ceiling, even when a caller asks for more (the SkyBlock item list is about 4 MB). */
    public static final int HARD_MAX_BYTES = 24 * 1024 * 1024;
    public static final String USER_AGENT = "Skytop/1.2-beta (+https://github.com/heartbrokxn/skytop)";

    /** Hosts Skytop is allowed to contact. Anything else is rejected before a connection is made. */
    public static final Set<String> DEFAULT_ALLOWED_HOSTS = Set.of(
            "api.hypixel.net",
            "api.github.com",
            "github.com",
            "objects.githubusercontent.com",
            "release-assets.githubusercontent.com");

    public static final class BlockedException extends IOException {
        private static final long serialVersionUID = 1L;

        public BlockedException(String message) {
            super(message);
        }
    }

    private final Set<String> allowedHosts;
    private final HttpClient client;
    private final Duration timeout;

    public SecureHttp() {
        this(DEFAULT_ALLOWED_HOSTS, Duration.ofSeconds(10));
    }

    public SecureHttp(Set<String> allowedHosts, Duration timeout) {
        this.allowedHosts = Set.copyOf(allowedHosts);
        this.timeout = timeout;
        this.client = HttpClient.newBuilder()
                .connectTimeout(timeout)
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    /** Throws {@link BlockedException} unless {@code uri} is HTTPS to an allowed host on the default port. */
    public void check(URI uri) throws BlockedException {
        if (uri == null || uri.getScheme() == null || !uri.getScheme().equalsIgnoreCase("https")) {
            throw new BlockedException("Only https:// URLs are allowed.");
        }
        if (uri.getUserInfo() != null) {
            throw new BlockedException("URLs with embedded credentials are not allowed.");
        }
        String host = uri.getHost();
        if (host == null || !allowedHosts.contains(host.toLowerCase(Locale.ROOT))) {
            throw new BlockedException("Host is not on the Skytop allowlist: " + host);
        }
        if (uri.getPort() != -1 && uri.getPort() != 443) {
            throw new BlockedException("Non-standard ports are not allowed.");
        }
    }

    public String getString(String url) throws IOException, InterruptedException {
        return new String(getBytes(url), StandardCharsets.UTF_8);
    }

    /** GET with manual, allowlist-checked redirects (at most 3). */
    public byte[] getBytes(String url) throws IOException, InterruptedException {
        return getBytes(url, MAX_BYTES);
    }

    @Override
    public byte[] fetch(String url, int maxBytes) throws IOException, InterruptedException {
        return getBytes(url, Math.min(Math.max(1, maxBytes), HARD_MAX_BYTES));
    }

    /** GET with an explicit size limit (never above {@link #HARD_MAX_BYTES}). */
    public byte[] getBytes(String url, int maxBytes) throws IOException, InterruptedException {
        URI uri = URI.create(url);
        for (int hop = 0; hop <= 3; hop++) {
            check(uri);
            HttpRequest request = HttpRequest.newBuilder(uri)
                    .timeout(timeout)
                    .header("User-Agent", USER_AGENT)
                    .header("Accept", "application/json, application/octet-stream, text/plain")
                    .GET()
                    .build();
            HttpResponse<InputStream> response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
            int status = response.statusCode();
            if (status >= 300 && status < 400) {
                String location = response.headers().firstValue("Location").orElse(null);
                response.body().close();
                if (location == null) {
                    throw new IOException("Redirect without Location header");
                }
                uri = uri.resolve(location);
                continue;
            }
            try (InputStream in = response.body()) {
                if (status != 200) {
                    throw new IOException("HTTP " + status);
                }
                return readLimited(in, maxBytes);
            }
        }
        throw new IOException("Too many redirects");
    }

    private static byte[] readLimited(InputStream in, int maxBytes) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[16 * 1024];
        int n;
        while ((n = in.read(buf)) != -1) {
            if (out.size() + n > maxBytes) {
                throw new IOException("Response too large");
            }
            out.write(buf, 0, n);
        }
        return out.toByteArray();
    }
}
