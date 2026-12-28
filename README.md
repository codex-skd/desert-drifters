# Desert Drifters

Tumbleweeds roll and bounce across dry, sandy biomes with the wind. Break one to see what it
picked up along the way.

## Features

- Tumbleweeds of several sizes appear near dead bushes, then roll and bounce with the wind.
- They drop an item when destroyed. The drops can be changed with item tags or the loot table.
- Skeletons with a bow sometimes shoot at them.
- Empty moving minecarts can pick them up, and a name tag keeps them from disappearing.
- They can trample farmland (respects `mobGriefing` and can be turned off).

## Configuration

`config/desert_drifters-common.toml`: `enableDrops`, `dropOnlyByPlayer`, `spawnChance`,
`maxPerPlayer` and `damageCrops`.

Data pack tags: `desert_drifters:whitelist` (biomes), `desert_drifters:spawners` (blocks) and
`desert_drifters:drop_common`, `drop_uncommon`, `drop_rare` and `drop_epic` (items).

## Origin

Desert Drifters is an unofficial port of **Tumbleweed** by konwboj (Minecraft 1.20.1) to newer
Minecraft versions. It is not affiliated with or endorsed by the original author. It uses its
own mod id (`desert_drifters`), so it does not share worlds, configs or data packs with the
original mod.

## Requirements

- Minecraft 1.21.1
- NeoForge 21.1.259 or newer (21.1.x)
- No other mods required
- Must be installed on both the client and the server

## Status

Beta. All features are ported. The mod has been tested on a dedicated server and with an
automated in-game client test suite (single-player, no other mods installed).

## License

GNU Lesser General Public License v3 (see `LICENSE`, `COPYING` and `NOTICE`).

## Links

- Source code: https://github.com/codex-skd/desert-drifters
- Original mod: https://www.curseforge.com/minecraft/mc-mods/tumbleweed
- Original source: https://github.com/konwboj/Tumbleweed
