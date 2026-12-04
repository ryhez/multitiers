NameMC icon rendering
=====================

The NameMC button uses the same rendering strategy as PvPTiers/Tiers: a private-use
Unicode glyph (U+F00A) rendered through a bitmap font, rather than DrawContext.drawTexture.

Font definition: src/client/resources/assets/multitiers/font/namemc.json
Glyph atlas:     src/client/resources/assets/multitiers/textures/font/namemc.png
Usage:           PlayerSearchScreen.NAMEMC_ICON_TEXT

The atlas is a 16x16 white logo with transparent background, centered and padded.
