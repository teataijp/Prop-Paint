#!/usr/bin/env python3
"""The artist's desk, second edition: a small table top of real blocks, a handful of large meshes, a studio painted out of focus around it.
  lobby.py                      writes data/paintedprophunt/desk (structure pieces, desk.json), the meshes and textures under scenery/desk and the boards' marks
  lobby.py check                walks the desk with two body sizes without writing anything
  lobby.py look DIR [view ...]  renders eye level views into DIR. --boards=DIR = with the lettering BoardsTest wrote, --crowd = sixteen players, --size=WxH
x runs east, z south. The table top is the block layer y = 12, feet stand at y = 13. Everybody arrives in the south-west corner and looks north-east: practice mat on the left,
sketchbook with the red button in the middle, bell on the right, the gallery along the front edge. The shapes are in lobby_things.py."""
import functools, json, math, os, random, sys
HERE = os.path.dirname(os.path.abspath(__file__)); ROOT = os.path.dirname(os.path.dirname(HERE)); sys.path.insert(0, ROOT + '/tools/preview'); sys.path.insert(0, HERE)
from build import Build, DIR, parse
import build
import lobby_things as G
from lobby_mesh import Mesh, V, rot, yaw, save_textures
OUT = ROOT + '/src/main/resources/data/paintedprophunt/desk'
X1, Z1, TOP = 55, 37, 12              # last column, row and layer of the table top
F = TOP + 1                           # feet level
CEIL = F + 11                         # top of the invisible edge

# ---------------------------------------------------------------- tools
class Art(Build):
    """Build that takes functions of the position as material and remembers parsed states."""
    seen = {}
    def set(self, x, y, z, s, nbt=None):
        if callable(s): s = s(x, y, z)
        if s is None: self.b.pop((x, y, z), None); return
        if s not in self.seen: self.seen[s] = parse(s)
        self.b[(x, y, z)] = self.seen[s]
@functools.lru_cache(None)
def h3(x, y, z, s=0):
    n = (x * 374761393 + y * 668265263 + z * 2147483647 + s * 1274126177) & 0xffffffff; n = (n ^ (n >> 13)) * 1274126177 & 0xffffffff; return ((n ^ (n >> 16)) & 0xffff) / 65535
def noise(x, y, z=0., s=0):
    """Smooth value noise, 0..1."""
    a, b, c = math.floor(x), math.floor(y), math.floor(z); f = [t * t * (3 - 2 * t) for t in (x - a, y - b, z - c)]; v = 0
    for i in (0, 1):
        for j in (0, 1):
            for k in (0, 1): v += h3(a + i, b + j, c + k, s) * (f[0] if i else 1 - f[0]) * (f[1] if j else 1 - f[1]) * (f[2] if k else 1 - f[2])
    return v
def ramp(v, *blocks):
    """v 0..1 picks from a gradient of blocks."""
    return blocks[max(0, min(len(blocks) - 1, int(v * len(blocks))))]
def dither(v, x, y, z, *blocks, amount=.9):
    """Gradient with broken edges, so tones melt into each other."""
    return ramp(v + (h3(x, y, z, 5) - .5) * amount / len(blocks), *blocks)
def grain(x, z, seed):
    """Tone of the giant's board at a place: long streaks, a few knots."""
    v = noise(x / 17, z / 1.4, seed, 1) * .62 + noise(x / 6, z / 1.1, seed, 2) * .38
    return v

# ---------------------------------------------------------------- table top, all real blocks
def desk(b):
    W = ('stripped_spruce_log[axis=x]', 'oak_planks', 'stripped_jungle_log[axis=x]', 'stripped_jungle_log[axis=x]', 'stripped_jungle_log[axis=x]', 'stripped_oak_log[axis=x]', 'stripped_oak_log[axis=x]')
    def top(x, y, z):
        i, f = divmod(z + 3, 13); joint = {0: 41, 1: 22, 2: 47}.get(i, 30)
        if f == 0 or x == joint: return 'spruce_planks'
        v = grain(x + i * 31, z, i * 7) + (.04 if x > joint else -.02)
        return dither((v - .24) / .5, x, 0, z, *W, amount=.25)
    b.fill(0, TOP, 0, X1, TOP, Z1, top)
    b.walls(0, TOP - 1, 0, X1, TOP - 1, Z1, 'spruce_planks'); b.walls(0, TOP - 2, 0, X1, TOP - 2, Z1, 'jungle_planks')

MAT = (2, 11, 19, 25)
def practice(b):
    """Green cutting mat: a wall of materials, a pen with animals, three small groups of cubes and a lot of free floor."""
    x0, z0, x1, z1 = MAT; y = F
    for x in range(x0, x1 + 1):
        for z in range(z0, z1 + 1):
            e = x in (x0, x1) or z in (z0, z1); b.set(x, TOP, z, 'lime_concrete' if e else 'lime_concrete_powder' if (x - x0) % 6 == 5 or (z - z0) % 5 == 0 else 'green_concrete_powder' if h3(x, 0, z) > .1 else 'lime_terracotta')
    # wall of four materials; one cube is missing beside the furnace
    b.fill(4, y, 12, 6, y + 2, 12, 'oak_planks'); b.fill(7, y, 12, 10, y + 2, 12, 'bricks'); b.fill(11, y, 12, 13, y + 1, 12, 'bookshelf'); b.fill(14, y, 12, 17, y + 1, 12, 'stone_bricks')
    b.set(8, y, 12, 'furnace[facing=south,lit=true]'); b.set(9, y, 12, None); b.set(9, y, 11, 'bricks')
    b.fill(4, y + 3, 12, 6, y + 3, 12, 'oak_slab'); b.set(12, y + 2, 12, 'potted_fern'); b.set(13, y + 2, 12, 'candle[candles=3]'); b.set(16, y + 1, 12, 'chiseled_stone_bricks'); b.set(17, y + 2, 12, 'lantern'); b.set(14, y + 2, 12, 'stone_brick_slab')
    b.set(5, y + 1, 13, 'oak_trapdoor[facing=south,open=true]'); b.set(15, y + 1, 13, 'stone_button[face=wall,facing=south]')
    # pen
    b.fill(3, TOP, 17, 9, TOP, 23, lambda x, y, z: ramp(h3(x, 1, z), 'grass_block', 'grass_block', 'grass_block', 'moss_block', 'grass_block')); b.walls(3, y, 17, 9, y, 23, 'oak_fence'); b.set(9, y, 20, 'oak_fence_gate[facing=east]'); b.set(4, y, 18, 'hay_block'); b.set(8, y, 22, 'dandelion')
    # groups: a stall's worth of furniture, steps, colour cubes
    b.set(17, y, 16, 'barrel[facing=up]'); b.set(18, y, 16, 'crafting_table'); b.set(18, y + 1, 16, 'cake'); b.set(18, y, 17, 'barrel[facing=west]')
    b.set(12, y, 17, 'oak_stairs[facing=east]'); b.set(13, y, 17, 'oak_planks'); b.set(13, y + 1, 17, 'pumpkin'); b.set(13, y, 18, 'oak_slab')
    b.set(16, y, 21, 'red_concrete'); b.set(17, y, 21, 'yellow_concrete'); b.set(17, y, 20, 'light_blue_concrete'); b.set(17, y + 1, 21, 'white_concrete')
    b.set(12, TOP, 23, 'grass_block'); b.set(13, TOP, 23, 'grass_block'); b.set(12, y, 23, 'poppy'); b.set(13, y, 23, 'oxeye_daisy')
MOBS = [('pig', 5, 21, 200), ('sheep', 7, 19, 60), ('chicken', 7, 21, 330)]

GALLERY = 12
LIDS = ['red', 'yellow', 'cyan', 'orange', 'lime', 'light_blue']
def pot(i): return 12 + round(i * 3.4), 32 + 2 * (i % 2), i % 2     # x, z of the middle block, one step higher behind
def gallery(b):
    """Two rows of plinths like a class photograph: every second one stands behind and a step higher."""
    b.fill(10, F, 34, 51, F, 35, 'smooth_quartz')     # the step the back row stands on; without it there would be holes between the plinths
    for i in range(GALLERY):
        x, z, up = pot(i); b.fill(x - 1, F, z - 1, x + 1, F + up, z + 1, 'smooth_quartz'); b.fill(x - 1, F + 1 + up, z - 1, x + 1, F + 1 + up, z + 1, LIDS[i % 6] + '_concrete')
PAGE = {'page_next': (52, 'lime'), 'page_prev': (54, 'light_blue')}   # seen from the north, looking south
def turners(b):
    for x, c in PAGE.values(): b.set(x, F, 32, 'smooth_quartz'); b.set(x, F + 1, 32, c + '_concrete')
def limits(b):
    """Invisible walls round the table."""
    for y in range(F, CEIL):
        for x in range(-1, X1 + 2): b.set(x, y, -1, 'barrier'); b.set(x, y, Z1 + 1, 'barrier')
        for x, z in ((0, 36), (0, 37), (X1, 0), (X1, 36), (X1, 37)): b.set(x, y, z, 'barrier')
        for z in range(0, Z1 + 1): b.set(-1, y, z, 'barrier'); b.set(X1 + 1, y, z, 'barrier')
def table(): b = Art(); desk(b); practice(b); gallery(b); turners(b); limits(b); b.connect(); return b

# ---------------------------------------------------------------- meshes and texts
SPAWN = (6.8, 29.6); BOOK, TURN = (37., 13.5), 43.       # foot of the spine and the way the sketchbook looks
def before(d, s=0.): a = math.radians(TURN); return BOOK[0] - math.sin(a) * d + math.cos(a) * s, BOOK[1] + math.cos(a) * d + math.sin(a) * s
BUTTON, BELL, MUG, TIN, LAMP = before(7.6), (44.4, 27.), (20., 4.9), (9.6, 4.8), (50.5, 8.5)
LAMP_ARM = dict(elbow=(3.2, 15.5, 5.5), head=(-2.6, 17.6, 18.2), aim=(-.2, -1, .06))
RAIL = [(9.9, 37.05, 0, 'red'), (28., 37.05, 180, 'teal'), (46.1, 37.05, 0, 'sun'), (.95, 9.3, 90, 'sun'), (.95, 27.3, -90, 'red'), (55.05, 9.3, -90, 'teal'), (55.05, 27.3, 90, 'lime'), (45.6, .95, 180, 'red')]
CARDS = {'practice': (21.6, 16.4, 48, 4.2, G.LIME), 'taunts': (49.7, 27., 66, 4.2, G.ORANGE)}
def turned(m, deg): o = Mesh(); o.add(m, yaw(deg)); o.boxes = []; return o
def things():
    """name -> mesh, and the list of placements for desk.json."""
    M, P = {}, []; G.base_textures()
    def place(name, x, z, y=0., deg=0, **k): P.append({'mesh': 'desk/' + name, 'pos': [round(x, 3), round(F + y, 3), round(z, 3)], 'yaw': deg, **k})
    # turned by an odd angle: baked into the mesh, so its collision boxes stay true to the world's axes
    bk = G.book(); G.shadow(bk, [(-8, .6, 5.5, 3.6), (0, .6, 6, 3.8), (8, .6, 5.5, 3.6)]); o = turned(bk, TURN); o.boxes = turned_boxes(bk.boxes[:1], TURN, 2.4) + turned_boxes(bk.boxes[1:], TURN, 9); M['sketchbook'] = o; place('sketchbook', *BOOK)
    M['button'] = G.button(); G.shadow(M['button'], [(.3, .3, 4.6, 4.6)]); place('button', *BUTTON)
    M['note'] = G.note(6.8); place('note', *BELL, deg=0); M['bell'] = G.bell(); G.shadow(M['bell'], [(.2, .2, 3.3, 3.3)], .07); place('bell', *BELL)
    M['mug'] = G.mug(handle=205); G.shadow(M['mug'], [(.6, .6, 5.8, 5.8)]); place('mug', *MUG); M['steam'] = G.steam(); place('steam', *MUG, 7.6, motion={'type': 'spin', 'axis': 'y', 'degrees_per_second': 14})
    M['paint_tin'] = G.tin(front=-24); G.shadow(M['paint_tin'], [(.6, .6, 6.1, 6.1)]); r = Mesh(); r.add(G.brush(13.5), yaw(-16) @ rot('x', 0), (0, 8.2 + .84, .3)); M['paint_tin'].add(r); place('paint_tin', *TIN)
    l, H, d = G.lamp(**LAMP_ARM); G.shadow(l, [(.5, .5, 5.6, 5.6)]); M['lamp'] = l; place('lamp', *LAMP); c, spot = G.cone(H, d); c.g[('glowpool', 'translucent', False)] = []; q = 11.5; c.quad('glowpool', [(spot[0] - q, .035, spot[2] + q), (spot[0] + q, .035, spot[2] + q), (spot[0] + q, .035, spot[2] - q), (spot[0] - q, .035, spot[2] - q)], [(0, 1), (1, 1), (1, 0), (0, 0)], None, 'translucent'); M['lamp_light'] = c; place('lamp_light', *LAMP)
    for n, c in (('red', G.RED), ('teal', G.TEAL), ('sun', G.SUN), ('lime', G.LIME)): M['pencil_' + n] = G.pencil(17.6, n, c); m = M['pencil_' + n]; m.quad('shadow', [(-8.9, .02, 1.5), (8.6, .02, 1.5), (8.6, .02, -1.5), (-8.9, .02, -1.5)], [(.12, 1), (.88, 1), (.88, 0), (.12, 0)], None, 'translucent')
    for x, z, a, n in RAIL: place('pencil_' + n, x, z, deg=a)
    M['tape'] = turned(G.tape(8., 1.8), 24); place('tape', 26.6, 12.2)
    M['paper_large'] = G.crumple(1.7, 5); G.shadow(M['paper_large'], [(.2, .2, 2.4, 2.4)]); place('paper_large', 51.3, 19.4); M['paper_small'] = G.crumple(1.15, 9); G.shadow(M['paper_small'], [(.1, .1, 1.7, 1.7)]); place('paper_small', 48.6, 16.6)
    for n, (x, z, a, w, c) in CARDS.items(): k = G.card(w, 1.55, c); G.shadow(k, [(0, -.5, w * .62, 1.5)]); o = turned(k, a); o.boxes = turned_boxes([(-w / 2 + i * w / 6, 0, -.8, -w / 2 + (i + 1) * w / 6, 1.55, 0) for i in range(6)], a); M['card_' + n] = o; place('card_' + n, x, z)
    M['studio'] = G.studio(); place('studio', 0, 0); M['sunbeams'] = G.sunbeams(); place('sunbeams', 0, 0)
    for n, w, s, c, y, dr in (('painted', 'PAINTED', 3.1, G.SUN[1:], 20.5, [(-7.7, .8, .22), (-4.1, 1.5, .25), (-1.9, .6, .2), (2.3, 1.15, .23), (5.7, .7, .2)]), ('prophunt', 'PROP HUNT', 3.0, G.RED[2:] + ['#ffd0b8'], 16.3, [(-9.4, .5, .2), (2.2, .55, .2)])):
        M['title_' + n] = G.title(w, s, c, n, dr); x, z = before(1.2); place('title_' + n, x, z, y, TURN, motion={'type': 'bob', 'height': .28, 'seconds': 5.5, 'phase': 0 if n == 'painted' else .3})
    return M, P
def turned_boxes(l, deg, cell=1.):
    """Bounds of boxes after a turn. Long ones are cut first, so little air is walled in."""
    out = []; R = yaw(deg)
    for b in l:
        n = [max(1, math.ceil((b[3 + i] - b[i]) / cell)) if i != 1 else 1 for i in range(3)]
        for i in range(n[0]):
            for k in range(n[2]):
                x0, x1 = (b[0] + (b[3] - b[0]) * t / n[0] for t in (i, i + 1)); z0, z1 = (b[2] + (b[5] - b[2]) * t / n[2] for t in (k, k + 1)); c = [R @ V(x, 0, z) for x in (x0, x1) for z in (z0, z1)]; s = .12 * min(1, abs(math.sin(math.radians(2 * deg)))); lo, hi = min(q[0] for q in c) + s, max(q[0] for q in c) - s; za, zb = min(q[2] for q in c) + s, max(q[2] for q in c) - s
                if hi > lo and zb > za: out.append((lo, b[1], za, hi, b[4], zb))
    return out
BOB = lambda p: {'type': 'bob', 'height': .16, 'seconds': 4.5, 'phase': p}
TEXTS = [('START', (before(11.7)[0], F + .62, before(11.7)[1]), .85, '#ff7a5c'), ('PRACTICE', (11.6, F + 5.7, 12.6), 1.2, '#a8e25c'), ('TAUNT', (BELL[0], F + 4.1, BELL[1]), 1.05, '#ffd34d'), ('GALLERY', (39.5, F + 7.2, 33.5), 1.25, '#6fe0d0')]
def texts(): return [{'text': t, 'pos': [round(v, 3) for v in p], 'yaw': 0, 'size': s, 'style': 'marker', 'color': c, 'outline': '#2b2140', 'depth': .16, 'billboard': True, 'glow': True, 'motion': BOB(i * .25), 'phases': ['lobby']} for i, (t, p, s, c) in enumerate(TEXTS)]

def world(v, base=BOOK, deg=TURN): p = yaw(deg) @ v; return [round(float(p[0]) + base[0], 4), round(float(p[1]) + F, 4), round(float(p[2]) + base[1], 4)]
def manifest(b, places):
    """desk.json. A marker's yaw is the way the thing looks: 0 south, 90 west, 180 north. *_from and *_to are opposite corners of a volume.
    A page has three marks: its middle on the flat paper, and with _right and _top the points one block further along its own edges."""
    spot = lambda x, y, z, yaw=0: {'pos': [round(x, 4), round(y, 4), round(z, 4)], 'yaw': yaw}; x0, z0, x1, z1 = MAT; bx, bz = BUTTON; lx, lz = BELL
    m = {'spawn': spot(SPAWN[0], F, SPAWN[1], -128), 'panel': spot(bx, F + 1.7, bz), 'practice': spot(14.5, F, 20.5, 180), 'trial_taunts': spot(lx, F, lz + .5, 180),
         'practice_from': spot(x0, F - .5, z0), 'practice_to': spot(x1 + 1, F + 7, z1 + 1), 'taunt_from': spot(lx - 3.4, F, lz - 3.4), 'taunt_to': spot(lx + 3.4, F + 3, lz + 3.4), 'bell_from': spot(lx - 2.3, F, lz - 2.3), 'bell_to': spot(lx + 2.3, F + 2.9, lz + 2.3), 'panel_from': spot(bx - 3.4, F, bz - 3.4), 'panel_to': spot(bx + 3.4, F + 1.9, bz + 3.4), 'steam': spot(MUG[0], F + 7.8, MUG[1])}
    for n, s in (('map_display', -1), ('settings_board', 1)):
        o, r, u, k = G.page_frame(s); c = o + r * s * G.PW / 2 + u * G.PH / 2 + k; a = round(TURN - s * G.OPEN, 3)
        for e, d in (('', V(0, 0, 0)), ('_right', r), ('_top', u)): m[n + e] = {'pos': world(c + d), 'yaw': a}
    for n, (x, z, a, w, c) in CARDS.items(): m['card_' + n] = spot(x, F + .74, z, a)
    for n, (x, c) in PAGE.items(): m[n] = spot(x + .5, F + 2, 32.5, 180)
    for i in range(GALLERY): x, z, up = pot(i); m['exhibit_%d' % i] = spot(x + .5, F + 2 + up, z + .5, 180)
    box = lambda *v: {'from': list(v[:3]), 'to': list(v[3:])}
    return {'format': 1, 'pieces': [], 'bounds': box(-2, 0, -2, X1 + 2, 46, Z1 + 2), 'time': 5000, 'weather': 'clear', 'practice': [{'name': 'cutting mat', 'region': box(x0, F - 1, z0, x1, F + 5, z1)}], 'markers': m,
            'dressing': {'mobs': [{'type': 'minecraft:' + t, 'pos': [x + .5, F, z + .5], 'yaw': w, 'area': box(4, F, 18, 8, F + 1, 22)} for t, x, z, w in MOBS]}, 'scenery': places, 'texts': texts(), 'generator': 'tools/assets/lobby.py'}

# ---------------------------------------------------------------- checks
def solids(M, P):
    """Collision of the placed meshes, world coordinates. Pencils stand along the axes, everything else is not turned."""
    out = []
    for p in P:
        for q in M[p['mesh'][5:]].boxes:
            if p['yaw']: R = yaw(p['yaw']); c = [R @ V(x, 0, z) for x in (q[0], q[3]) for z in (q[2], q[5])]; q = (min(v[0] for v in c), q[1], min(v[2] for v in c), max(v[0] for v in c), q[4], max(v[2] for v in c))
            out.append([q[i] + p['pos'][i % 3] for i in range(6)])
    return out
def walk(b, start, size=(.6, 1.8), jump=1.25, extra=()):
    """Places a player can stand on, found by walking, jumping up and across gaps, and dropping. {(x, z, feet): places it is reached from}; feet None = a fall."""
    solid_ = {}; near = {}
    for q in extra:
        for i in range(math.floor(q[0] - .5), math.floor(q[3] + .5) + 1):
            for k in range(math.floor(q[2] - .5), math.floor(q[5] + .5) + 1): near.setdefault((i, k), []).append((q[0] - i, q[1], q[2] - k, q[3] - i, q[4], q[5] - k))
    def spans(x, z):
        """Collision boxes that touch a body standing in the middle of a column."""
        if (x, z) not in solid_:
            o = []; r = size[0] / 2
            for y in range(F - 4, F + 45):
                v = b.b.get((x, y, z))
                if v: o += [(y + q[1], y + q[4]) for q in build.boxes(*v) if q[0] < .5 + r and q[3] > .5 - r and q[2] < .5 + r and q[5] > .5 - r]
            o += [(q[1], q[4]) for q in near.get((x, z), ()) if q[0] < .5 + r and q[3] > .5 - r and q[2] < .5 + r and q[5] > .5 - r]
            solid_[(x, z)] = o
        return solid_[(x, z)]
    def free(x, z, a, e): return not any(p < e - 1e-3 and q > a + 1e-3 for p, q in spans(x, z))
    def floors(x, z, top): return [q for p, q in spans(x, z) if q <= top + 1e-3 and free(x, z, q, q + size[1])]
    seen = {start: set()}; todo = [start]
    while todo:
        x, z, y = n = todo.pop()
        for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1), (1, 1), (1, -1), (-1, 1), (-1, -1)):
            for k in range(1, 5):
                X, Z = x + dx * k, z + dz * k; up = jump if k < 4 else .2
                f = floors(X, Z, y + up)
                if f:
                    t = max(f)
                    if not all(free(x + dx * i, z + dz * i, max(y, t) + .01, max(y, t) + size[1]) for i in range(1, k + 1)): continue
                    if (X, Z, t) not in seen: seen[(X, Z, t)] = set(); todo.append((X, Z, t))
                    seen[(X, Z, t)].add(n)
                elif not free(X, Z, y + jump, y + jump + size[1]): break
                elif not spans(X, Z): seen.setdefault((X, Z, None), {n})
    return seen
def check(b, m, M, P):
    q = m['markers']['spawn']['pos']; start = (int(q[0]), int(q[2]), q[1]); bad = []; extra = solids(M, P)
    for size in ((.6, 1.8), (.3, .9)):
        s = walk(b, start, size, extra=extra); at = {(x, z) for x, z, y in s if y is not None}; tops = [y for x, z, y in s if y is not None]; pits = [n for n in s if n[2] is None]
        print('body %s: %d places on %d columns, highest %.1f above the table' % (size, len(tops), len(at), max(tops) - F))
        if pits: bad.append('fall at %s from %s' % (pits[0], s[pits[0]]))
        if min(tops) < F: bad.append('below the table')
        if max(tops) + 1.3 > CEIL: bad.append('climbs over the edge: %s' % max(tops))
        for n in ('panel', 'practice', 'trial_taunts', 'page_next', 'page_prev', 'map_display', 'settings_board', 'exhibit_0', 'exhibit_11'):
            p = m['markers'][n]['pos']; d = min(math.hypot(x + .5 - p[0], z + .5 - p[2]) for x, z in at)
            if d > 4: bad.append('no way to %s: %.1f' % (n, d))
        home = next(k for k in s if k[2] == F and (k[0], k[1]) == (22, 28)); back = {home}; todo = [home]    # nobody gets stuck
        while todo:
            for n in s[todo.pop()]:
                if n not in back: back.add(n); todo.append(n)
        stuck = sorted(k for k in s if k[2] is not None and k not in back)
        if stuck: bad.append('%d places without a way back: %s' % (len(stuck), stuck[:6]))
    # room for sixteen around the spawn, the way Engine.near spreads them
    free = 0
    for i in range(80):
        r, a = 1.1 * math.sqrt(i), i * 2.39996; x, z = q[0] + math.cos(a) * r, q[2] + math.sin(a) * r; o = (x - .3, F, z - .3, x + .3, F + 1.8, z + .3)
        hit = any(e[0] < o[3] and e[3] > o[0] and e[1] < o[4] and e[4] > o[1] + .01 and e[2] < o[5] and e[5] > o[2] for e in extra) or any((X, y, Z) in b.b for X in {math.floor(o[0]), math.floor(o[3])} for Z in {math.floor(o[2]), math.floor(o[5])} for y in (F, F + 1))
        free += not hit
        if free == 16: print('sixteen seats within %.1f blocks' % r); break
    quads = {n: k.quads() for n, k in M.items()}; print('%d quads in %d meshes, %d placed' % (sum(quads.values()), len(quads), sum(quads[p['mesh'][5:]] for p in P)))
    if max(quads.values()) > 3000: bad.append('a mesh is too heavy')
    return bad

def sheet():
    """Marks for the lettered boards: textures/lobby/sheet.png. Places are listed in lobby/client/Pen.java."""
    from PIL import Image, ImageDraw, ImageFilter
    K = 4; im = Image.new('RGBA', (512 * K, 512 * K), (255, 255, 255, 0)); d = ImageDraw.Draw(im); q = random.Random(5); W = (255, 255, 255, 255)
    def box(x, y, w, h, fill=W): d.rectangle((x * K, y * K, (x + w) * K - 1, (y + h) * K - 1), fill=fill)
    box(0, 0, 14, 14)
    def pencil_line(n, at):   # wobbly, drawn twice like by hand
        for o in (0, 1.6):
            y = 4 + o
            for i in range(n * 2):
                y += (4 + o - y) * .04 + q.uniform(-.22, .22); r = 1.15 + .45 * math.sin(i / 23 + o) + q.uniform(-.25, .25); X, Y = at(i / 2, y); d.ellipse(((X - r) * K, (Y - r) * K, (X + r) * K, (Y + r) * K), fill=(255, 255, 255, 235))
    pencil_line(498, lambda u, v: (u + 1, 16 + v)); pencil_line(468, lambda u, v: (500 + v, 33 + u))
    # tape with torn ends
    e = lambda x: [(x + q.uniform(-3, 3), 34 + i * 40 / 8) for i in range(9)]
    d.polygon([(x * K, y * K) for x, y in e(5) + e(155)[::-1]], fill=(255, 255, 255, 215))
    for i in range(6): d.line((8 * K, (40 + i * 6) * K, 152 * K, (40 + i * 6 + q.uniform(-1, 1)) * K), fill=(255, 255, 255, 235), width=K)
    # one stroke of a broad brush, dry at the end
    for i in range(46):
        y = 86 + i * 52 / 45; x0 = 10 + 9 * abs(i / 45 - .5) + q.uniform(0, 6); x1 = 300 - 14 * abs(i / 45 - .5) + q.uniform(-34, 14); d.line((x0 * K, (y + q.uniform(-1, 1)) * K, x1 * K, (y + 1.5 * math.sin(i)) * K), fill=W, width=int(2.3 * K))
    P = lambda pts, ox, oy: d.polygon([((ox + x) * K, (oy + y) * K) for x, y in pts], fill=W)
    P([(8, 34), (50, 32), (48, 8), (91, 49), (49, 89), (51, 64), (7, 62)], 0, 150)
    ring = lambda x, y, r, w: d.ellipse(((x - r) * K, (y - r) * K, (x + r) * K, (y + r) * K), outline=W, width=int(w * K)); dot = lambda x, y, r: d.ellipse(((x - r) * K, (y - r) * K, (x + r) * K, (y + r) * K), fill=W)
    ring(124, 174, 20, 5); d.line((124 * K, 174 * K, 124 * K, 161 * K), fill=W, width=5 * K); d.line((124 * K, 174 * K, 134 * K, 179 * K), fill=W, width=5 * K)
    lid = lambda s: [(24 + 22 * math.cos(math.pi * i / 16) * -1, 24 - s * 14 * math.sin(math.pi * i / 16)) for i in range(17)]
    d.line([((150 + x) * K, (150 + y) * K) for x, y in lid(1) + lid(-1)[::-1]], fill=W, width=int(4.5 * K), joint='curve'); dot(174, 174, 7.5)
    P([(24 + (22 if i % 2 == 0 else 9.5) * math.sin(math.pi * i / 5), 25 - (22 if i % 2 == 0 else 9.5) * math.cos(math.pi * i / 5)) for i in range(10)], 200, 150)
    for x, s in ((264, 1.), (284, 1.)): dot(x, 162, 7.5); d.pieslice(((x - 11) * K, 173 * K, (x + 11) * K, 208 * K), 180, 360, fill=W)
    im = im.resize((512, 512), Image.LANCZOS); a = im.getchannel('A'); out = Image.new('RGBA', im.size, (255, 255, 255, 0)); out.putalpha(a)
    f = ROOT + '/src/main/resources/assets/paintedprophunt/textures/lobby/sheet.png'; os.makedirs(os.path.dirname(f), exist_ok=True); out.save(f, optimize=True)

def main():
    a = [v for v in sys.argv[1:] if not v.startswith('--')]
    if a and a[0] == 'look': import lobby_look; return lobby_look.look(a[1], a[2:], sys.argv)
    b = table(); M, P = things(); m = manifest(b, P)
    bad = check(b, m, M, P)
    if bad: sys.exit('\n'.join(bad))
    if a and a[0] == 'check': return
    sheet()
    for n, k in M.items(): k.save('desk', n)
    save_textures('desk'); import map as maps
    os.makedirs(OUT, exist_ok=True); maps.write(maps.pieces(b, m, OUT), OUT + '/desk.json'); n = {}
    for v, _ in b.b.values(): n[v] = n.get(v, 0) + 1
    size = lambda d: sum(os.path.getsize(os.path.join(p, f)) for p, _, l in os.walk(d) for f in l); R = ROOT + '/src/main/resources/assets/paintedprophunt/'
    print('%d blocks (%d of them invisible), %d kinds, %d KB of structures, %d KB of meshes, %d KB of textures' % (len(b.b), n.get('minecraft:barrier', 0), len(n), size(OUT) >> 10, size(R + 'scenery/desk') >> 10, size(R + 'textures/scenery/desk') >> 10))
if __name__ == '__main__': main()
