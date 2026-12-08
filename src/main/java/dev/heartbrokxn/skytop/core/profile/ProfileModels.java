package dev.heartbrokxn.skytop.core.profile;

import java.util.List;
import java.util.Map;

/** Plain data produced by {@link ProfileParser}. Nothing here touches the network or Minecraft. */
public final class ProfileModels {

    private ProfileModels() {}

    /** One item from an inventory blob. {@code id} is the SkyBlock id, empty when the slot has none. */
    public record Item(String id, String name, int count) {}

    public record Pet(String type, String tier, double exp, String heldItem, boolean active, int candyUsed) {}

    public record Slayer(String type, long xp, Map<Integer, Integer> killsByTier) {}

    public record Dungeons(double catacombsXp, double masterXp, Map<String, Double> classXp, String selectedClass,
                           long secrets) {}

    /** Inventory-derived lists; {@code null} when the blob is missing (inventory API off) or unreadable. */
    public record Gear(List<Item> armor, List<Item> equipment, List<Item> accessories) {}

    public record Member(
            String uuid,
            double purse,
            double soloBank,
            boolean cookieActive,
            long skyblockXp,
            long firstJoinMillis,
            int fairySouls,
            Map<String, Double> skillXp,
            Map<String, Long> essence,
            Map<String, Slayer> slayers,
            Dungeons dungeons,
            List<Pet> pets,
            Gear gear,
            boolean hasCurrencies,
            boolean hasSkills) {

        public int skyblockLevel() {
            return (int) (skyblockXp / 100);
        }
    }

    /** A profile of a player: its id/name/mode, the profile-wide bank and that player's member data. */
    public record Profile(String id, String name, boolean selected, String gameMode, double bank, boolean bankKnown,
                          Member member) {}

    public record Profiles(String uuid, List<Profile> profiles) {

        public Profile selectedOrFirst() {
            for (Profile p : profiles) {
                if (p.selected()) {
                    return p;
                }
            }
            return profiles.isEmpty() ? null : profiles.get(0);
        }
    }
}
