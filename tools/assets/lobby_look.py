"""Eye level pictures of the desk for lobby.py look, with people, works on the plinths and, with --boards=DIR, the lettering written by BoardsTest.
--gallery = no works yet, --card=NAME --preview=PNG = another map on the left page."""
import math, os
import numpy as np
from PIL import Image
import render
import lobby as L, lobby_things as G
F, E, H = L.F, 1.62, .81      # eye of a player and of a half size hider
VIEWS = {'spawn': (6.8, E, 29.6, 27.5, 4.2, 13.1), 'step': (15, E, 28.6, 33, 5.2, 14), 'button': (25, E, 27.4, 35.4, 7.2, 13.8), 'pages': (26.8, E, 24.6, 36.8, 8.3, 13.6), 'mat': (15, E, 30, 11, 2, 14), 'mat_in': (17, E, 24, 7, 1.4, 14), 'tin': (15.5, E, 18.5, 11.5, 4.4, 5), 'bell': (35.5, E, 28.6, 46, 3.4, 25), 'gallery': (13, E, 27.6, 34, 2.4, 34),
         'gallery_front': (30, E, 26, 31, 2.6, 34), 'east': (52.5, E, 28, 20, 4.4, 18), 'back': (53.2, E, 14.5, 42, 5, 5), 'half': (18, H, 28.6, 34, 4, 16), 'half_mat': (10.6, H, 25.4, 13, 1.7, 12), 'half_pencil': (3.4, H, 33.4, 24, 2, 35), 'over': (-10, 25, 53, 29.5, 1, 17, 46), 'plan': (28, 60, 18.52, 28, 0, 18.5, 40), 'title': (20, E, 30, 36, 15, 14.6)}
WORKS = ['furnace', 'white_concrete', 'barrel', 'bricks', 'melon', 'bookshelf', 'loom', 'crafting_table', 'oak_planks', 'jukebox', 'pumpkin', 'hay_block']
class Baker(render.Baker):
    def entity(self, e): return self.item(e['nbt']['id'], (e['pos'][0], e['pos'][1] + 1, e['pos'][2]), e['yaw'], 2) if e['type'] == 'work' else super().entity(e)    # full blocks are shown at twice their size
def crowd(s): [s.entity('player', L.SPAWN[0] + math.cos(i * 2.39996) * 1.1 * i ** .5, F, L.SPAWN[1] + math.sin(i * 2.39996) * 1.1 * i ** .5, -128, scale=1) for i in range(1, 16)]
def lettering(s, m, d, bare=False, card='map', preview=None):
    """Pictures of the boards where the client draws them; the two pages follow the paper."""
    q = s.soup; k = m['markers']
    def flat(name, f, w, h, dy=0, off=0, turn=0):
        p = k[name]; a = math.radians(p['yaw'] + turn); r, n = np.array([math.cos(a), 0, math.sin(a)]), np.array([-math.sin(a), 0, math.cos(a)]); c = np.array(p['pos']) + (0, dy, 0) + n * (off + .03); u = np.array([0, 1, 0]); im = q.tex('%s/%s.png' % (d, f))
        q.quads([[[*(c + r * x * w / 2 + u * y * h / 2), (x + 1) / 2, (1 - y) / 2, *n] for x, y in ((-1, -1), (1, -1), (1, 1), (-1, 1))]], im, 2 | 4)
    for name, f, side in (('map_display', card, -1), ('settings_board', 'settings', 1)):
        im = Image.open('%s/%s.png' % (d, f)).convert('RGBA')
        if side < 0: pic = Image.open(preview or L.ROOT + '/src/main/resources/data/paintedprophunt/paintedprophunt_maps/test_arena/preview.png').convert('RGBA').resize((1056, 594)); im.paste(pic, (80, 80))
        im = q.tex(f, im); w = 304 / 21; o = []; R = L.yaw(L.TURN); n = R @ G.page_frame(side)[3]
        for i in range(28):
            e = []
            for x, y in ((i / 28, 0), ((i + 1) / 28, 0), ((i + 1) / 28, 1), (i / 28, 1)): px = (x - .5) * w; s_ = .5 + side * px / G.PW; e.append([*(R @ G.page_point(side, s_, G.PH / 2 + (y - .5) * w, .03) + (L.BOOK[0], F, L.BOOK[1])), x, 1 - y, *n])
            o.append(e)
        q.quads(o, im, 2 | 4)
    for n, c in L.CARDS.items(): flat('card_' + n, 'card_' + n, c[3], 1.5)
    for i in range(12):
        if bare: flat('exhibit_%d' % i, 'reserved', 3, 1.85, -1, 1.5); [flat('exhibit_%d' % i, 'waiting', 2.6, 2.6, 1.25, 0, a) for a in (0, 180)]; continue
        flat('exhibit_%d' % i, 'plate_win' if i == 3 else 'plate', 3, 2.25, -1, 1.5)
    for n in L.PAGE: flat(n, n[5:], 1, 1, -.5, .5)
def look(folder, names, args):
    """Shows what lobby.py has written last."""
    os.environ['VANILLA_LIGHT'] = '1'; render.Baker = Baker; opt = {v[2:].split('=')[0]: v.split('=')[-1] for v in args if v.startswith('--')}
    import mapdata; m = mapdata.load(L.OUT).m; size = tuple(map(int, opt.get('size', '800x450').split('x')))
    def scene(cam):
        s = render.Scene().add_map(L.OUT, scenery=False); s.soup.all(dict(m, texts=[dict(q, yaw=math.degrees(math.atan2(q['pos'][0] - cam[0], cam[2] - q['pos'][2]))) for q in m['texts']]), 'lobby')     # they turn to the camera
        if 'crowd' in opt: crowd(s)
        elif 'empty' not in opt: [s.entity('player', x, F, z, a, scale=k) for x, z, a, k in ((27.6, 21.4, 230, 1), (14.5, 19.5, 150, .5), (40.2, 24.2, 290, 1), (33.5, 28.4, 10, 1))]
        if 'gallery' not in opt:
          for i, id in enumerate(WORKS): x, y, z = m['markers']['exhibit_%d' % i]['pos']; s.entity('work', x, y, z, 180 + i * 37, id=id)
        if 'boards' in opt: lettering(s, m, opt['boards'], 'gallery' in opt, opt.get('card', 'map'), opt.get('preview'))
        return s
    for n in names or VIEWS: v = VIEWS[n]; c = (v[0], F + v[1], v[2], v[3], F + v[4], v[5], v[6] if len(v) > 6 else 70); scene(c).shoot([('%s/%s.png' % (folder, n), c, None)], size, 5000)
