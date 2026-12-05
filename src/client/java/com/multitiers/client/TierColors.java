package com.multitiers.client;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Tier colors (ARGB) with the user's overrides from the config on top of the built-in defaults. */
public final class TierColors {
    private TierColors() {}

    /** Every tier the color editor lists, strongest first. */
    public static final List<String> TIERS = List.of(
            "HT1", "MT1", "LT1", "HT2", "MT2", "LT2", "HT3", "MT3", "LT3",
            "HT4", "MT4", "LT4", "HT5", "MT5", "LT5", "HT6", "MT6", "LT6", "ST6");

    /** Retired tiers, in their own list under the regular ones; strongest first, as above. */
    public static final List<String> RETIRED_TIERS = List.of("RHT1", "RMT1", "RLT1", "RHT2", "RMT2", "RLT2");

    // The colors the mod has always used; tier 6 and ST6 follow the usual dark brown/grey.
    private static final Map<String, Integer> DEFAULTS = new LinkedHashMap<>();
    static {
        put("HT1", 0xE8BA3A); put("MT1", 0xDEB648); put("LT1", 0xD5B355);
        put("HT2", 0xC4D3E7); put("MT2", 0xB2BDCC); put("LT2", 0xA0A7B2);
        put("HT3", 0xF89F5A); put("MT3", 0xDF8D4E); put("LT3", 0xC67B43);
        put("HT4", 0x8F82A8); put("MT4", 0x7A6E90); put("LT4", 0x655B79);
        put("HT5", 0x8F82A8); put("MT5", 0x7A6E90); put("LT5", 0x655B79);
        put("HT6", 0x4C3B30); put("MT6", 0x45352B); put("LT6", 0x362921); put("ST6", 0x383838);
        for (String tier : RETIRED_TIERS) put(tier, 0x262E3C);
    }

    private static void put(String tier, int rgb) { DEFAULTS.put(tier, 0xFF000000 | rgb); }

    public static boolean isKnown(String tier) {
        return tier != null && DEFAULTS.containsKey(tier.trim().toUpperCase(Locale.ROOT));
    }

    public static int defaultColor(String tier) {
        return DEFAULTS.getOrDefault(tier.trim().toUpperCase(Locale.ROOT), 0xFFFFFFFF);
    }

    /** The color to draw a tier with, or {@code fallback} for tiers the editor does not list. */
    public static int get(String tier, int fallback) {
        if (!isKnown(tier)) return fallback;
        String key = tier.trim().toUpperCase(Locale.ROOT);
        Integer custom = MultiTiersConfig.get().tierColors.get(key);
        // Opaque only: colors saved while the picker still had transparency drop it.
        return custom != null ? 0xFF000000 | custom : DEFAULTS.get(key);
    }

    public static boolean isCustom(String tier) {
        return MultiTiersConfig.get().tierColors.containsKey(tier.trim().toUpperCase(Locale.ROOT));
    }

    /** Stores a color without saving; callers save once the user lets go of the picker. */
    public static void set(String tier, int argb) {
        String key = tier.trim().toUpperCase(Locale.ROOT);
        Map<String, Integer> custom = MultiTiersConfig.get().tierColors;
        if (argb == DEFAULTS.get(key)) custom.remove(key);
        else custom.put(key, argb);
    }

    public static void reset(String tier) {
        MultiTiersConfig.get().tierColors.remove(tier.trim().toUpperCase(Locale.ROOT));
    }

    /** #RRGGBB. */
    public static String hex(int argb) {
        return String.format(Locale.ROOT, "#%06X", argb & 0xFFFFFF);
    }
}
