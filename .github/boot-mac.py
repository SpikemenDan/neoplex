import json,os,sys,time,subprocess,urllib.request,glob
from concurrent.futures import ThreadPoolExecutor
root=os.path.abspath(sys.argv[1]); g=root+'/mc'; name=sorted(glob.glob(g+'/versions/neoforge-*'))[-1].split('/')[-1]
get=lambda u:json.load(urllib.request.urlopen(u))
a=json.load(open(f'{g}/versions/{name}/{name}.json'))
b=get(next(v['url'] for v in get('https://piston-meta.mojang.com/mc/game/version_manifest_v2.json')['versions'] if v['id']=='1.21.1'))
def ok(l):
    r=l.get('rules')
    if not r: return True
    res=False
    for x in r:
        if 'features' in x: return False
        o=x.get('os',{})
        if o.get('name','osx')=='osx' and o.get('arch','arm64')=='arm64': res=x['action']=='allow'
    return res
cp={};miss=[]
for l in a['libraries']+b['libraries']:
    art=l['downloads'].get('artifact')
    if not ok(l) or not art: continue
    k=l['name'].split(':'); key=(k[0],k[1],*k[3:])
    if key in cp: continue
    p=g+'/libraries/'+art['path']; cp[key]=p
    if not os.path.exists(p): miss.append((art['url'],p))
idx=get(b['assetIndex']['url']); os.makedirs(g+'/assets/indexes',exist_ok=True); json.dump(idx,open(f"{g}/assets/indexes/{b['assetIndex']['id']}.json",'w'))
for h in {o['hash'] for o in idx['objects'].values()}: miss.append((f'https://resources.download.minecraft.net/{h[:2]}/{h}',f'{g}/assets/objects/{h[:2]}/{h}'))
def dl(x):
    os.makedirs(os.path.dirname(x[1]),exist_ok=True)
    for _ in range(3):
        try: open(x[1],'wb').write(urllib.request.urlopen(x[0]).read()); return
        except Exception as e: err=e
    raise err
list(ThreadPoolExecutor(24).map(dl,miss))
jar=f'{g}/versions/{name}/{name}.jar'; open(jar,'wb').write(urllib.request.urlopen(b['downloads']['client']['url']).read())
v=dict(library_directory=g+'/libraries',classpath_separator=':',version_name=name,natives_directory=g+'/nat',launcher_name='t',launcher_version='1',classpath=':'.join([*cp.values(),jar]),game_directory=g+'/neoplex',assets_root=g+'/assets',assets_index_name=b['assetIndex']['id'],auth_player_name='Tester',auth_uuid='0'*32,auth_access_token='0',clientid='0',auth_xuid='0',user_type='legacy',version_type='release')
def args(x):
    o=[]
    for i in x:
        if isinstance(i,str): o.append(i)
        elif ok(i): o+=i['value'] if isinstance(i['value'],list) else [i['value']]
    for i,s in enumerate(o):
        for k,w in v.items(): s=s.replace('${'+k+'}',w)
        o[i]=s
    return o
open(g+'/neoplex/options.txt','a').write('onboardAccessibility:false\n')
java=root+'/data/java/jre.bundle/Contents/Home/bin/java'
cmd=[java,'-Xmx4G',*args(b['arguments']['jvm']),*args(a['arguments'].get('jvm',[])),a['mainClass'],*args(b['arguments']['game']),*args(a['arguments']['game'])]
p=subprocess.Popen(cmd,cwd=g+'/neoplex',stdout=open('boot.log','w'),stderr=subprocess.STDOUT)
t=time.time()
while time.time()-t<420 and p.poll() is None:
    time.sleep(3)
    if 'Finished uploading vanilla shaders' in open('boot.log',errors='replace').read(): time.sleep(25); break
subprocess.run(['screencapture','-x','game.png'])
print('exit',p.poll(),'after',int(time.time()-t)); s=open('boot.log',errors='replace').read()
print('\n'.join(l[:300] for l in s.splitlines() if any(k in l for k in ('OpenGL','GL_','Caused by','FATAL','Crash','UnsatisfiedLink','Finished uploading','Sound engine','GLFW')))[:6000]); print('---TAIL\n'+s[-3000:])
sys.exit(0 if p.poll() is None else 1)
