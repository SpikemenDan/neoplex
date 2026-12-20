# Pack

The current pack is v0.1.14 (72 mods + 14 libraries; server zip 80 jars, player zip 67 jars).

* `Test-Log-and-Mod-List.txt`: every test boot and the exact jar list per version.
* `CurseForge-Only-Mods.md`: jars that must be added by hand.
* `server-config/`: config overrides shipped in the server zip (no NPC food sales, corpse lifetime).

Jars and zips are not committed (they're large and rebuildable). The release zips are in the Claude project's
`mc-server/` files. Once the custom mod needs client parts, the pack moves to an auto-updating format
(packwiz or an unlisted Modrinth modpack) and that definition will live here.
