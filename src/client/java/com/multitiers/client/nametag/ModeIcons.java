package com.multitiers.client.nametag;

import com.multitiers.client.MultiTiersConfig;
import java.util.Locale;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;

/**
 * Mode icons drawn next to tiers. "classic" (shown as Minimalist) uses the mod's original Unicode glyphs,
 * with small 8x8 item icons for a few modes;
 * "tierlist" uses each tierlist's own colored icon, "vanilla" (shown as Classic) one Minecraft-item icon
 * per mode. Both bitmap styles fall back to the glyph when there is no icon for a mode.
 */
public final class ModeIcons {
    private ModeIcons() {}

    public static final String STYLE_CLASSIC = "classic";
    public static final String STYLE_TIERLIST = "tierlist";
    public static final String STYLE_VANILLA = "vanilla";
    // Bitmap glyphs are tinted by the text color, so white keeps the original icon colors.
    // The glyphs live in minecraft:default (supplementary private-use code points few packs touch), so
    // the icon renders in the same font as the name beside it; a separate font left a shadow in TAB.
    private static final Style SPRITE_STYLE = Style.EMPTY.withColor(TextColor.fromRgb(0xFFFFFF));
    // Classic icons have their own 3D side: Minecraft's text shadow (TAB, chat, shadowed labels) is
    // switched off for them with a fully transparent shadow color (shadow_color exists since 1.21.4).
    //? if >=1.21.4 {
    private static final Style CLASSIC_STYLE = SPRITE_STYLE.withShadowColor(0);
    //?} else
    //private static final Style CLASSIC_STYLE = SPRITE_STYLE;

    public static boolean tierlistStyle() {
        return STYLE_TIERLIST.equals(MultiTiersConfig.get().modeIconStyle);
    }

    /** The icon of the chosen bitmap style as a font glyph, or null for the glyph style or when no icon exists. */
    public static MutableComponent sprite(String tierlist, String mode) {
        return sprite(tierlist, mode, MultiTiersConfig.get().modeIconStyle);
    }

    /** The icon in a given style (the settings preview shows every style side by side). */
    public static MutableComponent sprite(String tierlist, String mode, String style) {
        if (mode == null) return null;
        String glyph;
        if (STYLE_VANILLA.equals(style) || STYLE_CLASSIC.equals(style)) {
            String key = alias(mode);
            // OGV is SubTiers' vanilla: it has its own icon and color, unlike crystal vanilla.
            boolean ogv = mode.equalsIgnoreCase("OGV") || (key.equals("VANILLA") && tierlist != null && canonicalTierlist(tierlist).equals("subtiers"));
            java.util.Map<String, String> set = STYLE_VANILLA.equals(style)
                    ? ClassicIconGlyphs.GLYPHS : MinimalIconGlyphs.GLYPHS;
            glyph = set.get(ogv ? "OGV" : key);
        } else {
            if (!STYLE_TIERLIST.equals(style) || tierlist == null) return null;
            glyph = ModeIconGlyphs.GLYPHS.get(canonicalTierlist(tierlist) + "|" + alias(mode));
        }
        if (glyph == null) return null;
        return Component.literal(glyph).setStyle(STYLE_VANILLA.equals(style) ? CLASSIC_STYLE : SPRITE_STYLE);
    }

    private static final java.util.regex.Pattern NOT_LETTERS = java.util.regex.Pattern.compile("[^a-z]");

    /** "MCTiers", "mctier" and "MC Tiers" all map to the generated key "mctiers". */
    static String canonicalTierlist(String tierlist) {
        String key = tierlist.toLowerCase(Locale.ROOT);
        key = NOT_LETTERS.matcher(key).replaceAll("");
        return key.endsWith("tier") ? key + "s" : key;
    }

    /** Normalizes the many spellings Ashfall and the UI use for the same mode. */
    static String alias(String mode) {
        String key = mode.toUpperCase(Locale.ROOT).replace("_", "").replace("-", "").replace(" ", "");
        return switch (key) {
            case "OGV", "CRYSTAL" -> "VANILLA";
            case "NETHERITEPOT", "NETHPOT", "NETHERITE" -> "NPOT";
            case "DIAMONDPOT", "POT" -> "DPOT";
            case "DIAMONDSMP", "DIASMP" -> "DSMP";
            case "SPEAR", "SMACE" -> "SPEARMACE";
            case "NETHOP", "NETHEROP" -> "OP";
            case "DIAMONDOP" -> "DIAOP";
            case "MINECART" -> "CART";
            case "SHLD" -> "SUHC";
            default -> key;
        };
    }
}
