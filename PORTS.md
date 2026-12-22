# MultiTiers 1.0.0 — multi-version build

One codebase (Stonecutter 0.10.1 + loom-back-compat, Mojang names for every version), `./gradlew build`
writes one jar per range to `W:\Проги\плр\ports\`. Each range is built against its lowest version.
Ranges were chosen by building every Minecraft version separately and comparing the jars: inside a
range the compiled classes are byte-identical (only fabric.mod.json differs).

| Range | Jar | What differs from the next range up |
|---|---|---|
| 1.21 – 1.21.1 | multitiers-1.0.0+1.21-1.21.1.jar | No entity render states: nametag via WrapOperation on `Entity.getDisplayName()` in `EntityRenderer.render`, text displays via `TextDisplay.cacheDisplay` in `renderInner`; skin preview via `InventoryScreen.renderEntityInInventory` |
| 1.21.2 – 1.21.3 | multitiers-1.0.0+1.21.2-1.21.3.jar | `SkinManager.getOrLoad` returns `PlayerSkin` (not `Optional`) |
| 1.21.4 – 1.21.5 | multitiers-1.0.0+1.21.4-1.21.5.jar | GUI uses `PoseStack` (push/pop/translate xyz); tooltips drawn immediately (`renderTooltip`); `Screen.render` draws the background, so screens draw from `renderBackground`; preview via `renderEntityInInventory` |
| 1.21.6 – 1.21.8 | multitiers-1.0.0+1.21.6-1.21.8.jar | Old input (`mouseClicked(double,double,int)`, `keyPressed(int,int,int)`); `KeyMapping` string category; `GameProfile.getName()`; `Style.withFont(ResourceLocation)`; `lookupInsecure`/`getOrLoad`; `PlayerSkin` in `client.resources`; preview state via `getRenderer().createRenderState()` |
| 1.21.9 – 1.21.11 | multitiers-1.0.0+1.21.9-1.21.11.jar | Reference API (`MouseButtonEvent`/`KeyEvent`, `KeyMapping.Category`, `FontDescription`, `extractEntity`, Matrix3x2f) |
| 26.1 – 26.1.2 | multitiers-1.0.0+26.1-26.1.2.jar | Unobfuscated, Java 25. `GuiGraphicsExtractor`, `extractRenderState`/`extractBackground`/`extractPanorama`, `text`/`centeredText`/`entity`; `GuiMessage` in `multiplayer.chat`; Fabric `ClientCommands`, `KeyMappingHelper` (fabric-key-mapping-api-v1); `sendSystemMessage`/`sendOverlayMessage` |
| 26.2 | multitiers-1.0.0+26.2.jar | Current screen moved to `Minecraft.gui` (`gui.screen()`, `gui.setScreen`) |
| 26.3 | multitiers-1.0.0+26.3.jar | SDL input: `InputConstants.Type.KEYBOARD`, SDL key codes; `Blaze3D.openUri` instead of `Util.getPlatform().openUri` |

Version-specific code lives in `src/client/java/com/multitiers/client/compat/Compat.java`, in `//? if` blocks,
and in the string replacements in `stonecutter.gradle.kts`.

Checked: every range compiles; mixin targets (`GuiMessage.Line.content`, `PlayerTabOverlay.getNameForDisplay`,
`EntityRenderer.getNameTag` or old `render`, `TextDisplayRenderer.extractRenderState`/`splitLines` or old
`renderInner`) were found with javap in every Minecraft version, and the vanilla code still calls them.
Started from the source to the main menu, with all mixins applied: 1.21, 1.21.2, 1.21.9 and 26.3.
Not checked: the other versions were not started, and no version was tested in a world or on a server.
