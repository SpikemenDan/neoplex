# Neoplex Launcher

A small app for Windows and Mac that installs the Neoplex pack, keeps it up to date and opens the official Minecraft Launcher. Players sign in there. This app never sees, asks for or reads a Minecraft or Microsoft account.

## Windows

1. Install the [Minecraft Launcher](https://www.minecraft.net/download), open it once, sign in, then close it.
2. Download [Neoplex-Launcher.exe](https://github.com/SpikemenDan/neoplex/releases/latest/download/Neoplex-Launcher.exe) and open it.
3. If a blue box says "Windows protected your PC", choose **More info**, then **Run anyway**. It appears because the app isn't code-signed.
4. Press **Install**. It installs into the folder shown at the bottom left; the pencil next to it picks or makes another. The first download is up to 500 MB.
5. Press **Play**. The Minecraft Launcher opens. Press Play there too, with the **Neoplex** profile selected.

## Mac

Needs macOS 12 or later, on Apple silicon or Intel.

1. Install the [Minecraft Launcher](https://www.minecraft.net/download), open it once, sign in, then quit it.
2. Download [Neoplex-Launcher-Mac.zip](https://github.com/SpikemenDan/neoplex/releases/latest/download/Neoplex-Launcher-Mac.zip). If it didn't unzip by itself, double-click it. Drag **Neoplex Launcher** into Applications.
3. Double-click it. macOS says it can't verify the app, or that it's from an unidentified developer. Choose **Done**, not Move to Trash. It appears because the app isn't registered with Apple.
4. Open the Apple menu > **System Settings** > **Privacy & Security**, scroll down to Security and choose **Open Anyway**. The button is only there for about an hour after step 3; if it's gone, repeat step 3.
5. Choose **Open Anyway** again if asked, and enter your Mac password. This is needed once.
6. Press **Install**. It installs into the folder shown at the bottom left; the pencil next to it picks or makes another. When it finishes, press **Play**, then press Play in the Minecraft Launcher, with the **Neoplex** profile selected.

These are [Apple's own steps](https://support.apple.com/guide/mac-help/open-a-mac-app-from-an-unidentified-developer-mh40616/mac). On macOS 14 and earlier, Control-clicking the app and choosing Open also works.

## After That

Start from Neoplex Launcher every time, and the mods stay up to date. It only downloads what changed. The launcher updates itself too: if there's a new version when you open it, it downloads that, closes and opens again.

If something seems broken, press **Repair**. It checks every file and reinstalls NeoForge. **Log** opens the file to send to the host.

## What Play Does

1. Reads `pack/packwiz/pack.toml` from `main` in this repo and checks every file against its hash.
2. Installs the NeoForge version that `pack.toml` names, with the official NeoForge installer. It uses the Java that the Minecraft Launcher downloaded, or gets the same one from Mojang.
3. Downloads new and changed mods from their original sites, and deletes mods that left the pack. It only deletes files it added itself, so a player's own extra mods, worlds and settings stay.
4. Adds or updates one profile, "Neoplex", in the Minecraft Launcher. If there are extra copies of it for the same folder, it keeps the one used last, after saving a copy as `launcher_profiles.json.before-cleanup`. Other profiles aren't touched, and the first run saves a copy next to the file as `launcher_profiles.json.before-neoplex`.
5. Opens the Minecraft Launcher.

**Install** and **Update** do steps 1 to 4 only.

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

## Neoplex Server, for the Host

A second app with the same look that installs, updates and runs the server on Linux, Windows or a Mac. Players don't need it.

On Linux (64-bit Intel or AMD, Ubuntu 22.04 or later), open a terminal and paste this. It downloads the app into the folder you're in and opens it, as a window on a desktop or in the terminal without one:

```
curl -L https://github.com/SpikemenDan/neoplex/releases/latest/download/Neoplex-Server-Linux.tar.gz | tar xz && ./neoplex-server
```

After the first time, a desktop also has it in the app menu. The terminal version asks the same things as the steps below; `./neoplex-server --terminal` picks it on a desktop.

1. Open Neoplex-Server.exe on Windows, or unzip Neoplex-Server-Mac.zip and move the app to Applications. The security warnings are the same as above.
2. Press **Install**. It goes into a `Neoplex Server` folder in your user folder; the pencil picks another place.
3. Read Minecraft's EULA and press **Accept**.
4. Add the players, including yourself, because the whitelist is on. When the server is on, open **Console** and type `auth whitelist add ONLINE <name>` for someone who owns Minecraft, or `auth whitelist add OFFLINE <name>` for someone who doesn't.

**Stop** saves the world first. **Console** shows what the server says and takes commands. **Start with the PC** opens the app and starts the server when you sign in to Windows or a Mac. Closing the window while the server is on asks first, and the PC doesn't go to sleep while it's on.

On Linux, **Start with the PC** starts the server before anyone signs in, and the server keeps running when you close the window or the terminal. Opening the app again shows the same server. Ubuntu gives a server only 5 seconds to save when the PC shuts down. The app says so and shows a command to run once, `sudo ~/neoplex-server --setup`. It lets the server start before you sign in and gives it up to 200 seconds to save, by adding one small file in `/etc/systemd/system` for your account. Without it, press **Stop** before you turn the PC off. It's a normal systemd service of your account: `systemctl --user status neoplex-server`. Turn off automatic suspend in the PC's power settings, because Linux may not let the app keep the PC awake while nobody is signed in. Use a normal account, not root.

Players still need a way in, such as playit.gg; the app doesn't open ports or change the router.

Every start updates the server first: NeoForge, the mods from their original sites, and the configs and Neoplex datapacks from `pack/packwiz-server`. An update never changes:

- the world, `server.properties`, the whitelist, the operators or the EULA file
- `config/neoplexcore-server.toml`, which holds what players voted on
- a config that the pack didn't change. If the pack did change one that you edited, yours is kept next to it with `.old1` added to its name.
- mods you added yourself

| What's in it | Windows | Mac | Linux |
|---|---|---|---|
| The server, unless the host chose another folder | `%USERPROFILE%\Neoplex Server` | `~/Neoplex Server` | `~/Neoplex Server` |
| The app's own settings, log and Java | `%APPDATA%\Neoplex Server` | `~/Library/Application Support/Neoplex Server` | `~/.config/Neoplex Server` |

## Beta Launcher and Profile

Testers can run the **Neoplex Launcher Beta** (and hosts can run **Neoplex Server Beta**) side by side with the regular release apps without touching regular players' files or profiles:

| What | Release | Beta |
|---|---|---|
| Pack branch | `main` | `beta` |
| Player profile in Minecraft Launcher | `Neoplex` (`neoplex`) | `Neoplex Beta` (`neoplex-beta`) |
| Game folder | `.minecraft/Neoplex` | `.minecraft/Neoplex Beta` |
| Launcher data folder | `Neoplex` | `Neoplex Beta` |
| Server folder / data folder | `Neoplex Server` | `Neoplex Server Beta` |
| GitHub release tag | `launcher-v*` (`latest`) | `launcher-beta-v*` (pre-release) |
| Branch selector | Hidden | `Branch` stepper (`<` / `>`) beside `Memory` |

In the beta apps, devs can cycle between `beta` and any active branch (`dev/...`, `agent/...`, etc.) directly beside `Memory` without editing environment variables or downloading separate launchers. The selected branch is saved in `Neoplex Beta/settings.json` (or `Neoplex Server Beta/settings.json`) and still respects `NEOPLEX_PACK_URL` / `NEOPLEX_SERVER_PACK_URL` overrides.

## For Developers

- Build: `./build-windows.sh` works on any system with Go. `./build-mac.sh` needs a Mac with Xcode's tools. The apps land in `dist/`. `./build-linux.sh` builds the host's app for Linux. Add `server` to the others to build the host's app, which is in `server/`. Add `beta` (or `server beta` / `server-beta`) to build the beta channel apps (`Neoplex-Launcher-Beta.*`, `Neoplex-Server-Beta.*`). Both share `look/` (what's on screen) and `core/` (the work).
- Test: `go test ./...`. `NEOPLEX_LIVE=1 go test ./core -run Live -v` installs the real pack into a temporary folder. With `NEOPLEX_SERVER_PACK_URL` set to a server pack, `-run ServerLive` installs, starts, updates and repairs the real server and checks that its world and settings stayed the same.
- Try an unpublished pack: set `NEOPLEX_PACK_URL` to another branch's `pack.toml` before starting the app.
- Release: raise `VERSION` and merge to `main` (publishes `launcher-v*` as `latest`). Pushing to `beta` publishes the beta apps under `launcher-beta-v*` as a pre-release (`--latest=false`) so regular download links and auto-updates are never affected. Both share one version number. The app updates itself the next time a player opens it (`core/selfupdate.go`), and shows a "New launcher" link if it can't. Keep other releases in this repo marked as "not latest", or they break.
- The lines shown while installing are a list at the top of `whimsy.go`. The fireworks stay off if the player turned them off in Windows or macOS.
- Icon: `python3 assets/icon.py`.

### What the Pack Must Keep

- Every file needs a direct https link with a sha1, sha256 or sha512 hash.
- `preserve = true` files are only written if they're missing.
- Optional mods show as checkboxes in a row under the main button, off by default. Files with the same option description share one checkbox, named by the text before the colon. Voxy is hidden on Macs, because it needs OpenGL 4.6 and macOS stops at 4.1.

### Picture and Fonts

- `look/assets/harbor.jpg` is Novigrad, a harbor city, from the gallery of [Noble Shaders](https://modrinth.com/shader/noble) by BelmuTM (GPL-3.0-only). It's the same picture as on the website's main page.
- Bungee and Exo 2, under the SIL Open Font License (`look/assets/`).
- The small icons are drawn in `look/icons.go`.
