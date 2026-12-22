package com.multitiers.client;

import com.multitiers.client.glass.Glass;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
//? if >=1.21.9
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import static com.multitiers.client.UiTheme.*;

/**
 * One glass window shared by every MultiTiers settings page: a sidebar with the pages,
 * a header with back/forward, the page title, an optional filter and a close button.
 */
public abstract class MultiTiersWindowScreen extends Screen {
    public enum Page { NAMETAG, PROFILE, PRIORITIES, COLORS, SEARCH }

    private record Nav(Page page, String key) {}
    private record NavGroup(String key, Nav[] items) {}
    private static final NavGroup[] NAV = {
            new NavGroup("nav.group.settings", new Nav[]{
                    new Nav(Page.NAMETAG, "nav.nametag"),
                    new Nav(Page.PROFILE, "nav.profile"),
                    new Nav(Page.PRIORITIES, "nav.priorities"),
                    new Nav(Page.COLORS, "nav.colors")}),
            new NavGroup("nav.group.tools", new Nav[]{
                    new Nav(Page.SEARCH, "nav.search")}),
    };

    // Back/forward history of the pages visited since the window was opened.
    private static final List<Page> HISTORY = new ArrayList<>();
    private static int historyIndex = -1;

    protected record Rect(int x, int y, int w, int h) {
        int right() { return x + w; }
        int bottom() { return y + h; }
    }
    private record PlacedNav(Nav nav, Rect rect) {}

    /** Hides Screen.font, so every page draws and measures with the interface style's font. */
    protected final Font font = uiFont();
    protected final Screen root;
    protected final Page page;
    protected EditBox filterField;
    protected String filter = "";

    protected MultiTiersWindowScreen(Screen root, Page page) {
        super(Component.literal("MultiTiers"));
        this.root = root;
        this.page = page;
    }

    static void resetHistory(Page start) {
        HISTORY.clear();
        HISTORY.add(start);
        historyIndex = 0;
    }

    protected abstract String title();
    protected abstract void renderContent(GuiGraphics ctx, Rect area, int mouseX, int mouseY, float delta);
    protected boolean hasFilter() { return false; }
    /** The page shown right now; a scrolling page reports the section in view. */
    protected Page currentPage() { return page; }
    /** Lets a page that holds several sections scroll to one instead of opening a new screen. */
    protected boolean showSection(Page target) { return false; }
    protected boolean contentClicked(double mx, double my, int button, Rect area) { return false; }
    /** True while the page shows a dropdown: clicks then go to it alone, not to the search, nav or filter. */
    protected boolean popupOpen() { return false; }
    protected boolean contentScrolled(double mouseX, double mouseY, double amount, Rect area) { return false; }
    protected void onFilterChanged() {}

    protected Rect window() {
        int w = Math.max(1, Math.min(width - 24, 920));
        return new Rect((width - w) / 2, 12, w, Math.max(1, height - 24));
    }

    /**
     * The sidebar is as wide as its longest label at the current GUI scale. When that would
     * leave the page too little room (large GUI scale or small window) it shows icons only.
     */
    protected int sidebarWidth() {
        if (iconOnlySidebar()) return 38;
        return Math.min(widestNavLabel() + 48, window().w() * 2 / 5);
    }

    private int widestNavLabel() {
        int widest = font.width("MultiTiers 1.0");
        for (NavGroup group : NAV) {
            widest = Math.max(widest, font.width(t(group.key()).toUpperCase(Locale.ROOT)) - 24);
            for (Nav nav : group.items()) widest = Math.max(widest, font.width(t(nav.key())));
        }
        return widest;
    }

    private boolean iconOnlySidebar() { return window().w() - (widestNavLabel() + 48) < 280; }

    /** Headings are drawn at 2x only at GUI scale 1-2; at 3+ the game already enlarges everything. */
    private boolean largeHeadings() {
        return minecraft == null || minecraft.getWindow().getGuiScale() <= 2;
    }

    protected Rect content() {
        Rect r = window();
        int x = r.x() + sidebarWidth() + 16;
        return new Rect(x, r.y() + 48, Math.max(1, r.right() - 16 - x), Math.max(1, r.h() - 60));
    }

    private Rect filterRect() {
        Rect r = window();
        int w = Math.min(180, content().w() / 3);
        return new Rect(r.right() - 38 - w, r.y() + 12, w, 20);
    }
    private Rect closeRect() { Rect r = window(); return new Rect(r.right() - 32, r.y() + 12, 20, 20); }
    private Rect backRect() { Rect c = content(); return new Rect(c.x() - 4, window().y() + 12, 20, 20); }
    private Rect forwardRect() { Rect b = backRect(); return new Rect(b.right() + 4, b.y(), 20, 20); }

    /** The floating panel with the pages; it ends where the header and content begin. */
    private Rect sidebar() { Rect r = window(); return new Rect(r.x() + 6, r.y() + 6, sidebarWidth() - 6, Math.max(1, r.h() - 12)); }

    private List<PlacedNav> navLayout() {
        Rect side = sidebar();
        List<PlacedNav> placed = new ArrayList<>();
        int y = side.y() + 44;
        for (NavGroup group : NAV) {
            y += 14; // group label
            for (Nav nav : group.items()) {
                placed.add(new PlacedNav(nav, new Rect(side.x() + 4, y, side.w() - 8, 22)));
                y += 24;
            }
            y += 10;
        }
        return placed;
    }

    @Override protected void init() {
        filterField = null;
        if (hasFilter()) {
            Rect f = filterRect();
            filterField = new EditBox(font, f.x() + 22, f.y() + 6, f.w() - 28, 12, Component.literal(t("filter")));
            filterField.setBordered(false);
            filterField.setValue(filter);
            filterField.setResponder(value -> {
                filter = value;
                onFilterChanged();
            });
            addRenderableWidget(filterField);
        }
    }

    @Override public void renderBackground(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
        if (minecraft != null && minecraft.level == null) renderPanorama(ctx, delta);
        backdrop(ctx, width, height);
        //? if <1.21.6
        //drawScreen(ctx, mouseX, mouseY, delta);
    }

    @Override public void render(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
        // Before 1.21.6 Screen.render() draws the background itself, so the screen is drawn there.
        //? if >=1.21.6
        drawScreen(ctx, mouseX, mouseY, delta);
        super.render(ctx, mouseX, mouseY, delta);
    }

    private void drawScreen(GuiGraphics ctx, int mouseX, int mouseY, float delta) {
        Rect r = window();
        Rect side = sidebar();
        pane(ctx, r.x(), r.y(), r.w(), r.h());
        bar(ctx, side.x(), side.y(), side.w(), side.h(), CARD_RADIUS);
        bar(ctx, side.right() + 6, r.y() + 6, r.right() - 6 - (side.right() + 6), 32, 16);

        if (iconOnlySidebar()) textCentered(ctx, font, "M", side.x() + side.w() / 2, r.y() + 20, TEXT);
        else drawScaled(ctx, "MULTITIERS", side.x() + 12, r.y() + 20, side.w() - 24, TEXT);

        int labelY = side.y() + 44;
        List<PlacedNav> placed = navLayout();
        Page current = currentPage();
        int index = 0;
        for (NavGroup group : NAV) {
            if (!iconOnlySidebar()) {
                text(ctx, font, font.plainSubstrByWidth(t(group.key()).toUpperCase(Locale.ROOT), side.w() - 18),
                        side.x() + 12, labelY + 2, TEXT_3);
            } else {
                ctx.fill(side.x() + 8, labelY + 5, side.right() - 8, labelY + 6, LINE);
            }
            for (int i = 0; i < group.items().length; i++, index++) {
                PlacedNav p = placed.get(index);
                Rect b = p.rect();
                boolean selected = p.nav().page() == current;
                boolean hover = inside(mouseX, mouseY, b.x(), b.y(), b.w(), b.h());
                if (selected) control(ctx, b.x(), b.y(), b.w(), b.h(), hover);
                else if (hover) hoverFill(ctx, b.x(), b.y(), b.w(), b.h());
                int iconColor = selected ? ACCENT : hover ? TEXT : TEXT_2;
                navIcon(ctx, p.nav().page(), b.x() + (iconOnlySidebar() ? 6 : 8), b.y() + 5, iconColor);
                if (!iconOnlySidebar()) {
                    String name = font.plainSubstrByWidth(t(p.nav().key()), b.w() - 32);
                    if (selected) text(ctx, font, name, b.x() + 26, b.y() + 7, TEXT);
                    else text(ctx, font, name, b.x() + 26, b.y() + 7, hover ? TEXT : TEXT_2);
                } else if (hover) {
                    com.multitiers.client.compat.Compat.tooltip(ctx, font, Component.literal(t(p.nav().key())), mouseX, mouseY);
                }
            }
            labelY = placed.get(index - 1).rect().bottom() + 12;
        }

        // Footer of the sidebar: who is signed in and the mod version. On a short window it shrinks
        // from 40 to 30 pixels to stay below the last page button, and is left out when that is not enough.
        int footerY = Math.max(side.bottom() - 40, placed.get(placed.size() - 1).rect().bottom());
        int footerH = side.bottom() - footerY;
        if (footerH >= 30) {
            ctx.fill(side.x() + 8, footerY, side.right() - 8, footerY + 1, LINE);
            if (!iconOnlySidebar()) {
                String name = minecraft != null ? minecraft.getUser().getName() : "";
                int nameY = footerY + (footerH - 22) / 2;
                text(ctx, font, font.plainSubstrByWidth(name, side.w() - 18), side.x() + 12, nameY, TEXT);
                text(ctx, font, font.plainSubstrByWidth("MultiTiers 1.0", side.w() - 18), side.x() + 12, nameY + 12, TEXT_3);
            }
        }

        // Header.
        Rect back = backRect(), forward = forwardRect(), close = closeRect();
        boolean canBack = historyIndex > 0;
        boolean canForward = historyIndex >= 0 && historyIndex < HISTORY.size() - 1;
        headerIcon(ctx, back, "←", Icon.CHEVRON_LEFT, canBack, mouseX, mouseY);
        headerIcon(ctx, forward, "→", Icon.CHEVRON_RIGHT, canForward, mouseX, mouseY);
        int titleX = forward.right() + 10;
        int titleRight = hasFilter() ? filterRect().x() - 12 : close.x() - 12;
        drawScaled(ctx, title(), titleX, r.y() + 18, titleRight - titleX, TEXT);
        headerIcon(ctx, close, "✕", Icon.X, true, mouseX, mouseY);
        if (filterField != null) {
            Rect f = filterRect();
            control(ctx, f.x(), f.y(), f.w(), f.h(), filterField.isFocused());
            searchIcon(ctx, f.x() + 7, f.y() + 5, TEXT_2);
            placeholder(ctx, filterField, t("filter"));
        }

        renderContent(ctx, content(), mouseX, mouseY, delta);
    }

    /** Draws a heading at 2x when it fits, otherwise at normal size. */
    private void drawScaled(GuiGraphics ctx, String value, int x, int y, int maxWidth, int color) {
        if (maxWidth <= 0) return;
        if (largeHeadings() && headingFont().width(value) * 2 <= maxWidth) {
            com.multitiers.client.compat.Compat.push(ctx);
            com.multitiers.client.compat.Compat.translate(ctx, x, y - 4);
            com.multitiers.client.compat.Compat.scale(ctx, 2.0F);
            text(ctx, headingFont(), value, 0, 0, color);
            com.multitiers.client.compat.Compat.pop(ctx);
        } else {
            text(ctx, font, font.plainSubstrByWidth(value, maxWidth), x, y, color);
        }
    }

    private void headerIcon(GuiGraphics ctx, Rect b, String glyph, Icon icon, boolean enabled, int mx, int my) {
        boolean hover = enabled && inside(mx, my, b.x(), b.y(), b.w(), b.h());
        control(ctx, b.x(), b.y(), b.w(), b.h(), hover);
        int color = !enabled ? TEXT_3 : hover ? TEXT : TEXT_2;
        if (modern()) icon(ctx, icon, b.x() + 4, b.y() + 4, color);
        else textCentered(ctx, font, glyph, b.x() + b.w() / 2, b.y() + 6, color);
    }

    //? if >=1.21.9 {
    @Override public boolean mouseClicked(MouseButtonEvent click, boolean doubled) {
        double mx = click.x();
        double my = click.y();
        int button = click.button();
    //?} else
    //@Override public boolean mouseClicked(double mx, double my, int button) {
        if (popupOpen()) { contentClicked(mx, my, button, content()); return true; }
        if (filterField != null) {
            Rect f = filterRect();
            if (inside(mx, my, f.x(), f.y(), f.w(), f.h())) {
                filterField.setFocused(true);
                setFocused(filterField);
                //? if >=1.21.9 {
                return super.mouseClicked(click, doubled);
                //?} else
                //return super.mouseClicked(mx, my, button);
            }
            filterField.setFocused(false);
            setFocused(null);
        }
        if (button == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT) {
            for (PlacedNav p : navLayout()) {
                Rect b = p.rect();
                if (inside(mx, my, b.x(), b.y(), b.w(), b.h())) { navigate(p.nav().page()); return true; }
            }
            Rect back = backRect(), forward = forwardRect(), close = closeRect();
            if (inside(mx, my, back.x(), back.y(), back.w(), back.h())) { goBack(); return true; }
            if (inside(mx, my, forward.x(), forward.y(), forward.w(), forward.h())) { goForward(); return true; }
            if (inside(mx, my, close.x(), close.y(), close.w(), close.h())) { onClose(); return true; }
        }
        if (contentClicked(mx, my, button, content())) return true;
        return true;
    }

    @Override public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (contentScrolled(mouseX, mouseY, verticalAmount, content())) return true;
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    protected void navigate(Page target) {
        if (minecraft == null || target == currentPage()) return;
        if (target == Page.SEARCH) {
            minecraft.setScreen(new PlayerSearchScreen(this));
            return;
        }
        while (HISTORY.size() > historyIndex + 1) HISTORY.remove(HISTORY.size() - 1);
        HISTORY.add(target);
        historyIndex = HISTORY.size() - 1;
        open(target);
    }

    private void goBack() {
        if (historyIndex <= 0) return;
        historyIndex--;
        open(HISTORY.get(historyIndex));
    }

    private void goForward() {
        if (historyIndex < 0 || historyIndex >= HISTORY.size() - 1) return;
        historyIndex++;
        open(HISTORY.get(historyIndex));
    }

    private void open(Page target) {
        if (minecraft == null || showSection(target)) return;
        minecraft.setScreen(new MultiTiersMenuScreen(root, target));
    }

    /** Thin rounded scroll bar just right of the content area. */
    protected void drawScrollBar(GuiGraphics ctx, Rect area, int scroll, int maxScroll) {
        if (maxScroll <= 0) return;
        int x = area.right() + 6;
        int trackH = Math.max(1, area.h());
        int thumbH = Math.max(16, trackH * trackH / (trackH + maxScroll));
        int thumbY = area.y() + (trackH - thumbH) * scroll / maxScroll;
        roundRect(ctx, x, area.y(), 2, trackH, 1, LINE);
        roundRect(ctx, x, thumbY, 2, thumbH, 1, TEXT_3);
    }

    @Override public void removed() {
        super.removed();
        Glass.release();
    }

    @Override public void onClose() { if (minecraft != null) minecraft.setScreen(root); }
    @Override public boolean isPauseScreen() { return false; }
}
