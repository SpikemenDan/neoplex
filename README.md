# Neoplex

Everything for the Neoplex Minecraft server (NeoForge 21.1.268, Minecraft 1.21.1).

| Folder | What's in it |
|---|---|
| `mod/` | The custom server-side rules mod, Neoplex Core (`neoplexcore`). See `mod/README.md`. |
| `pack/` | Pack build notes, the tested mod list and the server config overrides. The mod jars themselves are not committed. |
| `launcher/` | Neoplex Launcher, the Windows app that installs and updates the player pack. |
| `docs/` | Design and architecture notes. Start with `docs/custom-mod.md`. |

## Joining the Server (Players)

1. Install the [Minecraft Launcher](https://www.minecraft.net/download), open it once, sign in, then close it.
2. Download [Neoplex Launcher](https://github.com/SpikemenDan/neoplex/releases/latest/download/Neoplex-Launcher.exe) (Windows) and open it. If Windows says it protected your PC, choose More info, then Run anyway; the app isn't code-signed.
3. Press Play. It installs NeoForge and every mod into a separate Neoplex folder, then opens the Minecraft Launcher. Press Play there too.

Start from Neoplex Launcher every time, and it keeps the pack up to date. More in [launcher/README.md](launcher/README.md).

On a Mac or Linux, or without the app: ask the host for the player zip and follow its README. Prism Launcher users can import `Neoplex-Prism-Instance.zip`, which updates itself on every launch.

The pack in `pack/packwiz/` contains no jar files, only links to each mod's official download.

## For Developers

- Build and test Neoplex Core: `mod/README.md`.
- Build and release the launcher: `launcher/README.md`.
- Publish a pack update: `pack/README.md` (edit or regenerate `pack/packwiz/`, bump the version in `pack.toml`, merge to `main`).

The player guide, mod list sheet and private zips are kept with the host, not in this repo.
