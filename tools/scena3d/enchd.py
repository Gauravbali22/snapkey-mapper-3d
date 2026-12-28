from PIL import Image; import glob,os,sys
from concurrent.futures import ProcessPoolExecutor
q,w,aq=map(int,sys.argv[1:4]); D={'idle':42,'press':40,'sleep':80,'worry':47}; sz=(w,round(w*1520/1800))
def e(k):
    f=[Image.open(x).convert('RGBA').resize(sz,Image.LANCZOS) for x in sorted(glob.glob(f'hd/{k}[0-9]*.png'))]
    f[0].save(f'assets/{k}.webp',save_all=True,append_images=f[1:],duration=D[k],loop=1 if k=='press' else 0,quality=q,alpha_quality=aq,method=6,kmin=9,kmax=24)
    return k,len(f),os.path.getsize(f'assets/{k}.webp')
if __name__=='__main__':
    with ProcessPoolExecutor(4) as p: r=list(p.map(e,D))
    print(q,w,aq,r,sum(x[2] for x in r))
