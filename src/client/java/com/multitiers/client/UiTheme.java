package com.multitiers.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;

/**
 * Shared look for every MultiTiers screen: flat dark grey translucent surfaces,
 * square corners, hairline edges and three text roles.
 */
public final class UiTheme {
    private UiTheme() {}

    // Backdrop is 80% transparent, panels 60% transparent; colors ~18% darker than the first theme.
    public static final int BACKDROP = 0x33040506;
    public static final int SURFACE = 0x66121417;
    public static final int RAISED = 0x4D22262B;
    public static final int HOVER = 0x66383D44;
    public static final int PRESSED = 0x80474C53;
    public static final int LINE = 0x2EFFFFFF;
    public static final int LINE_STRONG = 0x4DFFFFFF;
    public static final int HIGHLIGHT = 0x1FFFFFFF;

    // Text roles.
    public static final int TEXT = 0xFFF0F2F4;
    public static final int TEXT_2 = 0xFFB4BAC2;
    public static final int TEXT_3 = 0xFF838A93;

    /** Dark grey accent: selected tab, switches that are on, top priority row. */
    public static final int ACCENT = 0xFF9EA5AE;
    public static final int DANGER = 0xFFE5645A;
    public static final int GOLD = 0xFFE8C267;

    public static final int RADIUS = 4;

    public enum Kind { PRIMARY, SECONDARY, DANGER }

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

    /** Flat translucent surface with a hairline rim. */
    public static void glass(GuiGraphics ctx, int x, int y, int w, int h, int r, int fill, int rim) {
        ctx.fill(x, y, x + w, y + h, fill);
        roundOutline(ctx, x, y, w, h, 0, rim);
    }

    public static void panel(GuiGraphics ctx, int x, int y, int w, int h) {
        glass(ctx, x, y, w, h, RADIUS + 2, SURFACE, LINE);
    }

    /** Small grey pill on the left edge marks the selected item. */
    public static void selectedBar(GuiGraphics ctx, int x, int y, int h) {
        roundRect(ctx, x + 2, y + 4, 2, Math.max(2, h - 8), 1, ACCENT);
    }

    public static void hoverFill(GuiGraphics ctx, int x, int y, int w, int h) {
        roundRect(ctx, x, y, w, h, RADIUS, HOVER);
    }

    public static void button(GuiGraphics ctx, Font tr, int x, int y, int w, int h,
                              String label, Kind kind, boolean hover) {
        int fill = kind == Kind.PRIMARY ? (hover ? PRESSED : HOVER) : (hover ? HOVER : RAISED);
        glass(ctx, x, y, w, h, RADIUS, fill, hover ? LINE_STRONG : LINE);
        int color = kind == Kind.DANGER ? (hover ? DANGER : TEXT_2) : TEXT;
        String shown = tr.plainSubstrByWidth(label, Math.max(0, w - 8));
        ctx.drawString(tr, Component.literal(shown), x + (w - tr.width(shown)) / 2, y + (h - 8) / 2, color);
    }

    /** 22x12 rounded switch; lighter grey track when on. */
    public static void toggle(GuiGraphics ctx, int x, int y, boolean on) {
        roundRect(ctx, x, y, 22, 12, 6, on ? 0xCC8A919A : 0x99353940);
        roundOutline(ctx, x, y, 22, 12, 6, LINE);
        int knobX = on ? x + 12 : x + 2;
        roundRect(ctx, knobX, y + 2, 8, 8, 4, on ? 0xFFFFFFFF : 0xFFA4AAB2);
    }

    /** 11x11 pixel magnifier: a ring and a diagonal handle. */
    public static void searchIcon(GuiGraphics ctx, int x, int y, int color) {
        ctx.fill(x + 2, y, x + 6, y + 1, color);
        ctx.fill(x + 2, y + 7, x + 6, y + 8, color);
        ctx.fill(x, y + 2, x + 1, y + 6, color);
        ctx.fill(x + 7, y + 2, x + 8, y + 6, color);
        ctx.fill(x + 1, y + 1, x + 2, y + 2, color);
        ctx.fill(x + 6, y + 1, x + 7, y + 2, color);
        ctx.fill(x + 1, y + 6, x + 2, y + 7, color);
        ctx.fill(x + 6, y + 6, x + 7, y + 7, color);
        for (int i = 0; i < 4; i++) ctx.fill(x + 7 + i, y + 7 + i, x + 9 + i, y + 9 + i, color);
    }

    /** 9x5 chevron with 2px strokes; points down, or up when the list is open. */
    public static void chevron(GuiGraphics ctx, int x, int y, int color, boolean up) {
        for (int i = 0; i < 5; i++) {
            int row = up ? y + 4 - i : y + i;
            ctx.fill(x + i, row, x + i + 2, row + 1, color);
            ctx.fill(x + 7 - i, row, x + 9 - i, row + 1, color);
        }
    }

    /** 11x12 counter-clockwise arrow with 2px strokes, for "reset to default". */
    public static void resetIcon(GuiGraphics ctx, int x, int y, int color) {
        for (int py = 0; py < 11; py++) {
            for (int px = 0; px < 11; px++) {
                double dx = px - 5, dy = py - 5;
                double d = Math.sqrt(dx * dx + dy * dy);
                if (d < 3.4 || d > 5.4) continue;
                if (dx > 0 && dy < 0) continue; // opening at the top right
                ctx.fill(x + px, y + 1 + py, x + px + 1, y + 2 + py, color);
            }
        }
        // Arrowhead at the top end of the arc, pointing right.
        ctx.fill(x + 6, y, x + 7, y + 5, color);
        ctx.fill(x + 7, y + 1, x + 8, y + 4, color);
        ctx.fill(x + 8, y + 2, x + 9, y + 3, color);
    }

    /** 5x11 grip of eight equal dots, two columns of four. */
    public static void gripIcon(GuiGraphics ctx, int x, int y, int color) {
        for (int row = 0; row < 4; row++) {
            ctx.fill(x, y + row * 3, x + 2, y + row * 3 + 2, color);
            ctx.fill(x + 3, y + row * 3, x + 5, y + row * 3 + 2, color);
        }
    }

    /** 12x12 pixel icons for the sidebar pages. */
    public static void navIcon(GuiGraphics ctx, MultiTiersWindowScreen.Page page, int x, int y, int color) {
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

    /** Grey checkerboard that shows through translucent colors. */
    public static void checker(GuiGraphics ctx, int x, int y, int w, int h) {
        for (int cy = 0; cy < h; cy += 4) {
            for (int cx = 0; cx < w; cx += 4) {
                int c = ((cx + cy) / 4 & 1) == 0 ? 0xFF9A9EA4 : 0xFF5C6066;
                ctx.fill(x + cx, y + cy, x + Math.min(w, cx + 4), y + Math.min(h, cy + 4), c);
            }
        }
    }

    public static void text(GuiGraphics ctx, Font tr, String s, int x, int y, int color) {
        ctx.drawString(tr, Component.literal(s), x, y, color);
    }

    public static void textRight(GuiGraphics ctx, Font tr, String s, int right, int y, int color) {
        ctx.drawString(tr, Component.literal(s), right - tr.width(s), y, color);
    }

    public static void textCentered(GuiGraphics ctx, Font tr, String s, int centerX, int y, int color) {
        ctx.drawString(tr, Component.literal(s), centerX - tr.width(s) / 2, y, color);
    }

    public static boolean inside(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }
}
