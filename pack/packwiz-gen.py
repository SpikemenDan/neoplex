# Writes pack/packwiz/ from /tmp/p18 (unpacked player zip) and /tmp/pw/files.json (from a Modrinth
# version_files lookup of those jars by sha1). CurseForge-only mods use direct forgecdn URLs below.
import json,hashlib,os,re,shutil
OUT='/home/user/neoplex/pack/packwiz'
shutil.rmtree(OUT,ignore_errors=True); os.makedirs(OUT+'/mods')
files=json.load(open('/tmp/pw/files.json'))
cf={'WI-Zoom-1.6-MC1.21.1-NeoForge.jar':'https://mediafilez.forgecdn.net/files/6288/498/WI-Zoom-1.6-MC1.21.1-NeoForge.jar',
 'cgs-aeronautics-compat-1.1.0.jar':'https://mediafilez.forgecdn.net/files/9410/969/cgs-aeronautics-compat-1.1.0.jar',
}
extra=[
 dict(name='zenadesidelight-1.21.1-0.2.jar',sha1='c2ab2993bad1501ff0cc2b03648d0b401406b7fe',url='https://cdn.modrinth.com/data/wjfcAXkh/versions/E787UKJb/zenadesidelight-1.21.1-0.2.jar',project='wjfcAXkh',version='E787UKJb',path='mods/x'),
 dict(name='fzzy_config-0.7.7+fix1+1.21+neoforge.jar',sha1='aa04a2ddbce2f50b21d667d2f3e589f9e043e472',url='https://cdn.modrinth.com/data/hYykXjDp/versions/jRuOkBAG/fzzy_config-0.7.7%2Bfix1%2B1.21%2Bneoforge.jar',project='hYykXjDp',version='jRuOkBAG',path='mods/x'),
 dict(name='immersive_paintings-neoforge-1.21.1-0.8.2.jar',sha1='b3e38ffcba8c639c2ac08074b6ddf7698f26cba4',url='https://cdn.modrinth.com/data/6txNkua3/versions/8fksg6yl/immersive_paintings-neoforge-1.21.1-0.8.2.jar',project='6txNkua3',version='8fksg6yl',path='mods/x'),
 dict(name='kotlinforforge-5.13.0-all.jar',sha1='b1d5563f4e3db9ec4a4a2b371560aa171d6de237',url='https://cdn.modrinth.com/data/ordsPcFz/versions/9ZlVvei8/kotlinforforge-5.13.0-all.jar',project='ordsPcFz',version='9ZlVvei8',path='mods/x'),
 dict(name='xercapaint-neoforge-1.21.1-3.0.0.jar',sha1='ec472e22adadc2ea6dcf5bbba621096ca7e078a1',url='https://cdn.modrinth.com/data/YOs4tZea/versions/V6xYiN2f/xercapaint-neoforge-1.21.1-3.0.0.jar',project='YOs4tZea',version='V6xYiN2f',path='mods/x'),
dict(name='etched-5.1.0.jar',sha1='0cc1f1d0bc5d9af3f9ffbb8ce166f5cc9b59ec89',url='https://cdn.modrinth.com/data/zi3Fnfmc/versions/h6eJfwiW/etched-5.1.0.jar',project='zi3Fnfmc',version='h6eJfwiW',path='mods/x'),
 dict(name='Essential_1-5-3_neoforge_1-21-1.jar',sha1='5514529b137ac49aaa4fd10d26192a070f9a6b76',url='https://cdn.modrinth.com/data/k2ZPuTBm/versions/M4P8TCdl/Essential_1-5-3_neoforge_1-21-1.jar',project='k2ZPuTBm',version='M4P8TCdl',path='mods/x'),
 dict(name='vista-1.21.1-7.0.0-neoforge.jar',sha1='c7299e0b393256c69189c10756b98970ef0fafe1',url='https://cdn.modrinth.com/data/zuARv1N7/versions/5aCndswx/vista-1.21.1-7.0.0-neoforge.jar',project='zuARv1N7',version='5aCndswx',path='mods/x'),
 dict(name='moonlight-1.21.1-3.9.6-neoforge.jar',sha1='4b60db30bca9e3d032146256ba7553834997ec32',url='https://cdn.modrinth.com/data/twkfQtEc/versions/RPo9xKin/moonlight-1.21.1-3.9.6-neoforge.jar',project='twkfQtEc',version='RPo9xKin',path='mods/x'),
 dict(name='sound-physics-remastered-neoforge-1.21.1-1.5.5.jar',sha1='e6e44dad18ace04a0fe7579a54af65a983a9b7bb',url='https://cdn.modrinth.com/data/qyVF9oeo/versions/FzWntP3D/sound-physics-remastered-neoforge-1.21.1-1.5.5.jar',project='qyVF9oeo',version='FzWntP3D',path='optional/Sound-Physics/x'),
 dict(name='recruits-1.21.1-1.15.2.jar',sha1='950b96c29619523c517133f01bc4a7347e9c050b',url='https://cdn.modrinth.com/data/WOg9lm4u/versions/IYZdzeH9/recruits-1.21.1-1.15.2.jar',project='WOg9lm4u',version='IYZdzeH9',path='mods/x')]
skip={'DistantHorizons-3.4.1-1.21.1-fabric-neoforge.jar','Incendium_1.21.x_v5.4.4.jar','Nullscape_1.21.x_v1.2.14.jar'}
opt={'sound-physics-remastered-neoforge-1.21.1-1.5.5.jar':'Sound Physics: Cave echoes and muffled sounds.'}
voxy='Voxy: Longer view distance for strong PCs.'
def q(s): return json.dumps(s)
idx=[]
for x in files+extra:
    n=x['name']
    if n in skip: continue
    url=x.get('url') or cf[n]
    slug=re.sub(r'[^a-z0-9]+','-',n.lower().rsplit('.jar',1)[0]).strip('-')
    t=f'name = {q(n[:-4])}\nfilename = {q(n)}\nside = "client"\n\n[download]\nurl = {q(url)}\nhash-format = "sha1"\nhash = {q(x["sha1"])}\n'
    if 'Voxy-instead' in x['path']:
        t+=f'\n[option]\noptional = true\ndefault = false\ndescription = {q(voxy)}\n'
    elif n in opt:
        t+=f'\n[option]\noptional = true\ndefault = false\ndescription = {q(opt[n])}\n'
    if x.get('project'):
        t+=f'\n[update.modrinth]\nmod-id = {q(x["project"])}\nversion = {q(x["version"])}\n'
    p=f'mods/{slug}.pw.toml'; open(f'{OUT}/{p}','w').write(t)
    idx.append((p,hashlib.sha256(t.encode()).hexdigest()))
it='hash-format = "sha256"\n'+''.join(f'\n[[files]]\nfile = {q(p)}\nhash = {q(h)}\nmetafile = true\n' for p,h in sorted(idx))
# Default keybinds for NEW installs only (preserve = true never overwrites a player's own options.txt).
# WI Zoom moves off V, which Simple Voice Chat uses for its menu.
# The version line must come first, or Minecraft drops the whole file.
# FTB Quests' editor Ctrl+A/Ctrl+D are active everywhere and steal A/D while sprinting, so unbind them.
opts='version:3955\nkey_key.wi_zoom.zoom:key.keyboard.c\nkey_key.ftbquests.gui_editor.select_all:key.keyboard.unknown\nkey_key.ftbquests.gui_editor.select_none:key.keyboard.unknown\nkey_key.createmarketplace.open_market:key.keyboard.semicolon\nkey_iris.keybind.reload:key.keyboard.unknown\n'
open(OUT+'/options.txt','w').write(opts)
it+=f'\n[[files]]\nfile = "options.txt"\nhash = {q(hashlib.sha256(opts.encode()).hexdigest())}\npreserve = true\n'
# Skip first-run pop-ups on NEW installs only: Vista's Iris/Veil warnings.
for f,c in {'config/vista-client.toml':'[general]\n\tiris_warn_screen_off = true\n\tveil_warn_screen_off = true\n'}.items():
    os.makedirs(os.path.dirname(f'{OUT}/{f}'),exist_ok=True); open(f'{OUT}/{f}','w').write(c)
    it+=f'\n[[files]]\nfile = "{f}"\nhash = {q(hashlib.sha256(c.encode()).hexdigest())}\npreserve = true\n'
# Files players need in step with the server: wine settings (tooltips) and the names jar. Replaced on every update.
import subprocess
shutil.copy('/home/user/neoplex/pack/server-config/vinery-common.toml',OUT+'/config/vinery-common.toml')
subprocess.run(['python3','-I','/home/user/neoplex/pack/names/build.py',OUT+'/mods/neoplex-names-1.0.0.jar'],check=True)
for f in ('config/vinery-common.toml','mods/neoplex-names-1.0.0.jar'):
    it+=f'\n[[files]]\nfile = "{f}"\nhash = {q(hashlib.sha256(open(f"{OUT}/{f}","rb").read()).hexdigest())}\n'
open(OUT+'/index.toml','w').write(it)
ih=hashlib.sha256(it.encode()).hexdigest()
open(OUT+'/pack.toml','w').write(f'name = "Neoplex"\nauthor = "SpikemenDan"\nversion = "0.1.27"\npack-format = "packwiz:1.1.0"\n\n[index]\nfile = "index.toml"\nhash-format = "sha256"\nhash = {q(ih)}\n\n[versions]\nminecraft = "1.21.1"\nneoforge = "21.1.268"\n')
print(len(idx),'mod files')
