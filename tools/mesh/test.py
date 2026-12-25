#!/usr/bin/env python3
"""Checks the kit itself: shapes face outwards, volumes are right, cuts and booleans close, boxes fit, files obey the contract. test.py [picture folder] also draws the material board and the shapes."""
import os, sys, tempfile
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__))); tmp = tempfile.mkdtemp(); os.environ['PPH_ASSETS'] = tmp
import kit
from kit import *
w = wood(); bad = []
def ok(c, s):
    if not c: bad.append(s)
def near(a, b, t, s): ok(abs(a - b) < t, '%s is %.4f, not %.4f' % (s, a, b))
P = lambda n: n / 2 * sin(tau / n) # area of a regular polygon
SH = {'box': (box(1, 1, 1, w), 1), 'bevel': (box(1, 1, 1, w, .1), None), 'cylinder': (cylinder(.5, 2, w, 12), P(12) * .25 * 2), 'cone': (cone(.5, 1, w, 12), P(12) * .25 / 3), 'sphere': (sphere(.5, w, 16, 12), None), 'dome': (dome(.5, w), None), 'torus': (torus(.5, .1, w), None),
      'tube': (tube(curve([(0, 0, 0), (0, 1, 0), (1, 1.5, 0)]), .1, w), None), 'extrude': (extrude([(0, 0), (1, 0), (1, 1), (.5, .4), (0, 1)], .3, w), .7 * .3), 'letters': (letters('Abg8', 1, .2, w), None), 'arch': (arch(1, 1.5, .4, .3, w), None), 'sweep': (sweep([(-.1, -.1), (.1, -.1), (.1, .1), (-.1, .1)], [(0, 0, 0), (0, 1, 0)], w), .04),
      'jitter': (sphere(1, w, 7, 5).jitter(.18, 14), None), 'jitter2': (sphere(1, w, 7, 5).jitter(.02, 5), None),
      'mirror': (tube([(0, 0, 0), (1, 1, 0)], .1, w).mirror('x'), None), 'cut': (box(1, 1, 1, w).cut((0, .5, 0), (1, 1, 0), w), .5), 'minus': (box(1, 1, 1, w).minus(box(.5, 2, .5, w).at(0, -.5, 0)), .75), 'union': (box(1, 1, 1, w).union(box(1, 1, 1, w).at(.5, 0, 0)), 1.5), 'inter': (box(1, 1, 1, w).inter(box(1, 1, 1, w).at(.5, .5, 0)), .25), 'bend': (box(.2, 2, .2, w).fine(.25).bend(60), .08), 'frame': (frame(2, 1, [(0, 0), (0, .1), (.1, .1), (.1, 0)], w), None)}
for n, (m, v) in SH.items():
    ok(m.volume() > 0, n + ' is inside out'); q = outward(m); ok(q > .97 or n in ('frame', 'extrude', 'letters') and q > .8 or n.startswith('jitter') and q > .6, '%s: only %.2f of the faces look outwards' % (n, q))
    if v is not None: near(m.volume(), v, .012, 'volume of ' + n)
b = fit(box(1, 1, 1, w).at(0, 0, 0) + box(3, .5, 1, w), .25); near(sum((c[3] - c[0]) * (c[4] - c[1]) * (c[5] - c[2]) for c in b), 2.5, .05, 'fitted volume'); ok(len(b) <= 3, 'too many boxes')
k = Kit('test', quiet=True); [k.add(n, m) for n, (m, _) in SH.items()]; inner = box(1, 1, 1, w) + box(.3, .3, .3, w).at(0, .3, 0); k.add('hidden', inner); k.write(); r = check(tmp + '/scenery/test/hidden.json'); ok(r['quads'] == 6, 'hidden faces were kept: %d' % r['quads'])
if len(sys.argv) > 1:
    out = sys.argv[1]; os.makedirs(out, exist_ok=True); sys.path.insert(0, kit.ROOT + '/tools/preview'); import look, render, build as B; from PIL import ImageDraw
    MT = dict(wood=wood(), planks=wood('#a9814e', 'u', 4), painted=painted(), worn=painted('#d8433b').worn(iron(), .6), metal=metal(), iron=iron(), brass=brass(), gold=gold(), copper=copper(), porcelain=porcelain(), marble=marble(), stone=stone(), concrete=concrete(), plaster=plaster(), bricks=bricks(), tiles=tiles(), fabric=fabric(), stripes=fabric('#d8433b').stripes(fabric('#f2eadb'), 3), dots=fabric('#2b3f63').dots(fabric('#f2eadb')), velvet=velvet(), wool=wool(), plush=plush(), leather=leather(), paper=paper(), cardboard=cardboard(), chalk=chalk(), leaf=leaf(), cloud=cloud(), rope=rope(), soil=soil(), plastic=plastic(), glass=glass(), neon=neon(), bulb=bulb(), oak_planks=Block('oak_planks'))
    k = Kit('board', quiet=True); s = render.Scene(); b = B.Build(); C = 7; R = -(-len(MT) // C); b.fill(-1, -1, -1, C * 2, -1, int(R * 2.6) + 1, 'smooth_stone'); s.add(b); [k.add(n, box(.9, .9, .9, m, .0625).at(-.45, 0, 0) + sphere(.42, m, 12, 8).at(.5, .42, .1), ground=False) for n, m in MT.items()]; k.write()
    for i, n in enumerate(MT): x, z = i % C * 2 + .5, i // C * 2.6 + .5; s.soup.mesh('board/' + n, (x, 0, z)); s.soup.text(n, (x, .02, z + 1.05), 0, .24, 'bold', '#2a2733', depth=.02, pitch=-90)
    s.shoot([(out + '/materials.png', (C - .5, 19.5, R * 2.6 + 6, C - .5, 0, R * 1.3 - .3, 38), None)], (1400, 1120), 4500)
    k = Kit('shapes', quiet=True); W, S, G = wood(plank=4), stone(), gold()
    demo = dict(spiral=spiral(.12, 1.1, 2.6, 1.1, 14, W, pole=brass()), arch=arch(1.6, 2.2, .5, .35, bricks()), csg=box(1.4, 1.4, 1.4, S, 0).minus(sphere(.85, painted('#d8433b'), 14, 10).at(0, .7, 0)), drape=drape(1.4, .9, .8, fabric('#1f8a86').stripes(fabric('#f2eadb'), 3)).at(0, .8, 0), flag=flag(1.8, 1.1, fabric('#e5a92f').check(fabric('#d8433b'), 8)).at(0, 1, 0) + cylinder(.04, 2.3, W, 8), chain=chain((-1, 1.6, 0), (1, 1.6, 0), .5) + cord((-1, 2, 0), (1, 2, 0), .4), neon=tube([(p[0], p[1] + 1, 0) for p in curve([(0, -.6, 0), (.8, .3, 0), (.4, .7, 0), (0, .4, 0), (-.4, .7, 0), (-.8, .3, 0)], 5, True)], .05, neon(), 6, True) + box(2, 1.9, .08, painted('#2a2733'), .02).at(0, .2, -.12), twist=box(.6, 2, .6, marble(), .05).fine(.25).twist(90), letters=letters('CAFE', .9, .25, painted('#d8433b'), painted('#f2eadb'), bevel=.04), stairs=stairs(5, 1.4, .3, .35, bricks(), tread=W), helix=tube(helix(.5, 1.8, 3, 12, .15), .06, copper(), 6), sphere=sphere(.7, plastic('#1f8a86'), 16, 10).smooth().at(0, .7, 0))
    [k.add(n, m) for n, m in demo.items()]; k.write(); os.system('PPH_ASSETS=%s %s %s/look.py --contact shapes %s/shapes.png --cols 4 --size 320' % (tmp, sys.executable, kit.HERE, out))
import shutil; shutil.rmtree(tmp); print('\n'.join('FAIL ' + b for b in bad) or 'mesh kit: all checks pass'); sys.exit(bool(bad))
