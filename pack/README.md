# Pack

The current version is in `packwiz/pack.toml` (the player set includes Essential, Villager Recruits and Vista; the server zip lives in the Claude project).

* `packwiz/`: the auto-updating player pack. Players' launchers read `packwiz/pack.toml` from this public repo on every Play.
* `packwiz/config/`: first-run defaults for new installs only (preserve = true): the Split the Atom visuals prompt is marked as seen, and Vista's Iris and Veil warning screens are off.
* `packwiz-server/`: the same kind of pack for the server, which the Neoplex Server app installs from. Run `python3 pack/packwiz-server-gen.py <unpacked server zip>` after `packwiz/` or `server-config/` changes, or the server stays on the old version.
* `packwiz-gen.py`: the script that wrote `packwiz/` from the tested player jars (needs the unpacked player zip and its Modrinth lookup; see the top of the file).
* `Test-Log-and-Mod-List.txt`: every test boot and the exact jar list per version.
* `CurseForge-Only-Mods.md`: jars that aren't on Modrinth.
* `server-config/`: config overrides shipped in the server zip (no NPC food sales, corpse lifetime, Recruits, repeated food, seasons, the quest book).
* `farming/`: the script for the server's farming datapack and the text of the quest book.

## How the auto-update works

Everything that updates players reads
`https://raw.githubusercontent.com/SpikemenDan/neoplex/main/pack/packwiz/pack.toml`:

* **Neoplex Launcher** (`launcher/`, the default for players on the official Minecraft Launcher): checks the pack on start, downloads only what changed, deletes mods we removed, then opens the Minecraft Launcher.
* **Prism Launcher** (secondary): the "Neoplex" instance's pre-launch command runs `packwiz-installer-bootstrap.jar` against the same link.

Each optional mod is a checkbox in Neoplex Launcher, off by default. Files that belong together (Voxy, Roxy and Forgified Fabric API) share the exact same description, so they show as one checkbox. The text before the colon is the name. `options.txt` is marked `preserve = true`, so it only sets defaults (zoom on C) on a fresh install.

No jar is stored here except our own (Neoplex Core, the farming datapack and the names). Every mod file is downloaded from its official source: Modrinth's CDN, or CurseForge's CDN
for the eight CurseForge-only mods. That's why All Rights Reserved mods (Essential, Villager Recruits, the
Gunsmithing Aeronautics compat) can be in the pack: we only link to them, we don't redistribute them.

## Publishing an update

1. Change the mod list, regenerate `packwiz/` (or edit the `.pw.toml` files and re-hash `index.toml` and `pack.toml`).
2. Bump `version` in `packwiz/pack.toml`.
3. Merge to `main`. Players get it the next time they press Play.

Server-only mods (Neoplex Core, LuckPerms, YUNG's, Towns and Towers, Structory, etc.) are not in the player pack. They are in `packwiz-server/` and the server zip.
