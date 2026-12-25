"""Annotated floor plans of Grandma's House from the written package: rooms, loops, sightlines, release, climbs."""
import math, os
from PIL import Image, ImageDraw, ImageFont
K = 14; X0, Z0, X1, Z1 = 8, 8, 107, 75
def draw(folder):
    import map_grandma as M, grandma_rooms as G, render, build as B
    s = M.scene(False); os.makedirs(folder, exist_ok=True); cx, cz = (X0 + X1) / 2, (Z0 + Z1) / 2; size = ((X1 - X0) * K, (Z1 - Z0) * K)
    shot = lambda n, cut: s.shoot([(folder + '/' + n, (cx, 90, cz, cx, 0, cz - .001, -(Z1 - Z0)), cut)], size, 13200)
    f = next((p for p in ('/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf',) if os.path.exists(p)), None); font = lambda n: ImageFont.truetype(f, n) if f else ImageFont.load_default()
    P = lambda p: ((p[0] - X0) * K, (p[1] - Z0) * K)
    def path(d, pts, col, w=5, arrow=True, dash=False):
        q = [P(p) for p in pts]
        for a, b in zip(q, q[1:]):
            L = math.dist(a, b); n = max(1, int(L // 14)) if dash else 1
            for i in range(n): u, v = i / n, (i + (.55 if dash else 1)) / n; d.line([(a[0] + (b[0] - a[0]) * u, a[1] + (b[1] - a[1]) * u), (a[0] + (b[0] - a[0]) * v, a[1] + (b[1] - a[1]) * v)], fill=col, width=w)
        if arrow: a, b = q[-2:]; t = math.atan2(b[1] - a[1], b[0] - a[0]); d.polygon([b] + [(b[0] - 16 * math.cos(t + k), b[1] - 16 * math.sin(t + k)) for k in (.45, -.45)], fill=col)
    def label(d, x, z, t, n=20, col='#fff6df'): x, y = P((x, z)); w = d.textlength(t, font=font(n)); d.rounded_rectangle([x - w / 2 - 6, y - 4, x + w / 2 + 6, y + n + 6], 6, fill='#2b2440'); d.text((x - w / 2, y), t, font=font(n), fill=col)
    for n, cut, names, walks, sight, climbs, spots in (
        ('grandmas_house_ground.png', 21, [(24, 22, 'KITCHEN'), (46, 13, 'PANTRY'), (64, 32, 'DINING ROOM'), (92, 25, 'SEWING ROOM'), (89, 40, 'BATHROOM'), (92, 52, 'BEDROOM'), (31, 64, 'LIVING ROOM'), (62, 66, 'HALL'), (46, 34.6, 'mouse flat')],
         [[(63, 55), (52, 57), (49, 55), (40.5, 45), (27.5, 44.5), (23.5, 37), (33, 28), (39, 28), (48, 18), (54, 18), (56, 31), (63, 37), (64, 50)], [(66, 51), (75, 66), (84, 63), (85.5, 48), (93, 41), (93.5, 33), (82, 24), (75, 24), (70, 32)], [(85, 42), (75, 42), (66, 41)]],
         [((63, 69), (63, 14)), ((49, 57), (18, 53)), ((56, 21), (100, 24)), ((79, 41), (95, 41))], [((78, 29), (94, 29), 'scarf'), ((71, 62), (71, 47), 'stairs')], [(60, 44), (54, 44)]),
        ('grandmas_house_attic.png', 31, [(70, 30, 'ATTIC, NORTH'), (92, 45, "DOLL'S HOUSE"), (62, 50, 'open to the hall'), (80, 41, 'laundry chute'), (80, 58, 'eaves')],
         [[(71, 46), (71, 34), (60, 31)], [(71, 34), (86, 34), (99, 39), (99, 53), (82, 52), (77, 40), (72, 41)], [(57, 26), (57.5, 24.7), (101, 24.7), (100.5, 27)]], [((56, 36), (64, 66)), ((100, 33), (58, 33)), ((75, 50), (58, 60))], [((99, 29), (95, 29), 'scarf'), ((79.5, 43), (79.5, 45), 'chute')], [])):
        shot(n, cut); im = Image.open(folder + '/' + n).convert('RGB'); d = ImageDraw.Draw(im)
        for a, b in sight: path(d, [a, b], '#ffd23f', 3, False, True)
        for w in walks: path(d, w, '#ff5d73')
        for a, b, t in climbs: path(d, [a, b], '#4fe0c6', 7); label(d, (a[0] + b[0]) / 2, (a[1] + b[1]) / 2 + 1, t, 14, '#4fe0c6')
        for x, z in spots: x, y = P((x, z)); d.ellipse([x - 11, y - 11, x + 11, y + 11], outline='#ffffff', width=5)
        if spots:
            for q in G.SPAWNS['hiders']:
                if q['pos'][1] < 20: x, y = P((q['pos'][0], q['pos'][2])); d.ellipse([x - 6, y - 6, x + 6, y + 6], fill='#7df06a', outline='#1d3a18')
        for x, z, t in names: label(d, x, z, t)
        d.rounded_rectangle([8, 8, 470, 66], 8, fill='#2b2440'); d.text((16, 12), 'red: loops   yellow: long sightlines   green: climbs', font=font(15), fill='#fff6df');  d.text((16, 36), 'white ring: clock doors   green dots: hider spawns', font=font(15), fill='#fff6df')
        im.quantize(160, dither=Image.Dither.NONE).save(folder + '/' + n, optimize=True)
