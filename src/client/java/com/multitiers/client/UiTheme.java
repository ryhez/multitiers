package com.multitiers.client;

import com.multitiers.client.glass.Glass;
import com.multitiers.client.compat.Compat;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;

/**
 * Shared look for every MultiTiers screen: liquid glass panes and controls over calm translucent
 * cards, and three text roles. While {@link Glass} is not active every shape falls back to a flat
 * translucent fill with square corners and a hairline edge; the Minecraft interface style never starts it.
 */
public final class UiTheme {
    private UiTheme() {}

    // Backdrop is 84% transparent, panels 68% transparent.
    public static final int BACKDROP = 0x29040506;
    public static final int SURFACE = 0x52121417;
    public static final int RAISED = 0x3E22262B;
    public static final int HOVER = 0x52383D44;
    public static final int PRESSED = 0x66474C53;
    public static final int LINE = 0x2EFFFFFF;
    public static final int LINE_STRONG = 0x4DFFFFFF;
    public static final int HIGHLIGHT = 0x19FFFFFF;

    // Text roles.
    public static final int TEXT = 0xFFF0F2F4;
    public static final int TEXT_2 = 0xFFC8CDD4;
    public static final int TEXT_3 = 0xFFA6ACB4;

    /** Active state: icon of the open page, selected list item, top priority row. */
    public static final int ACCENT = 0xFF5AB0FF;
    /** Switches that are on. */
    private static final int ON = 0xFF34C759;
    public static final int DANGER = 0xFFFF7D74;
    public static final int GOLD = 0xFFE8C267;

    public static final int RADIUS = 4;
    public static final int WINDOW_RADIUS = 18;
    /** Setting cards and other calm surfaces. */
    public static final int CARD_RADIUS = 12;

    private static final Glass.Style PANE = new Glass.Style(1, 1, 1, 10);
    private static final Glass.Style BAR = new Glass.Style(1, 0.8F, 0.8F, 3);
    private static final Glass.Style CONTROL = new Glass.Style(0, 1, 1, 2);
    private static final Glass.Style POPUP = new Glass.Style(1, 0.4F, 0.7F, 10);
    private static final Glass.Style FLAT = new Glass.Style(-1, 0, 0, 0);

    public enum Kind { PRIMARY, SECONDARY, DANGER }

    /** Interface style: Modern (glass, Montserrat, Lucide icons) or Minecraft (flat squares, the game's font). */
    static boolean modern() { return MultiTiersConfig.get().modernUi; }

    /** First call of every screen: glass shows the world as it is, flat panels get a dimmed world. */
    static void backdrop(GuiGraphics ctx, int width, int height) {
        if (modern()) Glass.begin(ctx);
        else Glass.release();
        if (!Glass.active()) ctx.fill(0, 0, width, height, BACKDROP);
    }

    /** Fonts of the screens; both are the game's own font in the Minecraft style and follow the GUI scale. */
    private static final class Fonts {
        static final Font TEXT = Compat.uiFont(() -> modern() ? guiScale() : 0);
        static final Font MODERN = Compat.uiFont(Fonts::guiScale);
        static final Font HEADING = Compat.uiFont(() -> modern() ? guiScale() * 2 : 0);

        private static int guiScale() { return (int) Minecraft.getInstance().getWindow().getGuiScale(); }
    }
    static Font uiFont() { return Fonts.TEXT; }
    /** The font an interface style uses, whichever style is on now. */
    static Font styleFont(boolean modern) { return modern ? Fonts.MODERN : Minecraft.getInstance().font; }
    /** For text drawn at 2x: its glyphs have twice the pixels. */
    static Font headingFont() { return Fonts.HEADING; }

    /** Hint of an empty text field; the game's own hint always has a shadow. */
    static void placeholder(GuiGraphics ctx, net.minecraft.client.gui.components.EditBox field, String s) {
        if (field.getValue().isEmpty() && !field.isFocused()) text(ctx, uiFont(), s, field.getX(), field.getY(), TEXT_2);
    }

    /** Lucide icons of the Modern style, in the order of tools/gen_ui_font.py. */
    enum Icon {
        MONITOR, TROPHY, ARROW_UP_DOWN, PALETTE, USER_SEARCH, SEARCH, CHEVRON_LEFT, CHEVRON_RIGHT, X,
        CHEVRON_DOWN, CHEVRON_UP, ROTATE_CCW, GRIP_VERTICAL
    }

    /** Draws a 12x12 icon of the Modern style. */
    static void icon(GuiGraphics ctx, Icon icon, int x, int y, int color) {
        ctx.drawString(uiFont(), Component.literal(String.valueOf((char) (0xF100 + icon.ordinal()))), x, y, color, true);
    }

    /** Translated string from assets/multitiers/lang; follows the game language. */
    public static String t(String key, Object... args) {
        return I18n.get("multitiers.ui." + key, args);
    }

    /** Horizontal inset of a rounded corner on row dy (0 = top row) for radius r. */
    private static int inset(int r, int dy) {
        double d = r - dy - 0.5;
        return (int) Math.round(r - Math.sqrt(Math.max(0, r * r - d * d)));
    }

    public static void roundRect(GuiGraphics ctx, int x, int y, int w, int h, int r, int color) {
        if (r > 0 && Glass.active()) {
            Glass.draw(ctx, x, y, w, h, r, color, FLAT);
            return;
        }
        r = 0; // flat square style: corners are no longer rounded
        for (int dy = 0; dy < r; dy++) {
            int in = inset(r, dy);
            ctx.fill(x + in, y + dy, x + w - in, y + dy + 1, color);
            ctx.fill(x + in, y + h - dy - 1, x + w - in, y + h - dy, color);
        }
        ctx.fill(x, y + r, x + w, y + h - r, color);
    }

    /** One-pixel rounded outline that never overlaps itself, so translucent colors stay even. */
    public static void roundOutline(GuiGraphics ctx, int x, int y, int w, int h, int r, int color) {
        r = 0; // flat square style
        ctx.fill(x + r, y, x + w - r, y + 1, color);
        ctx.fill(x + r, y + h - 1, x + w - r, y + h, color);
        // Side edges skip the top and bottom rows so corner pixels are not drawn twice (brighter dots).
        int edge = Math.max(r, 1);
        ctx.fill(x, y + edge, x + 1, y + h - edge, color);
        ctx.fill(x + w - 1, y + edge, x + w, y + h - edge, color);
        int previous = r; // row 0 joins the straight top edge, which starts at r
        for (int dy = 0; dy < r; dy++) {
            int in = inset(r, dy);
            int end = Math.max(in + 1, previous);
            int top = y + dy;
            int bottom = y + h - dy - 1;
            ctx.fill(x + in, top, x + end, top + 1, color);
            ctx.fill(x + w - end, top, x + w - in, top + 1, color);
            ctx.fill(x + in, bottom, x + end, bottom + 1, color);
            ctx.fill(x + w - end, bottom, x + w - in, bottom + 1, color);
            previous = in;
        }
    }

    /** Calm translucent surface with a hairline rim; it does not bend or blur what is behind it. */
    public static void glass(GuiGraphics ctx, int x, int y, int w, int h, int r, int fill, int rim) {
        if (Glass.active()) {
            Glass.draw(ctx, x, y, w, h, r, fill, new Glass.Style(-1, 0, (rim >>> 24) / 255F, 0));
            return;
        }
        ctx.fill(x, y, x + w, y + h, fill);
        roundOutline(ctx, x, y, w, h, 0, rim);
    }

    /** Setting card on the window. */
    static void card(GuiGraphics ctx, int x, int y, int w, int h) {
        glass(ctx, x, y, w, h, CARD_RADIUS, Glass.active() ? 0x08FFFFFF : RAISED, LINE);
    }

    /** The window itself. */
    public static void pane(GuiGraphics ctx, int x, int y, int w, int h) {
        if (Glass.active()) Glass.draw(ctx, x, y, w, h, WINDOW_RADIUS, 0, PANE);
        else glass(ctx, x, y, w, h, 0, SURFACE, LINE);
    }

    /** Navigation that floats on the window: sidebar and header. */
    public static void bar(GuiGraphics ctx, int x, int y, int w, int h, int r) {
        if (Glass.active()) Glass.draw(ctx, x, y, w, h, r, 0, BAR);
        else glass(ctx, x, y, w, h, 0, RAISED, LINE);
    }

    /** Capsule (or circle, when square) for buttons, tabs and fields; lit when hovered, selected or focused. */
    public static void control(GuiGraphics ctx, int x, int y, int w, int h, boolean lit) {
        if (Glass.active()) Glass.draw(ctx, x, y, w, h, h / 2F, lit ? 0x29FFFFFF : 0x0CFFFFFF, CONTROL);
        else glass(ctx, x, y, w, h, 0, lit ? HOVER : RAISED, lit ? LINE_STRONG : LINE);
    }

    /** Dense frosted glass for dropdowns, which lie over text. */
    public static void popup(GuiGraphics ctx, int x, int y, int w, int h) {
        if (Glass.active()) Glass.draw(ctx, x, y, w, h, 10, 0x9A1C1F23, POPUP);
        else glass(ctx, x, y, w, h, 0, 0xF01C1F23, LINE_STRONG);
    }

    /** Small pill on the left edge marks the selected item. */
    public static void selectedBar(GuiGraphics ctx, int x, int y, int h) {
        roundRect(ctx, x + 2, y + 4, 2, Math.max(2, h - 8), 1, ACCENT);
    }

    public static void hoverFill(GuiGraphics ctx, int x, int y, int w, int h) {
        roundRect(ctx, x, y, w, h, Math.min(h / 2, 10), Glass.active() ? HIGHLIGHT : HOVER);
    }

    public static void button(GuiGraphics ctx, Font tr, int x, int y, int w, int h,
                              String label, Kind kind, boolean hover) {
        if (Glass.active()) {
            control(ctx, x, y, w, h, hover || kind == Kind.PRIMARY);
        } else {
            int fill = kind == Kind.PRIMARY ? (hover ? PRESSED : HOVER) : (hover ? HOVER : RAISED);
            glass(ctx, x, y, w, h, RADIUS, fill, hover ? LINE_STRONG : LINE);
        }
        int color = kind == Kind.DANGER ? DANGER : TEXT;
        String shown = tr.plainSubstrByWidth(label, Math.max(0, w - 8));
        text(ctx, tr, shown, x + (w - tr.width(shown)) / 2, y + (h - 8) / 2, color);
    }

    /** 22x12 switch: green when on. The key names the setting, so its knob can slide after a change. */
    public static void toggle(GuiGraphics ctx, int x, int y, boolean on, String key) {
        float at = slide(SLIDES, key, on, System.nanoTime() / 1_000_000L);
        if (Glass.active()) {
            roundRect(ctx, x, y, 22, 12, 6, 0x33FFFFFF);
            if (at > 0) roundRect(ctx, x, y, 22, 12, 6, Math.round(255 * at) << 24 | ON & 0xFFFFFF);
            Glass.draw(ctx, x + 1 + 10 * at, y + 1, 10, 10, 5, 0xFFFFFFFF, FLAT);
        } else {
            glass(ctx, x, y, 22, 12, 0, on ? ON : 0x7A353940, LINE);
            ctx.fill(x + 2 + Math.round(10 * at), y + 2, x + 10 + Math.round(10 * at), y + 10, 0xFFFFFFFF);
        }
    }

    record Slide(boolean on, long since) {}
    private static final Map<String, Slide> SLIDES = new HashMap<>();
    static final int SLIDE_MS = 180;

    /** Knob position from 0 (off) to 1 (on); a change in mid-slide turns back from where the knob is. */
    static float slide(Map<String, Slide> slides, String key, boolean on, long now) {
        Slide slide = slides.get(key);
        if (slide == null || slide.on() != on) {
            long left = slide == null ? 0 : Math.max(0, SLIDE_MS - (now - slide.since()));
            slide = new Slide(on, slide == null ? now - SLIDE_MS : now - left);
            slides.put(key, slide);
        }
        float t = Math.min(1, (now - slide.since()) / (float) SLIDE_MS);
        t = t * t * (3 - 2 * t);
        return on ? t : 1 - t;
    }

    /** 11x11 magnifier: a square lens and a stepped handle. */
    public static void searchIcon(GuiGraphics ctx, int x, int y, int color) {
        if (modern()) { icon(ctx, Icon.SEARCH, x, y - 1, color); return; }
        roundOutline(ctx, x, y, 8, 8, 0, color);
        ctx.fill(x + 7, y + 7, x + 9, y + 9, color);
        ctx.fill(x + 9, y + 9, x + 11, y + 11, color);
    }

    /** 9x5 chevron with 2px strokes; points down, or up when the list is open. */
    public static void chevron(GuiGraphics ctx, int x, int y, int color, boolean up) {
        if (modern()) { icon(ctx, up ? Icon.CHEVRON_UP : Icon.CHEVRON_DOWN, x - 1, y - 4, color); return; }
        for (int i = 0; i < 5; i++) {
            int row = up ? y + 4 - i : y + i;
            ctx.fill(x + i, row, x + i + 2, row + 1, color);
            ctx.fill(x + 7 - i, row, x + 9 - i, row + 1, color);
        }
    }

    /** 11x12 counter-clockwise square loop with 2px strokes, for "reset to default". */
    public static void resetIcon(GuiGraphics ctx, int x, int y, int color) {
        if (modern()) { icon(ctx, Icon.ROTATE_CCW, x - 1, y, color); return; }
        ctx.fill(x, y + 7, x + 2, y + 10, color);
        ctx.fill(x, y + 10, x + 11, y + 12, color);
        ctx.fill(x + 9, y + 2, x + 11, y + 10, color);
        ctx.fill(x + 6, y + 2, x + 9, y + 4, color);
        // Arrowhead at the top end of the loop, pointing left.
        ctx.fill(x + 5, y, x + 6, y + 6, color);
        ctx.fill(x + 4, y + 1, x + 5, y + 5, color);
        ctx.fill(x + 3, y + 2, x + 4, y + 4, color);
    }

    /** 5x11 grip of eight equal dots, two columns of four. */
    public static void gripIcon(GuiGraphics ctx, int x, int y, int color) {
        if (modern()) { icon(ctx, Icon.GRIP_VERTICAL, x - 4, y, color); return; }
        for (int row = 0; row < 4; row++) {
            ctx.fill(x, y + row * 3, x + 2, y + row * 3 + 2, color);
            ctx.fill(x + 3, y + row * 3, x + 5, y + row * 3 + 2, color);
        }
    }

    /** 12x12 pixel icons for the sidebar pages. */
    public static void navIcon(GuiGraphics ctx, MultiTiersWindowScreen.Page page, int x, int y, int color) {
        if (modern()) {
            icon(ctx, switch (page) {
                case NAMETAG -> Icon.MONITOR;
                case PROFILE -> Icon.TROPHY;
                case PRIORITIES -> Icon.ARROW_UP_DOWN;
                case COLORS -> Icon.PALETTE;
                case SEARCH -> Icon.USER_SEARCH;
            }, x, y, color);
            return;
        }
        switch (page) {
            case NAMETAG -> { // monitor
                roundOutline(ctx, x, y + 1, 12, 8, 0, color);
                ctx.fill(x + 5, y + 9, x + 7, y + 10, color);
                ctx.fill(x + 3, y + 10, x + 9, y + 11, color);
            }
            case PROFILE -> { // pencil
                for (int i = 0; i < 7; i++) ctx.fill(x + 3 + i, y + 7 - i, x + 5 + i, y + 9 - i, color);
                ctx.fill(x + 9, y, x + 12, y + 1, color);
                ctx.fill(x + 11, y, x + 12, y + 3, color);
                ctx.fill(x + 1, y + 9, x + 3, y + 11, color);
                ctx.fill(x, y + 11, x + 2, y + 12, color);
            }
            case PRIORITIES -> { // up and down arrows
                ctx.fill(x + 2, y + 1, x + 4, y + 11, color);
                ctx.fill(x + 1, y + 2, x + 5, y + 3, color);
                ctx.fill(x, y + 3, x + 6, y + 4, color);
                ctx.fill(x + 8, y + 1, x + 10, y + 11, color);
                ctx.fill(x + 7, y + 9, x + 11, y + 10, color);
                ctx.fill(x + 6, y + 8, x + 12, y + 9, color);
            }
            case COLORS -> { // swatches
                ctx.fill(x, y, x + 5, y + 5, color);
                roundOutline(ctx, x + 7, y, 5, 5, 0, color);
                roundOutline(ctx, x, y + 7, 5, 5, 0, color);
                ctx.fill(x + 7, y + 7, x + 12, y + 12, color);
            }
            case SEARCH -> searchIcon(ctx, x, y, color);
        }
    }

    /** Grey text gets lost on clear glass, so the Modern style lightens it. */
    private static int ink(int color) {
        return modern() && (color == TEXT_2 || color == TEXT_3) ? 0xFFE6EAEE : color;
    }

    /** The glass is nearly clear, so text keeps its shadow in both styles. */
    public static void text(GuiGraphics ctx, Font tr, String s, int x, int y, int color) {
        ctx.drawString(tr, Component.literal(s), x, y, ink(color), true);
    }

    public static void textRight(GuiGraphics ctx, Font tr, String s, int right, int y, int color) {
        ctx.drawString(tr, Component.literal(s), right - tr.width(s), y, ink(color), true);
    }

    public static void textCentered(GuiGraphics ctx, Font tr, String s, int centerX, int y, int color) {
        ctx.drawString(tr, Component.literal(s), centerX - tr.width(s) / 2, y, ink(color), true);
    }

    public static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }
}
