package dev.heartbrokxn.skytop.core.log;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Removes credential-like material from text before it is logged, shown or sent anywhere.
 *
 * <p>This is a defence-in-depth measure. The primary protection is architectural: Skytop never
 * reads Minecraft session or authentication data in the first place (see SECURITY.md).
 */
public final class Redactor {

    public static final String MASK = "[REDACTED]";

    private static final Pattern BEARER =
            Pattern.compile("(?i)(bearer\\s+)[A-Za-z0-9._~+/=-]{8,}");
    private static final Pattern JWT =
            Pattern.compile("eyJ[A-Za-z0-9_-]{8,}\\.[A-Za-z0-9_-]{8,}\\.[A-Za-z0-9_-]{8,}");
    private static final Pattern KEY_VALUE = Pattern.compile(
            "(?i)((?:access|refresh|session|id|auth)[_-]?token|password|passwd|secret|api[_-]?key|authorization)"
                    + "(\"?\\s*[:=]\\s*\"?)[^\\s\"'&,;}]{4,}");
    private static final Pattern URL_PARAM = Pattern.compile(
            "(?i)([?&](?:key|token|access_token|api_key|apikey|sig|signature|password|session)=)[^&\\s]+");

    private static final java.util.Set<String> SECRETS = java.util.concurrent.ConcurrentHashMap.newKeySet();

    private Redactor() {}

    /** Registers an exact secret (the user's Hypixel API key) that must never appear in any log or message. */
    public static void registerSecret(String secret) {
        if (secret != null && secret.length() >= 8) {
            SECRETS.add(secret);
        }
    }

    public static void forgetSecret(String secret) {
        if (secret != null) {
            SECRETS.remove(secret);
        }
    }

    /** Returns {@code input} with anything that looks like a credential replaced by {@link #MASK}. */
    public static String redact(String input) {
        if (input == null || input.isEmpty()) {
            return input;
        }
        String out = input;
        for (String secret : SECRETS) {
            out = out.replace(secret, MASK);
        }
        out = BEARER.matcher(out).replaceAll("$1" + MASK);
        out = JWT.matcher(out).replaceAll(Matcher.quoteReplacement(MASK));
        out = KEY_VALUE.matcher(out).replaceAll("$1$2" + MASK);
        out = URL_PARAM.matcher(out).replaceAll("$1" + MASK);
        return out;
    }

    /** True when the text contains something that looks like a credential. */
    public static boolean containsSecret(String input) {
        if (input == null || input.isEmpty()) {
            return false;
        }
        for (String secret : SECRETS) {
            if (input.contains(secret)) {
                return true;
            }
        }
        return BEARER.matcher(input).find()
                || JWT.matcher(input).find()
                || KEY_VALUE.matcher(input).find()
                || URL_PARAM.matcher(input).find();
    }
}
