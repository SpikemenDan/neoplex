# Neoplex Launcher

A small Windows app that installs the Neoplex pack, keeps it up to date and opens the official Minecraft Launcher. Players sign in there. This app never sees, asks for or reads a Minecraft or Microsoft account.

## For Players

1. Install the [Minecraft Launcher](https://www.minecraft.net/download), open it once, sign in, then close it.
2. Open `Neoplex-Launcher.exe` and press **Play**. The first time downloads up to 500 MB.
3. The Minecraft Launcher opens. Press Play there, with the **Neoplex** profile selected.

From then on, start from Neoplex Launcher every time. It only downloads what changed.

**"Windows protected your PC"** appears because the app isn't code-signed. Choose More info, then Run anyway.

If something seems broken, press **Repair**. It checks every file and reinstalls NeoForge. **Log** opens the file to send to the host.

## What Play Does

1. Reads `pack/packwiz/pack.toml` from `main` in this repo and checks every file against its hash.
2. Installs the NeoForge version that `pack.toml` names, with the official NeoForge installer. It uses the Java that the Minecraft Launcher downloaded, or gets the same one from Mojang.
3. Downloads new and changed mods from their original sites, and deletes mods that left the pack. It only deletes files it added itself, so a player's own extra mods, worlds and settings stay.
4. Adds or updates one profile, "Neoplex", in the Minecraft Launcher. Other profiles aren't touched, and the first run saves a copy next to the file as `launcher_profiles.json.before-neoplex`.
5. Opens the Minecraft Launcher.

With no internet, it opens the pack that's already installed.

| Folder | What's in it |
|---|---|
| `%APPDATA%\.minecraft\neoplex` | The game folder: mods, worlds, settings |
| `%APPDATA%\Neoplex` | The launcher's own settings, log and downloaded Java |

To uninstall, delete both folders, the Neoplex profile in the Minecraft Launcher, and the app.

## For Developers

- Build: `./build.sh` (needs Go). The app lands in `dist/`.
- Test: `go test ./...`. `NEOPLEX_LIVE=1 go test ./core -run Live -v` installs the real pack into a temporary folder.
- Try an unpublished pack: set `NEOPLEX_PACK_URL` to another branch's `pack.toml` before starting the app.
- Release: raise `VERSION` and merge to `main`. The Launcher workflow tests it on Windows and publishes a GitHub release. Players see "Get launcher x.y.z" in the app. The download link never changes: `https://github.com/SpikemenDan/neoplex/releases/latest/download/Neoplex-Launcher.exe`. Keep other releases in this repo marked as "not latest", or that link breaks.
- Banner and icon: `python3 assets/art.py`.

### What the Pack Must Keep

- Every file needs a direct https link with a sha1, sha256 or sha512 hash.
- `preserve = true` files are only written if they're missing.
- Optional mods with the same option description form one choice in the app, named by the text before the colon. Players can pick one choice at most.

### Fonts

Silkscreen and Atkinson Hyperlegible, both under the SIL Open Font License (texts in `assets/`).
