package com.multitiers.client;

import com.multitiers.client.nametag.ModeIcons;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.MutableComponent;

import static com.multitiers.client.UiTheme.*;

import com.multitiers.client.UiTheme.Kind;

/**
 * Left/right tierlist priorities: side tabs, a drag-to-reorder list with a mode and a switch per
 * tierlist, and presets. Drawn as a section of the settings list at whatever y it scrolls to.
 */
final class PriorityEditor {
    private static final int TAB_H = 24;
    private static final int ROW_H = 26;
    private static final int PAD = 4;
    private static final int BUTTON_H = 24;
    private static final int BUTTON_W = 88;
    private static final String[] PRESET_KEYS = {"GLOBAL", "CIS", "ELO", "OTHER", "ALL"};
    private static final String[] PRESET_LABELS = {"preset.global", "preset.cis", "preset.elo", "preset.other", "preset.all"};
    private static final String[][] PRESETS = {
            {"GLOBAL", "PvPTiers", "MCTiers", "SubTiers"},
            {"CIS", "ATiers", "MyTiers", "CISTiers"},
            {"ELO", "MCPvP", "PvPHQ"},
            {"OTHER", "NovaTiers"}
    };
    private static final int MENU_W = 116;
    private static final int MENU_ITEM_H = 20;
    private static final int MENU_H = MENU_ITEM_H * PRESET_KEYS.length + 8;

    private final Font tr;
    private boolean leftSide = true;
    private int draggingIndex = -1;
    private int dragTargetIndex = -1;
    private double dragMouseY = -1;
    private double dragOffsetY = 0;
    private boolean dragMoved = false;
    private boolean presetsOpen = false;
    // Mode dropdown of one tierlist row and where it opens.
    private String modeMenu;
    private int modeMenuX, modeMenuY, modeMenuW;
    private static final int MODE_H = 16;
    // Where the editor was drawn last frame; clicks arrive in the same coordinates.
    private int x, y, w, screenWidth;

    PriorityEditor(Font tr) { this.tr = tr; }

    private int rowCount() { return order(MultiTiersConfig.get()).size(); }
    int height() { return TAB_H + 8 + listHeight() + 8 + BUTTON_H; }
    private int listHeight() { return rowCount() * ROW_H + PAD * 2; }
    private int listTop() { return y + TAB_H + 8; }
    private int rowY(int i) { return listTop() + PAD + i * ROW_H; }
    private int buttonY() { return listTop() + listHeight() + 8; }
    private int presetsX() { return x + w - BUTTON_W; }
    private int tabWidth() { return Math.min(112, (w - 4) / 2); }
    private int toggleX() { return x + w - 34; }
    private int menuX() { return Math.max(4, Math.min(screenWidth - MENU_W - 4, presetsX() + BUTTON_W - MENU_W)); }
    private int menuY() { return buttonY() - MENU_H - 4; }
    boolean isDragging() { return draggingIndex >= 0; }
    boolean popupOpen() { return presetsOpen || modeMenu != null; }
    void closePopup() { presetsOpen = false; modeMenu = null; }

    /** Tierlist names, for the settings filter. */
    List<String> tierlists() { return order(MultiTiersConfig.get()); }

    void render(GuiGraphics ctx, int x, int y, int w, int screenWidth, int mouseX, int mouseY) {
        this.x = x; this.y = y; this.w = w; this.screenWidth = screenWidth;
        int hoverY = popupOpen() ? Integer.MIN_VALUE : mouseY;
        int tabW = tabWidth();
        drawTab(ctx, x, tabW, t("side.left"), leftSide, mouseX, hoverY);
        drawTab(ctx, x + tabW + 4, tabW, t("side.right"), !leftSide, mouseX, hoverY);

        glass(ctx, x, listTop(), w, listHeight(), RADIUS, RAISED, LINE);
        List<String> values = order(MultiTiersConfig.get());
        if (draggingIndex >= 0 && draggingIndex < values.size()) {
            // Preview the final order: rows slide into the gap while the grabbed row follows the pointer.
            List<String> preview = new ArrayList<>(values);
            String grabbed = preview.remove(draggingIndex);
            int target = Math.max(0, Math.min(preview.size(), dragTargetIndex));
            preview.add(target, grabbed);
            for (int i = 0; i < preview.size(); i++) {
                if (i == target) {
                    ctx.fill(x + 4, rowY(i), x + w - 4, rowY(i) + ROW_H - 2, 0x14FFFFFF);
                    roundOutline(ctx, x + 4, rowY(i), w - 8, ROW_H - 2, 0, LINE_STRONG);
                } else {
                    drawRow(ctx, preview.get(i), i, rowY(i), mouseX, hoverY, false);
                }
            }
            int floatingY = (int) Math.round(dragMouseY - dragOffsetY);
            floatingY = Math.max(listTop() + 2, Math.min(listTop() + listHeight() - ROW_H - 2, floatingY));
            drawRow(ctx, grabbed, target, floatingY, mouseX, hoverY, true);
        } else {
            for (int i = 0; i < values.size(); i++) drawRow(ctx, values.get(i), i, rowY(i), mouseX, hoverY, false);
        }

        int by = buttonY();
        text(ctx, tr, tr.plainSubstrByWidth(t("priority.hint"), Math.max(0, presetsX() - x - 8)), x, by + 8, TEXT_3);
        button(ctx, tr, presetsX(), by, BUTTON_W, BUTTON_H, t("presets"), Kind.SECONDARY,
                presetsOpen || inside(mouseX, mouseY, presetsX(), by, BUTTON_W, BUTTON_H));
    }

    /** The presets popup; drawn after the settings list so the list's clipping does not cut it. */
    void renderOverlay(GuiGraphics ctx, int mouseX, int mouseY) {
        if (modeMenu != null) renderModeMenu(ctx, mouseX, mouseY);
        if (!presetsOpen) return;
        int mx = menuX(), my = menuY();
        glass(ctx, mx, my, MENU_W, MENU_H, RADIUS, 0xE61C1F23, LINE_STRONG);
        for (int i = 0; i < PRESET_KEYS.length; i++) {
            int iy = my + 4 + i * MENU_ITEM_H;
            boolean hover = inside(mouseX, mouseY, mx + 4, iy, MENU_W - 8, MENU_ITEM_H);
            if (hover) hoverFill(ctx, mx + 4, iy, MENU_W - 8, MENU_ITEM_H);
            text(ctx, tr, t(PRESET_LABELS[i]), mx + 12, iy + 6, hover ? TEXT : TEXT_2);
        }
    }

    private static String modeLabel(String mode) {
        return mode.equalsIgnoreCase("AUTO") ? t("mode.auto") : mode.toUpperCase(Locale.ROOT);
    }

    private void openModeMenu(String tierlist, int ry) {
        List<String> modes = PlayerProfileCache.getAvailableModes(tierlist);
        if (modes.isEmpty()) return;
        int widest = 0;
        for (String mode : modes) {
            MutableComponent sprite = mode.equalsIgnoreCase("AUTO") ? null : ModeIcons.sprite(tierlist, mode);
            widest = Math.max(widest, tr.width(modeLabel(mode)) + (sprite != null ? tr.width(sprite) + 4 : 0));
        }
        modeMenu = tierlist;
        modeMenuW = Math.max(90, widest + 28);
        modeMenuX = Math.max(4, Math.min(screenWidth - modeMenuW - 4, toggleX() - 12 - modeMenuW + 8));
        int h = modes.size() * MODE_H + 4;
        int screenHeight = net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScaledHeight();
        // Below the row, or above it when the screen ends first.
        modeMenuY = ry + ROW_H + h <= screenHeight - 4 ? ry + ROW_H - 2 : Math.max(4, ry - h);
    }

    private void renderModeMenu(GuiGraphics ctx, int mouseX, int mouseY) {
        List<String> modes = PlayerProfileCache.getAvailableModes(modeMenu);
        String current = modes(MultiTiersConfig.get()).getOrDefault(modeMenu, "");
        glass(ctx, modeMenuX, modeMenuY, modeMenuW, modes.size() * MODE_H + 4, RADIUS, 0xF01C1F23, LINE_STRONG);
        for (int i = 0; i < modes.size(); i++) {
            String mode = modes.get(i);
            int iy = modeMenuY + 2 + i * MODE_H;
            boolean selected = current.isBlank() ? mode.equalsIgnoreCase("AUTO") : mode.equalsIgnoreCase(current);
            boolean hover = inside(mouseX, mouseY, modeMenuX + 2, iy, modeMenuW - 4, MODE_H);
            if (hover) hoverFill(ctx, modeMenuX + 2, iy, modeMenuW - 4, MODE_H);
            if (selected) selectedBar(ctx, modeMenuX + 2, iy, MODE_H);
            int tx = modeMenuX + 10;
            MutableComponent sprite = mode.equalsIgnoreCase("AUTO") ? null : ModeIcons.sprite(modeMenu, mode);
            if (sprite != null) {
                ctx.drawString(tr, sprite, tx, iy + 4, 0xFFFFFFFF, false);
                tx += tr.width(sprite) + 4;
            }
            text(ctx, tr, modeLabel(mode), tx, iy + 4, hover || selected ? TEXT : TEXT_2);
        }
    }

    private void selectMode(String tierlist, String mode) {
        MultiTiersConfig c = MultiTiersConfig.get();
        if (mode.equalsIgnoreCase("AUTO")) modes(c).remove(tierlist);
        else modes(c).put(tierlist, mode);
        c.save();
    }

    private void drawTab(GuiGraphics ctx, int tx, int tw, String label, boolean active, int mx, int my) {
        boolean hover = inside(mx, my, tx, y, tw, TAB_H);
        if (active) glass(ctx, tx, y, tw, TAB_H, RADIUS, hover ? HOVER : RAISED, LINE_STRONG);
        else if (hover) hoverFill(ctx, tx, y, tw, TAB_H);
        textCentered(ctx, tr, tr.plainSubstrByWidth(label, tw - 8), tx + tw / 2, y + 8, active || hover ? TEXT : TEXT_2);
    }

    private void drawRow(GuiGraphics ctx, String tierlist, int index, int ry, int mouseX, int mouseY, boolean floating) {
        MultiTiersConfig config = MultiTiersConfig.get();
        boolean isEnabled = !Boolean.FALSE.equals(findEnabled(enabled(config), tierlist));
        boolean hover = !floating && draggingIndex < 0 && inside(mouseX, mouseY, x, ry, w, ROW_H - 2);
        int x0 = x + 4;
        int x1 = x + w - 4;
        if (floating) {
            ctx.fill(x0, ry, x1, ry + ROW_H - 2, 0xE6343840);
            roundOutline(ctx, x0, ry, x1 - x0, ROW_H - 2, 0, LINE_STRONG);
        } else if (hover) {
            hoverFill(ctx, x0, ry, x1 - x0, ROW_H - 2);
        }
        if (index == 0 && isEnabled) selectedBar(ctx, x0, ry, ROW_H - 2);

        int textY = ry + (ROW_H - 10) / 2;
        text(ctx, tr, String.valueOf(index + 1), x0 + 8, textY, isEnabled ? TEXT_2 : TEXT_3);
        gripIcon(ctx, x0 + 22, ry + (ROW_H - 2 - 11) / 2, TEXT_3);

        int modeRight = toggleX() - 12;
        int nameX = x0 + 36;
        String name = tr.plainSubstrByWidth(tierlist, Math.max(24, modeRight - nameX - Math.min(96, w / 3)));
        text(ctx, tr, name, nameX, textY, isEnabled ? TEXT : TEXT_3);

        String mode = modes(config).getOrDefault(tierlist, "");
        String modeLabel = mode.isBlank() ? t("mode.auto") : mode.toUpperCase(Locale.ROOT);
        modeLabel = tr.plainSubstrByWidth(modeLabel, Math.max(28, modeRight - nameX - tr.width(name) - 20));
        int labelX = modeRight - tr.width(modeLabel);
        text(ctx, tr, modeLabel, labelX, textY, isEnabled ? TEXT_2 : TEXT_3);
        if (!mode.isBlank()) {
            MutableComponent sprite = ModeIcons.sprite(tierlist, mode);
            if (sprite != null) ctx.drawString(tr, sprite, labelX - 4 - tr.width(sprite), textY, 0xFFFFFFFF, false);
        }
        toggle(ctx, toggleX(), ry + (ROW_H - 2) / 2 - 6, isEnabled);
    }

    /** Returns true when the click belongs to the editor. */
    boolean mouseClicked(double mx, double my, int button) {
        if (draggingIndex >= 0) return true;
        if (modeMenu != null) {
            List<String> modes = PlayerProfileCache.getAvailableModes(modeMenu);
            if (button == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT && inside(mx, my, modeMenuX, modeMenuY + 2, modeMenuW, modes.size() * MODE_H)) {
                int index = (int) ((my - modeMenuY - 2) / MODE_H);
                if (index >= 0 && index < modes.size()) selectMode(modeMenu, modes.get(index));
            }
            modeMenu = null; // any click closes the list
            return true;
        }
        if (presetsOpen) {
            if (inside(mx, my, menuX(), menuY(), MENU_W, MENU_H)) {
                int index = (int) Math.floor((my - menuY() - 4) / MENU_ITEM_H);
                if (index >= 0 && index < PRESET_KEYS.length) {
                    applyPreset(PRESET_KEYS[index]);
                    presetsOpen = false;
                }
                return true;
            }
            presetsOpen = false; // any click outside the popup closes it
            return true;
        }
        if (!inside(mx, my, x, y, w, height())) return false;
        if (button != com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT && button != com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT) return true;
        if (inside(mx, my, presetsX(), buttonY(), BUTTON_W, BUTTON_H)) { presetsOpen = true; return true; }
        int tabW = tabWidth();
        if (inside(mx, my, x, y, tabW, TAB_H)) { leftSide = true; return true; }
        if (inside(mx, my, x + tabW + 4, y, tabW, TAB_H)) { leftSide = false; return true; }
        List<String> values = order(MultiTiersConfig.get());
        for (int i = 0; i < values.size(); i++) {
            int ry = rowY(i);
            if (my < ry || my >= ry + ROW_H - 2) continue;
            if (mx >= toggleX() - 4) { setEnabled(values.get(i)); return true; }
            if (mx >= x + w - 150) { openModeMenu(values.get(i), ry); return true; }
            if (button == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT) {
                draggingIndex = i;
                dragTargetIndex = i;
                dragMouseY = my;
                dragOffsetY = my - ry;
                dragMoved = false;
            }
            return true;
        }
        return true;
    }

    boolean mouseDragged(double mx, double my) {
        if (draggingIndex < 0) return false;
        dragMouseY = my;
        double rowCenterY = my - dragOffsetY + ROW_H / 2.0;
        int relative = (int) Math.floor((rowCenterY - rowY(0)) / ROW_H);
        dragTargetIndex = Math.max(0, Math.min(rowCount() - 1, relative));
        dragMoved = dragMoved || Math.abs(my - (rowY(draggingIndex) + dragOffsetY)) > 3;
        return true;
    }

    boolean mouseReleased(double mx, double my) {
        if (draggingIndex < 0) return false;
        if (dragMoved && inside(mx, my, x, listTop(), w, listHeight())) moveTo(draggingIndex, dragTargetIndex);
        draggingIndex = -1;
        dragTargetIndex = -1;
        dragMoved = false;
        return true;
    }

    private List<String> order(MultiTiersConfig c) { return leftSide ? c.leftPriorityOrder : c.rightPriorityOrder; }
    private Map<String, String> modes(MultiTiersConfig c) { return leftSide ? c.leftModes : c.rightModes; }
    private Map<String, Boolean> enabled(MultiTiersConfig c) { return leftSide ? c.leftTierlistsEnabled : c.rightTierlistsEnabled; }

    private static Boolean findEnabled(Map<String, Boolean> map, String key) {
        for (Map.Entry<String, Boolean> entry : map.entrySet()) if (entry.getKey().equalsIgnoreCase(key)) return entry.getValue();
        return null;
    }

    private void setEnabled(String tierlist) {
        MultiTiersConfig c = MultiTiersConfig.get();
        Map<String, Boolean> map = enabled(c);
        boolean current = !Boolean.FALSE.equals(findEnabled(map, tierlist));
        // Drop differently-cased duplicates so the lookup above stays unambiguous.
        map.keySet().removeIf(key -> key.equalsIgnoreCase(tierlist));
        map.put(tierlist, !current);
        c.save();
    }

    private void moveTo(int index, int target) {
        MultiTiersConfig c = MultiTiersConfig.get();
        List<String> values = order(c);
        if (index < 0 || index >= values.size()) return;
        String item = values.remove(index);
        values.add(Math.max(0, Math.min(values.size(), target)), item);
        c.save();
    }

    private void applyPreset(String preset) {
        MultiTiersConfig c = MultiTiersConfig.get();
        Map<String, Boolean> map = enabled(c);
        Set<String> allowed = new HashSet<>();
        for (String[] entry : PRESETS) {
            if (!entry[0].equals(preset)) continue;
            for (int i = 1; i < entry.length; i++) allowed.add(entry[i].toLowerCase(Locale.ROOT));
        }
        for (String tierlist : order(c)) {
            map.keySet().removeIf(key -> key.equalsIgnoreCase(tierlist));
            map.put(tierlist, preset.equals("ALL") || allowed.contains(tierlist.toLowerCase(Locale.ROOT)));
        }
        c.save();
    }
}
