# Neoplex Fixes

Small crash fixes for other mods in the pack. It goes in the server pack and the player pack (single-player and Essential worlds run their own server), but nobody needs it to join.

Build: `mod/gradlew -p fixes build`. The jar lands in `fixes/build/libs/`.

| Mod | Fix |
| --- | --- |
| Sable 2.0.7 | A physics object whose last block just broke (a ragdoll in an explosion, for example) crashed the server with "Body has been removed" if the world saved or its chunk unloaded in the same moment. |

Remove a fix once the mod it's for has its own.

## Settings

| Biome modifier | What it does |
| --- | --- |
| `neoplexfixes:creature_spawn_chance` | Multiplies how often passive animals are placed when new land generates (`multiplier`, capped at `max`, default 0.35). Biomes without passive animal spawns, such as oceans, are left alone. The pack uses it in `moonlight-global-datapacks/neoplex-animals`. |
