"""
Builds the menu's font (assets/neoplexcore/font/menu_text.ttf and font/menu/*.json): Miracode, a smooth take on
Minecraft's letters (SIL Open Font License), with Minecraft's own letter widths, a little bolder.

    npm pack @fontsource/miracode      # and unpack it
    pip install fonttools brotli skia-pathops
    python3 menu_font.py <package>/files/miracode-latin-400-normal.woff2 <package>/files/miracode-extra-400-normal.woff2
"""
import json, pathlib
import sys
from fontTools.ttLib import TTFont
from fontTools.fontBuilder import FontBuilder
from fontTools.pens.recordingPen import DecomposingRecordingPen
from fontTools.pens.transformPen import TransformPen
from fontTools.pens.ttGlyphPen import TTGlyphPen
from fontTools.pens.cu2quPen import Cu2QuPen
import pathops
FONTS=pathlib.Path(__file__).resolve().parents[1]/'src/main/resources/assets/neoplexcore/font'
PX,D=256,28 # units per Minecraft pixel; how much bolder on each side
glyphs,widths,cmap={},{},{}
def rect(p,x0,y0,x1,y1):
    p.moveTo((x0,y0));p.lineTo((x0,y1));p.lineTo((x1,y1));p.lineTo((x1,y0));p.closePath()
def finish(name,path):
    path.simplify(fix_winding=True,keep_starting_points=False,clockwise=True)
    t=TTGlyphPen(None); path.draw(Cu2QuPen(t,1.0)); glyphs[name]=t.glyph()
h=(PX-192)//2-D # side gap of a stroke inside its pixel
for src in sys.argv[1:]:
    f=TTFont(src); gs=f.getGlyphSet()
    for cp,n in f.getBestCmap().items():
        if cp in cmap or cp<32 or cp>0x24F and not 0x2000<=cp<=0x23FF: continue # other scripts use the game's own font
        name='u%04X'%cp; path=pathops.Path()
        for dx in (-D,D):
            for dy in (-D,D): gs[n].draw(TransformPen(path.getPen(glyphSet=gs),(1,0,0,1,dx,dy-PX)))
        if cp in (ord('i'),ord('l'),ord('|'),ord(',')):
            path=pathops.Path(); p=path.getPen(); a,b=h,PX-h
            if cp==ord('i'): rect(p,a,h,b,5*PX-h); rect(p,a,6*PX+h,b,7*PX-h)
            elif cp==ord('l'): rect(p,a,h,b,7*PX-h)
            elif cp==ord(','): p.moveTo((a,-PX+h));p.lineTo((a+40,PX-h));p.lineTo((b+40,PX-h));p.lineTo((b-60,-PX+h));p.closePath() # longer than a full stop
            else: rect(p,a,-PX+h,b,7*PX-h)
        if cp in (32,0xA0): glyphs[name]=TTGlyphPen(None).glyph(); widths[name]=4*PX; cmap[cp]=name; continue
        path.simplify(fix_winding=True,clockwise=True)
        if not list(path.segments): continue
        x0,_,x1,_=path.bounds
        ink=max(1,round((x1-x0)/PX)) # whole pixels of ink
        shift=(ink*PX-(x1-x0))/2-x0
        q=pathops.Path(); path.draw(TransformPen(q.getPen(),(1,0,0,1,round(shift),0)))
        finish(name,q); widths[name]=(ink+1)*PX; cmap[cp]=name
glyphs['.notdef']=TTGlyphPen(None).glyph(); widths['.notdef']=6*PX
order=['.notdef']+[n for n in glyphs if n!='.notdef']
fb=FontBuilder(9*PX,isTTF=True); fb.setupGlyphOrder(order); fb.setupCharacterMap(cmap); fb.setupGlyf(glyphs)
fb.setupHorizontalMetrics({n:(widths[n],getattr(fb.font['glyf'][n],'xMin',0) or 0) for n in order})
fb.setupHorizontalHeader(ascent=9*PX,descent=-2*PX)
fb.setupNameTable({'familyName':'Neoplex Text','styleName':'Regular','copyright':'Based on Miracode, Copyright (c) 2022 Idrees Hassan. SIL Open Font License 1.1.','licenseDescription':'SIL Open Font License 1.1'})
fb.setupOS2(sTypoAscender=9*PX,sTypoDescender=-2*PX,usWinAscent=9*PX,usWinDescent=2*PX); fb.setupPost()
# a do-nothing program: without one, FreeType "corrects" the letters' shapes, which bends them at small sizes
from fontTools.ttLib import newTable
from fontTools.ttLib.tables.ttProgram import Program
fb.font['fpgm']=newTable('fpgm'); fb.font['fpgm'].program=Program(); fb.font['fpgm'].program.fromBytecode(bytes([0xB0,0,0x21])) # PUSHB 0, POP
fb.font['maxp'].maxStackElements=1; fb.save(FONTS/'menu_text.ttf')

# one file per size on screen; keep in step with MenuFont.SIZES
(FONTS/'menu').mkdir(exist_ok=True)
for o in (75,100,150,200,225,300,375,400,450,500,525,600,700,750,800,900,1050,1200):
    for name,file in (('text','menu_text'),('bungee','bungee')):
        providers=[{'type':'ttf','file':'neoplexcore:%s.ttf'%file,'shift':[0,0],'size':9,'oversample':o/100},{'type':'reference','id':'minecraft:default'}]
        (FONTS/'menu'/('%s_%d.json'%(name,o))).write_text(json.dumps({'providers':providers})+'\n')
