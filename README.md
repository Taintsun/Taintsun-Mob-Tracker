# Taintsun's Mob Tracker (生物追踪)

A client-side Minecraft mod: search any mob or item source (Chinese, English, full pinyin, pinyin initials), point at the target, and keep a marker on your map.

## Features

- **Unified search** – mob name, item name, full pinyin, pinyin initials, or the English ID
- **Loot index** – built from the game's loot tables: drop chance and count range, plus enchanted-book and potion details
- **Non-kill sources** – shearing, milking, honey, sniffer digging, archaeology, trading
- **Tracking** – HUD shows the target name, distance and height direction, with an on-screen arrow
- **Container shortcut** – hover an item in any container and press Left Alt to open a pre-filled search
- **Map markers** – optional dots on Xaero's Minimap and World Map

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
| `T` | Open search |
| `Y` | Stop tracking |
| Left `Alt` | Track the item hovered in a container |

## Version

1.0.1 — UI and mob names follow the game language, English/ID search, minimap marker rotation, world map marker timing.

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
