import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Source scanner that fails the build when Skytop's own source does something its security rules forbid.
 * Run it with: {@code java tools/SecurityScan.java src/main/java}
 *
 * <p>It is a tripwire, not a proof: it makes accidental or lazy violations (reading session tokens, turning off
 * TLS checks, opening raw sockets, running processes, loading code dynamically, simulating input) fail loudly.
 * Comments and string contents are ignored for API checks, so documentation can mention the forbidden names.
 * Anything that legitimately needs one of them must be added here on purpose, in a reviewed change.
 */
public final class SecurityScan {

    private record Rule(String id, String why, Pattern pattern, Set<String> allowedIn, boolean inStrings) {}

    /** Hosts that may appear inside https:// string literals. A new host needs a reviewed change here and in PRIVACY.md. */
    private static final Set<String> KNOWN_HOSTS = Set.of(
            "api.hypixel.net", "api.github.com", "github.com", "objects.githubusercontent.com",
            "release-assets.githubusercontent.com", "sky.shiiyu.moe", "plancke.io", "api.mojang.com");

    private static final List<Rule> RULES = List.of(
            rule("session-user", "Minecraft account/session object", "\\bgetUser\\s*\\(|\\bnet\\.minecraft\\.client\\.User\\b|\\bgetGameProfile\\s*\\("),
            rule("token-names", "authentication token accessors", "\\b(getAccessToken|getSessionId|getRefreshToken|getXuid|getSessionToken|getClientId|accessToken|refreshToken)\\b"),
            stringRule("launcher-files", "launcher account files and game directory paths", "launcher_accounts|launcher_profiles|usercache|[/\\\\\"]\\.minecraft\\b"),
            rule("environment", "environment variables can hold credentials", "\\bSystem\\.getenv\\b"),
            rule("tls-bypass", "TLS / certificate validation changes",
                    "\\b(TrustManager|X509TrustManager|HostnameVerifier|setDefaultHostnameVerifier|setHostnameVerifier|SSLContext|SSLSocketFactory|checkServerTrusted|TrustAllCerts|trustAll)\\b"),
            rule("raw-http", "networking outside SecureHttp", "\\b(HttpURLConnection|URLConnection|openConnection)\\b"),
            rule("http-client", "java.net.http only in SecureHttp", "\\bjava\\.net\\.http\\b|\\bHttpClient\\b", "core/net/SecureHttp.java"),
            rule("raw-socket", "raw sockets (P2P is postponed to 1.1)", "\\b(Socket|ServerSocket|DatagramSocket|SocketChannel|ServerSocketChannel|AsynchronousSocketChannel)\\b"),
            rule("process", "starting processes or opening the desktop", "\\b(ProcessBuilder|ProcessHandle)\\b|\\.exec\\s*\\(|Desktop\\s*\\.\\s*getDesktop"),
            rule("dynamic-code", "loading or generating code at runtime",
                    "\\b(URLClassLoader|defineClass|ScriptEngine|ScriptEngineManager|Unsafe)\\b|Class\\s*\\.\\s*forName|\\bSystem\\s*\\.\\s*(load|loadLibrary)\\s*\\(|MethodHandles\\s*\\.\\s*(lookup|privateLookupIn)"),
            rule("reflection", "reflection that bypasses access checks", "\\bsetAccessible\\s*\\("),
            rule("input-automation", "simulating input (no automation on Hypixel)",
                    "\\bjava\\.awt\\.Robot\\b|\\bRobot\\b|\\bsetDown\\s*\\(|\\breleaseAll\\s*\\(|glfwSetKeyCallback|glfwSetCursorPos|glfwSetMouseButtonCallback|\\bclickMouse\\b|\\bsimulate(Key|Click)"),
            rule("chat-send", "sending chat or commands only through McPlatform",
                    "\\.(sendChat|sendCommand|sendUnsignedCommand)\\s*\\(", "platform/McPlatform.java"),
            rule("debug-leak", "printing stack traces or raw output", "\\.printStackTrace\\s*\\(|\\bSystem\\.out\\b", "core/log/Log.java"));

    private static Rule rule(String id, String why, String regex, String... allowedIn) {
        return new Rule(id, why, Pattern.compile(regex), Set.of(allowedIn), false);
    }

    /** A rule that is checked against string literals too (for file paths). */
    private static Rule stringRule(String id, String why, String regex, String... allowedIn) {
        return new Rule(id, why, Pattern.compile(regex), Set.of(allowedIn), true);
    }

    private static final Pattern CORE_FORBIDDEN_IMPORT = Pattern.compile(
            "^\\s*import\\s+(static\\s+)?(net\\.minecraft|net\\.fabricmc|com\\.mojang|org\\.lwjgl|org\\.joml|org\\.slf4j)\\b");
    private static final Pattern URL_LITERAL = Pattern.compile("(https?)://([A-Za-z0-9.-]+)");

    public static void main(String[] args) throws IOException {
        if (args.length != 1) {
            System.err.println("usage: java SecurityScan.java <source-root>");
            System.exit(2);
        }
        Path root = Paths.get(args[0]).toAbsolutePath().normalize();
        List<String> violations = new ArrayList<>();
        Set<String> hostsSeen = new TreeSet<>();
        int files = 0;
        try (Stream<Path> walk = Files.walk(root)) {
            for (Path p : (Iterable<Path>) walk.filter(f -> f.toString().endsWith(".java"))::iterator) {
                files++;
                scan(root, p, violations, hostsSeen);
            }
        }
        System.out.println("SecurityScan: " + files + " files, https hosts referenced: " + hostsSeen);
        if (violations.isEmpty()) {
            System.out.println("SecurityScan: OK");
            return;
        }
        System.err.println("SecurityScan: " + violations.size() + " violation(s):");
        violations.forEach(v -> System.err.println("  " + v));
        System.exit(1);
    }

    private static void scan(Path root, Path file, List<String> violations, Set<String> hostsSeen) throws IOException {
        String rel = root.relativize(file).toString().replace('\\', '/');
        // Package path below dev/heartbrokxn/skytop/, e.g. "core/net/SecureHttp.java".
        String key = rel.contains("skytop/") ? rel.substring(rel.indexOf("skytop/") + "skytop/".length()) : rel;
        String source = Files.readString(file, StandardCharsets.UTF_8);
        String[] code = stripCommentsAndStrings(source, false).split("\n", -1);
        String[] withStrings = stripCommentsAndStrings(source, true).split("\n", -1);
        boolean isCore = key.startsWith("core/");
        for (int i = 0; i < code.length; i++) {
            String line = code[i];
            for (Rule r : RULES) {
                if (r.allowedIn().contains(key)) {
                    continue;
                }
                Matcher m = r.pattern().matcher(r.inStrings() ? withStrings[i] : line);
                if (m.find()) {
                    violations.add(rel + ":" + (i + 1) + " [" + r.id() + "] " + r.why() + " -> '" + m.group().strip() + "'");
                }
            }
            if (isCore && CORE_FORBIDDEN_IMPORT.matcher(line).find()) {
                violations.add(rel + ":" + (i + 1) + " [core-boundary] the core must not import Minecraft/Fabric/LWJGL/JOML/SLF4J classes");
            }
        }
        for (int i = 0; i < withStrings.length; i++) {
            Matcher m = URL_LITERAL.matcher(withStrings[i]);
            while (m.find()) {
                String host = m.group(2).toLowerCase();
                hostsSeen.add(host);
                if (m.group(1).equals("http")) {
                    violations.add(rel + ":" + (i + 1) + " [plain-http] insecure http:// URL literal");
                } else if (!KNOWN_HOSTS.contains(host)) {
                    violations.add(rel + ":" + (i + 1) + " [unknown-host] https host '" + host + "' is not on the reviewed list");
                }
            }
        }
    }

    /**
     * Returns the source with comments removed. When {@code keepStrings} is false the contents of string and
     * char literals are blanked as well. Line structure is preserved so reported line numbers are correct.
     */
    static String stripCommentsAndStrings(String s, boolean keepStrings) {
        StringBuilder out = new StringBuilder(s.length());
        int n = s.length();
        int i = 0;
        while (i < n) {
            char c = s.charAt(i);
            char next = i + 1 < n ? s.charAt(i + 1) : '\0';
            if (c == '/' && next == '/') {
                while (i < n && s.charAt(i) != '\n') {
                    i++;
                }
            } else if (c == '/' && next == '*') {
                i += 2;
                while (i < n && !(s.charAt(i) == '*' && i + 1 < n && s.charAt(i + 1) == '/')) {
                    if (s.charAt(i) == '\n') {
                        out.append('\n');
                    }
                    i++;
                }
                i += 2;
            } else if (c == '"' && s.startsWith("\"\"\"", i)) {
                out.append("\"\"\"");
                i += 3;
                while (i < n && !s.startsWith("\"\"\"", i)) {
                    char t = s.charAt(i);
                    out.append(t == '\n' ? '\n' : (keepStrings ? t : ' '));
                    i++;
                }
                out.append("\"\"\"");
                i += 3;
            } else if (c == '"' || c == '\'') {
                out.append(c);
                i++;
                while (i < n && s.charAt(i) != c && s.charAt(i) != '\n') {
                    if (s.charAt(i) == '\\' && i + 1 < n) {
                        out.append(keepStrings ? s.charAt(i) : ' ');
                        i++;
                    }
                    out.append(keepStrings ? s.charAt(i) : ' ');
                    i++;
                }
                out.append(c);
                i++;
            } else {
                out.append(c);
                i++;
            }
        }
        return out.toString();
    }
}
