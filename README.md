# Create Slag Leech

An add-on for [Create](https://modrinth.com/mod/create) on Minecraft 1.21.1. The Slag Leech is a living puddle that spawns near factories, steals items from chests, and can jam mechanical belts. You can recover what it stole with a trap made from a standard Create Basin and Mechanical Press.

## Installation

1. Use **Minecraft 1.21.1**, [NeoForge](https://neoforged.net/), and **Java 21**. This mod was tested with **NeoForge 21.1.255** and **Create 6.0.10** for Minecraft 1.21.1.
2. Download [Create](https://modrinth.com/mod/create) and get `create_slag_leech-1.0.jar` from the [1.0 release page](https://github.com/Kurw1k/Create-Slag-Leech/releases/tag/v1.0). Put both JARs in your `mods` folder.
3. For multiplayer on a dedicated server, install the same versions of both mods on the server and on each client.

## How it works

- **Theft.** A leech prefers an accessible mechanical belt over a chest and favors Create items. To steal from a belt, it has to climb onto the belt itself. It can carry up to 64 items, with a maximum of five of any one item. Killing it normally won't drop the stolen goods.
- **Belt jams.** A belt only carries a leech while it's chasing moving cargo. It can get caught inside the belt, jamming it and sending sparks from a pulley. **Right-click with a Create Wrench** on the sparking pulley or the shaft connected along its axis to free the leech and restart the belt. If you leave it alone, the leech escapes after five in-game minutes, provided there is space nearby.
- **Factories.** Natural spawn attempts begin roughly ten in-game minutes after the mod detects a chunk with at least 12 Create machines. Decorative blocks don't count, and a whole belt counts as one machine. Attempts become more frequent over time, but stop while three leeches are already nearby. Lighting doesn't prevent these spawns; Peaceful difficulty and `doMobSpawning=false` do. Theft and belt jams respect `mobGriefing`.
- **Slag Casing.** Craft it from a Slag Block and a stripped log. Right-click a shaft, cogwheel, or large cogwheel to apply the casing. **Shift-right-click with a Wrench** to remove it.

### Recovering stolen items

1. Drop **exactly one Brass Ingot** into an empty, unfiltered Create Basin. A golden spark shows that the bait is active. With more than one ingot, the basin works as usual.
2. Place a Create Mechanical Press two blocks above the basin, leaving one air block between them, and power it with rotation.
3. Once a leech is trapped, the press has **five in-game minutes** to start a stroke. When the stroke finishes, you get the stolen items, the Brass Ingot, and a Slag Block. If the press doesn't start in time, the leech escapes with the loot and the bait is lost.

### Try it in-game

In Creative mode, find the Slag Leech Spawn Egg in the vanilla **Spawn Eggs** tab, or run:

```mcfunction
/summon create_slag_leech:slag_leech ~ ~ ~
```

## Building from source

Install JDK 21. The Create 6.0.10 dependency used for building is already in `libs/`.

```bash
./gradlew build             # Build the JAR in build/libs/
./gradlew runGameTestServer # Run in-game tests
./gradlew runClient         # Launch the development client
```

In Windows PowerShell, use `.\gradlew.bat` instead of `./gradlew`.

License: **All Rights Reserved**.
