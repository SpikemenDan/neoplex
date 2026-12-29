"""Writes pack/packwiz-server/, which the Neoplex Server app installs from.

Usage: python3 pack/packwiz-server-gen.py <unpacked server zip>

The mods come from the zip's mods folder and the configs from pack/server-config. No mod is stored
here except our own two: each one is linked to its original download, found in pack/packwiz or by
its sha1 on Modrinth. If a mod is on neither, add its link to LINKS below.
The versions are copied from pack/packwiz/pack.toml, so generate that one first.
"""
import hashlib, json, os, re, shutil, sys, tomllib, urllib.request

PACK = os.path.dirname(os.path.abspath(__file__))
OUT = f'{PACK}/packwiz-server'
MODS = os.path.join(sys.argv[1], 'mods')
OURS = re.compile(r'neoplex-(core|farming|fixes)-[0-9.]+\.jar')
LINKS = {}  # file name: direct https link
# The server app never touches these either (see protected in launcher/core/server.go, checkServerPack).
NEVER = {'neoplexcore-server.toml', 'neoplexcore-base-values.csv'}

def read(p):
    with open(p, 'rb') as f: return f.read()
def write(rel, b):
    p = f'{OUT}/{rel}'
    os.makedirs(os.path.dirname(p), exist_ok=True)
    with open(p, 'wb') as f: f.write(b)
    return hashlib.sha256(b).hexdigest()
q = json.dumps

jars = {n: read(f'{MODS}/{n}') for n in sorted(os.listdir(MODS)) if n.endswith('.jar')}
if len(jars) < 20: sys.exit(f'only {len(jars)} mods in {MODS}, is this the unpacked server zip?')
sha1 = {n: hashlib.sha1(b).hexdigest() for n, b in jars.items()}

link = {}  # sha1: url
for f in os.listdir(f'{PACK}/packwiz/mods'):
    if f.endswith('.pw.toml'):
        d = tomllib.loads(read(f'{PACK}/packwiz/mods/{f}').decode())['download']
        if d['hash-format'] == 'sha1': link[d['hash']] = d['url']
req = urllib.request.Request('https://api.modrinth.com/v2/version_files', headers={'Content-Type': 'application/json', 'User-Agent': 'packwiz-server-gen'},
    data=json.dumps({'hashes': list(sha1.values()), 'algorithm': 'sha1'}).encode())
for h, v in json.load(urllib.request.urlopen(req)).items():
    for f in v['files']:
        if f['hashes']['sha1'] == h: link.setdefault(h, f['url'])
missing = [n for n in jars if not OURS.fullmatch(n) and n not in LINKS and sha1[n] not in link]
if missing: sys.exit('no original download found for: ' + ', '.join(missing))

shutil.rmtree(OUT, ignore_errors=True)
index = []
for n, b in jars.items():
    if OURS.fullmatch(n):
        index.append((f'mods/{n}', write(f'mods/{n}', b), False))
        continue
    rel = 'mods/' + re.sub(r'[^a-z0-9]+', '-', n[:-4].lower()).strip('-') + '.pw.toml'
    t = f'name = {q(n[:-4])}\nfilename = {q(n)}\nside = "both"\n\n[download]\nurl = {q(LINKS.get(n) or link[sha1[n]])}\nhash-format = "sha1"\nhash = {q(sha1[n])}\n'
    index.append((rel, write(rel, t.encode()), True))
for d, _, names in os.walk(f'{PACK}/server-config'):
    for n in names:
        src = os.path.join(d, n)
        rel = 'config/' + os.path.relpath(src, f'{PACK}/server-config').replace(os.sep, '/')
        if n not in NEVER: index.append((rel, write(rel, read(src)), False))
# Global datapacks (Moonlight loads them into every world) are shared with the player pack.
for d, _, names in os.walk(f'{PACK}/packwiz/moonlight-global-datapacks'):
    for n in names:
        src = os.path.join(d, n)
        rel = os.path.relpath(src, f'{PACK}/packwiz').replace(os.sep, '/')
        index.append((rel, write(rel, read(src)), False))
# Files for the server's main folder (the multiplayer list icon). The server app allows only these names there.
for n in sorted(os.listdir(f'{PACK}/server-root')):
    index.append((n, write(n, read(f'{PACK}/server-root/{n}')), False))
index.sort()
if len({f for f, _, _ in index}) != len(index): sys.exit('two files ended up with the same name')
t = 'hash-format = "sha256"\n' + ''.join(f'\n[[files]]\nfile = {q(f)}\nhash = {q(h)}\n' + 'metafile = true\n' * m for f, h, m in index)
h = write('index.toml', t.encode())
v = tomllib.loads(read(f'{PACK}/packwiz/pack.toml').decode())
write('pack.toml', f'''name = "Neoplex Server"
author = "SpikemenDan"
version = {q(v["version"])}
pack-format = "packwiz:1.1.0"

[index]
file = "index.toml"
hash-format = "sha256"
hash = {q(h)}

[versions]
minecraft = {q(v["versions"]["minecraft"])}
neoforge = {q(v["versions"]["neoforge"])}
'''.encode())
print(f'{v["version"]}: {len(jars)} mods, {len(index) - len(jars)} config files')
