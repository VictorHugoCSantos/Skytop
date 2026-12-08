package dev.heartbrokxn.skytop.platform.screen;

import dev.heartbrokxn.skytop.core.SkytopCore;
import dev.heartbrokxn.skytop.core.actions.ActionResult;
import dev.heartbrokxn.skytop.core.profile.ProfileModels.Profile;
import dev.heartbrokxn.skytop.core.profile.ProfileModels.Profiles;
import dev.heartbrokxn.skytop.core.profile.ProfileSections;
import dev.heartbrokxn.skytop.core.profile.ProfileSections.Line;
import dev.heartbrokxn.skytop.core.profile.ProfileSections.Section;
import dev.heartbrokxn.skytop.core.profile.ProfileSections.Tab;
import dev.heartbrokxn.skytop.core.profile.ProfileService;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ResolvableProfile;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * In-game SkyBlock profile viewer: category tabs on top, a player card on the left, panels on the right and a
 * profile selector at the bottom. Data comes from Hypixel with the player's own API key (see
 * docs/PROFILE_VIEWER.md); nothing about the Minecraft session is used. Every frame draws from the latest
 * {@link ProfileService.View}, so loading never blocks the game.
 */
public final class ProfileViewerScreen extends Screen {

    // light-gray, Minecraft-like palette with lilac headers
    private static final int BG = 0xFFC6C6C6;
    private static final int EDGE_DARK = 0xFF555555;
    private static final int EDGE_LIGHT = 0xFFFFFFFF;
    private static final int PANEL = 0xFFE2E2E2;
    private static final int PANEL_EDGE = 0xFF8B8B8B;
    private static final int HEADER = 0xFFB9A3E3;
    private static final int HEADER_TEXT = 0xFF2A1B4D;
    private static final int TAB = 0xFFA9A9A9;
    private static final int TEXT = 0xFF202020;
    private static final int MUTED = 0xFF626262;
    private static final int GOOD = 0xFF1E7B34;
    private static final int BAD = 0xFFB02A2A;
    private static final int BAR_BG = 0xFF9A9A9A;
    private static final int BAR = 0xFF7E57C2;

    private static final int CARD_W = 112;
    private static final int TAB_H = 22;
    private static final int BOTTOM_H = 22;
    private static final int LINE_H = 11;
    private static final int BAR_H = 4;
    private static final Map<String, Optional<ItemStack>> ICONS = new HashMap<>();

    private final SkytopCore core;
    private final Screen parent;
    private final String initialName;
    private Tab tab = Tab.GENERAL;
    private int profileIndex = -1;
    private String shownProfilesFor = "";
    private int chipOffset;
    private int scroll;
    private int maxScroll;
    private boolean autoLoadDone;
    private boolean renderFailed;
    private String status = "";
    private boolean statusGood;

    private EditBox nameBox;
    private EditBox keyBox;
    private Button loadButton;
    private Button webButton;
    private Button saveKeyButton;

    // layout, recomputed in init()
    private int px;
    private int py;
    private int pw;
    private int ph;

    // cached sections for the visible tab
    private String sectionsKey = "";
    private List<Section> sections = List.of();

    public ProfileViewerScreen(SkytopCore core, Screen parent, String playerName) {
        super(Component.literal("Skytop Profile Viewer"));
        this.core = core;
        this.parent = parent;
        this.initialName = playerName == null ? "" : playerName;
    }

    // ---- layout ----

    private int bodyTop() {
        return py + 6 + TAB_H + 4;
    }

    private int bodyBottom() {
        return py + ph - BOTTOM_H - 8;
    }

    private int contentX() {
        return px + 8 + CARD_W + 6;
    }

    private int contentW() {
        return px + pw - 8 - contentX();
    }

    @Override
    protected void init() {
        super.init();
        pw = Math.max(300, Math.min(this.width - 16, 640));
        ph = Math.max(200, Math.min(this.height - 16, 360));
        px = (this.width - pw) / 2;
        py = (this.height - ph) / 2;
        Font f = this.getFont();
        int cx = px + 8;
        int by = bodyBottom();
        nameBox = new EditBox(f, cx, by - 46, CARD_W, 18, Component.literal("Player"));
        nameBox.setMaxLength(16);
        nameBox.setHint(Component.literal("Player name"));
        String shown = core.profiles().view().name();
        nameBox.setValue(!initialName.isEmpty() && !autoLoadDone ? initialName : shown);
        this.addRenderableWidget(nameBox);
        loadButton = Button.builder(Component.literal("Load Status"), b -> load(true))
                .bounds(cx, by - 24, CARD_W - 40, 20).build();
        this.addRenderableWidget(loadButton);
        webButton = Button.builder(Component.literal("Web"), b -> report(core.actions().profileOpen(nameBox.getValue().strip())))
                .bounds(cx + CARD_W - 38, by - 24, 38, 20).build();
        this.addRenderableWidget(webButton);

        int kx = contentX() + 10;
        int ky = bodyTop() + 92;
        keyBox = new EditBox(f, kx, ky, Math.max(120, contentW() - 20 - 64), 18, Component.literal("API key"));
        keyBox.setMaxLength(64);
        keyBox.setHint(Component.literal("Paste your Hypixel API key"));
        this.addRenderableWidget(keyBox);
        saveKeyButton = Button.builder(Component.literal("Save key"), b -> saveKey())
                .bounds(kx + keyBox.getWidth() + 4, ky - 1, 60, 20).build();
        this.addRenderableWidget(saveKeyButton);

        if (!autoLoadDone) {
            autoLoadDone = true;
            if (!initialName.isEmpty()) {
                load(false);
            }
        }
    }

    // ---- actions ----

    private void load(boolean force) {
        String name = nameBox.getValue().strip();
        ActionResult check = core.actions().pvCheckName(name);
        if (!check.ok()) {
            report(check);
            return;
        }
        status = "";
        scroll = 0;
        profileIndex = -1;
        core.profiles().load(name, force, null);
    }

    private void saveKey() {
        ActionResult r = core.actions().pvKeySet(keyBox.getValue().strip());
        keyBox.setValue("");
        report(r);
        if (r.ok() && !nameBox.getValue().isBlank()) {
            load(false);
        }
    }

    private void report(ActionResult r) {
        status = r.message();
        statusGood = r.ok();
    }

    // ---- state helpers ----

    private boolean noKey() {
        return !core.profiles().keys().present();
    }

    private Profile current(ProfileService.View v) {
        Profiles ps = v.profiles();
        if (ps == null || ps.profiles().isEmpty()) {
            return null;
        }
        if (!v.name().equals(shownProfilesFor)) {
            shownProfilesFor = v.name();
            profileIndex = -1;
        }
        if (profileIndex < 0 || profileIndex >= ps.profiles().size()) {
            Profile sel = ps.selectedOrFirst();
            profileIndex = ps.profiles().indexOf(sel);
        }
        return ps.profiles().get(profileIndex);
    }

    // ---- input ----

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) {
            return true;
        }
        if (event.button() != 0) {
            return false;
        }
        double mx = event.x();
        double my = event.y();
        // tabs
        Tab[] tabs = Tab.values();
        int tw = tabWidth();
        for (int i = 0; i < tabs.length; i++) {
            if (Ui.inside(mx, my, px + 4 + i * tw, py + 4, tw - 2, TAB_H)) {
                if (tab != tabs[i]) {
                    tab = tabs[i];
                    scroll = 0;
                }
                return true;
            }
        }
        // profile chips
        ProfileService.View v = core.profiles().view();
        Profiles ps = v.profiles();
        if (ps != null) {
            int by = py + ph - BOTTOM_H - 4;
            if (Ui.inside(mx, my, px + 56, by, 12, 16)) {
                chipOffset = Math.max(0, chipOffset - 1);
                return true;
            }
            if (Ui.inside(mx, my, px + 70, by, 12, 16)) {
                chipOffset = Math.min(Math.max(0, ps.profiles().size() - 1), chipOffset + 1);
                return true;
            }
            int x = px + 86;
            Font f = this.getFont();
            for (int i = chipOffset; i < ps.profiles().size(); i++) {
                int w = chipWidth(f, ps.profiles().get(i));
                if (x + w > chipsRight()) {
                    break;
                }
                if (Ui.inside(mx, my, x, by, w, 16)) {
                    profileIndex = i;
                    scroll = 0;
                    return true;
                }
                x += w + 3;
            }
        }
        return false;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (nameBox.isFocused() && event.isConfirmation()) {
            load(true);
            return true;
        }
        if (keyBox.visible && keyBox.isFocused() && event.isConfirmation()) {
            saveKey();
            return true;
        }
        if (nameBox.isFocused() && !event.isEscape() && nameBox.keyPressed(event)) {
            return true;
        }
        if (keyBox.visible && keyBox.isFocused() && !event.isEscape() && keyBox.keyPressed(event)) {
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (nameBox.isFocused() && nameBox.charTyped(event)) {
            return true;
        }
        if (keyBox.visible && keyBox.isFocused() && keyBox.charTyped(event)) {
            return true;
        }
        return super.charTyped(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        scroll = Math.max(0, Math.min(maxScroll, scroll + (int) Math.round(-scrollY * 14)));
        return true;
    }

    @Override
    public void onClose() {
        Minecraft.getInstance().setScreenAndShow(parent);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ---- drawing ----

    private int tabWidth() {
        return (pw - 8) / Tab.values().length;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        // everything is drawn in extractRenderState so the order stays known
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float pt) {
        Font f = this.getFont();
        ProfileService.View v = core.profiles().view();
        Profile profile = current(v);
        boolean noKey = noKey();
        keyBox.visible = noKey;
        saveKeyButton.visible = noKey;
        loadButton.active = !core.profiles().busy() && !noKey;
        webButton.active = !nameBox.getValue().isBlank();

        g.fill(0, 0, this.width, this.height, 0xB0000000);
        bevel(g, px, py, pw, ph, BG);
        drawTabs(g, f, mx, my);
        drawPlayerCard(g, f, v, profile, mx, my);
        drawContent(g, f, v, profile, noKey);
        drawBottom(g, f, v, profile);
        super.extractRenderState(g, mx, my, pt);
    }

    private static void bevel(GuiGraphicsExtractor g, int x, int y, int w, int h, int fill) {
        g.fill(x, y, x + w, y + h, EDGE_DARK);
        g.fill(x, y, x + w - 1, y + h - 1, EDGE_LIGHT);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, fill);
    }

    private void drawTabs(GuiGraphicsExtractor g, Font f, int mx, int my) {
        Tab[] tabs = Tab.values();
        int tw = tabWidth();
        for (int i = 0; i < tabs.length; i++) {
            int x = px + 4 + i * tw;
            boolean sel = tabs[i] == tab;
            boolean hot = Ui.inside(mx, my, x, py + 4, tw - 2, TAB_H);
            g.fill(x, py + 4, x + tw - 2, py + 4 + TAB_H, sel ? HEADER : (hot ? 0xFFBDBDBD : TAB));
            Ui.border(g, x, py + 4, tw - 2, TAB_H, sel ? EDGE_DARK : PANEL_EDGE);
            Optional<ItemStack> icon = icon(iconId(tabs[i]));
            int tx = x + 4;
            if (icon.isPresent()) {
                g.item(icon.get(), x + 3, py + 4 + 3);
                tx = x + 22;
            }
            if (tw >= 80 || icon.isEmpty()) {
                g.text(f, Ui.trim(f, tabs[i].label, tw - (tx - x) - 4), tx, py + 4 + 7, sel ? HEADER_TEXT : TEXT, false);
            }
        }
    }

    private static String iconId(Tab t) {
        return switch (t) {
            case GENERAL -> "nether_star";
            case SKILLS -> "diamond_pickaxe";
            case DUNGEONS -> "wither_skeleton_skull";
            case SLAYER -> "diamond_sword";
            case EQUIPMENT -> "diamond_chestplate";
            case PETS -> "bone";
            case ACCESSORIES -> "emerald";
        };
    }

    private static Optional<ItemStack> icon(String id) {
        return ICONS.computeIfAbsent(id, key -> {
            Identifier ident = Identifier.tryParse("minecraft:" + key);
            if (ident == null) {
                return Optional.empty();
            }
            return BuiltInRegistries.ITEM.getOptional(ident).map(item -> new ItemStack(item)).filter(s -> !s.isEmpty());
        });
    }

    // ---- player card ----

    private void drawPlayerCard(GuiGraphicsExtractor g, Font f, ProfileService.View v, Profile profile, int mx, int my) {
        int x = px + 8;
        int top = bodyTop();
        int bottom = bodyBottom() - 50;
        g.fill(x, top, x + CARD_W, bottom, PANEL);
        Ui.border(g, x, top, CARD_W, bottom - top, PANEL_EDGE);
        String title = profile != null ? "SkyBlock Level " + profile.member().skyblockLevel() : "SkyBlock Level -";
        g.text(f, Ui.trim(f, title, CARD_W - 8), x + 4, top + 4, HEADER_TEXT, false);
        String name = v.name().isEmpty() ? "No player" : v.name();
        g.text(f, Ui.trim(f, name, CARD_W - 8), x + 4, top + 16, TEXT, false);
        int ry = top + 30;
        int rh = bottom - ry - 4;
        if (rh < 30) {
            return;
        }
        boolean drawn = false;
        UUID id = uuidOf(v.uuid());
        if (id != null && !renderFailed) {
            try {
                drawn = drawPlayer(g, id, x + 4, ry, x + CARD_W - 4, ry + rh, mx, my);
            } catch (RuntimeException e) {
                renderFailed = true;
            }
        }
        if (!drawn) {
            g.text(f, "?", x + CARD_W / 2 - 3, ry + rh / 2 - 4, MUTED, false);
        }
    }

    private static UUID uuidOf(String hex) {
        if (hex == null || hex.length() != 32) {
            return null;
        }
        try {
            return UUID.fromString(hex.replaceFirst("(\\p{XDigit}{8})(\\p{XDigit}{4})(\\p{XDigit}{4})(\\p{XDigit}{4})(\\p{XDigit}+)", "$1-$2-$3-$4-$5"));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /**
     * 3D model when the player is loaded in the current world (the game already has their skin and model then);
     * otherwise the player's head, with the skin fetched by the game's own skin system. Never uses the session.
     */
    private boolean drawPlayer(GuiGraphicsExtractor g, UUID id, int x1, int y1, int x2, int y2, int mx, int my) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) {
            Player entity = mc.level.getPlayerByUUID(id);
            if (entity != null) {
                InventoryScreen.extractEntityInInventoryFollowsMouse(g, x1, y1, x2, y2, (int) ((y2 - y1) * 0.4), 0.0625f,
                        (float) mx, (float) my, entity);
                return true;
            }
        }
        if (mc.playerSkinRenderCache() != null) {
            PlayerSkin skin = mc.playerSkinRenderCache().getOrDefault(ResolvableProfile.createUnresolved(id)).playerSkin();
            int size = Math.min(48, Math.min(x2 - x1, y2 - y1));
            PlayerFaceExtractor.extractRenderState(g, skin, (x1 + x2) / 2 - size / 2, y1 + 4, size);
            Font f = this.getFont();
            int ty = y1 + 4 + size + 6;
            for (String line : ItemBrowserScreen.wrap(f, "3D model shows when the player is near you; otherwise the head.", x2 - x1)) {
                if (ty + 9 > y2) {
                    break;
                }
                g.text(f, line, x1, ty, MUTED, false);
                ty += 9;
            }
            return true;
        }
        return false;
    }

    // ---- content ----

    private void drawContent(GuiGraphicsExtractor g, Font f, ProfileService.View v, Profile profile, boolean noKey) {
        int x = contentX();
        int y = bodyTop();
        int w = contentW();
        int h = bodyBottom() - y;
        g.fill(x, y, x + w, y + h, 0xFFD2D2D2);
        Ui.border(g, x, y, w, h, PANEL_EDGE);

        if (noKey) {
            drawKeySetup(g, f, x, y, w);
            return;
        }
        String banner = null;
        int bannerColor = TEXT;
        if (v.phase() == ProfileService.Phase.LOADING) {
            banner = "Loading" + ".".repeat((int) (System.currentTimeMillis() / 400 % 4));
            bannerColor = HEADER_TEXT;
        } else if (v.phase() == ProfileService.Phase.ERROR) {
            banner = v.message();
            bannerColor = BAD;
        } else if (!status.isEmpty()) {
            banner = status;
            bannerColor = statusGood ? GOOD : BAD;
        }
        int top = y + 4;
        if (banner != null) {
            g.text(f, Ui.trim(f, banner, w - 12), x + 6, top + 1, bannerColor, false);
            top += 13;
        }
        if (profile == null) {
            if (v.phase() == ProfileService.Phase.IDLE) {
                g.text(f, "Type a player name and press Load Status.", x + 6, top + 4, MUTED, false);
            }
            return;
        }
        String key = tab + "|" + profile.id() + "|" + v.loadedAt() + "|" + v.levels().hasSkills();
        if (!key.equals(sectionsKey)) {
            sectionsKey = key;
            sections = ProfileSections.build(tab, profile, v.levels());
        }
        int cx = x + 4;
        int cw = w - 8;
        int ch = y + h - top - 3;
        int[] total = new int[1];
        List<Placed> placed = layout(f, sections, cw, total);
        maxScroll = Math.max(0, total[0] - ch);
        scroll = Math.min(scroll, maxScroll);
        g.enableScissor(cx, top, cx + cw, top + ch);
        for (Placed p : placed) {
            drawSection(g, f, p, cx, top - scroll);
        }
        g.disableScissor();
        if (maxScroll > 0) {
            int barH = Math.max(12, ch * ch / (ch + maxScroll));
            int barY = top + (ch - barH) * scroll / maxScroll;
            g.fill(x + w - 4, top, x + w - 2, top + ch, BAR_BG);
            g.fill(x + w - 4, barY, x + w - 2, barY + barH, BAR);
        }
    }

    private record Placed(Section section, int x, int y, int w, int h) {}

    private static int sectionHeight(Section s) {
        int h = 16;
        for (Line l : s.lines()) {
            h += LINE_H + (l.progress() >= 0 ? BAR_H + 1 : 0);
        }
        return h + 3;
    }

    private static List<Placed> layout(Font f, List<Section> list, int width, int[] totalHeight) {
        int cols = list.size() > 1 && width >= 340 ? 2 : 1;
        int gap = 4;
        int colW = (width - 10 - gap * (cols - 1)) / cols;
        int[] heights = new int[cols];
        List<Placed> out = new ArrayList<>();
        for (Section s : list) {
            int c = 0;
            for (int i = 1; i < cols; i++) {
                if (heights[i] < heights[c]) {
                    c = i;
                }
            }
            int h = sectionHeight(s);
            out.add(new Placed(s, c * (colW + gap), heights[c], colW, h));
            heights[c] += h + gap;
        }
        int max = 0;
        for (int h : heights) {
            max = Math.max(max, h);
        }
        totalHeight[0] = max;
        return out;
    }

    private void drawSection(GuiGraphicsExtractor g, Font f, Placed p, int ox, int oy) {
        int x = ox + p.x();
        int y = oy + p.y();
        g.fill(x, y, x + p.w(), y + p.h(), PANEL);
        Ui.border(g, x, y, p.w(), p.h(), PANEL_EDGE);
        g.fill(x + 1, y + 1, x + p.w() - 1, y + 14, HEADER);
        g.text(f, Ui.trim(f, p.section().title(), p.w() - 8), x + 5, y + 4, HEADER_TEXT, false);
        int ly = y + 17;
        for (Line l : p.section().lines()) {
            int color = switch (l.tone()) {
                case GOOD -> GOOD;
                case BAD -> BAD;
                case MUTED -> MUTED;
                default -> TEXT;
            };
            int valueW = l.value().isEmpty() ? 0 : f.width(l.value());
            int labelMax = p.w() - 12 - (valueW == 0 ? 0 : valueW + 8);
            g.text(f, Ui.trim(f, l.label(), Math.max(20, labelMax)), x + 5, ly, l.tone() == ProfileSections.Tone.MUTED ? MUTED : TEXT, false);
            if (valueW > 0) {
                g.text(f, l.value(), x + p.w() - 5 - valueW, ly, color, false);
            }
            ly += LINE_H;
            if (l.progress() >= 0) {
                int bw = p.w() - 10;
                g.fill(x + 5, ly, x + 5 + bw, ly + BAR_H, BAR_BG);
                g.fill(x + 5, ly, x + 5 + (int) Math.round(bw * Math.max(0, Math.min(1, l.progress()))), ly + BAR_H, BAR);
                ly += BAR_H + 1;
            }
        }
    }

    private void drawKeySetup(GuiGraphicsExtractor g, Font f, int x, int y, int w) {
        g.fill(x + 6, y + 6, x + w - 6, y + 20, HEADER);
        g.text(f, "Hypixel API key needed", x + 11, y + 10, HEADER_TEXT, false);
        String[] text = {
                "The viewer reads SkyBlock data from the official Hypixel API with your own key.",
                "1. Open developer.hypixel.net and create a key for your account.",
                "2. Paste it below (or use /pv key <key> in chat) and press Save key.",
                "The key stays on this computer in its own file, is sent only to api.hypixel.net,",
                "and is never put in config backups. Skytop never uses your Minecraft login."};
        int ty = y + 26;
        for (String t : text) {
            for (String line : ItemBrowserScreen.wrap(f, t, w - 24)) {
                g.text(f, line, x + 11, ty, TEXT, false);
                ty += 10;
            }
        }
        if (!status.isEmpty()) {
            g.text(f, Ui.trim(f, status, w - 24), x + 11, keyBox.getY() + 26, statusGood ? GOOD : BAD, false);
        }
    }

    // ---- bottom bar ----

    private int chipsRight() {
        return px + pw - 8 - Math.min(180, pw / 3);
    }

    private int chipWidth(Font f, Profile p) {
        return f.width(p.name()) + 10;
    }

    private void drawBottom(GuiGraphicsExtractor g, Font f, ProfileService.View v, Profile profile) {
        int by = py + ph - BOTTOM_H - 4;
        g.fill(px + 4, by - 3, px + pw - 4, py + ph - 4, 0xFFB4B4B4);
        Ui.border(g, px + 4, by - 3, pw - 8, BOTTOM_H + 3, PANEL_EDGE);
        g.text(f, "Profile", px + 9, by + 4, TEXT, false);
        Profiles ps = v.profiles();
        if (ps == null) {
            return;
        }
        g.fill(px + 56, by, px + 68, by + 16, TAB);
        g.text(f, "<", px + 60, by + 4, TEXT, false);
        g.fill(px + 70, by, px + 82, by + 16, TAB);
        g.text(f, ">", px + 74, by + 4, TEXT, false);
        int x = px + 86;
        for (int i = chipOffset; i < ps.profiles().size(); i++) {
            Profile p = ps.profiles().get(i);
            int w = chipWidth(f, p);
            if (x + w > chipsRight()) {
                break;
            }
            boolean sel = i == profileIndex;
            g.fill(x, by, x + w, by + 16, sel ? HEADER : TAB);
            Ui.border(g, x, by, w, 16, sel ? EDGE_DARK : PANEL_EDGE);
            g.text(f, p.name(), x + 5, by + 4, sel ? HEADER_TEXT : TEXT, false);
            x += w + 3;
        }
        if (profile != null) {
            String right = v.name() + "  -  " + profile.name() + (profile.gameMode().equals("normal") ? "" : " (" + profile.gameMode().toLowerCase(Locale.ROOT) + ")");
            int rw = chipsRight() + 4;
            g.text(f, Ui.trim(f, right, px + pw - 10 - rw), rw, by + 4, MUTED, false);
        }
    }
}
