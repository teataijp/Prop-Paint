#!/usr/bin/env python3
"""Turntable of one scenery mesh with the engine's textures on a checkered floor, a seeker (2.7) and a hider (0.9) for scale.
  look.py museum/frame_gold out.png [more meshes ...]     look.py --all museum out_folder
  look.py --contact museum out.png [name parts]      one picture of everything in a folder, one view each
options: --size 420, --views 4, --zoom 1.2, --time 3500, --boxes (collision), --alone, --night"""
import argparse, math, os, sys
HERE = os.path.dirname(os.path.abspath(__file__)); ROOT = os.path.dirname(os.path.dirname(HERE)); sys.path[:0] = [HERE, ROOT + '/tools/preview']
import numpy as np
from PIL import Image, ImageDraw
import build as B, mapdata, render
def scene(id, boxes=False, alone=False):
    m = mapdata.mesh(id); P = np.concatenate([np.array(g['vertices'], float).reshape(-1, 8)[:, :3] for g in m['groups']]); lo, hi = P.min(0), P.max(0); r = max(1.2, *(hi - lo)[[0, 2]] / 2 + .6); b = B.Build(); R = math.ceil(r); s = render.Scene(); y = min(0, math.floor(lo[1] + .06)) # floor below hanging parts
    b.fill(-R - 1, y - 1, -R - 1, R, y - 1, R, lambda x, _, z: 'light_gray_concrete' if (x + z) % 2 else 'white_concrete'); s.add(b); s.soup.mesh(id)
    if boxes: s.soup.boxes(m['collision'])
    if not alone: s.entity('player', R - .1, y, -R + .4, 30, scale=1.5); s.entity('player', R - .9, y, -R + .4, 30, scale=.5)
    return s, lo, hi, y
def shots(lo, hi, views, zoom, y, path):
    c = (lo + hi) / 2; r = float(np.linalg.norm(hi - lo)) / 2 * 1.02; d = max(r, .45) / math.sin(math.radians(16)) / zoom; out = []
    for i in range(views): a = math.radians(35 + 360 * i / views); e = math.radians(20 if i % 2 == 0 else 38); out.append(('%s_%d.png' % (path, i), (c[0] + d * math.cos(e) * math.sin(a), c[1] + d * math.sin(e), c[2] + d * math.cos(e) * math.cos(a), *c, 32), None))
    return out
def sheet(id, out, o):
    s, lo, hi, _ = scene(id, o.boxes, o.alone); t = os.path.splitext(out)[0] + '.%d' % os.getpid(); sh = shots(lo, hi, o.views, o.zoom, 0, t); s.shoot(sh, (o.size, o.size), 18000 if o.night else o.time); im = [Image.open(p[0]) for p in sh]; W = Image.new('RGB', (o.size * len(im), o.size))
    for i, a in enumerate(im): W.paste(a, (o.size * i, 0)); os.remove(sh[i][0])
    q = sum(len(g['vertices']) // 32 for g in mapdata.mesh(id)['groups']); ImageDraw.Draw(W).text((6, 4), '%s  %d quads  %s' % (id, q, ' x '.join('%.2f' % v for v in hi - lo)), fill=(20, 20, 30)); return W
def main():
    a = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter); a.add_argument('mesh', nargs='+'); a.add_argument('--all'); a.add_argument('--contact'); a.add_argument('--cols', type=int, default=5); a.add_argument('--size', type=int, default=420); a.add_argument('--views', type=int, default=4); a.add_argument('--zoom', type=float, default=1.); a.add_argument('--time', type=int, default=3500); a.add_argument('--boxes', action='store_true'); a.add_argument('--alone', action='store_true'); a.add_argument('--night', action='store_true'); o = a.parse_args()
    if o.all: out = o.mesh[0]; os.makedirs(out, exist_ok=True); [sheet('%s/%s' % (o.all, f[:-5]), '%s/%s.png' % (out, f[:-5]), o).save('%s/%s.png' % (out, f[:-5])) for f in sorted(os.listdir('%s/scenery/%s' % (mapdata.ASSETS, o.all))) if f.endswith('.json')]; return
    if o.contact:
        out, *want = o.mesh; l = [f[:-5] for f in sorted(os.listdir('%s/scenery/%s' % (mapdata.ASSETS, o.contact))) if f.endswith('.json') and (not want or any(w in f for w in want))]; z = min(o.size, 320); o.size, o.views = z, 1; W = Image.new('RGB', (z * min(o.cols, len(l)), z * math.ceil(len(l) / o.cols)))
        for i, f in enumerate(l): W.paste(sheet(o.contact + '/' + f, out, o), (i % o.cols * z, i // o.cols * z))
        os.makedirs(os.path.dirname(os.path.abspath(out)), exist_ok=True); W.save(out); return
    *ids, out = o.mesh if o.mesh[-1].endswith('.png') else [*o.mesh, 'look.png']; ids = [os.path.relpath(os.path.abspath(i), mapdata.ASSETS + '/scenery')[:-5] if i.endswith('.json') else i for i in ids]; ims = [sheet(i, out, o) for i in ids]; W = Image.new('RGB', (max(i.width for i in ims), sum(i.height for i in ims))); y = 0
    for i in ims: W.paste(i, (0, y)); y += i.height
    os.makedirs(os.path.dirname(os.path.abspath(out)), exist_ok=True); W.save(out)
if __name__ == '__main__': main()
