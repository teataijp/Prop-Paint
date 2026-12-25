"""Level checks for Grandma's House: block light, reach per body size and what a seeker can see of every spot a hider can stand on."""
import math, os, subprocess, sys
import numpy as np
import build as B
def grids(b, man):
    lo = man['bounds']['from']; hi = man['bounds']['to']; n = [hi[i] - lo[i] + 1 for i in range(3)]; op = np.zeros(n, bool); em = np.zeros(n, np.int8); so = np.zeros(n, bool)
    for (x, y, z), (k, p) in b.b.items():
        i = (x - lo[0], y - lo[1], z - lo[2])
        if min(i) < 0 or any(i[k_] >= n[k_] for k_ in range(3)): continue
        op[i] = B.opaque(k, p); em[i] = B.light(k, p); so[i] = bool(B.boxes(k, p))
    return lo, op, em, so
def flood(op, em):
    L = em.copy()
    for _ in range(15):
        M = L.copy()
        for a in range(3):
            s0 = [slice(None)] * 3; s1 = [slice(None)] * 3; s0[a] = slice(1, None); s1[a] = slice(None, -1); s0, s1 = tuple(s0), tuple(s1)
            M[s0] = np.maximum(M[s0], L[s1] - 1); M[s1] = np.maximum(M[s1], L[s0] - 1)
        M[op & (em == 0)] = 0; M = np.maximum(M, em)
        if (M == L).all(): break
        L = M
    return L
def lit(b, man, zones, cap=1500):
    """Adds invisible lights high above the darkest walkable cells until each zone ((x0,y0,z0,x1,y1,z1), wanted level, strength) is served."""
    def touching(so):
        n = np.zeros_like(so); n[1:] |= so[:-1]; n[:-1] |= so[1:]; n[:, 1:] |= so[:, :-1]; n[:, :-1] |= so[:, 1:]; n[:, :, 1:] |= so[:, :, :-1]; n[:, :, :-1] |= so[:, :, 1:]; return n
    # a disguise may lock onto any surface, and a light block counts as an occupied cell: lights keep off every surface where there is room
    lo, op, em, so = grids(b, man); near = touching(so)
    for q in [q for q, v in b.b.items() if v[0] == 'minecraft:light' and near[tuple(q[i] - lo[i] for i in range(3))]]: b.set(*q, None)
    lo, op, em, so = grids(b, man); used = 0; air = ~so & ~op; filled = np.zeros_like(so)
    for q in b.b:
        i = tuple(q[k] - lo[k] for k in range(3))
        if min(i) >= 0 and all(i[k] < so.shape[k] for k in range(3)): filled[i] = b.b[q][0] != 'minecraft:light'
    near = touching(filled)
    stand = np.zeros_like(op); stand[:, 1:, :] = air[:, 1:, :] & so[:, :-1, :]
    for (x0, y0, z0, x1, y1, z1), want, power in zones:
        z = np.zeros_like(op); z[x0 - lo[0]:x1 - lo[0] + 1, y0 - lo[1]:y1 - lo[1] + 1, z0 - lo[2]:z1 - lo[2] + 1] = True; todo = stand & z; dead = np.zeros_like(op)
        while used < cap:
            L = flood(op, em); d = np.where(todo & ~dead, L, 99); i = np.unravel_index(d.argmin(), d.shape)
            if d[i] >= want: break
            touches = lambda i, o: bool(near[min(i[0] + o[0], near.shape[0] - 1), min(i[1] + o[2], near.shape[1] - 1), min(i[2] + o[1], near.shape[2] - 1)])
            p = None; budget = power - want             # as far along +x and +z as still serves this cell, two up when there is room
            for dx, dz, h in sorted(((dx, dz, h) for dx in range(-1, 5) for dz in range(-1, 5) for h in range(3)), key=lambda o: (touches(i, o), -(o[0] + o[1]), abs(o[0] - o[1]), -o[2])):
                if abs(dx) + abs(dz) + h > budget: continue
                q = (i[0] + dx, i[1] + h, i[2] + dz)
                if q[0] >= op.shape[0] or q[2] >= op.shape[2] or not air[q] or not air[i[0], q[1], i[2]] or not air[i[0] + dx, q[1], i[2]] or (q := (q[0] + lo[0], q[1] + lo[1], q[2] + lo[2])) in b.b: continue
                p = q; break
            if p and near[p[0] - lo[0], p[1] - lo[1], p[2] - lo[2]] and L[i] >= min(want, 8): p = None      # bright enough, leave the surface free
            if not p: dead[i] = True; continue
            b.set(*map(int, p), 'light[level=%d]' % power); em[p[0] - lo[0], p[1] - lo[1], p[2] - lo[2]] = power; used += 1; dead[i] = True
    print('light blocks beside a surface:', sum(v[0] == 'minecraft:light' and bool(near[tuple(q[i] - lo[i] for i in range(3))]) for q, v in b.b.items()), 'of', sum(v[0] == 'minecraft:light' for v in b.b.values()))
    return used
SRC = r'''
#include <stdio.h>
#include <stdlib.h>
#include <math.h>
static int X,Y,Z; static unsigned char*g; static int at(int x,int y,int z){return x<0||y<0||z<0||x>=X||y>=Y||z>=Z||g[(x*Y+y)*Z+z];}
static int clear(const float*a,const float*b){float d[3],t=0;int c[3],s[3];float m[3],k[3];for(int i=0;i<3;i++){d[i]=b[i]-a[i];c[i]=floorf(a[i]);s[i]=d[i]>0?1:-1;k[i]=fabsf(d[i])<1e-6?1e9:fabsf(1/d[i]);m[i]=k[i]>1e8?1e9:((s[i]>0?c[i]+1:c[i])-a[i])/d[i];}
 while(1){if(at(c[0],c[1],c[2]))return 0;int q=m[0]<m[1]?(m[0]<m[2]?0:2):(m[1]<m[2]?1:2);if(m[q]>=1)return 1;c[q]+=s[q];m[q]+=k[q];}}
int main(int n,char**v){FILE*f=fopen(v[1],"rb");int h[5];fread(h,4,5,f);X=h[0];Y=h[1];Z=h[2];g=malloc(X*Y*Z);fread(g,1,X*Y*Z,f);float*H=malloc(h[3]*12),*E=malloc(h[4]*12);fread(H,12,h[3],f);fread(E,12,h[4],f);
 for(int i=0;i<h[3];i++){int c=0;for(int j=0;j<h[4];j++){float dx=E[j*3]-H[i*3],dy=E[j*3+1]-H[i*3+1],dz=E[j*3+2]-H[i*3+2],r=dx*dx+dy*dy+dz*dz;if(r>1600||r<1)continue;float a[3]={H[i*3],H[i*3+1],H[i*3+2]};if(clear(a,E+j*3)){c++;if(c>=40)break;}}printf("%d\n",c);}}
'''
def sight(op, lo, hid, eyes):
    d = B.ROOT + '/out/preview'; exe = d + '/sight'
    if not os.path.exists(exe): open(d + '/sight.c', 'w').write(SRC); subprocess.run(['gcc', '-O3', '-w', '-o', exe, d + '/sight.c', '-lm'], check=True)
    H = np.array([[x - lo[0], y + .45 - lo[1], z - lo[2]] for x, z, y in hid], '<f4'); E = np.array([[x - lo[0], y - lo[1], z - lo[2]] for x, z, y in eyes], '<f4')
    with open(d + '/sight.bin', 'wb') as f: f.write(np.array([*op.shape, len(H), len(E)], '<i4').tobytes() + op.astype(np.uint8).tobytes() + H.tobytes() + E.tobytes())
    return np.array([int(v) for v in subprocess.run([exe, d + '/sight.bin'], capture_output=True, text=True).stdout.split()])
def where(x, y, z, rooms):
    if y >= 23: return 'attic'
    for n, (a, c, d, e, _) in rooms.items():
        if a <= x <= d + 1 and c <= z <= e + 1: return n
    return 'walls'
def report(b, man, args=()):
    from reach import reach; import map_grandma as M, collections, json
    c = b; st = (63.5, 8, 55.5); box = (11, 11, 104, 72); opened = B.Build(); opened.b = dict(b.b)
    for x in (54, 60): opened.fill(x, 8, 42, x, 12, 46, None)
    R = {n: reach(opened, st, w, h, box) for n, w, h in (('hider', .45, .9), ('prone', .9, .9), ('seeker', .9, 2.7))}
    lo, op, em, so = grids(b, man); L = flood(op, em)
    for n, r in R.items(): print('%-7s %5d spots  %s' % (n, len(r), dict(collections.Counter(where(x, y, z, M.ROOMS) for x, z, y in r).most_common())))
    lt = lambda p: L[int(p[0] // 1) - lo[0], int((p[2] + .1) // 1) - lo[1], int(p[1] // 1) - lo[2]]
    dark = [p for p in R['hider'] if lt(p) < 5]; print('light: mean %.1f, below 5 at %d hider spots' % (np.mean([lt(p) for p in R['hider']]), len(dark)), sorted(dark)[:12])
    # a seeker only shoots from where it stands; crawling counts too
    eyes = [(x, z, y + 2.4) for x, z, y in R['seeker']] + [(x, z, y + .6) for x, z, y in R['prone']]; hid = sorted(R['hider']); s = sight(op, lo, hid, eyes); no = [hid[i] for i in np.where(s < 3)[0]]
    print('seen from fewer than 3 seeker spots:', len(no), [(int(x), int(z), y) for x, z, y in no][:40])
    only = [p for p in hid if (p not in R['prone'])]; print('hider only spots', len(only))
    for k in man['spawns'].values():
        for q in k:
            x, y, z = q['pos']; w = 'seeker' if k is not man['spawns']['hiders'] else 'hider'
            if (x, z, y) not in R[w] and not any(abs(a - x) < .1 and abs(c_ - z) < .1 and abs(f - y) < .2 for a, c_, f in R[w]): print('spawn not reachable', w, q)
    json.dump([[*p] for p in sorted(R['seeker'])], open(B.ROOT + '/out/preview/seeker.json', 'w'))
    return R
