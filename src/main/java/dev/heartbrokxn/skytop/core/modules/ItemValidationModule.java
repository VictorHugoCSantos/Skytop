package dev.heartbrokxn.skytop.core.modules;

import dev.heartbrokxn.skytop.core.items.ItemCatalog;
import dev.heartbrokxn.skytop.core.module.Category;
import dev.heartbrokxn.skytop.core.module.Module;
import dev.heartbrokxn.skytop.core.settings.BooleanSetting;
import dev.heartbrokxn.skytop.core.skyblock.BazaarData;

import java.util.Optional;

/**
 * Checks item ids typed into Skytop (for now the Bazaar tracked list) against the SkyBlock item list.
 * An id the Bazaar itself knows is always accepted, because some Bazaar products do not appear in the item list.
 */
public final class ItemValidationModule extends Module {

    public final BooleanSetting rejectUnknown = setting(new BooleanSetting("rejectUnknown", "Reject unknown ids",
            "Refuse ids that are in neither the item list nor the Bazaar. Off only warns.", true));

    public ItemValidationModule() {
        super("itemvalidation", "Item validation", "Checks item ids against the SkyBlock item list.",
                Category.SKYBLOCK, false);
    }

    @Override
    protected void onEnable() {
        ctx().items().acquire();
    }

    @Override
    protected void onDisable() {
        ctx().items().release();
    }

    /** What the check found for an id, or empty when the module is off or has no data yet. */
    public Optional<ItemCatalog.Validation> check(String raw, BazaarData bazaar) {
        if (!isEnabled()) {
            return Optional.empty();
        }
        ItemCatalog catalog = ctx().items().catalog();
        if (catalog.isEmpty()) {
            return Optional.empty();
        }
        ItemCatalog.Validation v = catalog.validate(raw);
        if (v.status() == ItemCatalog.Validation.Status.UNKNOWN && bazaar != null && bazaar.find(v.normalizedId()).isPresent()) {
            return Optional.of(new ItemCatalog.Validation(ItemCatalog.Validation.Status.VALID, v.normalizedId(), java.util.List.of()));
        }
        return Optional.of(v);
    }

    /** A short message when the id should not be accepted, otherwise empty. */
    public Optional<String> problem(String raw, BazaarData bazaar) {
        Optional<ItemCatalog.Validation> v = check(raw, bazaar);
        if (v.isEmpty() || v.get().valid()) {
            return Optional.empty();
        }
        ItemCatalog.Validation r = v.get();
        if (r.status() == ItemCatalog.Validation.Status.INVALID_FORMAT) {
            return Optional.of("That is not a valid item id.");
        }
        String hint = r.suggestions().isEmpty() ? "" : " Did you mean " + String.join(", ", r.suggestions()) + "?";
        return Optional.of("Unknown item id " + r.normalizedId() + "." + hint);
    }
}
