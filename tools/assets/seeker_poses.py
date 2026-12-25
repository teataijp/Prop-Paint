#!/usr/bin/env python3
"""Contact sheets of the seeker in third and first person, posed by the mod's own Stance and HandView classes. Needs tools/build.sh first.
seeker_poses.py <classpath> <skin.png> <outdir>"""
import json, math, os, subprocess, sys, tempfile
import numpy as np
from PIL import Image, ImageDraw
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import seeker as S

U = 1.5 * .9375 / 16
def rot(ax, a):
    c, s = math.cos(a), math.sin(a)
    return np.array({'x': [[1, 0, 0], [0, c, -s], [0, s, c]], 'y': [[c, 0, s], [0, 1, 0], [-s, 0, c]], 'z': [[c, -s, 0], [s, c, 0], [0, 0, 1]]}[ax])
def aff(R=np.eye(3), t=(0, 0, 0)): m = np.eye(4); m[:3, :3] = R; m[:3, 3] = t; return m
def joint(j): return aff(rot('z', j[5]) @ rot('y', j[4]) @ rot('x', j[3]), j[:3])
def mbox(o, s, uv, skin):
    """vanilla model cube: quads in y-down pixels with its unwrapped texture"""
    x0, y0, z0 = o; w, h, d = s; x1, y1, z1 = x0 + w, y0 + h, z0 + d; u, v = uv
    P = lambda *p: np.array(p, float); q = []
    def f(a, b, c, e, u0, v0, u1, v1): q.append((np.array([a, b, c, e]), [(u0, v0), (u0, v1), (u1, v1), (u1, v0)], skin))
    f(P(x0, y0, z0), P(x0, y1, z0), P(x1, y1, z0), P(x1, y0, z0), u + d, v + d, u + d + w, v + d + h)                       # front
    f(P(x1, y0, z1), P(x1, y1, z1), P(x0, y1, z1), P(x0, y0, z1), u + 2 * d + w, v + d, u + 2 * d + 2 * w, v + d + h)       # back
    f(P(x0, y0, z1), P(x0, y1, z1), P(x0, y1, z0), P(x0, y0, z0), u, v + d, u + d, v + d + h)                               # -x
    f(P(x1, y0, z0), P(x1, y1, z0), P(x1, y1, z1), P(x1, y0, z1), u + d + w, v + d, u + 2 * d + w, v + d + h)               # +x
    f(P(x0, y0, z1), P(x0, y0, z0), P(x1, y0, z0), P(x1, y0, z1), u + d, v, u + d + w, v + d)                               # top
    f(P(x0, y1, z0), P(x0, y1, z1), P(x1, y1, z1), P(x1, y1, z0), u + d + w, v, u + d + 2 * w, v + d)                       # bottom
    return q
def put(quads, M, centre=None):
    out = []
    for v, uv, tex in quads:
        w = (M @ np.c_[v, np.ones(4)].T).T[:, :3]; n = np.cross(w[2] - w[0], w[3] - w[1]); c = (M @ np.append(centre, 1))[:3]
        if n @ (w.mean(0) - c) < 0: n = -n
        out.append((w, uv, tex, n / np.linalg.norm(n)))
    return out
ARMS = {'right': ((-3, -2, -2), (4, 12, 4), (40, 16)), 'left': ((-1, -2, -2), (4, 12, 4), (32, 48))}
def motion(t):
    sm = lambda a, b: (lambda x: x * x * (3 - 2 * x))(min(1, max(0, (t - a) / (b - a))))
    back = sm(13, 16.5) * (1 - sm(23, 28)); turn = sm(10, 13) * (1 - sm(28, 31)); cart = None
    if 13 <= t < 16: cart = (0, .45, -9.4 + back * 2.7)
    if 18 <= t < 28.5: cart = (0, -1.6 + 2.05 * sm(18, 21.5), -9.4 - 1.9 * (1 - back) * (t > 23))
    return dict(back=2.7 * back, turn=68 * turn, cart=cart)
def rifle(img, m, M):
    out = []
    for v, uv, tex, n in S.rifle_quads(img, **motion(m)):
        out.append(((M @ np.c_[v, np.ones(4)].T).T[:, :3], uv, tex, (M[:3, :3] @ n) / np.linalg.norm(M[:3, :3] @ n)))
    return out
def third(o, img, skin):
    flip = aff(np.diag([-U, -U, U]), (0, 24 * U, 0)); b, up, tip, sway = o['root']
    W = aff(t=(0, up, b)) @ aff(rot('y', math.radians(sway))) @ aff(rot('x', math.radians(tip))) @ flip; q = []
    for n, (a, s, uv) in {'head': ((-4, -8, -4), (8, 8, 8), (0, 0)), 'body': ((-4, 0, -2), (8, 12, 4), (16, 16)), 'rightLeg': ((-2, 0, -2), (4, 12, 4), (0, 16)), 'leftLeg': ((-2, 0, -2), (4, 12, 4), (16, 48)), **ARMS}.items():
        q += put(mbox(a, s, uv, skin), W @ joint(o[n]), np.array(a) + np.array(s) / 2)
    M = np.array(o['rifle']).reshape(4, 4).T; return q + rifle(img, o['shot'], W @ M)
def floor(): 
    q = []
    for x in range(-4, 4):
        for z in range(-5, 5): q.append((np.array([[x, 0, z], [x, 0, z + 1], [x + 1, 0, z + 1], [x + 1, 0, z]], float), None, (196, 186, 160) if (x + z) % 2 else (206, 197, 172), np.array([0, 1., 0])))
    return q
def fine(quads, n=6):
    # the rasteriser drops whatever touches the near plane, so near things come in small pieces
    out = []
    for v, uv, tex, nn in quads:
        uv = np.array(uv, float); g = lambda a, i, j: (1 - i) * (1 - j) * a[0] + (1 - i) * j * a[1] + i * j * a[2] + i * (1 - j) * a[3]
        for i in range(n):
            for j in range(n): c = [(i / n, j / n), (i / n, (j + 1) / n), ((i + 1) / n, (j + 1) / n), ((i + 1) / n, j / n)]; out.append((np.array([g(v, *q) for q in c]), [g(uv, *q) for q in c], tex, nn))
    return out
def first(o, img, skin):
    M = np.array(o['fp']).reshape(4, 4).T; q = fine(rifle(img, o['shot'], M), 2); r, rd, l, ld = [np.array(v) for v in o['hands']]
    for at, d, n in ((r, rd, 'right'), (l, ld, 'left')):
        # the arm's own y axis runs from the shoulder to the hand
        y = -d; x = np.cross(y, (0, 0, 1)); x /= np.linalg.norm(x); z = np.cross(x, y); k = .052 * 1.0
        a, s, uv = ARMS[n]; R = np.stack([x, y, z], 1); c = np.array([a[0] + 2, 9.2, 0])
        st = np.diag([k, k * 1.6, k]); q += fine(put(mbox(a, s, uv, skin), aff(R @ st, at - R @ st @ c), np.array(a) + np.array(s) / 2))
    return q

if __name__ == '__main__':
    cp, skin, out = sys.argv[1:4]; os.makedirs(out, exist_ok=True); skin = np.array(Image.open(skin).convert('RGBA')); img = S.bake()
    # name shot equip prone carry tuck yaw pitch limb stride
    poses = """aim 1000 1000 0 0 0 0 0 0 0
recoil 1 1000 0 0 0 0 0 0 0
bolt_up 12.5 1000 0 0 0 0 0 0 0
bolt_back 17 1000 0 0 0 0 0 0 0
chamber 22 1000 0 0 0 0 0 0 0
closing 27 1000 0 0 0 0 0 0 0
walk 1000 1000 0 0 0 0 0 2.2 .7
sprint 1000 1000 0 1 0 0 0 2.2 1
carry 1000 1000 0 1 0 0 0 0 0
up60 1000 1000 0 0 0 0 -60 0 0
down60 1000 1000 0 0 0 0 60 0 0
twist 1000 1000 0 0 0 -50 10 0 0
equip 1000 5 0 0 0 0 0 0 0
tuck 1000 1000 0 0 1 0 0 0 0
lying 1000 1000 1 0 0 0 0 0 0
lying_up 1000 1000 1 0 0 25 -30 2 .4
lying_bolt 17 1000 1 0 0 0 0 0 0
going_down 1000 1000 .5 0 0 0 0 0 0"""
    with tempfile.TemporaryDirectory() as t:
        here = os.path.dirname(os.path.abspath(__file__)); env = {k: v for k, v in os.environ.items() if not k.startswith(('JAVA_', '_JAVA'))}
        subprocess.run(['javac', '-nowarn', '-d', t, '-cp', cp, os.path.join(here, 'SeekerPoses.java')], check=True, env=env)
        rows = [json.loads(l) for l in subprocess.run(['java', '-cp', t + ':' + cp, 'SeekerPoses'], input=poses, text=True, capture_output=True, check=True, env=env).stdout.splitlines()]
    def sheet(name, make, cols):
        im = [];
        for o in rows:
            f = make(o); g = Image.fromarray(f); ImageDraw.Draw(g).text((6, 4), f"{o['name']}  miss {o['miss'][0]:.1f} {o['miss'][1]:.1f}", fill=(60, 40, 40)); im.append(np.array(g))
        while len(im) % cols: im.append(np.zeros_like(im[0]))
        Image.fromarray(np.vstack([np.hstack(im[i:i + cols]) for i in range(0, len(im), cols)])).save(os.path.join(out, name))
    fl = floor()
    sheet('third_right.png', lambda o: S.raster(fl + third(o, img, skin), (4.6, 3.0, -4.4), (0, 1.15, -.4), (330, 330), 38), 6)
    sheet('third_left.png', lambda o: S.raster(fl + third(o, img, skin), (-4.8, 2.4, -3.6), (0, 1.15, -.4), (330, 330), 38), 6)
    sheet('first.png', lambda o: S.raster(first(o, img, skin), (0, 0, 0), (0, 0, -1), (480, 270), 70), 4)
