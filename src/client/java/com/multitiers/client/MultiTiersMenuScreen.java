package com.multitiers.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
//? if >=1.21.9
import net.minecraft.client.input.MouseButtonEvent;

import static com.multitiers.client.UiTheme.*;

import com.multitiers.client.UiTheme.Kind;

/**
 * Every settings section of the MultiTiers window in one scroll list: option groups, the
 * tierlist priorities and the tier colors. The sidebar and title follow the section in view.
 */
public final class MultiTiersMenuScreen extends MultiTiersWindowScreen {
    private static final int ROW_H = 40;
    private static final int HEADING_H = 18;
    private static final int GROUP_GAP = 16;
    private static final int SECTION_H = 22;
    private static final int TIER_H = 24;
    private static final int PICKER_H = 108;
    private static final int PICKER_SIZE = 96;
    private static final int HEX_W = 62;
    private static final int OPTION_H = 18;
    private static final int LINE_H = 10;

    private enum Control { TOGGLE, CHOICE, BUTTON }
    /** Options of a CHOICE row: stored ids and the translation keys shown for them. */
    private record Choice(String[] ids, String[] labelKeys, Supplier<String> current, Consumer<String> set) {
        int selected() {
            for (int i = 0; i < ids.length; i++) if (ids[i].equals(current.get())) return i;
            return 0;
        }
        String label() { return t(labelKeys[selected()]); }
    }
    private record Row(String key, Control control, Supplier<Boolean> on, Supplier<String> value,
                       Supplier<String> description, Runnable action, Choice choice) {
        String title() { return t(key); }
    }
    private record Group(Page section, String key, List<Row> rows) {}
    private enum Item { SECTION, GROUP, ROW, PRIORITIES, TIER }
    /** Something placed at an unscrolled y inside the content area. */
    private record Placed(Item item, Page section, Group group, Row row, String tier, int y, int h, boolean first) {}
    private enum Part { SV, HUE }

    private int scroll;
    /** Section to scroll to once the first frame knows the layout. */
    private Page pendingSection;
    private final PriorityEditor priorities;

    // Open dropdown of a CHOICE row and where it was drawn.
    private Row openChoice;
    private int dropX, dropY, dropW;

    // Tier whose color picker is open, with its color as hue/saturation/value.
    private String openTier;
    private float hue, sat, val;
    private Part dragPart;
    // Typed #RRGGBB for the open tier; hidden while no picker is on screen.
    private net.minecraft.client.gui.components.EditBox hexField;
    private boolean syncingHex, hexShown;
    private int hexX, hexY; // capsule of the hex field
    private int pickerX, pickerY, pickerW; // square position last frame

    /** Opens the window on its first page; used by Mod Menu and /mtiers -config. */
    public MultiTiersMenuScreen(Screen parent) {
        this(parent, Page.NAMETAG);
        resetHistory(Page.NAMETAG);
    }

    MultiTiersMenuScreen(Screen root, Page page) {
        super(root, page);
        pendingSection = page;
        priorities = new PriorityEditor(font);
    }

    private static String sectionKey(Page section) {
        return switch (section) {
            case PROFILE -> "nav.profile";
            case PRIORITIES -> "nav.priorities";
            case COLORS -> "nav.colors";
            default -> "nav.nametag";
        };
    }

    @Override protected String title() { return t(sectionKey(currentPage())); }

    /** The section whose title has scrolled to (or past) the top of the content area. */
    @Override protected Page currentPage() {
        List<Placed> placed = layout();
        Page current = placed.isEmpty() ? Page.NAMETAG : placed.get(0).section();
        int max = maxScroll(content(), placed);
        for (Placed p : placed) {
            if (p.item() != Item.SECTION) continue;
            if (p.y() <= scroll + 8 || (max > 0 && scroll >= max)) current = p.section();
        }
        return current;
    }

    @Override protected boolean showSection(Page target) {
        if (target == Page.SEARCH) return false;
        scrollTo(target);
        return true;
    }

    private void scrollTo(Page section) {
        List<Placed> placed = layout();
        for (Placed p : placed) {
            if (p.item() == Item.SECTION && p.section() == section) {
                scroll = Math.max(0, Math.min(p.y(), maxScroll(content(), placed)));
                return;
            }
        }
    }

    @Override protected boolean hasFilter() { return true; }

    @Override protected void onFilterChanged() { scroll = 0; closePopups(); }

    @Override protected void init() {
        super.init();
        hexField = new net.minecraft.client.gui.components.EditBox(font, 0, 0, 56, 12,
                net.minecraft.network.chat.Component.literal("#RRGGBB"));
        hexField.setBordered(false);
        hexField.setMaxLength(7);
        hexField.setVisible(false);
        hexField.setResponder(this::hexTyped);
        if (openTier != null) syncHex();
        addRenderableWidget(hexField);
    }

    private void hexTyped(String value) {
        if (syncingHex || openTier == null) return;
        String digits = value.startsWith("#") ? value.substring(1) : value;
        if (!digits.matches("[0-9a-fA-F]{6}")) return;
        int rgb = Integer.parseInt(digits, 16);
        TierColors.set(openTier, 0xFF000000 | rgb);
        float[] hsv = rgbToHsv(rgb);
        hue = hsv[0]; sat = hsv[1]; val = hsv[2];
        MultiTiersConfig.get().save();
    }

    /** Shows the open tier's color in the field without treating it as typed input. */
    private void syncHex() {
        if (hexField == null || openTier == null) return;
        syncingHex = true;
        hexField.setValue(TierColors.hex(TierColors.get(openTier, 0xFFFFFFFF)));
        syncingHex = false;
    }

    /** The hex text stays centred in its capsule, also while it is typed. */
    private int hexTextX() { return hexX + (HEX_W - font.width(hexField.getValue())) / 2; }

    private void closePopups() {
        openChoice = null;
        priorities.closePopup();
    }

    private static Row toggleRow(String key, Supplier<Boolean> on, Runnable flip) {
        return new Row(key, Control.TOGGLE, on, null, () -> t(key + ".desc"), flip, null);
    }

    /** Nametags / TAB / chat: tier and mode icon, tier only, or nothing. */
    private static Row displayRow(String key, Supplier<String> current, Consumer<String> set) {
        return choiceRow(key, new String[]{"icon", "tier", "off"},
                new String[]{"value.display_icon", "value.display_tier", "value.display_off"},
                current, set, () -> t(key + ".desc"));
    }

    private static Row choiceRow(String key, String[] ids, String[] labelKeys, Supplier<String> current,
                                 Consumer<String> set, Supplier<String> description) {
        Choice choice = new Choice(ids, labelKeys, current, set);
        return new Row(key, Control.CHOICE, null, choice::label, description, null, choice);
    }

    private List<Group> groups() {
        MultiTiersConfig c = MultiTiersConfig.get();
        return List.of(
                new Group(Page.NAMETAG, null, List.of(
                        choiceRow("option.interface", new String[]{"modern", "minecraft"},
                                new String[]{"value.modern", "value.minecraft"},
                                () -> c.modernUi ? "modern" : "minecraft", v -> {
                                    c.modernUi = "modern".equals(v);
                                    rebuildWidgets(); // the text fields keep the old style's shadow
                                }, () -> t("desc.interface")),
                        toggleRow("toggle.tiertagger", () -> c.tierTaggerEnabled, () -> c.tierTaggerEnabled = !c.tierTaggerEnabled),
                        toggleRow("toggle.mode_icon", () -> c.showModeIcon, () -> c.showModeIcon = !c.showModeIcon),
                        toggleRow("toggle.separator", () -> c.dynamicTierSeparator, () -> c.dynamicTierSeparator = !c.dynamicTierSeparator),
                        toggleRow("toggle.peak", () -> c.showPeakTierInNametag, () -> c.showPeakTierInNametag = !c.showPeakTierInNametag),
                        toggleRow("toggle.no_duplicate", () -> c.hideDuplicateTier, () -> c.hideDuplicateTier = !c.hideDuplicateTier),
                        displayRow("toggle.nametag", () -> c.nametagDisplay, v -> c.nametagDisplay = v),
                        displayRow("toggle.tab", () -> c.tabDisplay, v -> c.tabDisplay = v),
                        displayRow("toggle.chat", () -> c.chatDisplay, v -> c.chatDisplay = v))),
                new Group(Page.PROFILE, null, List.of( // the section title already says "Tier display"
                        choiceRow("option.displayed",
                                new String[]{"selected", "absolute_highest", "adaptive_highest"},
                                new String[]{"value.selected", "value.absolute", "value.adaptive"},
                                () -> c.displayedTier, v -> c.displayedTier = v, () -> displayDescription(c)),
                        choiceRow("option.retired", new String[]{"classic", "modern"},
                                new String[]{"value.classic", "value.modern"},
                                () -> "modern".equals(c.retiredVisual) ? "modern" : "classic", v -> c.retiredVisual = v,
                                () -> t("modern".equals(c.retiredVisual) ? "desc.retired_modern" : "desc.retired_classic")),
                        toggleRow("toggle.retired_profile", () -> c.showRetiredInProfile, () -> c.showRetiredInProfile = !c.showRetiredInProfile),
                        choiceRow("option.icon_style", new String[]{"tierlist", "vanilla", "classic"},
                                new String[]{"value.tierlist", "value.icon_vanilla", "value.icon_minimal"},
                                () -> c.modeIconStyle, v -> c.modeIconStyle = v,
                                () -> t(switch (c.modeIconStyle) {
                                    case "classic" -> "desc.icon_classic";
                                    case "vanilla" -> "desc.icon_vanilla";
                                    default -> "desc.icon_tierlist";
                                })))),
                new Group(Page.PROFILE, "group.data", List.of(
                        new Row("clear_all", Control.BUTTON, null, () -> t("clear.button"), () -> t("clear_all.desc"),
                                PlayerProfileCache::clearCache, null))));
    }

    private String needle() { return filter.trim().toLowerCase(Locale.ROOT); }

    private boolean has(String haystack) { return haystack.toLowerCase(Locale.ROOT).contains(needle()); }

    private boolean matches(Row row) {
        if (filter.isBlank()) return true;
        if (has(row.title()) || has(row.description().get())) return true;
        if (row.choice() != null) for (String key : row.choice().labelKeys()) if (has(t(key))) return true;
        return false;
    }

    private boolean prioritiesMatch() {
        if (filter.isBlank() || has(t("nav.priorities")) || has(t("presets"))) return true;
        for (String tierlist : priorities.tierlists()) if (has(tierlist)) return true;
        return false;
    }

    private List<String> visibleTiers(List<String> tiers, String groupKey) {
        if (filter.isBlank() || has(t("nav.colors")) || (groupKey != null && has(t(groupKey)))) return tiers;
        return tiers.stream().filter(this::has).toList();
    }

    /** A group without a title (the section title already names it) sits right under the section line. */
    private static int headingH(Group group) { return group == null || group.key() == null ? 4 : HEADING_H; }

    /** Icon-style choices show the icon they give (PvPHQ Sword: a similar shape in every style) next to their name. */
    private static Component choiceIcon(Row row, String id) {
        return "option.icon_style".equals(row.key()) ? com.multitiers.client.nametag.ModeIcons.sprite("pvphq", "SWORD", id) : null;
    }

    private void drawChoice(GuiGraphics ctx, Row row, String id, String label, int x, int y, int maxW, int color, Font labelFont) {
        Component icon = choiceIcon(row, id);
        if (icon != null) {
            // Scales picked by eye so the three swords look one size (Minimalist fills its cell already)
            float scale = switch (id) { case "vanilla" -> 1.5F; case "tierlist" -> 1.5F; default -> 1.0F; };
            com.multitiers.client.compat.Compat.push(ctx);
            com.multitiers.client.compat.Compat.translate(ctx, x, y + 4);
            com.multitiers.client.compat.Compat.scale(ctx, scale);
            // Minimalist icons carry Minecraft's text shadow, as everywhere else
            ctx.drawString(font, icon, 0, -4, 0xFFFFFFFF, "classic".equals(id));
            com.multitiers.client.compat.Compat.pop(ctx);
            x += 11; maxW -= 11;
        }
        text(ctx, labelFont, labelFont.plainSubstrByWidth(label, maxW), x, y, color);
    }

    private List<net.minecraft.util.FormattedCharSequence> descriptionLines(Row row, int contentW) {
        int textW = Math.max(24, contentW - 36 - controlWidth(row, contentW));
        return font.split(Component.literal(row.description().get()), textW);
    }

    /** Two description lines fit in a normal row; longer texts make it taller. */
    private int rowH(Row row, int contentW) {
        return ROW_H + Math.max(0, descriptionLines(row, contentW).size() - 2) * LINE_H;
    }

    /** Sections, group frames and their rows, at unscrolled offsets from the content top. */
    private List<Placed> layout() {
        List<Placed> placed = new ArrayList<>();
        int contentW = content().w();
        int[] y = {0};
        Page[] section = {null};
        Consumer<Page> startSection = s -> {
            if (s == section[0]) return;
            section[0] = s;
            if (!placed.isEmpty()) y[0] += 8;
            placed.add(new Placed(Item.SECTION, s, null, null, null, y[0], SECTION_H, false));
            y[0] += SECTION_H;
        };
        for (Group group : groups()) {
            List<Row> visible = group.rows().stream().filter(this::matches).toList();
            if (visible.isEmpty()) continue;
            startSection.accept(group.section());
            int rowY = y[0] + headingH(group);
            List<Placed> rows = new ArrayList<>();
            for (Row row : visible) {
                int h = rowH(row, contentW);
                rows.add(new Placed(Item.ROW, section[0], group, row, null, rowY, h, rows.isEmpty()));
                rowY += h;
            }
            placed.add(new Placed(Item.GROUP, section[0], group, null, null, y[0], rowY - y[0], false));
            placed.addAll(rows);
            y[0] = rowY + GROUP_GAP;
        }
        if (prioritiesMatch()) {
            startSection.accept(Page.PRIORITIES);
            placed.add(new Placed(Item.PRIORITIES, Page.PRIORITIES, null, null, null, y[0] + 4, priorities.height(), false));
            y[0] += 4 + priorities.height() + GROUP_GAP;
        }
        // Regular tiers under the section title, retired tiers in a titled frame of their own.
        String[] colorGroups = {null, "group.retired_colors"};
        List<List<String>> colorTiers = List.of(TierColors.TIERS, TierColors.RETIRED_TIERS);
        for (int g = 0; g < colorGroups.length; g++) {
            List<String> tiers = visibleTiers(colorTiers.get(g), colorGroups[g]);
            if (tiers.isEmpty()) continue;
            startSection.accept(Page.COLORS);
            Group frame = new Group(Page.COLORS, colorGroups[g], List.of());
            int frameY = y[0];
            int rowY = frameY + headingH(frame);
            List<Placed> rows = new ArrayList<>();
            for (int i = 0; i < tiers.size(); i++) {
                String tier = tiers.get(i);
                int h = tier.equals(openTier) ? TIER_H + PICKER_H : TIER_H;
                rows.add(new Placed(Item.TIER, Page.COLORS, null, null, tier, rowY, h, i == 0));
                rowY += h;
            }
            placed.add(new Placed(Item.GROUP, Page.COLORS, frame, null, null, frameY, rowY - frameY, false));
            placed.addAll(rows);
            y[0] = rowY + GROUP_GAP;
        }
        return placed;
    }

    private int maxScroll(Rect area, List<Placed> placed) {
        int bottom = 0;
        int lastSection = 0;
        for (Placed p : placed) {
            bottom = Math.max(bottom, p.y() + p.h());
            if (p.item() == Item.SECTION) lastSection = p.y();
        }
        // The last section may scroll up to the top even when the page is short, so the sidebar can select it.
        return Math.max(0, Math.max(bottom - area.h(), lastSection));
    }

    private int controlWidth(Row row, int contentW) {
        return switch (row.control()) {
            case TOGGLE -> 22;
            case CHOICE -> {
                int widest = 0;
                for (String key : row.choice().labelKeys()) widest = Math.max(widest, font.width(t(key)));
                yield Math.min(Math.max(100, widest + 32 + (choiceIcon(row, row.choice().ids()[0]) != null ? 14 : 0)), contentW / 2);
            }
            case BUTTON -> Math.max(72, font.width(row.value().get()) + 24);
        };
    }

    @Override protected void renderContent(GuiGraphics ctx, Rect area, int mouseX, int mouseY, float delta) {
        if (pendingSection != null) {
            scrollTo(pendingSection);
            pendingSection = null;
        }
        List<Placed> placed = layout();
        int max = maxScroll(area, placed);
        scroll = Math.max(0, Math.min(scroll, max));
        boolean popup = openChoice != null || priorities.popupOpen();
        int hoverY = !popup && mouseY >= area.y() && mouseY < area.bottom() ? mouseY : Integer.MIN_VALUE;
        ctx.enableScissor(area.x() - 2, area.y(), area.right() + 2, area.bottom());
        int x = area.x();
        int w = area.w();
        boolean choiceShown = false;
        hexShown = false;
        for (Placed p : placed) {
            int y = area.y() + p.y() - scroll;
            boolean visible = y + p.h() > area.y() && y < area.bottom();
            switch (p.item()) {
                case SECTION -> {
                    if (!visible) continue;
                    text(ctx, font, font.plainSubstrByWidth(t(sectionKey(p.section())).toUpperCase(Locale.ROOT), w),
                            x + 2, y + 6, TEXT_3);
                    ctx.fill(x, y + 17, x + w, y + 18, LINE);
                }
                case GROUP -> {
                    if (!visible) continue;
                    int heading = headingH(p.group());
                    if (p.group().key() != null) text(ctx, font, t(p.group().key()), x + 2, y + 2, TEXT);
                    card(ctx, x, y + heading, w, p.h() - heading);
                }
                case ROW -> {
                    if (renderRow(ctx, p, x, y, w, mouseX, hoverY)) choiceShown = true;
                }
                case PRIORITIES -> priorities.render(ctx, x, y, w, width, mouseX, hoverY);
                case TIER -> {
                    if (visible) renderTier(ctx, p, x, y, w, mouseX, hoverY);
                }
            }
        }
        if (placed.isEmpty()) {
            textCentered(ctx, font, t("nothing_found"), x + w / 2, area.y() + 24, TEXT_2);
        }
        ctx.disableScissor();
        drawScrollBar(ctx, area, scroll, max);
        if (hexField != null) {
            boolean show = hexShown && !popup && hexY >= area.y() && hexY + 16 <= area.bottom();
            hexField.setVisible(show);
            if (!show && hexField.isFocused()) { hexField.setFocused(false); setFocused(null); }
            hexField.setX(hexTextX());
            hexField.setY(hexY + 4);
        }
        if (openChoice != null && !choiceShown) openChoice = null; // its row scrolled away or was filtered out
        if (openChoice != null) renderDropdown(ctx, mouseX, mouseY);
        priorities.renderOverlay(ctx, mouseX, mouseY);
    }

    /** Draws an option row; returns true when it is the row whose dropdown is open. */
    private boolean renderRow(GuiGraphics ctx, Placed p, int x, int y, int w, int mouseX, int hoverY) {
        Row row = p.row();
        boolean isOpen = openChoice != null && openChoice.key().equals(row.key());
        int controlW = controlWidth(row, w);
        int controlX = x + w - 12 - controlW;
        if (isOpen) {
            dropX = controlX;
            dropW = controlW;
            int listH = row.choice().ids().length * OPTION_H + 4;
            // Below the box, or above it when the window ends first.
            dropY = y + 31 + listH <= content().bottom() ? y + 31 : y + 9 - listH;
        }
        if (y + p.h() <= content().y() || y >= content().bottom()) return isOpen;
        if (!p.first()) ctx.fill(x + 12, y, x + w - 12, y + 1, LINE);
        boolean rowHover = inside(mouseX, hoverY, x, y, w, p.h());
        boolean controlHover = inside(mouseX, hoverY, controlX, y + 10, controlW, 20);
        if (rowHover && row.control() != Control.BUTTON) hoverFill(ctx, x + 2, y + 2, w - 4, p.h() - 4);
        int textW = Math.max(24, controlX - x - 24);
        List<net.minecraft.util.FormattedCharSequence> lines = descriptionLines(row, w);
        text(ctx, font, font.plainSubstrByWidth(row.title(), textW), x + 12, y + (lines.size() > 1 ? 5 : 9), TEXT);
        for (int i = 0; i < lines.size(); i++) {
            ctx.drawString(font, lines.get(i), x + 12, y + (lines.size() > 1 ? 16 : 22) + i * LINE_H, TEXT_2, true);
        }
        switch (row.control()) {
            case TOGGLE -> toggle(ctx, controlX, y + 14, row.on().get(), row.key());
            case CHOICE -> {
                boolean lit = rowHover || isOpen;
                control(ctx, controlX, y + 10, controlW, 20, lit);
                drawChoice(ctx, row, row.choice().ids()[row.choice().selected()], row.value().get(), controlX + 8, y + 16, controlW - 26, TEXT, font);
                chevron(ctx, controlX + controlW - 16, y + 18, lit ? TEXT : TEXT_2, isOpen);
            }
            case BUTTON -> button(ctx, font, controlX, y + 10, controlW, 20, row.value().get(), Kind.DANGER, controlHover);
        }
        return isOpen;
    }

    private void renderDropdown(GuiGraphics ctx, int mouseX, int mouseY) {
        Choice choice = openChoice.choice();
        int h = choice.ids().length * OPTION_H + 4;
        popup(ctx, dropX, dropY, dropW, h);
        int selected = choice.selected();
        for (int i = 0; i < choice.ids().length; i++) {
            int iy = dropY + 2 + i * OPTION_H;
            boolean hover = inside(mouseX, mouseY, dropX + 2, iy, dropW - 4, OPTION_H);
            if (hover) hoverFill(ctx, dropX + 2, iy, dropW - 4, OPTION_H);
            if (i == selected) selectedBar(ctx, dropX + 2, iy, OPTION_H);
            // An interface style under the cursor shows its own font.
            Font labelFont = hover && "option.interface".equals(openChoice.key()) ? styleFont("modern".equals(choice.ids()[i])) : font;
            drawChoice(ctx, openChoice, choice.ids()[i], t(choice.labelKeys()[i]), dropX + 10, iy + 5, dropW - 20,
                    hover || i == selected ? TEXT : TEXT_2, labelFont);
        }
    }

    // ---- Tier colors ----

    private static final int RESET_W = 20;
    private int swatchX(int x, int w) { return x + w - 12 - RESET_W - 6 - 22; }
    private int resetX(int x, int w) { return x + w - 12 - RESET_W; }

    private void renderTier(GuiGraphics ctx, Placed p, int x, int y, int w, int mouseX, int hoverY) {
        String tier = p.tier();
        int color = TierColors.get(tier, 0xFFFFFFFF);
        boolean isOpen = tier.equals(openTier);
        if (!p.first()) ctx.fill(x + 12, y, x + w - 12, y + 1, LINE);
        boolean hover = inside(mouseX, hoverY, x, y, w, TIER_H);
        if (hover || isOpen) hoverFill(ctx, x + 2, y + 2, w - 4, TIER_H - 4);
        if (isOpen) selectedBar(ctx, x + 2, y + 2, TIER_H - 4);
        int textY = y + (TIER_H - 8) / 2;
        text(ctx, font, tier, x + 12, textY, 0xFF000000 | color);
        int sx = swatchX(x, w);
        textRight(ctx, font, TierColors.hex(color), sx - 8, textY, TEXT_2);
        glass(ctx, sx, y + 6, 22, TIER_H - 12, 6, color, LINE_STRONG);
        if (TierColors.isCustom(tier)) {
            int rx = resetX(x, w);
            boolean resetHover = inside(mouseX, hoverY, rx, y + 2, RESET_W, TIER_H - 4);
            if (resetHover) {
                control(ctx, rx, y + 2, RESET_W, TIER_H - 4, true);
                com.multitiers.client.compat.Compat.tooltip(ctx, font, net.minecraft.network.chat.Component.literal(t("color.reset")), mouseX, hoverY);
            }
            resetIcon(ctx, rx + 5, y + 6, resetHover ? TEXT : TEXT_2);
        }
        if (isOpen) renderPicker(ctx, x, y + TIER_H, w, color);
    }

    private void renderPicker(GuiGraphics ctx, int x, int y, int w, int color) {
        int size = PICKER_SIZE;
        int sqW = Math.max(40, Math.min(180, w - 24 - 20 - 64));
        int sqX = x + 12;
        int sqY = y + 4;
        pickerX = sqX; pickerY = sqY; pickerW = sqW;
        // Saturation left to right, value top to bottom: each column is one vertical gradient.
        for (int i = 0; i < sqW; i++) {
            float s = i / (float) (sqW - 1);
            ctx.fillGradient(sqX + i, sqY, sqX + i + 1, sqY + size, 0xFF000000 | hsvToRgb(hue, s, 1), 0xFF000000);
        }
        roundOutline(ctx, sqX - 1, sqY - 1, sqW + 2, size + 2, 0, LINE_STRONG);
        int mx = sqX + Math.round(sat * (sqW - 1));
        int my = sqY + Math.round((1 - val) * (size - 1));
        roundOutline(ctx, mx - 2, my - 2, 5, 5, 0, 0xFF000000);
        roundOutline(ctx, mx - 1, my - 1, 3, 3, 0, 0xFFFFFFFF);

        int hueX = sqX + sqW + 8;
        for (int i = 0; i < size; i++) {
            ctx.fill(hueX, sqY + i, hueX + 12, sqY + i + 1, 0xFF000000 | hsvToRgb(i / (float) size, 1, 1));
        }
        roundOutline(ctx, hueX - 1, sqY - 1, 14, size + 2, 0, LINE_STRONG);
        barMarker(ctx, hueX, sqY + Math.round(hue * (size - 1)));

        int previewX = hueX + 24;
        if (previewX + 40 <= x + w - 12) {
            glass(ctx, previewX, sqY, 40, 40, 10, color, LINE_STRONG);
            hexX = previewX - 3; hexY = sqY + 43;
            control(ctx, hexX, hexY, HEX_W, 16, hexField != null && hexField.isFocused());
            hexShown = true;
        }
    }

    private static void barMarker(GuiGraphics ctx, int x, int y) {
        ctx.fill(x - 2, y - 1, x + 14, y + 2, 0xFF000000);
        ctx.fill(x - 1, y, x + 13, y + 1, 0xFFFFFFFF);
    }

    private void openPicker(String tier) {
        openTier = tier;
        int color = TierColors.get(tier, 0xFFFFFFFF);
        float[] hsv = rgbToHsv(color);
        hue = hsv[0]; sat = hsv[1]; val = hsv[2];
        syncHex();
    }

    private Part pickerPart(double mx, double my) {
        if (my < pickerY - 2 || my >= pickerY + PICKER_SIZE + 2) return null;
        int hueX = pickerX + pickerW + 8;
        if (mx >= pickerX - 2 && mx < pickerX + pickerW + 2) return Part.SV;
        if (mx >= hueX - 2 && mx < hueX + 14) return Part.HUE;
        return null;
    }

    private void dragPicker(double mx, double my) {
        float fy = (float) Math.max(0, Math.min(1, (my - pickerY) / (PICKER_SIZE - 1)));
        switch (dragPart) {
            case SV -> {
                sat = (float) Math.max(0, Math.min(1, (mx - pickerX) / (pickerW - 1)));
                val = 1 - fy;
            }
            case HUE -> hue = Math.min(fy, 0.999f);
        }
        TierColors.set(openTier, 0xFF000000 | hsvToRgb(hue, sat, val));
        syncHex();
    }

    static int hsvToRgb(float h, float s, float v) {
        float r, g, b;
        float hh = (h - (float) Math.floor(h)) * 6;
        int i = (int) hh;
        float f = hh - i, p = v * (1 - s), q = v * (1 - s * f), t = v * (1 - s * (1 - f));
        switch (i) {
            case 0 -> { r = v; g = t; b = p; }
            case 1 -> { r = q; g = v; b = p; }
            case 2 -> { r = p; g = v; b = t; }
            case 3 -> { r = p; g = q; b = v; }
            case 4 -> { r = t; g = p; b = v; }
            default -> { r = v; g = p; b = q; }
        }
        return Math.round(r * 255) << 16 | Math.round(g * 255) << 8 | Math.round(b * 255);
    }

    static float[] rgbToHsv(int rgb) {
        float r = ((rgb >> 16) & 0xFF) / 255f, g = ((rgb >> 8) & 0xFF) / 255f, b = (rgb & 0xFF) / 255f;
        float max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b)), d = max - min;
        float h = 0;
        if (d > 0) {
            if (max == r) h = ((g - b) / d) % 6;
            else if (max == g) h = (b - r) / d + 2;
            else h = (r - g) / d + 4;
            h /= 6;
            if (h < 0) h += 1;
        }
        return new float[]{h, max == 0 ? 0 : d / max, max};
    }

    // ---- Input ----

    @Override protected boolean popupOpen() { return openChoice != null || priorities.popupOpen(); }

    @Override protected boolean contentClicked(double mx, double my, int button, Rect area) {
        if (hexField != null && hexField.visible && inside(mx, my, hexX, hexY, HEX_W, 16)) {
            setFocused(hexField);
            hexField.setFocused(true);
            hexField.moveCursorTo(font.plainSubstrByWidth(hexField.getValue(), Math.max(0, (int) mx - hexTextX() + 2)).length(), false);
            return true;
        }
        if (openChoice != null) {
            Choice choice = openChoice.choice();
            if (button == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT && inside(mx, my, dropX, dropY + 2, dropW, choice.ids().length * OPTION_H)) {
                int index = (int) ((my - dropY - 2) / OPTION_H);
                choice.set().accept(choice.ids()[Math.max(0, Math.min(choice.ids().length - 1, index))]);
                MultiTiersConfig.get().save();
            }
            openChoice = null;
            return true;
        }
        if (priorities.popupOpen()) return priorities.mouseClicked(mx, my, button);
        if (!inside(mx, my, area.x(), area.y(), area.w(), area.h())) return false;
        for (Placed p : layout()) {
            int y = area.y() + p.y() - scroll;
            if (!inside(mx, my, area.x(), y, area.w(), p.h())) continue;
            switch (p.item()) {
                case PRIORITIES -> { return priorities.mouseClicked(mx, my, button); }
                case ROW -> {
                    if (button != com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT) return false;
                    Row row = p.row();
                    int controlW = controlWidth(row, area.w());
                    if (row.control() == Control.CHOICE) { openChoice = row; return true; }
                    if (row.control() == Control.BUTTON
                            && !inside(mx, my, area.right() - 12 - controlW, y + 10, controlW, 20)) return false;
                    row.action().run();
                    MultiTiersConfig.get().save();
                    return true;
                }
                case TIER -> {
                    if (button != com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT) return false;
                    String tier = p.tier();
                    if (my >= y + TIER_H) { // inside the open picker
                        dragPart = pickerPart(mx, my);
                        if (dragPart != null) dragPicker(mx, my);
                        return true;
                    }
                    if (TierColors.isCustom(tier) && inside(mx, my, resetX(area.x(), area.w()), y + 2, RESET_W, TIER_H - 4)) {
                        TierColors.reset(tier);
                        MultiTiersConfig.get().save();
                        if (tier.equals(openTier)) openPicker(tier);
                        return true;
                    }
                    if (tier.equals(openTier)) openTier = null;
                    else openPicker(tier);
                    return true;
                }
                default -> { }
            }
        }
        return false;
    }

    //? if >=1.21.9 {
    @Override public boolean mouseDragged(MouseButtonEvent click, double offsetX, double offsetY) {
        double mx = click.x(), my = click.y();
    //?} else
    //@Override public boolean mouseDragged(double mx, double my, int button, double offsetX, double offsetY) {
        if (dragPart != null && openTier != null) { dragPicker(mx, my); return true; }
        if (priorities.mouseDragged(mx, my)) return true;
        //? if >=1.21.9 {
        return super.mouseDragged(click, offsetX, offsetY);
        //?} else
        //return super.mouseDragged(mx, my, button, offsetX, offsetY);
    }

    //? if >=1.21.9 {
    @Override public boolean mouseReleased(MouseButtonEvent click) {
        double mx = click.x(), my = click.y();
    //?} else
    //@Override public boolean mouseReleased(double mx, double my, int button) {
        if (dragPart != null) {
            dragPart = null;
            MultiTiersConfig.get().save();
            return true;
        }
        if (priorities.mouseReleased(mx, my)) return true;
        //? if >=1.21.9 {
        return super.mouseReleased(click);
        //?} else
        //return super.mouseReleased(mx, my, button);
    }

    @Override protected boolean contentScrolled(double mouseX, double mouseY, double amount, Rect area) {
        if (!inside(mouseX, mouseY, area.x(), area.y(), area.w() + 12, area.h())) return false;
        closePopups();
        scroll = Math.max(0, Math.min(maxScroll(area, layout()), scroll - (int) Math.signum(amount) * 24));
        return true;
    }

    private static String displayDescription(MultiTiersConfig c) {
        return switch (c.displayedTier) {
            case "selected" -> t("desc.selected");
            case "absolute_highest" -> t("desc.absolute");
            default -> t("desc.adaptive");
        };
    }
}
