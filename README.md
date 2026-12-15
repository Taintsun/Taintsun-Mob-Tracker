# Taintsun's Mob Tracker (塔伊缇桑的生物追踪)

A client-side Minecraft mod: search any mob or item source (Chinese, English, full pinyin, pinyin initials), point at the target, and keep a marker on your map.

## Features

- **Unified search** – mob name, item name, full pinyin, pinyin initials, or the English ID
- **Loot index** – built from the game's loot tables: drop chance and count range, plus enchanted-book and potion details
- **Non-kill sources** – shearing, milking, honey, sniffer digging, archaeology, trading
- **Tracking** – HUD shows the target name, distance and height direction, with an on-screen arrow or full-screen elliptical indicator
- **Container shortcut** – hover an item in any container and press Left Alt to open a pre-filled search
- **Map markers** – optional dots on Xaero's Minimap and World Map
- **Image markers** – use any local image (PNG / JPG / BMP / GIF / WebP; AVIF on Windows) as the tracked marker, with a built-in image editor (crop, 90° rotations, free angle, flip, zoom/pan, live preview)
- **Separate map and screen markers** – own switch, image, aspect, size and edit per side, plus a "follow the other side" option
- **Bug report screen** – build a zip with your description, environment, full log and latest crash report, copy a summary, or open the GitHub issues page

## Supported versions

| Minecraft | Loader | Directory |
|---|---|---|
| 26.3 | Fabric | `fabric-26.3/` |
| 1.21.1 | Fabric | `fabric-1.21.1/` |
| 1.21.1 | NeoForge | `neoforge-1.21.1/` |
| 1.20.1 | Forge | `forge-1.20.1/` |

Requirements: Fabric API for the Fabric builds. Xaero's Minimap / World Map are optional.

## Default keys

| Key | Action |
|---|---|
| `,` | Open search |
| `.` | Stop tracking |
| `[` | Open the tracker hub (marker settings / indicator mode / bug report) |
| Left `Alt` | Track the item hovered in a container |

## Version

1.1.0 — image markers and editor, separate map / screen marker settings with follow, full-screen indicator modes, bug report screen, and the Forge 1.20.1 minimap Mixin fix.

## Download

- CurseForge: <https://www.curseforge.com/minecraft/mc-mods/taintsuns-mob-tracker>
- Modrinth: <https://modrinth.com/mod/taintsuns-mob-tracker>

## Building

Each directory is a standalone project.

- `fabric-26.3` – 26.3 is unobfuscated, so the jar is built with plain `javac` + `jar`
- `fabric-1.21.1` – Fabric Loom 1.7.4, `gradle build`
- `neoforge-1.21.1` – ModDevGradle 2.0.149, `gradle build`
- `forge-1.20.1` – ForgeGradle 6 with Gradle 8.1.1 and JDK 17, run `build-forge.bat`

## License

MIT, see [LICENSE](LICENSE).
