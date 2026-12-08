package dev.heartbrokxn.skytop.core.log;

/**
 * Tiny logging facade so that the core has no dependency on Minecraft or SLF4J.
 * The platform layer installs a sink that forwards to the game logger.
 * Every message and exception text passes through {@link Redactor}.
 */
public final class Log {

    public enum Level { DEBUG, INFO, WARN, ERROR }

    public interface Sink {
        void log(Level level, String message, Throwable error);
    }

    private static volatile Sink sink =
            (level, message, error) -> System.err.println("[Skytop/" + level + "] " + message);
    private static volatile boolean debug;

    private Log() {}

    public static void setSink(Sink newSink) {
        sink = newSink == null ? (l, m, e) -> { } : newSink;
    }

    public static void setDebug(boolean enabled) {
        debug = enabled;
    }

    public static boolean isDebug() {
        return debug;
    }

    public static void debug(String message) {
        if (debug) {
            emit(Level.DEBUG, message, null);
        }
    }

    public static void info(String message) {
        emit(Level.INFO, message, null);
    }

    public static void warn(String message) {
        emit(Level.WARN, message, null);
    }

    public static void warn(String message, Throwable error) {
        emit(Level.WARN, message, error);
    }

    public static void error(String message, Throwable error) {
        emit(Level.ERROR, message, error);
    }

    private static void emit(Level level, String message, Throwable error) {
        String safe = Redactor.redact(message);
        Throwable safeError = error == null ? null : new RedactedThrowable(error);
        try {
            sink.log(level, safe, safeError);
        } catch (RuntimeException ignored) {
            // Logging must never break the game.
        }
    }

    /** Wraps an exception so that its message is redacted but the stack trace is kept. */
    private static final class RedactedThrowable extends RuntimeException {
        private static final long serialVersionUID = 1L;

        RedactedThrowable(Throwable original) {
            super(original.getClass().getName() + ": " + Redactor.redact(String.valueOf(original.getMessage())),
                    null, false, true);
            setStackTrace(original.getStackTrace());
        }
    }
}
