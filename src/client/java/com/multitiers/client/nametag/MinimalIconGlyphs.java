package com.multitiers.client.nametag;

import java.util.Map;

/**
 * "MODE" to its 8x8 glyph in minecraft:default for the Minimalist icon style (textures/font/minimalicons).
 * Modes not listed keep their original Unicode symbol.
 */
final class MinimalIconGlyphs {
    private MinimalIconGlyphs() {}

    static final Map<String, String> GLYPHS = Map.ofEntries(
            Map.entry("MACE", "\uDB93\uDF00"),
            Map.entry("SPEARMACE", "\uDB93\uDF01"),
            Map.entry("ELYTRASPEAR", "\uDB93\uDF02"),
            Map.entry("DSMP", "\uDB93\uDF03"),
            Map.entry("CART", "\uDB93\uDF04"),
            Map.entry("DIAMONDCART", "\uDB93\uDF05"),
            Map.entry("BED", "\uDB93\uDF06"),
            Map.entry("DEBUFF", "\uDB93\uDF07"),
            Map.entry("ELYTRA", "\uDB93\uDF08"),
            Map.entry("LATEGAME", "\uDB93\uDF09"),
            Map.entry("SPLEEF", "\uDB93\uDF0A"),
            Map.entry("CREEPER", "\uDB93\uDF0B")
    );
}
