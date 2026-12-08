package dev.heartbrokxn.skytop.core.modules;

import dev.heartbrokxn.skytop.core.items.ItemBrowserModel;
import dev.heartbrokxn.skytop.core.items.ItemCatalog;
import dev.heartbrokxn.skytop.core.module.Category;
import dev.heartbrokxn.skytop.core.module.Module;
import dev.heartbrokxn.skytop.core.settings.BooleanSetting;

import java.util.function.Consumer;

/** The in-game SkyBlock item browser. Switching it on makes the item list load; off, it holds nothing. */
public final class ItemBrowserModule extends Module {

    public final BooleanSetting showDescriptions = setting(new BooleanSetting("showDescriptions", "Show descriptions",
            "Show the item description in the details panel when the data has one.", true));

    private final ItemBrowserModel model = new ItemBrowserModel();
    private final Consumer<ItemCatalog> listener = model::setCatalog;

    public ItemBrowserModule() {
        super("itembrowser", "Item browser", "Browse every SkyBlock item in groups, with search and filters.",
                Category.SKYBLOCK, false);
    }

    public ItemBrowserModel model() {
        return model;
    }

    @Override
    protected void onEnable() {
        ctx().items().addListener(listener);
        ctx().items().acquire();
    }

    @Override
    protected void onDisable() {
        ctx().items().removeListener(listener);
        ctx().items().release();
        model.setCatalog(ItemCatalog.empty());
    }

    @Override
    public com.google.gson.JsonElement dataToJson() {
        return model.preferencesToJson();
    }

    @Override
    public void dataFromJson(com.google.gson.JsonElement element) {
        model.preferencesFromJson(element);
    }
}
