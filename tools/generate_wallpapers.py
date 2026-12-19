import numpy as np, cv2, sys
W,H=1080,2340
rng=np.random.default_rng(7)
yy,xx=np.mgrid[0:H,0:W].astype(np.float32)
Y=yy/H; X=xx/W
def noise(scale, seed, w=W, h=H):
    r=np.random.default_rng(seed)
    g=r.random((max(2,int(h/scale))+2, max(2,int(w/scale))+2)).astype(np.float32)
    return cv2.resize(g,(w,h),interpolation=cv2.INTER_CUBIC)
def fbm(seed, base=600, oct=6, w=W, h=H):
    a=np.zeros((h,w),np.float32); amp=1; tot=0; s=base
    for i in range(oct):
        a+=amp*noise(s,seed+i,w,h); tot+=amp; amp*=0.5; s/=2
    return a/tot
def lerp(a,b,t): return a+(b-a)*t[...,None]
def grad(stops, t):
    t=np.clip(t,0,1); out=np.zeros(t.shape+(3,),np.float32)
    if stops[-1][0]<1: stops=list(stops)+[(1.0,stops[-1][1])]
    for (p0,c0),(p1,c1) in zip(stops,stops[1:]):
        m=(t>=p0)&(t<=p1); u=((t-p0)/(p1-p0+1e-6))
        out[m]=(np.array(c0)+(np.array(c1)-np.array(c0))*u[m][:,None])
    return out
def hexc(h): h=h.lstrip('#'); return [int(h[i:i+2],16)/255 for i in (0,2,4)]
def stars(img, n, seed, maxr=1.6):
    r=np.random.default_rng(seed)
    layer=np.zeros((H,W),np.float32)
    xs=r.integers(0,W,n); ys=r.integers(0,H,n); b=r.random(n)**3
    layer[ys,xs]=b*3
    layer=cv2.GaussianBlur(layer,(0,0),maxr)*4+ cv2.GaussianBlur(layer,(0,0),6)*0.6
    return img+np.clip(layer,0,1)[...,None]*np.array([1,0.97,1.0])
def save(name,img,grain=0.012):
    img=img+ (np.random.default_rng(1).random(img.shape[:2]).astype(np.float32)[...,None]-0.5)*grain
    out=(np.clip(img,0,1)*255).astype(np.uint8)[...,::-1]
    cv2.imwrite(f'{name}.webp',out,[cv2.IMWRITE_WEBP_QUALITY,82]); print(name)

which=sys.argv[1:] or ['aurora','nebula','dunes','mountains','liquid','ocean','ember','glacier']
if 'aurora' in which:
    img=grad([(0,hexc('02030a')),(0.55,hexc('061226')),(1,hexc('0b1f2e'))],Y)
    img=stars(img,1400,3)
    curt=np.zeros((H,W),np.float32); col=np.zeros((H,W,3),np.float32)
    for k,(cy,amp,wid,c1,c2,seed) in enumerate([(0.36,0.06,0.09,'34f5a6','8b5cf6',11),(0.5,0.05,0.07,'22d3ee','a78bfa',21),(0.27,0.04,0.05,'7c3aed','34f5a6',31)]):
        n1=fbm(seed,900,4,W,1)[0]; center=cy+amp*np.sin(X*6.3+k)+ (n1-0.5)*0.12
        d=(Y-center)
        up=np.exp(-np.maximum(-d,0)/ (wid*2.6)); down=np.exp(-(np.maximum(d,0)/(wid*0.35))**2)
        streak=0.55+0.45*fbm(seed+5,70,3,W,1)[0]**1.5
        inten=up*down*streak*(0.8 if k else 1.0)
        t=np.clip((center-Y)/(wid*2.6)+0.2,0,1)
        c=lerp(np.array(hexc(c1)),np.array(hexc(c2)),t)
        col+=c*inten[...,None]*0.95
    glow=cv2.GaussianBlur(col,(0,0),30)
    img=img+col*0.9+glow*0.5
    hz=np.clip((Y-0.82)/0.18,0,1); ridge=0.86+0.04*fbm(5,300,5,W,1)[0]
    img=np.where((Y>ridge)[...,None], np.array(hexc('020306'))*(1-0.3*hz[...,None]), img)
    save('aurora',img)
if 'nebula' in which:
    f=fbm(41,700,7); g=fbm(91,400,6)
    t=np.clip((f-0.35)*2.2,0,1)
    img=grad([(0,hexc('030208')),(0.35,hexc('1b0b3a')),(0.6,hexc('5b1a8c')),(0.8,hexc('d9468f')),(1,hexc('ffd1e8'))],t*0.85+g*0.15)
    dust=np.clip((g-0.5)*3,0,1)
    img=img*(1-0.55*dust[...,None])
    img=stars(img,2600,8,1.2)
    save('nebula',img)
if 'dunes' in which:
    img=grad([(0,hexc('2a1150')),(0.3,hexc('b23a6f')),(0.52,hexc('ff8a5b')),(0.62,hexc('ffc78a'))],Y/0.62)
    sun=np.exp(-(((X-0.62)/0.12)**2+((Y-0.5)/0.055)**2)); img+=np.array(hexc('fff0c8'))*np.clip(sun*1.2,0,1)[...,None]
    img+=np.array(hexc('ffb36b'))*cv2.GaussianBlur(sun,(0,0),80)[...,None]*0.5
    layers=[('c8506b',0.55),('8f2f5e',0.62),('5d1d4d',0.7),('35113a',0.79),('1a0820',0.9)]
    for i,(c,base) in enumerate(layers):
        n=fbm(100+i,500,3,W,1)[0]
        yline=base+0.035*np.sin(X*(3+i)+i*1.7)+0.05*(n-0.5)
        m=Y>yline
        shade=np.clip((Y-yline)*6,0,0.35)
        img=np.where(m[...,None], np.array(hexc(c))*(1-shade[...,None]), img)
    save('dunes',img)
if 'mountains' in which:
    img=grad([(0,hexc('0b1630')),(0.45,hexc('3a3f7a')),(0.62,hexc('f0a6a0'))],Y/0.62)
    img=stars(img,500,12,1.0)
    for i,(c,base,rough) in enumerate([('6b6fa8',0.5,0.12),('4b4f8a',0.58,0.14),('33356a',0.67,0.16),('1f1f48',0.77,0.17),('0c0c22',0.88,0.15)]):
        n=fbm(200+i,700,7,W,1)[0]
        yline=base-rough*(n-0.3)
        m=Y>yline
        fog=np.clip(1-(Y-yline)*9,0,1)*0.35
        c=np.array(hexc(c)); fogc=np.array(hexc('c9b7e8'))
        img=np.where(m[...,None], c*(1-fog[...,None])+fogc*fog[...,None]*0.6, img)
    save('mountains',img)
if 'liquid' in which:
    img=np.zeros((H,W,3),np.float32)+np.array(hexc('07060d'))
    blobs=[(0.2,0.2,0.45,'8b5cf6'),(0.85,0.35,0.4,'22d3ee'),(0.3,0.7,0.5,'ec4899'),(0.8,0.85,0.35,'6366f1'),(0.55,0.48,0.3,'f97316')]
    for bx,by,r,c in blobs:
        d=((X-bx)**2*(W/H)**2+(Y-by)**2)/(r*0.5)**2
        img+=np.array(hexc(c))*np.exp(-d)[...,None]*0.85
    warp=fbm(300,500,4)
    img=cv2.remap(img,(xx+ (warp-0.5)*260).astype(np.float32),(yy+(fbm(301,500,4)-0.5)*260).astype(np.float32),cv2.INTER_LINEAR,borderMode=cv2.BORDER_REFLECT)
    img=img/(1+img*0.35)
    save('liquid',img,0.02)
if 'ocean' in which:
    img=grad([(0,hexc('0b4f7a')),(0.4,hexc('063052')),(1,hexc('010812'))],Y)
    n=fbm(400,260,5); c=np.abs(np.sin(n*14))
    caust=cv2.GaussianBlur(np.clip(1-c*2.2,0,1)**3,(0,0),2.5)*np.clip(1-Y*1.4,0,1)
    img+=np.array(hexc('7fe3ff'))*caust[...,None]*0.28
    light=np.exp(-(((X-0.5)/0.35)**2+(Y/0.25)**2)); img+=np.array(hexc('5fd4ff'))*light[...,None]*0.25
    img=stars(img*1.0,350,14,0.8)*0+img+np.clip(cv2.GaussianBlur((np.random.default_rng(3).random((H,W))>0.9993).astype(np.float32),(0,0),1.4)*6,0,1)[...,None]*np.array(hexc('bff3ff'))*np.clip(Y*1.2,0,1)[...,None]*0.6
    save('ocean',img)
if 'ember' in which:
    img=grad([(0,hexc('0c0406')),(1,hexc('1a0608'))],Y)
    f=fbm(500,800,6)
    lines=np.abs(np.sin(f*55+X*3))
    glow=np.clip(1-lines*4,0,1)**2*np.clip(fbm(510,900,3)*1.6-0.3,0,1)
    col=lerp(np.array(hexc('ff3d2e')),np.array(hexc('ffb547')),np.clip(fbm(520,600,3),0,1))
    img+=col*glow[...,None]*1.1+col*cv2.GaussianBlur(glow,(0,0),18)[...,None]*0.6
    save('ember',img)
if 'glacier' in which:
    img=np.zeros((H,W,3),np.float32)+np.array(hexc('f3f1fb'))
    for bx,by,r,c in [(0.1,0.15,0.6,'c7b8ff'),(0.9,0.3,0.55,'b8f0ff'),(0.4,0.75,0.7,'ffd6ec'),(0.85,0.9,0.5,'d6ffe9')]:
        d=((X-bx)**2*(W/H)**2+(Y-by)**2)/(r*0.5)**2
        img=img*(1-0.55*np.exp(-d)[...,None])+np.array(hexc(c))*0.55*np.exp(-d)[...,None]
    save('glacier',img,0.01)
