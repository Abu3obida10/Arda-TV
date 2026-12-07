import numpy as np, sys
from PIL import Image
sys.path.insert(0,'.')
import shot
F='/downloads/madrid-launcher/launcher/src/main/res/font'
CSS=f'''<style>@font-face{{font-family:T;src:url(file://{F}/tajawal_regular.ttf);font-weight:400}}@font-face{{font-family:T;src:url(file://{F}/tajawal_bold.ttf);font-weight:700}}@font-face{{font-family:T;src:url(file://{F}/tajawal_extrabold.ttf);font-weight:800}}
body{{margin:0;font-family:T;direction:rtl}} .a{{position:absolute;left:20px;top:20px;white-space:nowrap;line-height:1.5}}
.n{{font-weight:700;color:#E6E6E7}} .m{{font-weight:700;color:#F2CC66}}</style>'''
def piece(name,inner,style):
    open(f'p_{name}.html','w').write(CSS+f'<div class=a style="{style}">{inner}</div>')
    shot.shot(f'/downloads/island/bd/p_{name}.html',f'/downloads/island/bd/p_{name}.png',1400,200)
    a=Image.open(f'p_{name}.png').convert('RGBA'); m=np.array(a)[:,:,3]>10
    ys,xs=np.where(m); return a.crop((xs.min(),ys.min(),xs.max()+1,ys.max()+1))
P={}
P['st']=piece('st','النهاية','font-size:24px;font-weight:700;color:#fff')
P['z']=piece('z','0','font-size:116px;font-weight:700;color:#fff;line-height:1')
TKS=sys.argv[1] if len(sys.argv)>1 else '19'
P['tk']=piece('tk',f'<b style="font-weight:800;color:#fff">ريال مدريد <span dir=ltr style="unicode-bidi:isolate">0-4</span> ريال سوسيداد (النهاية)</b><span style="color:#cdd5e0;font-weight:400"> · كامافينجا وروديغر وغولر وفينيسيوس</span>',f'font-size:{TKS}px')
for k,n,mn in (('r1','كامافينجا','٥١′'),('r2','روديغر','٦٥′'),('r3','غولر','٧١′'),('r4','فينيسيوس','٧٦′')):
    P[k]=piece(k,f'<span class=n>{n}</span> <span class=m>{mn}</span>','font-size:18px')
for k,v in P.items(): print(k,v.size)
import pickle; pickle.dump({k:v for k,v in P.items()},open('P.pkl','wb'))
