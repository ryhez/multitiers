package com.multitiers.client.nametag;

import java.util.Map;

/**
 * "MODE" to its glyph in minecraft:default for the Minimalist icon style: 8x8 item icons for some modes, the original symbols for the rest.
 * No shadow is baked in: Minecraft (TAB, chat) and servers (text displays) draw their own.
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
            Map.entry("CREEPER", "\uDB93\uDF0B"),
            Map.entry("SUHC", "\uDB93\uDF0C"),
            Map.entry("VANILLA", "\uDB93\uDF0D"),
            Map.entry("OGV", "\uDB93\uDF0E"),
            Map.entry("UHC", "\uDB93\uDF0F"),
            Map.entry("DPOT", "\uDB93\uDF10"),
            Map.entry("NPOT", "\uDB93\uDF11"),
            Map.entry("SMP", "\uDB93\uDF12"),
            Map.entry("SWORD", "\uDB93\uDF13"),
            Map.entry("AXE", "\uDB93\uDF14"),
            Map.entry("OP", "\uDB93\uDF15"),
            Map.entry("DIAOP", "\uDB93\uDF16"),
            Map.entry("DIACRYSTAL", "\uDB93\uDF17"),
            Map.entry("SPEED", "\uDB93\uDF18"),
            Map.entry("MANHUNT", "\uDB93\uDF19"),
            Map.entry("BOW", "\uDB93\uDF1A"),
            Map.entry("TRIDENT", "\uDB93\uDF1B"),
            Map.entry("PUFFERFISH", "\uDB93\uDF1C")
    );
}
