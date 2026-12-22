# MultiTiers

A client-side Fabric mod for Minecraft 1.21 – 1.21.11 and 26.1 – 26.3 that shows PvP player tiers from nine tierlists through the Ashfall API.

Tiers show on nametags, in the tab list and in chat. Download: [Modrinth](https://modrinth.com/mod/multitier) or [Releases](https://github.com/ryhez/multitiers/releases).

## Using the mod

| Action | How |
|---|---|
| Open the nearest player's profile | **G** |
| Search a player | **O** |
| Open a player's profile | `/mtiers <name>` |
| Open the settings | `/mtiers -config`, or Mod Menu → MultiTiers → Configure |

Both keys can be changed under Options → Controls → Key Binds → MultiTiers. Mod Menu is optional.

The menus have two looks: **Modern** (Liquid Glass, with its own font and icons) and **Minecraft** (the classic look). Switch between them in Settings → Display → Interface style.

## Build

Run `./gradlew build` (Windows: `gradlew.bat build`) with Java 25. Gradle downloads the Java versions it needs to compile (21 and 25).

## License

Copyright (C) 2026 Tsuyorei, raychz.

The code is licensed under the GNU General Public License v3.0 only (`GPL-3.0-only`). See [LICENSE](LICENSE).

The bundled Montserrat font (SIL Open Font License 1.1) and Lucide icons keep their own licenses, see [licenses](src/client/resources/licenses).
