# Neoplex

Everything for the Neoplex Minecraft server (NeoForge 21.1.268, Minecraft 1.21.1).

| Folder | What's in it |
|---|---|
| `mod/` | The custom server-side rules mod, Neoplex Core (`neoplexcore`). See `mod/README.md`. |
| `pack/` | Pack build notes, the tested mod list and the server config overrides. The mod jars themselves are not committed. |
| `launcher/` | Neoplex Launcher, the Windows and Mac app that installs and updates the player pack. |
| `docs/` | Design and architecture notes. Start with `docs/custom-mod.md`. |

## Joining the Server (Players)

Get Neoplex Launcher and follow the [Windows](launcher/README.md#windows) or [Mac](launcher/README.md#mac) guide. It installs NeoForge and every mod into a separate Neoplex folder, then opens the normal Minecraft Launcher. Start from it every time, and the pack stays up to date.

Without the app: ask the host for the player zip and follow its README. Prism Launcher users can import `Neoplex-Prism-Instance.zip`, which updates itself on every launch.

What changed in each update: [Patch Notes](PATCH-NOTES.md).

The pack in `pack/packwiz/` contains no jar files, only links to each mod's official download.

## For Developers

- Build and test Neoplex Core: `mod/README.md`.
- Build and release the launcher: `launcher/README.md`.
- Publish a pack update: `pack/README.md` (edit or regenerate `pack/packwiz/`, bump the version in `pack.toml`, merge to `main`).

The player guide, mod list sheet and private zips are kept with the host, not in this repo.
