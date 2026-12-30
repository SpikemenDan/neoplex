"""Builds the website into site/dist. Run: python3 site/build.py [--pack pack/packwiz]

Each file in pages/ is one page: "key: value" lines, then ---, then the HTML. layout.html goes around
it. TABS below sets the tabs at the top; a tab with several pages shows them as a second row of links.

To swap a picture, replace its file in img/ and remove it from images.json (or change its credit there).

The mod list comes from the pack's packwiz files, so it always matches the pack. Names and
descriptions are in mods.json; a mod that isn't there yet is listed under "More Mods".
"""
import argparse, html, json, re, shutil, subprocess, tomllib, zipfile
from datetime import datetime, timezone
from pathlib import Path

# Download links. Set each one once that release is out; empty shows "coming soon".
# Windows: https://github.com/SpikemenDan/neoplex/releases/latest/download/Neoplex-Launcher.exe
# Mac: https://github.com/SpikemenDan/neoplex/releases/latest/download/Neoplex-Launcher-Mac.zip
DOWNLOADS = {
    "WINDOWS": ("Windows", "https://github.com/SpikemenDan/neoplex/releases/latest/download/Neoplex-Launcher.exe"),
    "MAC": ("Mac", "https://github.com/SpikemenDan/neoplex/releases/latest/download/Neoplex-Launcher-Mac.zip"),
    "SERVER_LINUX": ("Linux", "https://github.com/SpikemenDan/neoplex/releases/latest/download/Neoplex-Server-Linux.tar.gz"),
    "SERVER_WINDOWS": ("Windows", "https://github.com/SpikemenDan/neoplex/releases/latest/download/Neoplex-Server.exe"),
    "SERVER_MAC": ("Mac", "https://github.com/SpikemenDan/neoplex/releases/latest/download/Neoplex-Server-Mac.zip"),
}

TABS = [("Rules", ["rules", "status"]), ("Government", ["laws"]), ("Economy", ["land", "money"]), ("Guide", ["commands", "mods", "manual", "host"])]

HERE = Path(__file__).parent
ap = argparse.ArgumentParser()
ap.add_argument("--pack", type=Path, default=HERE.parent / "pack/packwiz")
pack_dir = ap.parse_args().pack
esc = html.escape

pack = tomllib.loads((pack_dir / "pack.toml").read_text())
info = json.loads((HERE / "mods.json").read_text())
groups = {t: [] for t in info["types"] + ["More Mods"]}
files = []  # every mod's download, for installing by hand

for f in sorted((pack_dir / "mods").glob("*.pw.toml")):
    t = tomllib.loads(f.read_text())
    modrinth = t.get("update", {}).get("modrinth", {}).get("mod-id") or next(iter(re.findall(r"modrinth\.com/data/(\w+)/", t["download"]["url"])), None)
    key = modrinth or next((k for k in info["mods"] if t["filename"].lower().startswith(k.lower())), None)
    if key in info["mods"]:
        name, kind, *rest = info["mods"][key]
    else:
        print("Not in mods.json:", t["filename"], modrinth)
        name, kind, rest = re.split(r"[-_]\d", t["filename"])[0], "More Mods", []
    desc, optional = (rest + ["", ""])[:2]
    link = f"https://modrinth.com/mod/{modrinth}" if modrinth else info["curseforge"].get(key)
    assert link, f"no mod page for {t['filename']}: add it to \"curseforge\" in mods.json"
    label = f'<a href="{link}">{esc(name)}</a>'
    groups[kind].append((name, label, desc, optional))
    files.append((name, t["download"]["url"], t["filename"], t.get("option", {}).get("optional", False)))

libs = groups.pop("Libraries")
out = []
for kind, mods in groups.items():
    if not mods: continue
    items = "".join(f'<li>{l}{" <em>optional</em>" if o else ""}{f"<span>{esc(d)}</span>" if d else ""}</li>' for _, l, d, o in mods)
    out.append(f"<details open><summary><h2>{esc(kind)}</h2><span>{len(mods)}</span></summary><ul>{items}</ul></details>")

buttons = {k: f'<a class="btn" href="{esc(url)}">{"" if k.startswith("SERVER") else "Download for "}{os}</a>' if url else f'<p class="soon">{os} Is Coming Soon</p>'
           for k, (os, url) in DOWNLOADS.items()}
count = sum(map(len, groups.values())) + len(libs)

# When the pack last changed on main: the merge that brought it in, not the commit on its branch (needs the full git history)
stamp = subprocess.run(["git", "log", "-1", "--first-parent", "--format=%ct", "--", str(pack_dir.resolve())], cwd=HERE, capture_output=True, text=True).stdout.strip()
assert stamp, "no git history for the pack, so the update time is unknown"
updated = datetime.fromtimestamp(int(stamp), timezone.utc)

credits = json.loads((HERE / "images.json").read_text())
cards = []
for slug, p in credits["projects"].items():
    shots = [n for n, i in credits["images"].items() if i["project"] == slug]
    if not shots: continue
    thumbs = "".join(f'<figure><img src="img/{n}.webp" alt="" loading="lazy"><figcaption>{esc(credits["images"][n]["shows"])}</figcaption></figure>' for n in shots)
    link = f"https://spdx.org/licenses/{p['license']}.html"
    cards.append(f'<section><h2><a href="https://modrinth.com/project/{slug}">{esc(p["name"])}</a></h2>'
                 f'<p>By {esc(p["by"])}. License: <a href="{link}">{p["license"]}</a></p><div class="thumbs">{thumbs}</div></section>')

def links(optional):
    return "".join(f'<li><a href="{esc(url)}">{esc(name)}</a></li>' for name, url, _, o in sorted(files, key=lambda f: f[0].lower()) if o == optional)

values = {"FILES": links(False), "FILES_OPTIONAL": links(True), "FILE_COUNT": str(sum(not o for *_, o in files)),
          "NEOFORGE": esc(pack["versions"]["neoforge"]), "CREDITS": "\n".join(cards), "MODS": "\n".join(out), "LIBS": ", ".join(l for _, l, _, _ in libs), "COUNT": str(count), "VERSION": esc(pack["version"]),
          "MC": esc(pack["versions"]["minecraft"]), "UPDATED_ISO": updated.isoformat(),
          "UPDATED": f"{updated:%B} {updated.day}, {updated:%Y at %H:%M} UTC", **buttons}

def picture(m):
    name, alt = m[1], m[2]
    assert (HERE / f"img/{name}.webp").exists(), f"missing picture {name}"
    return f'<img class="pic" src="img/{name}.webp" alt="{esc(alt)}" loading="lazy">'

pages = {}
for f in (HERE / "pages").glob("*.html"):
    head, body = f.read_text().split("\n---\n", 1)
    pages[f.stem] = (dict(line.split(": ", 1) for line in head.splitlines()), body)

dist = HERE / "dist"
shutil.rmtree(dist, ignore_errors=True); dist.mkdir()
layout = (HERE / "layout.html").read_text()
for name, (meta, body) in pages.items():
    group = next((names for _, names in TABS if name in names), [])
    sub = "" if len(group) < 2 else '<nav class="sub" aria-label="In this section">' + "".join(
        f'<a href="{n}.html"{" aria-current=page" if n == name else ""}>{pages[n][0]["nav"]}</a>' for n in group) + "</nav>"
    if "banner" in meta:
        img, alt = meta["banner"].split(" | ")
        body = (f'<div class="banner"><img src="img/{img}.webp" alt="{esc(alt)}"></div>\n'
                f'<div class="title">{sub}<h1>{meta["title"]}</h1><p>{meta["lead"]}</p></div>\n{body}')
    nav = "".join(f'<a href="{names[0]}.html"{" aria-current=true" if name in names else ""}>{tab}</a>' for tab, names in TABS)
    title = meta["title"] if name == "index" else meta["title"] + " | Neoplex"
    page = layout
    for k, v in {"NAV": nav, "HEADER": "over home" if name == "index" else "over" if "banner" in meta else "", "BODY": body, "TITLE": title, "DESCRIPTION": esc(meta["description"]), **values}.items():
        page = page.replace("{{" + k + "}}", v)
    page = re.sub(r"\{\{img:([\w-]+)\|([^}]*)\}\}", picture, page)
    if name == "404":  # served at any address, so its links can't be relative
        page = page.replace("<head>", '<head>\n<base href="/neoplex/">')
    assert "{{" not in page, f"unfilled placeholder in {name}"
    (dist / f"{name}.html").write_text(page)
for f in ("style.css", "site.js", "icon.svg", "touch-icon.png"): shutil.copy(HERE / f, dist / f)
for d in ("fonts", "img"): shutil.copytree(HERE / d, dist / d)

# Our own files for a manual install: our mods and the settings. Other people's mods are only linked, never copied here.
with zipfile.ZipFile(dist / "Neoplex-Files.zip", "w", zipfile.ZIP_DEFLATED) as z:
    for f in sorted(pack_dir.rglob("*")):
        rel = f.relative_to(pack_dir).as_posix()
        if f.is_file() and rel not in ("pack.toml", "index.toml") and not rel.endswith(".pw.toml"):
            assert not rel.endswith(".jar") or rel.startswith("mods/neoplex-"), f"{rel} isn't ours to share"
            z.write(f, rel)
print(f"Built {len(pages)} pages for pack {pack['version']} with {count} mods")
