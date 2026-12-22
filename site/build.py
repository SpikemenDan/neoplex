"""Builds the website into site/dist. Run: python3 site/build.py [--pack pack/packwiz]

Each file in pages/ is one page: "key: value" lines, then ---, then the HTML. layout.html goes around
it. Pages with a "nav" line appear in the top strip, in the order of NAV below.

The mod list comes from the pack's packwiz files, so it always matches the pack. Names and
descriptions are in mods.json; a mod that isn't there yet is listed under "New in the pack".
"""
import argparse, html, json, re, shutil, subprocess, tomllib
from datetime import datetime, timezone
from pathlib import Path

# Download links. Set each one once that release is out; empty shows "coming soon".
# Windows: https://github.com/SpikemenDan/neoplex/releases/latest/download/Neoplex-Launcher.exe
# Mac: https://github.com/SpikemenDan/neoplex/releases/latest/download/Neoplex-Launcher-Mac.zip
DOWNLOADS = {"WINDOWS": ("Windows", ""), "MAC": ("Mac", "")}

NAV = ["rules", "laws", "status", "land", "money", "commands", "mods"]

HERE = Path(__file__).parent
ap = argparse.ArgumentParser()
ap.add_argument("--pack", type=Path, default=HERE.parent / "pack/packwiz")
pack_dir = ap.parse_args().pack
esc = html.escape

pack = tomllib.loads((pack_dir / "pack.toml").read_text())
info = json.loads((HERE / "mods.json").read_text())
groups = {t: [] for t in info["types"] + ["New in the pack"]}

for f in sorted((pack_dir / "mods").glob("*.pw.toml")):
    t = tomllib.loads(f.read_text())
    modrinth = t.get("update", {}).get("modrinth", {}).get("mod-id") or next(iter(re.findall(r"modrinth\.com/data/(\w+)/", t["download"]["url"])), None)
    key = modrinth or next((k for k in info["mods"] if t["filename"].lower().startswith(k.lower())), None)
    if key in info["mods"]:
        name, kind, *rest = info["mods"][key]
    else:
        print("Not in mods.json:", t["filename"], modrinth)
        name, kind, rest = re.split(r"[-_]\d", t["filename"])[0], "New in the pack", []
    desc, optional = (rest + ["", ""])[:2]
    label = f'<a href="https://modrinth.com/mod/{modrinth}">{esc(name)}</a>' if modrinth else f"<b>{esc(name)}</b>"
    groups[kind].append((name, label, desc, optional))

libs = groups.pop("Libraries")
out = []
for kind, mods in groups.items():
    if not mods: continue
    items = "".join(f'<li>{l}{" <em>optional</em>" if o else ""}{f"<span>{esc(d)}</span>" if d else ""}</li>' for _, l, d, o in mods)
    out.append(f"<section><h3>{esc(kind)}</h3><ul>{items}</ul></section>")

buttons = {k: f'<a class="btn" href="{esc(url)}">Download for {os}</a>' if url else f'<p class="soon">The {os} download is coming soon.</p>'
           for k, (os, url) in DOWNLOADS.items()}
count = sum(map(len, groups.values())) + len(libs)

# When the pack last changed: the newest commit that touched it (needs the full git history)
stamp = subprocess.run(["git", "log", "-1", "--format=%ct", "--", str(pack_dir.resolve())], cwd=HERE, capture_output=True, text=True).stdout.strip()
assert stamp, "no git history for the pack, so the update time is unknown"
updated = datetime.fromtimestamp(int(stamp), timezone.utc)

values = {"MODS": "\n".join(out), "LIBS": ", ".join(l for _, l, _, _ in libs), "COUNT": str(count), "VERSION": esc(pack["version"]),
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
    if "banner" in meta:
        img, alt = meta["banner"].split(" | ")
        body = (f'<div class="banner"><img src="img/{img}.webp" alt="{esc(alt)}"></div>\n'
                f'<div class="title"><h1>{meta["title"]}</h1><p>{meta["lead"]}</p></div>\n{body}')
    nav = "".join(f'<a href="{n}.html"{" aria-current=page" if n == name else ""}>{pages[n][0]["nav"]}</a>' for n in NAV)
    title = meta["title"] if name == "index" else meta["title"] + " | Neoplex"
    page = layout
    for k, v in {"NAV": nav, "BODY": body, "TITLE": title, "DESCRIPTION": esc(meta["description"]), **values}.items():
        page = page.replace("{{" + k + "}}", v)
    page = re.sub(r"\{\{img:([\w-]+)\|([^}]*)\}\}", picture, page)
    assert "{{" not in page, f"unfilled placeholder in {name}"
    (dist / f"{name}.html").write_text(page)
for f in ("style.css", "site.js", "icon.svg"): shutil.copy(HERE / f, dist / f)
for d in ("fonts", "img"): shutil.copytree(HERE / d, dist / d)
print(f"Built {len(pages)} pages for pack {pack['version']} with {count} mods")
