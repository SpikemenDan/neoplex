"""Builds the website into site/dist. Run: python3 site/build.py [--pack pack/packwiz]

The mod list comes from the pack's packwiz files, so it always matches the pack. Names and
descriptions are in mods.json; a mod that isn't there yet is listed under "New in the pack".
"""
import argparse, html, json, re, shutil, tomllib
from pathlib import Path

# Download links. Set each one once that release is out; empty shows "coming soon".
# Windows: https://github.com/SpikemenDan/neoplex/releases/latest/download/Neoplex-Launcher.exe
DOWNLOADS = {"WINDOWS": ("Windows", ""), "MAC": ("Mac", "")}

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
page = (HERE / "index.html").read_text()
for k, v in {"MODS": "\n".join(out), "LIBS": ", ".join(l for _, l, _, _ in libs), "COUNT": str(count), "VERSION": esc(pack["version"]),
             "MC": esc(pack["versions"]["minecraft"]), "NEOFORGE": esc(pack["versions"]["neoforge"]), **buttons}.items():
    page = page.replace("{{" + k + "}}", v)
assert "{{" not in page, "unfilled placeholder"

dist = HERE / "dist"
shutil.rmtree(dist, ignore_errors=True); dist.mkdir()
(dist / "index.html").write_text(page)
for f in ("style.css", "site.js", "icon.svg"): shutil.copy(HERE / f, dist / f)
shutil.copytree(HERE / "fonts", dist / "fonts")
print(f"Built {dist} for pack {pack['version']} with {count} mods")
