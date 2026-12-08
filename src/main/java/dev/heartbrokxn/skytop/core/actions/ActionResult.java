package dev.heartbrokxn.skytop.core.actions;

import java.util.List;

/**
 * Outcome of one Skytop operation, in plain text (no colour codes). Chat commands and the menu screens both
 * show it, each in its own way, so the wording is written once.
 *
 * @param ok      whether the operation did what was asked
 * @param message one line for the player
 * @param details extra lines (a list, a report); empty for simple operations
 */
public record ActionResult(boolean ok, String message, List<String> details) {

    public ActionResult {
        details = List.copyOf(details);
    }

    public static ActionResult ok(String message) {
        return new ActionResult(true, message, List.of());
    }

    public static ActionResult ok(String message, List<String> details) {
        return new ActionResult(true, message, details);
    }

    public static ActionResult fail(String message) {
        return new ActionResult(false, message, List.of());
    }

    /** Turns a {@code null}-means-success error string (the style of the core's setters) into a result. */
    public static ActionResult fromError(String error, String successMessage) {
        return error == null ? ok(successMessage) : fail(error);
    }
}
