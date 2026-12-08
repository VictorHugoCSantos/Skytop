package dev.heartbrokxn.skytop.core;

import static org.junit.Assert.*;

import dev.heartbrokxn.skytop.core.items.*;
import org.junit.Test;

import java.util.List;
import java.util.Set;

public class ItemDatabaseTest {

    /** Builds a response in the shape of /v2/resources/skyblock/items, padded to {@code pad} generic items. */
    static String json(int pad) {
        StringBuilder sb = new StringBuilder("{\"success\":true,\"lastUpdated\":1700000000000,\"items\":[");
        sb.append("{\"id\":\"HYPERION\",\"name\":\"§6Hyperion\",\"material\":\"IRON_SWORD\",\"tier\":\"LEGENDARY\",")
          .append("\"category\":\"SWORD\",\"npc_sell_price\":1,\"stats\":{\"DAMAGE\":260,\"damage\":250,\"STRENGTH\":150}},");
        sb.append("{\"id\":\"HYPERION\",\"name\":\"Duplicate\",\"material\":\"STONE\"},");
        sb.append("{\"id\":\"bad id!\",\"name\":\"Broken\"},");
        sb.append("42,");
        sb.append("{\"id\":\"ASPECT_OF_THE_END\",\"name\":\"Aspect of the End\",\"material\":\"DIAMOND_SWORD\",\"tier\":\"RARE\",\"category\":\"SWORD\"},");
        sb.append("{\"id\":\"SUPERIOR_DRAGON_HELMET\",\"name\":\"Superior Dragon Helmet\",\"material\":\"SKULL_ITEM\",\"tier\":\"LEGENDARY\",\"category\":\"HELMET\",\"skin\":{\"value\":\"x\"}},");
        sb.append("{\"id\":\"ENCHANTED_COAL\",\"name\":\"Enchanted Coal\",\"material\":\"COAL\",\"tier\":\"UNCOMMON\"}");
        for (int i = 0; i < pad; i++) {
            sb.append(",{\"id\":\"ENCHANTED_THING_").append(i).append("\",\"name\":\"Enchanted Thing ").append(i)
              .append("\",\"material\":\"STONE\",\"tier\":\"COMMON\"}");
        }
        return sb.append("]}").toString();
    }

    static ItemCatalog catalog() {
        return ItemCatalogParser.parse(json(120));
    }

    @Test public void parsesAndDeduplicates() {
        ItemCatalog c = catalog();
        assertEquals(124, c.size());
        assertEquals(List.of("HYPERION"), c.duplicateIds());
        assertEquals(2, c.invalidCount());
        ItemEntry h = c.find("hyperion").orElseThrow();
        assertEquals("Hyperion", h.name());
        assertEquals(Rarity.LEGENDARY, h.rarity());
        assertEquals(260.0, h.stats().get("damage"), 0);
        assertEquals(1, h.stats().size() - 1); // damage + strength
        assertTrue(c.find("SUPERIOR_DRAGON_HELMET").orElseThrow().hasSkin());
    }

    @Test public void rejectsUnusableResponses() {
        for (String bad : new String[] {"", "not json", "{\"success\":false,\"items\":[]}", "{\"success\":true}",
                "{\"success\":true,\"items\":[{\"id\":\"A\",\"name\":\"A\"}]}"}) {
            try {
                ItemCatalogParser.parse(bad);
                fail("accepted: " + bad);
            } catch (IllegalArgumentException expected) {
                // ok
            }
        }
    }

    @Test public void validatesWithSuggestions() {
        ItemCatalog c = catalog();
        assertTrue(c.validate("aspect of the end").valid());
        ItemCatalog.Validation typo = c.validate("ASPECT_OF_THE_ND");
        assertEquals(ItemCatalog.Validation.Status.UNKNOWN, typo.status());
        assertTrue(typo.suggestions().contains("ASPECT_OF_THE_END"));
        assertEquals(ItemCatalog.Validation.Status.INVALID_FORMAT, c.validate("a b!?").status());
        assertEquals(ItemCatalog.Validation.Status.INVALID_FORMAT, c.validate("").status());
        assertEquals(ItemCatalog.Validation.Status.INVALID_FORMAT, c.validate(null).status());
    }

    @Test public void searchRanksExactThenPrefix() {
        ItemSearch s = new ItemSearch(catalog());
        List<ItemEntry> r = s.search(new ItemQuery("hyperion", null, "", ItemQuery.Sort.NAME));
        assertEquals("HYPERION", r.get(0).id());
        r = s.search(new ItemQuery("dragon helm", null, "", null));
        assertEquals(1, r.size());
        r = s.search(new ItemQuery("", Set.of(Rarity.LEGENDARY), "", null));
        assertEquals(2, r.size());
        r = s.search(new ItemQuery("", null, "Armor", null));
        assertEquals(1, r.size());
        assertTrue(s.search(new ItemQuery("zzzzz", null, "", null)).isEmpty());
    }

    @Test public void groupsByCategoryAndFamily() {
        ItemCatalog c = catalog();
        assertArrayEquals(new String[] {"Weapons", "Swords"}, c.groupOf(c.find("HYPERION").orElseThrow()));
        assertArrayEquals(new String[] {"Armor", "Helmets"}, c.groupOf(c.find("SUPERIOR_DRAGON_HELMET").orElseThrow()));
        String[] fam = c.groupOf(c.find("ENCHANTED_COAL").orElseThrow());
        assertEquals("Materials and misc", fam[0]);
        assertEquals("Enchanted", fam[1]);
    }

    @Test public void treeCountsAndExpansion() {
        ItemCatalog c = catalog();
        CategoryTree t = CategoryTree.build(c.items(), c);
        assertEquals(124, t.totalItems());
        assertEquals("Weapons", t.roots().get(0).label());
        assertEquals(t.roots().size(), t.rows(Set.of()).size());
        List<CategoryTree.Row> open = t.rows(Set.of("Weapons", "Weapons/Swords"));
        assertTrue(open.stream().filter(CategoryTree.Row::isItem).count() == 2);
    }

    @Test public void browserModelFlow() {
        ItemBrowserModel m = new ItemBrowserModel();
        m.setCatalog(catalog());
        m.setPageSize(50);
        assertEquals(3, m.pageCount());
        assertEquals(50, m.pageItems().size());
        m.setPage(99);
        assertEquals(2, m.page());
        m.setText("aspect");
        assertEquals(0, m.page());
        assertEquals(1, m.results().size());
        assertTrue(m.rows().stream().anyMatch(CategoryTree.Row::isItem)); // auto-expanded while searching
        m.clearFilters();
        assertTrue(m.select("HYPERION"));
        assertTrue(m.select("ASPECT_OF_THE_END"));
        assertTrue(m.canGoBack());
        assertTrue(m.back());
        assertEquals("HYPERION", m.selected().orElseThrow().id());
        assertFalse(m.select("NOPE"));
        assertFalse(m.related(4).isEmpty());
        m.toggleRarity(Rarity.RARE);
        m.setView(ItemBrowserModel.View.GRID);
        ItemBrowserModel m2 = new ItemBrowserModel();
        m2.preferencesFromJson(m.preferencesToJson());
        assertTrue(m2.hasRarityFilter(Rarity.RARE));
        assertEquals(ItemBrowserModel.View.GRID, m2.view());
        m2.preferencesFromJson(new com.google.gson.JsonPrimitive("garbage")); // ignored, no throw
    }

    @Test public void searchIsFastOnLargeCatalog() {
        ItemCatalog big = ItemCatalogParser.parse(json(8000));
        ItemSearch s = new ItemSearch(big);
        s.search(new ItemQuery("thing 77", null, "", null));
        long t = System.nanoTime();
        for (int i = 0; i < 20; i++) {
            s.search(new ItemQuery("thing 77", null, "", null));
        }
        assertTrue("search too slow", (System.nanoTime() - t) / 20 < 50_000_000L);
    }

    @Test public void validationModuleIsOffUntilEnabled() throws Exception {
        java.nio.file.Path dir = java.nio.file.Files.createTempDirectory("skytop-iv");
        FakePlatform fp = new FakePlatform();
        SkytopCore core = new SkytopCore(fp, dir, new dev.heartbrokxn.skytop.core.net.SecureHttp(),
                (url, max) -> json(120).getBytes(java.nio.charset.StandardCharsets.UTF_8));
        assertFalse(core.itemValidation().isEnabled());
        assertTrue(core.itemValidation().problem("NOT_A_REAL_ITEM", null).isEmpty());
        assertEquals(0, core.items().users());
        core.shutdown();
    }

    @Test public void materialNamesMapLegacyNames() {
        assertEquals(List.of("iron_sword"), MaterialNames.candidates("IRON_SWORD"));
        assertEquals("player_head", MaterialNames.candidates("SKULL_ITEM").get(0));
        assertEquals("wooden_pickaxe", MaterialNames.candidates("WOOD_PICKAXE").get(0));
        assertEquals("golden_shovel", MaterialNames.candidates("GOLD_SPADE").get(0));
        assertEquals("diamond_shovel", MaterialNames.candidates("DIAMOND_SPADE").get(0));
        assertTrue(MaterialNames.candidates("../x").isEmpty());
        assertTrue(MaterialNames.candidates(null).isEmpty());
        assertTrue(MaterialNames.candidates("").isEmpty());
    }
}
