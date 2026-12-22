# Pack

The current pack is v0.1.19 (player set: 89 jars, including Essential, Villager Recruits and Vista; the server zip lives in the Claude project).

* `packwiz/`: the auto-updating player pack. Players' launchers read `packwiz/pack.toml` from this public repo on every Play.
* `packwiz-gen.py`: the script that wrote `packwiz/` from the tested player jars (needs the unpacked player zip and its Modrinth lookup; see the top of the file).
* `Test-Log-and-Mod-List.txt`: every test boot and the exact jar list per version.
* `CurseForge-Only-Mods.md`: jars that aren't on Modrinth.
* `server-config/`: config overrides shipped in the server zip (no NPC food sales, corpse lifetime, Recruits).

## How the auto-update works

Players install the "Plunder & Protect" Prism Launcher instance once. Its pre-launch command runs
`packwiz-installer-bootstrap.jar` against
`https://raw.githubusercontent.com/SpikemenDan/neoplex/main/pack/packwiz/pack.toml`.
On each Play a small updater window opens, downloads only what changed (and deletes mods we removed), then the
game starts. Pressing Cancel in that window skips the update for that launch. The first run also asks which
optional mods to turn on (Distant Horizons, or the Voxy set; pick one).

No jar is stored here. Every mod file is downloaded from its official source: Modrinth's CDN, or CurseForge's CDN
for the four CurseForge-only mods. That's why All Rights Reserved mods (Essential, Villager Recruits, the
Gunsmithing Aeronautics compat) can be in the pack: we only link to them, we don't redistribute them.

## Publishing an update

1. Change the mod list, regenerate `packwiz/` (or edit the `.pw.toml` files and re-hash `index.toml` and `pack.toml`).
2. Bump `version` in `packwiz/pack.toml`.
3. Merge to `main`. Players get it the next time they press Play.

Server-only mods (Neoplex Core, LuckPerms, YUNG's structures, etc.) are not in this pack; the server zip is separate.
