package com.multitiers.client.nametag;

import com.multitiers.client.AshfallApi;
import com.multitiers.client.MultiTiersConfig;
import com.multitiers.client.PlayerProfileCache;
import java.util.Locale;
import java.util.Map;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;

/** Shared tier decoration logic, kept outside Mixin classes. */
public final class TierNametagDecorator {
    private TierNametagDecorator() {}

    /**
     * Shared decoration path for vanilla player labels and server-created Text Display labels.
     * The supplied original component is retained, including its formatting and siblings.
     */
    public static Component decorateForPlayer(String nickname, Component original) {
        return decorate(nickname, original, DisplaySurface.NAMETAG);
    }

    /** Server-created label (Text Display or a holder entity's custom name). */
    public static Component decorateForTextDisplay(String nickname, Component original) {
        return decorate(nickname, original, DisplaySurface.NAMETAG);
    }

    /** Decorates the name rendered in the vanilla player list. */
    public static Component decorateForTab(String nickname, Component original) {
        return decorate(nickname, original, DisplaySurface.TAB);
    }

    /** Decorates only the sender-name span inside a chat message. */
    public static Component decorateForChat(String nickname, Component original) {
        return decorate(nickname, original, DisplaySurface.CHAT);
    }

    private enum DisplaySurface { NAMETAG, TAB, CHAT }

    private static Component decorate(String nickname, Component original, DisplaySurface surface) {
        if (original == null || nickname == null) return original;
        try {
            MultiTiersConfig config = MultiTiersConfig.get();
            if (!config.tierTaggerEnabled) return original;
            if (surface == DisplaySurface.NAMETAG && "off".equals(config.nametagDisplay)) return original;
            if (surface == DisplaySurface.TAB && "off".equals(config.tabDisplay)) return original;
            if (surface == DisplaySurface.CHAT && "off".equals(config.chatDisplay)) return original;
            if (!AshfallApi.isValidNickname(nickname)) return original;
            // Rendering only reads the cache. A missing or stale name is noted for the next tick
            // scan, which starts the background lookup; no disk or network work runs here.
            AshfallApi.PlayerData data = PlayerProfileCache.profileForRender(nickname);
            if (data == null) return original;
            return MEMO.get(new MemoKey(surface, nickname, original), original, data,
                    () -> build(original, data, surface, config));
        } catch (Throwable ignored) {
            // A bad or incomplete remote profile must never break name rendering.
            return original;
        }
    }

    private record MemoKey(DisplaySurface surface, String nickname, Component original) {}
    private static final FrameMemo<Component> MEMO = FrameMemo.byEquality(1024);

    private static Component build(Component original, AshfallApi.PlayerData data, DisplaySurface surface,
                                   MultiTiersConfig config) {
        try {
            TierDisplay left = findByPriority(data, config.leftPriorityOrder, config.leftModes, config.leftTierlistsEnabled, config, d -> true);
            TierDisplay right = findByPriority(data, config.rightPriorityOrder, config.rightModes, config.rightTierlistsEnabled, config, d -> true);
            // No repeated tier: the same tier of the same tierlist and mode stays on the side whose
            // priorities rank that tierlist higher (left on a tie); the other side skips that tierlist.
            if (config.hideDuplicateTier && left != null && right != null && left.tierlist().equals(right.tierlist())
                    && left.mode().equalsIgnoreCase(right.mode()) && left.tier().equals(right.tier())) {
                String repeated = left.tierlist();
                java.util.function.Predicate<TierDisplay> otherTierlist = d -> !d.tierlist().equals(repeated);
                if (priorityIndex(config.rightPriorityOrder, repeated) < priorityIndex(config.leftPriorityOrder, repeated)) {
                    left = findByPriority(data, config.leftPriorityOrder, config.leftModes, config.leftTierlistsEnabled, config, otherTierlist);
                } else {
                    right = findByPriority(data, config.rightPriorityOrder, config.rightModes, config.rightTierlistsEnabled, config, otherTierlist);
                }
            }
            if (left == null && right == null) return original;

            MutableComponent result = Component.empty();
            // The mode-icon toggle hides icons everywhere; each place can also drop them on its own.
            boolean icons = config.showModeIcon && switch (surface) {
                case NAMETAG -> "icon".equals(config.nametagDisplay);
                case TAB -> "icon".equals(config.tabDisplay);
                case CHAT -> "icon".equals(config.chatDisplay);
            };
            if (left != null) result.append(renderTier(left, config, false, icons));
            int separatorColor = config.dynamicTierSeparator
                    ? effectiveTierColor(left != null ? left : right, config) : 0xFFAAAAAA;
            if (left != null) {
                result.append(Component.literal(" | ").setStyle(Style.EMPTY.withColor(TextColor.fromRgb(separatorColor & 0xFFFFFF))));
            }
            result.append(original.copy());
            if (right != null) {
                int rightSeparatorColor = config.dynamicTierSeparator
                        ? effectiveTierColor(right, config) : 0xFFAAAAAA;
                result.append(Component.literal(" | ").setStyle(Style.EMPTY.withColor(TextColor.fromRgb(rightSeparatorColor & 0xFFFFFF))));
                result.append(renderTier(right, config, true, icons));
            }
            return result;
        } catch (Throwable ignored) {
            // A bad or incomplete remote profile must never break name rendering.
            return original;
        }
    }

    /** peak: the tier shown is the peak tier, higher than the current one. */
    private record TierDisplay(String tierlist, String mode, String tier, int color, boolean peak) {}

    private static int priorityIndex(java.util.List<String> priority, String tierlist) {
        java.util.List<String> order = priority == null || priority.isEmpty() ? MultiTiersConfig.defaultTierlists() : priority;
        for (int i = 0; i < order.size(); i++) if (canonical(order.get(i)).equalsIgnoreCase(tierlist)) return i;
        return Integer.MAX_VALUE;
    }

    /**
     * Resolves one side of the nametag according to the selected display policy.
     * Selected: only the configured mode, from the first tierlist in priority that has it.
     * Highest (absolute_highest): only the highest tier of every mode in every tierlist.
     * Adaptive highest: the configured mode of the first tierlist in priority; when the player
     * has no tier in it there, the highest tier of that tierlist instead.
     */
    private static TierDisplay findByPriority(AshfallApi.PlayerData player, java.util.List<String> priority,
                                               Map<String, String> selectedModes, Map<String, Boolean> enabledTierlists, MultiTiersConfig config,
                                               java.util.function.Predicate<TierDisplay> allowed) {
        if (player == null || player.tierlists() == null || player.tierlists().isEmpty()) return null;
        java.util.List<String> order = priority == null || priority.isEmpty()
                ? MultiTiersConfig.defaultTierlists() : priority;

        if ("absolute_highest".equals(config.displayedTier)) {
            TierDisplay best = null;
            for (String tierlistName : order) {
                if (enabledTierlists != null && Boolean.FALSE.equals(findBoolean(enabledTierlists, tierlistName))) continue;
                AshfallApi.TierlistData tierlist = findTierlist(player, tierlistName);
                if (tierlist == null || tierlist.tiers() == null) continue;
                for (Map.Entry<String, String> entry : tierlist.tiers().entrySet()) {
                    TierDisplay candidate = makeDisplay(tierlistName, entry.getKey(), entry.getValue(), tierlist, config);
                    if (candidate != null && allowed.test(candidate) && (best == null || compareTier(candidate.tier(), best.tier()) > 0)) {
                        best = candidate;
                    }
                }
            }
            return best;
        }

        for (String tierlistName : order) {
            if (enabledTierlists != null && Boolean.FALSE.equals(findBoolean(enabledTierlists, tierlistName))) continue;
            AshfallApi.TierlistData tierlist = findTierlist(player, tierlistName);
            if (tierlist == null || tierlist.tiers() == null || tierlist.tiers().isEmpty()) continue;

            String selectedMode = findValue(selectedModes, tierlistName);
            if ("AUTO".equalsIgnoreCase(selectedMode)) selectedMode = null;
            TierDisplay selected = null;
            if (selectedMode != null && !selectedMode.isBlank()) {
                selected = displayForMode(tierlistName, tierlist, selectedMode, config);
            } else {
                // AUTO: first valid mode in the API's stable mode order.
                for (Map.Entry<String, String> entry : tierlist.tiers().entrySet()) {
                    selected = makeDisplay(tierlistName, entry.getKey(), entry.getValue(), tierlist, config);
                    if (selected != null && allowed.test(selected)) break;
                    selected = null;
                }
            }
            if (selected != null && !allowed.test(selected)) selected = null;
            if (selected != null) return selected;
            if (!"adaptive_highest".equals(config.displayedTier)) continue;

            // Adaptive highest: the chosen mode has no tier here, so show this tierlist's highest one.
            TierDisplay best = null;
            for (Map.Entry<String, String> entry : tierlist.tiers().entrySet()) {
                TierDisplay candidate = makeDisplay(tierlistName, entry.getKey(), entry.getValue(), tierlist, config);
                if (candidate != null && allowed.test(candidate) && (best == null || compareTier(candidate.tier(), best.tier()) > 0)) {
                    best = candidate;
                }
            }
            if (best != null) return best;
        }
        return null;
    }

    private static Boolean findBoolean(Map<String, Boolean> map, String key) {
        if (map == null) return null;
        for (Map.Entry<String, Boolean> entry : map.entrySet())
            if (canonical(entry.getKey()).equalsIgnoreCase(canonical(key))) return entry.getValue();
        return null;
    }

    private static AshfallApi.TierlistData findTierlist(AshfallApi.PlayerData player, String wanted) {
        for (Map.Entry<String, AshfallApi.TierlistData> entry : player.tierlists().entrySet()) {
            if (canonical(entry.getKey()).equalsIgnoreCase(canonical(wanted))) return entry.getValue();
        }
        return null;
    }

    private static TierDisplay displayForMode(String tierlistName, AshfallApi.TierlistData tierlist, String selectedMode,
                                              MultiTiersConfig config) {
        String apiMode = apiModeName(selectedMode);
        String tier = findValue(tierlist.tiers(), apiMode);
        return makeDisplay(tierlistName, selectedMode, tier, tierlist, config);
    }

    private static TierDisplay makeDisplay(String tierlistName, String mode, String rawTier,
                                           AshfallApi.TierlistData tierlist, MultiTiersConfig config) {
        if (rawTier == null || rawTier.isBlank() || rawTier.equalsIgnoreCase("UNRANKED")) return null;
        String normalizedTier = rawTier.trim().toUpperCase(Locale.ROOT);
        boolean peakShown = false;
        if (config.showPeakTierInNametag && tierlist != null && tierlist.peakTiers() != null) {
            String peak = findValue(tierlist.peakTiers(), apiModeName(mode));
            if (peak != null && !peak.isBlank() && !peak.equalsIgnoreCase("UNRANKED")) {
                String normalizedPeak = peak.trim().toUpperCase(Locale.ROOT);
                if (tierRank(normalizedPeak) >= 0 && tierRank(normalizedPeak) > tierRank(normalizedTier)) {
                    normalizedTier = normalizedPeak;
                    peakShown = true;
                }
            }
        }
        if (tierRank(normalizedTier) < 0) return null;
        return new TierDisplay(canonical(tierlistName), displayModeName(mode, tierlistName), normalizedTier, tierColor(normalizedTier), peakShown);
    }

    private static String apiModeName(String selectedMode) {
        return switch (selectedMode.toUpperCase(Locale.ROOT)) {
            case "OGV" -> "Vanilla";
            case "NPOT" -> "npot";
            case "DPOT" -> "dpot";
            case "DSMP" -> "dsmp";
            default -> selectedMode;
        };
    }

    /** Returns -1 for an unknown tier; known tiers use the user's exact 24-step order. */
    public static int tierRank(String tier) {
        return switch (tier.toUpperCase(Locale.ROOT).trim()) {
            case "LT6" -> 0; case "MT6" -> 1; case "HT6" -> 2;
            case "LT5" -> 3; case "MT5" -> 4; case "HT5" -> 5;
            case "LT4" -> 6; case "MT4" -> 7; case "HT4" -> 8;
            case "LT3" -> 9; case "MT3" -> 10; case "HT3" -> 11;
            case "RLT2" -> 12; case "LT2" -> 13; case "RMT2" -> 14;
            case "MT2" -> 15; case "RHT2" -> 16; case "HT2" -> 17;
            case "RLT1" -> 18; case "LT1" -> 19; case "RMT1" -> 20;
            case "MT1" -> 21; case "RHT1" -> 22; case "HT1" -> 23;
            default -> -1;
        };
    }

    private static int compareTier(String first, String second) {
        int firstRank = tierRank(first);
        int secondRank = tierRank(second);
        if (firstRank < 0) return secondRank < 0 ? 0 : -1;
        if (secondRank < 0) return 1;
        return Integer.compare(firstRank, secondRank);
    }

    private static String displayModeName(String mode, String tierlistName) {
        if (mode.equalsIgnoreCase("Vanilla") && tierlistName != null && canonical(tierlistName).equals("SubTiers")) return "OGV";
        if (mode.equalsIgnoreCase("NetheritePot") || mode.equalsIgnoreCase("NethPot") || mode.equalsIgnoreCase("npot")) return "NPOT";
        if (mode.equalsIgnoreCase("DiamondPot") || mode.equalsIgnoreCase("dpot")) return "DPOT";
        if (mode.equalsIgnoreCase("DiamondSMP") || mode.equalsIgnoreCase("diamondsmp") || mode.equalsIgnoreCase("dsmp")) return "DSMP";
        return mode;
    }

    private static String canonical(String value) {
        return switch (value.toLowerCase(Locale.ROOT)) {
            case "subtiers" -> "SubTiers"; case "cistiers" -> "CISTiers"; case "atiers" -> "ATiers";
            case "mytiers" -> "MyTiers"; case "pvphq" -> "PvPHQ"; case "pvptiers" -> "PvPTiers";
            case "mcpvp" -> "MCPvP"; case "novatiers" -> "NovaTiers"; case "mctiers" -> "MCTiers";
            default -> value;
        };
    }

    private static String findValue(Map<String, String> map, String key) {
        if (map == null) return null;
        for (Map.Entry<String, String> entry : map.entrySet()) {
            String actual = entry.getKey();
            if (actual.equalsIgnoreCase(key) || displayModeName(actual, null).equalsIgnoreCase(displayModeName(key, null))) return entry.getValue();
            String actualDisplay = displayModeName(actual, null);
            String requestedDisplay = displayModeName(key, null);
            if (actualDisplay.equals(requestedDisplay)) return entry.getValue();
        }
        return null;
    }

    private static int effectiveTierColor(TierDisplay display, MultiTiersConfig config) {
        if (display == null) return 0xFFAAAAAA;
        String tier = display.tier.toUpperCase(Locale.ROOT);
        boolean retiredModern = config.retiredVisual.equals("modern") && tier.startsWith("R") && tier.length() > 1;
        return retiredModern ? tierColor(tier.substring(1)) : display.color;
    }

    private static MutableComponent renderTier(TierDisplay display, MultiTiersConfig config, boolean rightSide, boolean icons) {
        MutableComponent out = Component.empty();
        String tier = display.tier.toUpperCase(Locale.ROOT);
        boolean retiredModern = config.retiredVisual.equals("modern") && tier.startsWith("R") && tier.length() > 1;
        int visibleTierColor = effectiveTierColor(display, config);

        // Keep the mode icon on the outside edge of each nameplate side:
        // before the tier on the left, after the tier on the right.
        if (icons && !rightSide) appendModeIcon(out, display.tierlist, display.mode, false);
        // A peak tier gets "^" on the side next to the name: "LT2^ | Name | ^LT1".
        Style tierStyle = Style.EMPTY.withColor(TextColor.fromRgb(visibleTierColor & 0xFFFFFF));
        if (display.peak && rightSide) out.append(Component.literal("^").setStyle(tierStyle));
        if (retiredModern) {
            out.append(Component.literal("(R) ").setStyle(Style.EMPTY.withColor(TextColor.fromRgb(0xB3D4F9))));
            tier = tier.substring(1);
        }
        out.append(Component.literal(tier).setStyle(tierStyle));
        if (display.peak && !rightSide) out.append(Component.literal("^").setStyle(tierStyle));
        if (icons && rightSide) appendModeIcon(out, display.tierlist, display.mode, true);
        return out;
    }

    private static void appendModeIcon(MutableComponent out, String tierlist, String mode, boolean rightSide) {
        MutableComponent sprite = ModeIcons.sprite(tierlist, mode);
        if (sprite != null) {
            if (rightSide) out.append(Component.literal(" ")).append(sprite);
            else out.append(sprite).append(Component.literal(" "));
            return;
        }
        String glyph = modeGlyph(mode);
        if (!glyph.isEmpty()) {
            String text = rightSide ? " " + glyph : glyph + " ";
            out.append(Component.literal(text).setStyle(Style.EMPTY.withColor(TextColor.fromRgb(modeColor(mode) & 0xFFFFFF))));
        }
    }

    private static int tierColor(String tier) {
        String value = tier.toUpperCase(Locale.ROOT);
        return com.multitiers.client.TierColors.get(value, value.startsWith("R") ? 0xFF262E3C : 0xFFFFFFFF);
    }

    private static String modeGlyph(String mode) {
        return switch (mode.toUpperCase(Locale.ROOT)) {
            case "VANILLA", "OGV" -> "✦"; case "UHC" -> "❤"; case "DPOT" -> "⚗";
            case "NPOT", "NETHERITEPOT", "POT" -> "☠"; case "LATEGAME" -> "🛡";
            case "SMP" -> "⛨"; case "SWORD" -> "🗡"; case "AXE" -> "🪓";
            case "MACE" -> "🔨"; case "SPEARMACE" -> "🔱"; case "OP", "DIAOP" -> "☄";
            case "CART" -> "☀"; case "DIACRYSTAL", "CRYSTAL" -> "✦"; case "DEBUFF" -> "🧪";
            case "ELYTRA" -> "⚡"; case "SPEED" -> "⚗"; case "CREEPER" -> "🔥";
            case "MANHUNT" -> "⌚"; case "DSMP", "DIAMONDSMP" -> "※"; case "BOW" -> "🏹";
            case "BED" -> "🌊"; case "TRIDENT", "ELYTRASPEAR" -> "🔱";
            case "SPLEEF" -> "⛏"; case "PUFFERFISH" -> "🎣";
            default -> "";
        };
    }

    private static int modeColor(String mode) {
        return switch (mode.toUpperCase(Locale.ROOT)) {
            case "VANILLA" -> 0xFFF953F9; case "OGV" -> 0xFFFFCC5D; case "UHC" -> 0xFFF45151;
            case "DPOT" -> 0xFFF90000; case "NPOT", "NETHERITEPOT", "POT" -> 0xFF7B483E;
            case "SMP" -> 0xFFE6C743; case "SWORD" -> 0xFFA0F7EA; case "AXE" -> 0xFF53F953;
            case "MACE" -> 0xFFA6A6A6; case "SPEARMACE" -> 0xFF474242; case "OP" -> 0xFF379556;
            case "DIAOP" -> 0xFF3CE3E9; case "CART" -> 0xFFDB831C; case "DIACRYSTAL" -> 0xFFA0F7EA;
            case "DEBUFF" -> 0xFFD1BB2F; case "ELYTRA" -> 0xFF556A70; case "SPEED" -> 0xFF6DC4CD;
            case "CREEPER" -> 0xFF89DF89; case "MANHUNT" -> 0xFF7F7F7F; case "DSMP" -> 0xFFCDE4E5;
            case "BOW" -> 0xFF92715D; case "BED" -> 0xFFBE3737; case "TRIDENT" -> 0xFF5A9D93;
            case "SPLEEF" -> 0xFF515151; case "PUFFERFISH" -> 0xFFD79C00; case "ELYTRASPEAR" -> 0xFF62482A;
            default -> 0xFFFFFFFF;
        };
    }
}
