package dev.heartbrokxn.skytop.platform.screen;

import dev.heartbrokxn.skytop.core.SkytopCore;
import dev.heartbrokxn.skytop.core.actions.ActionResult;
import dev.heartbrokxn.skytop.core.actions.Actions;
import dev.heartbrokxn.skytop.core.platform.PlatformApi;
import dev.heartbrokxn.skytop.core.update.ReleaseInfo;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.Screen;

import java.util.ArrayList;
import java.util.List;

/** Doctor report, security notes, update check and jar checksum. */
final class DiagnosticsPage extends PageScreen {

    private volatile String digest = "";

    DiagnosticsPage(SkytopCore core, Screen parent) {
        super(core, parent, "Diagnostics");
    }

    @Override
    protected String subtitle() {
        return "doctor, security, updates, jar check";
    }

    @Override
    protected List<Row> rows(Font font) {
        List<Row> rows = new ArrayList<>();
        rows.add(heading("Updates"));
        rows.add(text("Update check is " + (core.updates().isEnabled() ? "on" : "off")
                + ". Last result: " + core.updates().lastResult(), Ui.TEXT));
        core.updates().latest().ifPresent(info -> {
            if (ReleaseInfo.isNewer(info.tag(), SkytopCore.VERSION)) {
                rows.add(item("Version " + info.tag() + " is available.",
                        Link.of("open release page", () -> report(core.platform().openUrl(info.pageUrl())
                                ? ActionResult.ok("Opening the release page in your browser.")
                                : ActionResult.fail("Could not open the browser.")))));
            }
        });
        rows.add(heading("Jar check"));
        if (digest.isEmpty()) {
            rows.add(text("Press 'Verify jar' and compare the SHA-256 with SHA256SUMS.txt on the release page.", Ui.MUTED));
        } else {
            rows.add(item(digest, Link.of("send to chat", () -> {
                core.platform().sendClientMessage(new PlatformApi.ChatLine("§e" + digest,
                        PlatformApi.ClickKind.COPY_TEXT, digest, "Click to copy"));
                report(ActionResult.ok("Sent to your chat: click it there to copy."));
            })));
        }
        rows.add(heading("Doctor"));
        rows.addAll(textRows(font, cached("doctor", core.actions()::doctorLines), Ui.TEXT));
        rows.add(heading("Security: what Skytop does and does not touch"));
        rows.addAll(textRows(font, core.actions().securityLines(), Ui.TEXT));
        return rows;
    }

    @Override
    protected void controls(Controls c) {
        c.button("Check for updates", 110, this::checkUpdates, () -> !core.actions().isBusy(Actions.BUSY_UPDATE))
                .button("Verify jar", 80, this::verify, () -> !core.actions().isBusy(Actions.BUSY_VERIFY))
                .button(() -> "Update check: " + (core.updates().isEnabled() ? "ON" : "OFF"), 110,
                        () -> report(core.actions().module("updates", Actions.ModuleOp.TOGGLE)));
    }

    private void checkUpdates() {
        loading("Asking GitHub for the latest release");
        core.actions().updateCheck(this::report);
    }

    private void verify() {
        loading("Computing the SHA-256");
        core.actions().verifyJar(r -> {
            if (r.ok() && !r.details().isEmpty()) {
                digest = r.details().get(0);
            }
            report(r);
        });
    }
}
