# Neoplex Launcher

A small app for Windows and Mac that installs the Neoplex pack, keeps it up to date and opens the official Minecraft Launcher. Players sign in there. This app never sees, asks for or reads a Minecraft or Microsoft account.

## Windows

1. Install the [Minecraft Launcher](https://www.minecraft.net/download), open it once, sign in, then close it.
2. Download [Neoplex-Launcher.exe](https://github.com/SpikemenDan/neoplex/releases/latest/download/Neoplex-Launcher.exe) and open it.
3. If a blue box says "Windows protected your PC", choose **More info**, then **Run anyway**. It appears because the app isn't code-signed.
4. Press **Install and play**. It installs into the folder shown at the bottom left; the pencil next to it picks or makes another. The first download is up to 500 MB.
5. The Minecraft Launcher opens. Press Play there, with the **Neoplex** profile selected.

## Mac

Needs macOS 12 or later, on Apple silicon or Intel.

1. Install the [Minecraft Launcher](https://www.minecraft.net/download), open it once, sign in, then quit it.
2. Download [Neoplex-Launcher-Mac.zip](https://github.com/SpikemenDan/neoplex/releases/latest/download/Neoplex-Launcher-Mac.zip). If it didn't unzip by itself, double-click it. Drag **Neoplex Launcher** into Applications.
3. Double-click it. macOS says it can't verify the app, or that it's from an unidentified developer. Choose **Done**, not Move to Trash. It appears because the app isn't registered with Apple.
4. Open the Apple menu > **System Settings** > **Privacy & Security**, scroll down to Security and choose **Open Anyway**. The button is only there for about an hour after step 3; if it's gone, repeat step 3.
5. Choose **Open Anyway** again if asked, and enter your Mac password. This is needed once.
6. Press **Install and play**. It installs into the folder shown at the bottom left; the pencil next to it picks or makes another. When it finishes, press Play in the Minecraft Launcher, with the **Neoplex** profile selected.

These are [Apple's own steps](https://support.apple.com/guide/mac-help/open-a-mac-app-from-an-unidentified-developer-mh40616/mac). On macOS 14 and earlier, Control-clicking the app and choosing Open also works.

## After That

Start from Neoplex Launcher every time, and the mods stay up to date. It only downloads what changed. The launcher updates itself too: if there's a new version when you open it, it downloads that, closes and opens again.

If something seems broken, press **Repair**. It checks every file and reinstalls NeoForge. **Log** opens the file to send to the host.

## What Play Does

1. Reads `pack/packwiz/pack.toml` from `main` in this repo and checks every file against its hash.
2. Installs the NeoForge version that `pack.toml` names, with the official NeoForge installer. It uses the Java that the Minecraft Launcher downloaded, or gets the same one from Mojang.
3. Downloads new and changed mods from their original sites, and deletes mods that left the pack. It only deletes files it added itself, so a player's own extra mods, worlds and settings stay.
4. Adds or updates one profile, "Neoplex", in the Minecraft Launcher. Other profiles aren't touched, and the first run saves a copy next to the file as `launcher_profiles.json.before-neoplex`.
5. Opens the Minecraft Launcher.

### What It Never Overwrites

- Neoplex gets its own folder, which the player confirms or chooses before the first install. The normal `mods` folder isn't used.
- It only installs into a new or empty folder, or one it set up before. If the player picks a folder with files in it, it makes a new `Neoplex` folder inside.
- If a file it didn't install is in the way, it keeps that file and adds `.old1` to its name.
- Changing the Neoplex folder later installs a fresh copy in the new place. Worlds and settings stay in the old folder until the player moves them.
- If the Minecraft folder isn't in the usual place, the main button asks for it. The Microsoft Store edition of the Minecraft Launcher only reads the usual place.

With no internet, it opens the pack that's already installed.

| What's in it | Windows | Mac |
|---|---|---|
| The Neoplex folder, unless the player chose another: mods, worlds, settings | `%APPDATA%\.minecraft\Neoplex` | `~/Library/Application Support/minecraft/Neoplex` |
| The launcher's own settings, log and downloaded Java | `%APPDATA%\Neoplex` | `~/Library/Application Support/Neoplex` |

To uninstall, delete both folders, the Neoplex profile in the Minecraft Launcher, and the app.

## For Developers

- Build: `./build-windows.sh` works on any system with Go. `./build-mac.sh` needs a Mac with Xcode's tools. The apps land in `dist/`.
- Test: `go test ./...`. `NEOPLEX_LIVE=1 go test ./core -run Live -v` installs the real pack into a temporary folder.
- Try an unpublished pack: set `NEOPLEX_PACK_URL` to another branch's `pack.toml` before starting the app.
- Release: raise `VERSION` and merge to `main`. The Launcher workflow tests it on Windows and Mac and publishes a GitHub release. The app updates itself the next time a player opens it (`core/selfupdate.go`), and shows a "New launcher" link if it can't. The download links above never change. Keep other releases in this repo marked as "not latest", or they break.
- The lines shown while installing are a list at the top of `whimsy.go`. Animations rest while another window is in use, and stay off if the player turned them off in Windows or macOS.
- Icon: `python3 assets/icon.py`.

### What the Pack Must Keep

- Every file needs a direct https link with a sha1, sha256 or sha512 hash.
- `preserve = true` files are only written if they're missing.
- Optional mods show as checkboxes, off by default. Files with the same option description share one checkbox, named by the text before the colon. Voxy is hidden on Macs, because it needs OpenGL 4.6 and macOS stops at 4.1.

### Picture and Fonts

- `assets/harbor.jpg` is Novigrad, a harbor city, from the gallery of [Noble Shaders](https://modrinth.com/shader/noble) by BelmuTM (GPL-3.0-only). It's the same picture as on the website's main page.
- Bungee, under the SIL Open Font License (`assets/Bungee-OFL.txt`).
- The small icons are drawn in `icons.go`.
