from PIL import Image,ImageDraw,ImageFilter; import numpy as np,json,random
d=Image.open('out/day.png').convert('RGB'); a=np.asarray(d).astype(float)/255; H,W,_=a.shape; K=2
l=(a@[.3,.59,.11])[...,None]; b=l+(a-l)*.75; b=b**1.35*np.array([.36,.44,.78])+np.array([.015,.025,.075])
y=np.linspace(0,1,H)[:,None,None]; sky=np.clip((540-np.arange(H)/K)/200,0,1)[:,None,None]
top=np.array([.055,.075,.22]);low=np.array([.33,.27,.52]); grad=top+(low-top)*np.clip(np.arange(H)/K/540,0,1)[:,None,None]
m=np.clip((l-.55)*2,0,1); b=b*(1-sky*.75)+sky*.75*(grad+.16*m*np.array([.7,.75,1.]))
im=Image.fromarray((np.clip(b,0,1)*255).astype('uint8')); g=Image.new('RGB',(W,H)); dr=ImageDraw.Draw(g); r=random.Random(3)
lit=[[v*K for v in w] for w in json.load(open('out/wins.json')) if r.random()<.72]
for x,yy,w,h in lit: dr.rectangle([x,yy,x+w,yy+h],fill=(235,150,58))
for x,yy,w,h in lit: dr.rectangle([x-3*K,2*679*K-yy-h*2-20*K,x+w+3*K,2*679*K-yy-20*K],fill=(70,42,18)) if 2*679*K-yy-20*K<800*K else 0
gl=np.asarray(g.filter(ImageFilter.GaussianBlur(9*K))).astype(float)*.8+np.asarray(g.filter(ImageFilter.GaussianBlur(K))).astype(float)*.62
gl[679*K:]*=.6; b=np.asarray(im).astype(float)+gl
flat=np.array([0x1F,0x2B,0x4F]); f=np.clip((np.arange(H)/K-800)/98,0,1)[:,None,None]; b=b*(1-f)+flat*f
Image.fromarray(np.clip(b,0,255).astype('uint8')).save('out/night.png')
