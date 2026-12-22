# Neoplex

Everything for the Neoplex Minecraft server (NeoForge 21.1.268, Minecraft 1.21.1).

| Folder | What's in it |
|---|---|
| `mod/` | The custom server-side rules mod, Neoplex Core (`neoplexcore`). See `mod/README.md`. |
| `pack/` | Pack build notes, the tested mod list and the server config overrides. The mod jars themselves are not committed. |
| `docs/` | Design and architecture notes. Start with `docs/custom-mod.md`. |

## Joining the Server (Players)

Players use the normal Minecraft Launcher. The **Neoplex Launcher** (in progress, `launcher/`) installs NeoForge and every mod into its own Neoplex folder, keeps them up to date, and then opens the Minecraft Launcher. It reads the same pack list in `pack/packwiz/`.

Until it's ready, ask the host for the player zip and follow its README (NeoForge installer, a separate game folder, then copy the mods). Prism Launcher users can import `Neoplex-Prism-Instance.zip` instead, which updates itself on every launch.

The pack in `pack/packwiz/` contains no jar files, only links to each mod's official download.

## For Developers

- Build and test Neoplex Core: `mod/README.md`.
- Publish a pack update: `pack/README.md` (edit or regenerate `pack/packwiz/`, bump the version in `pack.toml`, merge to `main`).

The player guide, mod list sheet and private zips are kept with the host, not in this repo.
