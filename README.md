# Neoplex

Everything for the Plunder & Protect Minecraft server (NeoForge 21.1.268, Minecraft 1.21.1).

| Folder | What's in it |
|---|---|
| `mod/` | The custom server-side rules mod, Neoplex Core (`neoplexcore`). See `mod/README.md`. |
| `pack/` | Pack build notes, the tested mod list and the server config overrides. The mod jars themselves are not committed. |
| `docs/` | Design and architecture notes. Start with `docs/custom-mod.md`. |

## Joining the Server (Players)

The player modpack updates itself. Ask the host for `Plunder-Protect-Prism-Instance.zip`, then:

1. Install [Prism Launcher](https://prismlauncher.org) and sign in with your Microsoft account.
2. Add Instance > Import, and pick the zip.
3. Press Launch. The updater downloads every mod the first time (about 280 MB) and asks whether you want Distant Horizons or the Voxy set (one or the other, never both). After that it only downloads what changed.

The pack itself is in `pack/packwiz/`. It contains no jar files, only links to each mod's official download.

## For Developers

- Build and test Neoplex Core: `mod/README.md`.
- Publish a pack update: `pack/README.md` (edit or regenerate `pack/packwiz/`, bump the version in `pack.toml`, merge to `main`).

The player guide, mod list sheet and private zips are kept with the host, not in this repo.
