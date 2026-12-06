import numpy as np, pickle
from PIL import Image
P=pickle.load(open('P.pkl','rb'))
src=Image.open('../backdrop.png').convert('RGB'); S=np.array(src)
out=S.copy()
def clean(x0,y0,x1,y1,ref=None):
    for y in range(y0,y1): out[y,x0:x1]=out[y,(ref if ref is not None else x0-4)]
clean(900,180,1030,214); clean(772,336,858,428); clean(1066,336,1156,428)
clean(766,462,858,492); clean(978,464,1246,496)
# ticker reflow
tk=P['tk']; delta=tk.size[0]-431
SH0,SH1=429,1332
blk=S[1018:1070,SH0:SH1].copy()
out[1018:1070,SH0-delta:SH1-delta]=blk
# fill freed right zone
out[1018:1070,SH1-delta:SH1]=S[1018:1070,SH1:SH1+1] if False else out[1018:1070,SH1-delta:SH1]
# clear item 6 zone
X1=SH0-delta
for y in range(1018,1070):
    a=out[y,56].astype(float); b=out[y,X1+2].astype(float)
    for x in range(60,X1):
        t=(x-56)/(X1+2-56); out[y,x]=(a*(1-t)+b*t).round()
im=Image.fromarray(out)
def paste(p,x,y): im.paste(p,(x,y),p)
# gap between old item end 1332 region: fill [1332-delta .. 1772-tk] with pill bg then new item
for y in range(1018,1070): out[y,SH1-delta:1790]=S[y,1334]
im=Image.fromarray(out)
paste(tk,1773-tk.size[0],1045-tk.size[1]//2-0)
# status
st=P['st']; paste(st,961-st.size[0]//2,184)
z=P['z']; paste(z,811-z.size[0]//2,344)
four=src.crop((1698,342,1758,418)).convert('RGBA')
# build alpha from luminance so no bg box
a=np.array(four); lum=a[:,:,:3].max(2).astype(float); al=np.clip((lum-16)/(255-16),0,1)
a[:,:,:3]=255; a[:,:,3]=(al*255).astype(np.uint8)
four=Image.fromarray(a); paste(four,1109-30,343)
for k,(rx,y) in {'r1':(1237,446),'r2':(1092,446),'r3':(1237,488),'r4':(1092,488)}.items():
    paste(P[k],rx-P[k].size[0],y)
im.save('backdrop-v10.png')
print('delta',delta)
