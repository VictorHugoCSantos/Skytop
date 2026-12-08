package dev.heartbrokxn.skytop.platform.screen;

import dev.heartbrokxn.skytop.core.SkytopCore;
import dev.heartbrokxn.skytop.core.actions.ActionResult;
import dev.heartbrokxn.skytop.core.actions.Actions;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.Screen;

import java.util.ArrayList;
import java.util.List;

/** Downloaded data: mayor, Fire Sales, item data, Bazaar order detection, and the cache stored on disk. */
final class DataPage extends PageScreen {

    DataPage(SkytopCore core, Screen parent) {
        super(core, parent, "Data and cache");
    }

    @Override
    protected String subtitle() {
        return "what Skytop downloaded and stored";
    }

    @Override
    protected List<Row> rows(Font font) {
        List<Row> rows = new ArrayList<>();
        feed(rows, font, "mayor", "Mayor", core.actions().mayorLines());
        feed(rows, font, "firesale", "Fire Sales", core.actions().fireSaleLines());
        rows.add(heading("Items"));
        boolean itemsOn = core.itemBrowser().isEnabled() || core.itemValidation().isEnabled();
        rows.add(itemsOn ? text(core.items().status().message(), Ui.TEXT)
                : text("Not loaded: the item browser and item validation are both off.", Ui.MUTED));
        rows.add(heading("Bazaar order detection"));
        ActionResult orders = cached("orders", core.actions()::ordersLines);
        rows.add(text(orders.message(), Ui.TEXT));
        rows.addAll(textRows(font, orders.details(), Ui.MUTED));
        rows.add(heading("Stored on this computer (cache)"));
        ActionResult cache = cached("cache", core.actions()::cacheLines);
        rows.addAll(textRows(font, cache.details().isEmpty() ? List.of(cache.message()) : cache.details(), Ui.TEXT));
        return rows;
    }

    private void feed(List<Row> rows, Font font, String moduleId, String title, ActionResult r) {
        rows.add(heading(title));
        if (!r.ok()) {
            rows.add(moduleOffRow(moduleId, title));
            return;
        }
        rows.addAll(textRows(font, r.details(), Ui.TEXT));
    }

    @Override
    protected void controls(Controls c) {
        c.button("Refresh data", 100, this::refresh, () -> !core.actions().isBusy(Actions.BUSY_DATA))
                .button("Clear cache", 90, () -> confirm("Delete the cached data?",
                        "The files Skytop stored are deleted and downloaded again when a module needs them.",
                        "Delete", () -> report(core.actions().cacheClear())))
                .button("Delete order samples", 130, () -> confirm("Delete the recorded Bazaar chat lines?",
                        "These lines exist only on this computer. They are used to build order detection.",
                        "Delete", () -> report(core.actions().ordersClearSamples())));
    }

    private void refresh() {
        loading("Refreshing data");
        core.actions().dataRefresh(this::report);
    }
}
