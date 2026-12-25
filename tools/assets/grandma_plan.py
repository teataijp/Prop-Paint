"""Floor plan of Grandma's House, drawn from the same numbers the generator builds with."""
from PIL import Image, ImageDraw, ImageFont
K = 11
def draw(path):
    import map_grandma as M, grandma_rooms as G
    f = lambda n: ImageFont.truetype('/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf', n)
    im = Image.new('RGB', (M.W * K, (M.D - 4) * K), '#f2eadb'); d = ImageDraw.Draw(im); R = lambda x0, z0, x1, z1: [x0 * K, z0 * K, (x1 + 1) * K, (z1 + 1) * K]
    d.rectangle(R(10, 10, 121, 77), fill='#4a4358')
    for n, (x0, z0, x1, z1) in M.ROOMS.items(): d.rectangle(R(x0, z0, x1, z1), fill='#fffaf0')
    for x0, z0, x1, z1 in M.DOORS: d.rectangle(R(x0, z0, x1, z1), fill='#fffaf0')
    for x0, z0, x1, z1 in G.RUGS.values(): d.rounded_rectangle(R(x0, z0, x1, z1), 8, fill='#f0c9b8')
    for n, (x0, z0, x1, z1), kind in G.PIECES:
        d.rectangle(R(x0, z0, x1, z1), fill={'hero': '#d8433b', 'set': '#1f8a86', 'calm': '#b9a88a'}[kind]); t = n.replace(' ', '\n') if (x1 - x0) * K < len(n) * 8 else n
        d.multiline_text(((x0 + x1 + 1) / 2 * K, (z0 + z1 + 1) / 2 * K), t, font=f(12), fill='#ffffff' if kind != 'calm' else '#2b2440', anchor='mm', align='center')
    for l in ([(15, 64.5), (118, 57)], [(15, 26.5), (118, 24.5)], [(71.5, 74), (71.5, 20)]): d.line([(x * K, z * K) for x, z in l], fill='#e5a92f', width=3)
    for q in G.SPAWNS['hiders']: x, _, z = q['pos']; d.ellipse([x * K - 5, z * K - 5, x * K + 5, z * K + 5], fill='#5cb84a')
    for n, (x0, z0, x1, z1) in M.ROOMS.items(): d.text(((x0 + .6) * K, (z1 - 1.4) * K), '%s  %d x %d' % (n.upper(), x1 - x0 + 1, z1 - z0 + 1), font=f(16), fill='#2b2440')
    d.text((12, 12), 'red: the subject   teal: a set to hide in   sand: calm furniture   yellow: long views   green: hider spawns   1 block = 10 cm, all rooms 24 high', font=f(15), fill='#2b2440')
    im.quantize(64).save(path, optimize=True)
