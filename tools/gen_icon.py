import math, sys

def lerp(a,b,t): return a+(b-a)*t
def hexc(h): h=h.lstrip('#'); return tuple(int(h[i:i+2],16) for i in (0,2,4))
def mix(c1,c2,t): return tuple(int(lerp(a,b,t)) for a,b in zip(c1,c2))
def tohex(c): return '#%02X%02X%02X'%c

STOPS=[(0.0,'#4C1D95'),(0.25,'#8B3DFF'),(0.5,'#FF3DAA'),(0.75,'#FFB347'),(1.0,'#2DE2E6')]
def grad(t):
    for (a,ca),(b,cb) in zip(STOPS,STOPS[1:]):
        if t<=b: return mix(hexc(ca),hexc(cb),(t-a)/(b-a))
    return hexc(STOPS[-1][1])

def path_points(n=300, A=29.0, cx=54, cy=54):
    pts=[]
    # lemniscate of Bernoulli, theta from -pi*0.80 .. +pi*0.80 leaves a gap so head and tail are distinct
    t0,t1=-math.pi*0.86, math.pi*0.86
    for i in range(n):
        u=i/(n-1); th=lerp(t0,t1,u)
        d=1+math.sin(th)**2
        x=A*1.55*math.cos(th)/d; y=A*1.55*math.sin(th)*math.cos(th)/d
        pts.append((cx+x,cy+y,u))
    return pts

def snake_svg(glow=True, w=108):
    pts=path_points()
    out=[]
    # radius profile: thin tail -> fat head
    def rad(u):
        return lerp(3.2,8.2,min(1,u/0.15)) if u<0.15 else lerp(8.2,9.4,(u-0.15)/0.85)
    seg=[]
    for i,(x,y,u) in enumerate(pts):
        r = lerp(3.4,8.4,(u/0.12)) if u<0.12 else lerp(8.4,9.3,(u-0.12)/0.88)
        seg.append((x,y,u,r))
    if glow:
        out.append('<g filter="url(#blur)" opacity="0.85">')
        for x,y,u,r in seg[::5]:
            out.append(f'<circle cx="{x:.2f}" cy="{y:.2f}" r="{r*1.55:.2f}" fill="{tohex(grad(u))}"/>')
        out.append('</g>')
    halves=[[t for t in enumerate(seg) if t[1][2]<0.5],[t for t in enumerate(seg) if t[1][2]>=0.5]]
    for half in halves:
        for i,(x,y,u,r) in half:
            if u>=0.5 and u<0.6: continue
            dark=mix(grad(u),(10,5,30),0.6)
            out.append(f'<circle cx="{x:.2f}" cy="{y:.2f}" r="{r+0.9:.2f}" fill="{tohex(dark)}"/>')
        for i,(x,y,u,r) in half:
            c=grad(u)
            out.append(f'<circle cx="{x:.2f}" cy="{y:.2f}" r="{r:.2f}" fill="{tohex(c)}"/>')
        for i,(x,y,u,r) in half:
            if i%3==0:
                out.append(f'<circle cx="{x-r*0.3:.2f}" cy="{y-r*0.36:.2f}" r="{r*0.38:.2f}" fill="#fff" opacity="0.10"/>')
    # head details
    hx,hy,hu,hr=seg[-1]
    px,py,_,_=seg[-6]
    ang=math.atan2(hy-py,hx-px)
    ca,sa=math.cos(ang),math.sin(ang)
    # tongue
    tx,ty=hx+ca*(hr+0.5),hy+sa*(hr+0.5)
    out.append(f'<path d="M{tx:.2f},{ty:.2f} L{tx+ca*4:.2f},{ty+sa*4:.2f} M{tx+ca*4:.2f},{ty+sa*4:.2f} L{tx+ca*6-sa*1.7:.2f},{ty+sa*6+ca*1.7:.2f} M{tx+ca*4:.2f},{ty+sa*4:.2f} L{tx+ca*6+sa*1.7:.2f},{ty+sa*6-ca*1.7:.2f}" stroke="#FF2E6E" stroke-width="1.5" stroke-linecap="round" fill="none"/>')
    for s in (-1,1):
        ex=hx+ca*hr*0.38-sa*hr*0.52*s; ey=hy+sa*hr*0.38+ca*hr*0.52*s
        out.append(f'<circle cx="{ex:.2f}" cy="{ey:.2f}" r="{hr*0.40:.2f}" fill="#fff"/>')
        out.append(f'<circle cx="{ex+ca*hr*0.12:.2f}" cy="{ey+sa*hr*0.12:.2f}" r="{hr*0.22:.2f}" fill="#16102B"/>')
        out.append(f'<circle cx="{ex+ca*hr*0.12-hr*0.07:.2f}" cy="{ey+sa*hr*0.12-hr*0.09:.2f}" r="{hr*0.075:.2f}" fill="#fff"/>')
    return "\n".join(out)

def stars():
    import random
    rnd=random.Random(7)
    s=[]
    for _ in range(26):
        x=rnd.uniform(4,104); y=rnd.uniform(4,104)
        if math.hypot(x-54,y-54)<34: continue
        r=rnd.choice([0.5,0.7,0.9,1.2]); o=rnd.choice([0.35,0.55,0.8])
        s.append(f'<circle cx="{x:.1f}" cy="{y:.1f}" r="{r}" fill="#fff" opacity="{o}"/>')
    return "\n".join(s)

DEFS='''<defs>
<filter id="blur" x="-30%" y="-30%" width="160%" height="160%"><feGaussianBlur stdDeviation="4.2"/></filter>
<radialGradient id="bg" cx="50%" cy="46%" r="75%">
<stop offset="0" stop-color="#3B1478"/><stop offset="0.55" stop-color="#1B0A3D"/><stop offset="1" stop-color="#07030F"/></radialGradient>
<radialGradient id="halo" cx="50%" cy="50%" r="50%">
<stop offset="0" stop-color="#B06BFF" stop-opacity="0.45"/><stop offset="1" stop-color="#B06BFF" stop-opacity="0"/></radialGradient>
</defs>'''

def background():
    return f'<svg xmlns="http://www.w3.org/2000/svg" width="108" height="108" viewBox="0 0 108 108">{DEFS}<rect width="108" height="108" fill="url(#bg)"/><circle cx="54" cy="54" r="52" fill="url(#halo)"/>{stars()}</svg>'

def foreground():
    return f'<svg xmlns="http://www.w3.org/2000/svg" width="108" height="108" viewBox="0 0 108 108">{DEFS}<g transform="translate(54 54) scale(0.74) translate(-54 -54)">{snake_svg()}</g></svg>'

def composite():
    return f'<svg xmlns="http://www.w3.org/2000/svg" width="108" height="108" viewBox="0 0 108 108">{DEFS}<rect width="108" height="108" fill="url(#bg)"/><circle cx="54" cy="54" r="52" fill="url(#halo)"/>{stars()}<g transform="translate(54 54) scale(0.74) translate(-54 -54)">{snake_svg()}</g></svg>'

open('bg.svg','w').write(background())
open('fg.svg','w').write(foreground())
open('full.svg','w').write(composite())
