package dev.heartbrokxn.skytop.platform.screen;

import dev.heartbrokxn.skytop.core.SkytopCore;
import dev.heartbrokxn.skytop.core.actions.ActionResult;
import dev.heartbrokxn.skytop.core.actions.Actions;
import dev.heartbrokxn.skytop.core.util.Text;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.Screen;

import java.util.ArrayList;
import java.util.List;

/**
 * Bazaar: refresh prices, look up and track items, and keep the manual flip ledger (buy and sell with quantity and
 * unit price, session history, resets). Nothing is read from the game; trades are what the player types in.
 */
final class BazaarPage extends PageScreen {

    BazaarPage(SkytopCore core, Screen parent) {
        super(core, parent, "Bazaar");
    }

    @Override
    protected String subtitle() {
        return "prices, tracked items and the flip ledger";
    }

    @Override
    protected List<Row> rows(Font font) {
        List<Row> rows = new ArrayList<>();
        if (!core.bazaar().isEnabled()) {
            rows.add(moduleOffRow("bazaar", "The Bazaar module"));
        }
        rows.add(heading("Tracked items  (instant buy / instant sell)"));
        List<String> tracked = core.bazaar().tracked.get();
        if (tracked.isEmpty()) {
            rows.add(text("Nothing tracked yet. Type an item id below, for example ENCHANTED_DIAMOND.", Ui.MUTED));
        }
        for (String id : tracked) {
            rows.add(item(Text.stripFormatting(core.bazaar().describe(id)),
                    Link.danger("remove", () -> report(core.actions().bazaarUntrack(id)))));
        }
        rows.add(text(core.bazaar().data().size() + " products loaded"
                + (core.bazaar().lastError().isEmpty() ? "" : "; last error: " + core.bazaar().lastError()), Ui.MUTED));
        rows.add(heading("Flip tracker  (you record the trades, nothing is detected)"));
        ActionResult flips = core.actions().flipLines();
        rows.addAll(textRows(font, flips.details(), Ui.TEXT));
        rows.add(heading("This session and holdings"));
        ActionResult history = core.actions().flipHistory();
        if (history.details().isEmpty()) {
            rows.add(text(history.message(), Ui.MUTED));
        } else {
            rows.addAll(textRows(font, history.details(), Ui.TEXT));
        }
        return rows;
    }

    @Override
    protected void controls(Controls c) {
        c.field("item id", 150, 64)
                .button("Track", 50, this::track)
                .button("Price", 50, () -> report(core.actions().bazaarPrice(value(0))))
                .button("Refresh prices", 100, this::refresh, () -> !core.actions().isBusy(Actions.BUSY_BAZAAR))
                .newLine()
                .field("qty (1.5k)", 70, 12)
                .field("unit price (1.2m)", 100, 14)
                .button("Buy", 44, () -> trade(true))
                .button("Sell", 44, () -> trade(false))
                .newLine()
                .button("Reset session", 90, () -> confirm("Reset the flip session?",
                        "The profit and the trade list of this session are cleared. What you hold and the "
                                + "all-time profit stay.", "Reset session", () -> report(core.actions().flipResetSession())))
                .button("Reset all flips", 100, () -> confirm("Erase the whole flip tracker?",
                        "Session, holdings and the all-time profit are all forgotten. This cannot be undone.",
                        "Erase everything", () -> report(core.actions().flipResetAll())));
    }

    private void track() {
        reportAndClear(core.actions().bazaarTrack(value(0)), 0);
    }

    private void refresh() {
        loading("Downloading Bazaar prices");
        core.actions().bazaarRefresh(this::report);
    }

    private void trade(boolean buy) {
        ActionResult r = core.actions().flipTrade(buy, value(0), value(1), value(2));
        report(r);
        if (r.ok()) {
            setValue(1, "");
            setValue(2, "");
        }
    }

    @Override
    protected void onSubmit(int index) {
        if (index == 0) {
            track();
        } else {
            trade(true);
        }
    }
}
