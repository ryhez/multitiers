package com.multitiers.client.nametag;

import java.util.Map;

/**
 * "MODE" to its glyph in minecraft:default for the Classic icon style: one Minecraft item per mode.
 * No shadow is baked in: Minecraft (TAB, chat) and servers (text displays) draw their own.
 */
final class ClassicIconGlyphs {
    private ClassicIconGlyphs() {}

    static final Map<String, String> GLYPHS = Map.ofEntries(
            Map.entry("AXE", "\uDB93\uDE00"),
            Map.entry("BED", "\uDB93\uDE01"),
            Map.entry("BOW", "\uDB93\uDE02"),
            Map.entry("CART", "\uDB93\uDE03"),
            Map.entry("CREEPER", "\uDB93\uDE04"),
            Map.entry("DEBUFF", "\uDB93\uDE05"),
            Map.entry("DIACRYSTAL", "\uDB93\uDE06"),
            Map.entry("DIAMONDCART", "\uDB93\uDE07"),
            Map.entry("DIAOP", "\uDB93\uDE08"),
            Map.entry("DPOT", "\uDB93\uDE09"),
            Map.entry("DSMP", "\uDB93\uDE0A"),
            Map.entry("ELYTRA", "\uDB93\uDE0B"),
            Map.entry("ELYTRASPEAR", "\uDB93\uDE0C"),
            Map.entry("LATEGAME", "\uDB93\uDE0D"),
            Map.entry("MACE", "\uDB93\uDE0E"),
            Map.entry("MANHUNT", "\uDB93\uDE0F"),
            Map.entry("NPOT", "\uDB93\uDE10"),
            Map.entry("OGV", "\uDB93\uDE11"),
            Map.entry("OP", "\uDB93\uDE12"),
            Map.entry("PUFFERFISH", "\uDB93\uDE13"),
            Map.entry("SMP", "\uDB93\uDE14"),
            Map.entry("SPEARMACE", "\uDB93\uDE15"),
            Map.entry("SPEED", "\uDB93\uDE16"),
            Map.entry("SPLEEF", "\uDB93\uDE17"),
            Map.entry("SUHC", "\uDB93\uDE18"),
            Map.entry("SWORD", "\uDB93\uDE19"),
            Map.entry("TRIDENT", "\uDB93\uDE1A"),
            Map.entry("UHC", "\uDB93\uDE1B"),
            Map.entry("VANILLA", "\uDB93\uDE1C")
    );
}
