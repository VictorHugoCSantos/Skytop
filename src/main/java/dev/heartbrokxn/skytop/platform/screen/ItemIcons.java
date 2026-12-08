package dev.heartbrokxn.skytop.platform.screen;

import dev.heartbrokxn.skytop.core.items.ItemEntry;
import dev.heartbrokxn.skytop.core.items.MaterialNames;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Finds the vanilla item used as the icon of a SkyBlock item, from its {@code material}. Results (including
 * "no icon") are cached per material, so the registry is queried once per material and never during drawing.
 * Custom player-head skins are not rendered; those items use the player head icon or a letter tile.
 */
final class ItemIcons {

    private static final Map<String, Optional<ItemStack>> CACHE = new HashMap<>();

    private ItemIcons() {}

    static Optional<ItemStack> iconFor(ItemEntry e) {
        String material = e.material();
        if (material.isEmpty()) {
            return Optional.empty();
        }
        return CACHE.computeIfAbsent(material, ItemIcons::lookup);
    }

    private static Optional<ItemStack> lookup(String material) {
        for (String candidate : MaterialNames.candidates(material)) {
            Identifier id = Identifier.tryParse("minecraft:" + candidate);
            if (id == null) {
                continue;
            }
            Optional<ItemStack> stack = BuiltInRegistries.ITEM.getOptional(id).map(item -> new ItemStack(item));
            if (stack.isPresent() && !stack.get().isEmpty()) {
                return stack;
            }
        }
        return Optional.empty();
    }
}
