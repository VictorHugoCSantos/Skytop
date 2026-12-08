package dev.heartbrokxn.skytop.core.hud;

import com.google.gson.JsonObject;
import com.google.gson.JsonElement;
import dev.heartbrokxn.skytop.core.settings.ColorSetting;
import dev.heartbrokxn.skytop.core.util.Text;

/** Position and look of one HUD element inside one layout. Mutable; always clamped to valid ranges. */
public final class HudElementState {

    public static final int MIN_SCALE = 50;
    public static final int MAX_SCALE = 300;
    public static final int MAX_OFFSET = 4000;

    private boolean enabled = true;
    private HudAnchor anchor = HudAnchor.TOP_LEFT;
    private int offsetX = 4;
    private int offsetY = 4;
    private int scalePercent = 100;
    private int textColor = 0xFFFFFFFF;
    private int backgroundColor = 0xFF000000;
    private int backgroundOpacity = 35;
    private int opacity = 100;
    private boolean shadow = true;

    public HudElementState() {}

    public HudElementState(HudElementState other) {
        copyFrom(other);
    }

    public static HudElementState at(HudAnchor anchor, int offsetX, int offsetY) {
        HudElementState s = new HudElementState();
        s.setAnchor(anchor);
        s.setOffsetX(offsetX);
        s.setOffsetY(offsetY);
        return s;
    }

    public void copyFrom(HudElementState o) {
        this.enabled = o.enabled;
        this.anchor = o.anchor;
        this.offsetX = o.offsetX;
        this.offsetY = o.offsetY;
        this.scalePercent = o.scalePercent;
        this.textColor = o.textColor;
        this.backgroundColor = o.backgroundColor;
        this.backgroundOpacity = o.backgroundOpacity;
        this.opacity = o.opacity;
        this.shadow = o.shadow;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public HudAnchor anchor() {
        return anchor;
    }

    public void setAnchor(HudAnchor anchor) {
        this.anchor = anchor == null ? HudAnchor.TOP_LEFT : anchor;
    }

    public int offsetX() {
        return offsetX;
    }

    public void setOffsetX(int v) {
        this.offsetX = Text.clamp(v, -MAX_OFFSET, MAX_OFFSET);
    }

    public int offsetY() {
        return offsetY;
    }

    public void setOffsetY(int v) {
        this.offsetY = Text.clamp(v, -MAX_OFFSET, MAX_OFFSET);
    }

    public int scalePercent() {
        return scalePercent;
    }

    public void setScalePercent(int v) {
        this.scalePercent = Text.clamp(v, MIN_SCALE, MAX_SCALE);
    }

    public float scale() {
        return scalePercent / 100f;
    }

    /** Text color as ARGB; the alpha channel is replaced by {@link #opacity()} when drawing. */
    public int textColor() {
        return textColor;
    }

    public void setTextColor(int argb) {
        this.textColor = argb | 0xFF000000;
    }

    public int backgroundColor() {
        return backgroundColor;
    }

    public void setBackgroundColor(int argb) {
        this.backgroundColor = argb | 0xFF000000;
    }

    /** 0 = no background, 100 = fully opaque background. */
    public int backgroundOpacity() {
        return backgroundOpacity;
    }

    public void setBackgroundOpacity(int v) {
        this.backgroundOpacity = Text.clamp(v, 0, 100);
    }

    /** Overall opacity of the element in percent (10..100). */
    public int opacity() {
        return opacity;
    }

    public void setOpacity(int v) {
        this.opacity = Text.clamp(v, 10, 100);
    }

    public boolean shadow() {
        return shadow;
    }

    public void setShadow(boolean shadow) {
        this.shadow = shadow;
    }

    /** Final ARGB text color after applying {@link #opacity()}. */
    public int effectiveTextColor() {
        int alpha = Math.round(255 * opacity / 100f);
        return (alpha << 24) | (textColor & 0x00FFFFFF);
    }

    /** Final ARGB background color after applying background and overall opacity. */
    public int effectiveBackgroundColor() {
        int alpha = Math.round(255 * (backgroundOpacity / 100f) * (opacity / 100f));
        return (alpha << 24) | (backgroundColor & 0x00FFFFFF);
    }

    public JsonObject toJson() {
        JsonObject o = new JsonObject();
        o.addProperty("enabled", enabled);
        o.addProperty("anchor", anchor.name());
        o.addProperty("x", offsetX);
        o.addProperty("y", offsetY);
        o.addProperty("scale", scalePercent);
        o.addProperty("textColor", ColorSetting.format(textColor));
        o.addProperty("backgroundColor", ColorSetting.format(backgroundColor));
        o.addProperty("backgroundOpacity", backgroundOpacity);
        o.addProperty("opacity", opacity);
        o.addProperty("shadow", shadow);
        return o;
    }

    /** Reads a state from JSON; missing or invalid fields keep the values of {@code defaults}. */
    public static HudElementState fromJson(JsonElement element, HudElementState defaults) {
        HudElementState s = new HudElementState(defaults);
        if (element == null || !element.isJsonObject()) {
            return s;
        }
        JsonObject o = element.getAsJsonObject();
        if (isBool(o, "enabled")) {
            s.setEnabled(o.get("enabled").getAsBoolean());
        }
        if (isString(o, "anchor")) {
            s.setAnchor(HudAnchor.parse(o.get("anchor").getAsString(), s.anchor()));
        }
        if (isNumber(o, "x")) {
            s.setOffsetX(Text.toIntSaturated(o.get("x").getAsDouble()));
        }
        if (isNumber(o, "y")) {
            s.setOffsetY(Text.toIntSaturated(o.get("y").getAsDouble()));
        }
        if (isNumber(o, "scale")) {
            s.setScalePercent(Text.toIntSaturated(o.get("scale").getAsDouble()));
        }
        if (isString(o, "textColor")) {
            Integer c = ColorSetting.parse(o.get("textColor").getAsString());
            if (c != null) {
                s.setTextColor(c);
            }
        }
        if (isString(o, "backgroundColor")) {
            Integer c = ColorSetting.parse(o.get("backgroundColor").getAsString());
            if (c != null) {
                s.setBackgroundColor(c);
            }
        }
        if (isNumber(o, "backgroundOpacity")) {
            s.setBackgroundOpacity(Text.toIntSaturated(o.get("backgroundOpacity").getAsDouble()));
        }
        if (isNumber(o, "opacity")) {
            s.setOpacity(Text.toIntSaturated(o.get("opacity").getAsDouble()));
        }
        if (isBool(o, "shadow")) {
            s.setShadow(o.get("shadow").getAsBoolean());
        }
        return s;
    }

    private static boolean isBool(JsonObject o, String k) {
        return o.has(k) && o.get(k).isJsonPrimitive() && o.get(k).getAsJsonPrimitive().isBoolean();
    }

    private static boolean isNumber(JsonObject o, String k) {
        if (!o.has(k) || !o.get(k).isJsonPrimitive() || !o.get(k).getAsJsonPrimitive().isNumber()) {
            return false;
        }
        double d = o.get(k).getAsDouble();
        return !Double.isNaN(d) && !Double.isInfinite(d);
    }

    private static boolean isString(JsonObject o, String k) {
        return o.has(k) && o.get(k).isJsonPrimitive() && o.get(k).getAsJsonPrimitive().isString();
    }
}
