"""Builds the "tierlist" mode-icon bitmap font from a folder of downloaded tierlist icons.

Usage: python tools/gen_mode_icons.py <tier_icons dir>

Writes, relative to the repo root:
  src/client/resources/assets/multitiers/font/modeicons.json
  src/client/resources/assets/multitiers/textures/font/modeicons/*.png
  src/client/java/com/multitiers/client/nametag/ModeIconGlyphs.java  (generated, do not edit)
"""
import json
import pathlib
import sys

from PIL import Image

SRC = pathlib.Path(sys.argv[1])
ROOT = pathlib.Path(__file__).resolve().parent.parent
RES = ROOT / "src/client/resources/assets/multitiers"
JAVA = ROOT / "src/client/java/com/multitiers/client/nametag/ModeIconGlyphs.java"
FIRST_CODEPOINT = 0xE100
SMOOTH_SIZE = 32  # canvas for non-pixel-art icons; pixel art keeps its native size

# (tierlist key as returned by Ashfall, normalized mode keys, icon file relative to SRC).
# Mode keys are upper-case with "_", "-" and spaces removed, after ModeIcons.alias().
TABLE = [
    ("mctiers", ["VANILLA"], "MCTiers/Vanilla/vanilla.png"),
    ("mctiers", ["UHC"], "MCTiers/UHC/uhc.png"),
    ("mctiers", ["DPOT"], "MCTiers/Pot/pot.png"),
    ("mctiers", ["NPOT"], "MCTiers/NethPot/nethop.png"),
    ("mctiers", ["SMP"], "MCTiers/SMP/smp.png"),
    ("mctiers", ["SWORD"], "MCTiers/Sword/sword.png"),
    ("mctiers", ["AXE"], "MCTiers/Axe/axe.png"),
    ("mctiers", ["MACE"], "MCTiers/Mace/mace.png"),
    ("mctiers", ["SPEARMACE"], "MCTiers/Spear/spear.png"),

    ("pvptiers", ["VANILLA"], "PvPTiers/Crystal/tiers_crystal.png"),
    ("pvptiers", ["SWORD"], "PvPTiers/Sword/tiers_sword.png"),
    ("pvptiers", ["UHC"], "PvPTiers/UHC/tiers_uhc.png"),
    ("pvptiers", ["DPOT"], "PvPTiers/Pot/tiers_pot.png"),
    ("pvptiers", ["NPOT"], "PvPTiers/Netherite Pot/tiers_neth_pot.png"),
    ("pvptiers", ["SMP"], "PvPTiers/SMP/tiers_smp.png"),
    ("pvptiers", ["AXE"], "PvPTiers/Axe/tiers_axe.png"),
    ("pvptiers", ["MACE"], "PvPTiers/Mace/tiers_mace.png"),

    ("pvphq", ["SWORD"], "PVPHQ/Sword/sword.png"),
    ("pvphq", ["AXE"], "PVPHQ/Axe/axe.png"),
    ("pvphq", ["MACE"], "PVPHQ/Mace/mace.png"),
    ("pvphq", ["SPEARMACE"], "PVPHQ/Spear/spear.png"),
    ("pvphq", ["UHC"], "PVPHQ/UHC/uhc.png"),
    ("pvphq", ["NPOT"], "PVPHQ/NethPot/nethpot.png"),
    ("pvphq", ["DPOT"], "PVPHQ/Pot/pot.png"),
    ("pvphq", ["SMP"], "PVPHQ/SMP/smp.png"),
    ("pvphq", ["DSMP"], "PVPHQ/DiaSMP/diasmp.png"),
    ("pvphq", ["VANILLA"], "PVPHQ/Vanilla/crystal.png"),
    ("pvphq", ["CART"], "PVPHQ/Cart/cart.png"),
    ("pvphq", ["CREEPER"], "PVPHQ/Creeper/creeper_spawn_egg.png"),

    ("mcpvp", ["VANILLA"], "MCPVP/Crystal/hq_crystal.png"),
    ("mcpvp", ["SWORD"], "MCPVP/Sword/hq_sword.png"),
    ("mcpvp", ["SPEARMACE"], "MCPVP/Spear/hq_spear.png"),
    ("mcpvp", ["MACE"], "MCPVP/Mace/hq_mace.png"),
    ("mcpvp", ["EARLYGAME", "EARLY"], "MCPVP/Early Game/hq_early.png"),
    ("mcpvp", ["AXE", "SHIELD"], "MCPVP/Shield/shield.png"),
    ("mcpvp", ["LATEGAME"], "MCPVP/Late Game/netherite-chestplate.png"),
    ("mcpvp", ["DPOT"], "MCPVP/Pot/hq_pot.png"),
    ("mcpvp", ["DSMP"], "MCPVP/Diamond SMP/hq_diamond-chestplate.png"),
    ("mcpvp", ["CREEPER"], "MCPVP/Creeper/creeper.png"),
    ("mcpvp", ["NPOT"], "MCPVP/Netherite Pot/hq_netherite-sword.png"),
    ("mcpvp", ["CART"], "MCPVP/Cart/hq_cart.png"),
    ("mcpvp", ["SMP"], "MCPVP/SMP/hq_ender-pearl.png"),
    ("mcpvp", ["BOW"], "MCPVP/Bow/hq_bow.png"),
    ("mcpvp", ["UHC"], "MCPVP/UHC/uhc.png"),
    ("mcpvp", ["SMPBLITZ"], "MCPVP/SMP Blitz/question.png"),

    ("subtiers", ["VANILLA"], "SubTiers/OG Vanilla/og_vanilla-20260909.png"),
    ("subtiers", ["DIACRYSTAL", "DIAVANILLA", "DIAMONDVANILLA"], "SubTiers/Diamond Vanilla/dia_crystal-20260909.png"),
    ("subtiers", ["CART"], "SubTiers/Minecart/minecart-20260909-v2.png"),
    ("subtiers", ["DEBUFF"], "SubTiers/Debuff/debuff-20260909.png"),
    ("subtiers", ["ELYTRA"], "SubTiers/Elytra/elytra-20260909.png"),
    ("subtiers", ["SPEED"], "SubTiers/Speed/speed-116175c6.png"),
    ("subtiers", ["CREEPER"], "SubTiers/Creeper/creeper-2cbc5b3a.png"),
    ("subtiers", ["MANHUNT"], "SubTiers/Manhunt/manhunt-20260909.png"),
    ("subtiers", ["DSMP"], "SubTiers/Diamond SMP/dia_smp-20260909.png"),
    ("subtiers", ["BOW"], "SubTiers/Bow/bow-0b52585f.png"),
    ("subtiers", ["BED"], "SubTiers/Bed/bed-20260909.png"),
    ("subtiers", ["TRIDENT"], "SubTiers/Trident/trident-20260909.png"),

    ("mytiers", ["SWORD"], "MyTiers/Sword/sword.png"),
    ("mytiers", ["OP"], "MyTiers/NethOP/op.png"),
    ("mytiers", ["NPOT"], "MyTiers/NethPot/netherpot.png"),
    ("mytiers", ["DPOT"], "MyTiers/Pot/dpot.png"),
    ("mytiers", ["VANILLA"], "MyTiers/Vanilla/crystal.png"),
    ("mytiers", ["UHC"], "MyTiers/UHC/UHC.png"),
    ("mytiers", ["MACE"], "MyTiers/Mace/mace.png"),
    ("mytiers", ["DIAOP"], "MyTiers/DiaOP/DIAOP.png"),
    ("mytiers", ["AXE"], "MyTiers/Axe/AXE.png"),
    ("mytiers", ["SMP"], "MyTiers/SMP/SMP.png"),

    ("novatiers", ["SPEARMACE"], "NovaTiers/Spear Mace/spearmace.png"),
    ("novatiers", ["ELYTRASPEAR"], "NovaTiers/Elytra Spear/ElytraSpear.png"),
    ("novatiers", ["MODERNSMP"], "NovaTiers/Modern SMP/ModernSMP.png"),
    ("novatiers", ["SMP"], "NovaTiers/SMP/smp.png"),
    ("novatiers", ["DIAOP"], "NovaTiers/Diamond OP/diamondop.png"),
    ("novatiers", ["SPLEEF"], "NovaTiers/Spleef/spleef.png"),
    ("novatiers", ["PUFFERFISH"], "NovaTiers/Pufferfish/pufferfish.png"),
    ("novatiers", ["UHC"], "NovaTiers/UHC/uhc.png"),
    ("novatiers", ["CART", "DIAMONDCART", "DIACART"], "NovaTiers/Diamond Cart/diamondcart.png"),
    ("novatiers", ["VANILLA"], "NovaTiers/Vanilla/vanilla.png"),
    ("novatiers", ["AXE"], "NovaTiers/Axe/axe.png"),
    ("novatiers", ["ELYTRA"], "NovaTiers/Elytra/elytra.png"),

    ("cistiers", ["VANILLA"], "CISTiers/Vanilla/cryst.png"),
    ("cistiers", ["SWORD"], "CISTiers/Sword/dia_sword.png"),
    ("cistiers", ["NPOT"], "CISTiers/Netherite/netherite.png"),
    ("cistiers", ["DPOT"], "CISTiers/Diamond Pot/pot.png"),
    ("cistiers", ["UHC"], "CISTiers/UHC/gap.png"),
    ("cistiers", ["SMP"], "CISTiers/SMP/shield.png"),
    ("cistiers", ["OP"], "CISTiers/OP/ender_pearl.png"),
    ("cistiers", ["MACE"], "CISTiers/Mace/mace.png"),
    ("cistiers", ["AXE"], "CISTiers/Axe/axe.png"),
    ("cistiers", ["SPEARMACE"], "CISTiers/Spear Mace/spearmace-6c90892e.png"),

    # ATiers: only the colored icons (the 119px profile icons are white masks).
    ("atiers", ["MACE"], "ATiers/Mace/mace_color.png"),
    ("atiers", ["SPEARMACE"], "ATiers/Spear Mace/smace_color.png"),
    ("atiers", ["SWORD"], "ATiers/Sword/sword_color.png"),
    ("atiers", ["AXE"], "ATiers/Axe/axe_color.png"),
    ("atiers", ["UHC", "UUHC"], "ATiers/UHC/uhc_color.png"),
    ("atiers", ["SMP"], "ATiers/SMP/smp_color.png"),
    ("atiers", ["NPOT"], "ATiers/NPOT/npot_color.png"),
    ("atiers", ["OP"], "ATiers/OP/op_color.png"),
    ("atiers", ["SUHC"], "ATiers/SUHC/suhc_color.png"),
    ("atiers", ["VANILLA"], "ATiers/Vanilla/vanilla_color.png"),
    ("atiers", ["CREEPER"], "ATiers/Creeper/creeper_color.png"),
    ("atiers", ["DSMP"], "ATiers/DSMP/dsmp_color.png"),
]


def pixel_factor(im):
    """Largest k such that im is an exact k-times nearest-neighbour upscale (1 = not upscaled)."""
    w, h = im.size
    for k in range(min(w, h) // 4, 1, -1):
        if w % k or h % k:
            continue
        small = im.resize((w // k, h // k), Image.NEAREST)
        if small.resize((w, h), Image.NEAREST).tobytes() == im.tobytes():
            return k
    return 1


def prepare(path):
    im = Image.open(path).convert("RGBA")
    k = pixel_factor(im)
    if k > 1:
        im = im.resize((im.width // k, im.height // k), Image.NEAREST)
    pixel_art = max(im.size) <= 16
    if not pixel_art:
        bbox = im.getbbox()
        if bbox:
            im = im.crop(bbox)
        inner = SMOOTH_SIZE - 2
        scale = inner / max(im.size)
        im = im.resize((max(1, round(im.width * scale)), max(1, round(im.height * scale))), Image.LANCZOS)
    while pixel_art and max(im.size) % 16:
        im = im.resize((im.width * 2, im.height * 2), Image.NEAREST)
    side = max(im.size) if pixel_art else SMOOTH_SIZE
    # Half a GUI pixel of margin above and below: with ascent 8 and height 9 the icon is centred on the text.
    canvas = Image.new("RGBA", (side, side + side // 8), (0, 0, 0, 0))
    canvas.paste(im, ((side - im.width) // 2, (canvas.height - im.height) // 2))
    return canvas


def main():
    out_dir = RES / "textures/font/modeicons"
    out_dir.mkdir(parents=True, exist_ok=True)
    for old in out_dir.glob("*.png"):
        old.unlink()
    providers, glyphs = [], []
    for index, (tierlist, modes, rel) in enumerate(TABLE):
        name = f"{tierlist}_{modes[0].lower()}.png"
        prepare(SRC / rel).save(out_dir / name)
        char = chr(FIRST_CODEPOINT + index)
        providers.append({"type": "bitmap", "file": f"multitiers:font/modeicons/{name}",
                          "ascent": 8, "height": 9, "chars": [char]})
        for mode in modes:
            glyphs.append((f"{tierlist}|{mode}", FIRST_CODEPOINT + index))
    (RES / "font/modeicons.json").write_text(json.dumps({"providers": providers}, indent=2), encoding="utf8")

    entries = ",\n".join(f'            Map.entry("{key}", "\\u{cp:04X}")' for key, cp in glyphs)
    JAVA.write_text(f"""package com.multitiers.client.nametag;

import java.util.Map;

/** Generated by tools/gen_mode_icons.py. Do not edit: rerun the script instead. */
final class ModeIconGlyphs {{
    private ModeIconGlyphs() {{}}

    /** "tierlist|MODE" to its private-use glyph in the multitiers:modeicons font. */
    static final Map<String, String> GLYPHS = Map.ofEntries(
{entries}
    );
}}
""", encoding="utf8")
    print(len(TABLE), "icons,", len(glyphs), "keys")


if __name__ == "__main__":
    main()
