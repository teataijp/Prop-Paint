"""Level design check: which floor spots a body of a given size can walk, step or jump to. reach(build, start, width, height) -> set of (x, z, feet y).
Bodies move between cell centres, climb at most a jump (1.2 blocks) and may drop."""
import math
import build as B
def reach(b, start, w=.9, h=2.7, box=None, jump=1.2):
    solid = {}
    def cols(x, y, z):
        k = (x, y, z)
        if k not in solid: n, p = b.get(x, y, z); solid[k] = [] if n == 'minecraft:air' else [(x + a[0], y + a[1], z + a[2], x + a[3], y + a[4], z + a[5]) for a in B.boxes(n, p)]
        return solid[k]
    def near(a): return [c for x in range(math.floor(a[0]), math.floor(a[3]) + 1) for y in range(math.floor(a[1]) - 1, math.floor(a[4]) + 1) for z in range(math.floor(a[2]), math.floor(a[5]) + 1) for c in cols(x, y, z)]
    def free(a): e = 1e-3; return not any(c[0] < a[3] - e and c[3] > a[0] + e and c[1] < a[4] - e and c[4] > a[1] + e and c[2] < a[5] - e and c[5] > a[2] + e for c in near(a))
    r = w / 2; body = lambda x, y, z: (x - r, y, z - r, x + r, y + h, z + r)
    def floors(x, z, top): return sorted({c[4] for c in near((x - r + .01, top - 30, z - r + .01, x + r - .01, top, z + r - .01)) if c[4] <= top}, reverse=True)
    seen, q = set(), [start]
    while q:
        x, y, z = q.pop()
        for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            nx, nz = x + dx, z + dz
            if box and not (box[0] <= nx <= box[2] and box[1] <= nz <= box[3]): continue
            for f in floors(nx, nz, y + jump):
                if (nx, nz, f) in seen: break
                up = max(y, f); path = (min(x, nx) - r, up, min(z, nz) - r, max(x, nx) + r, up + h, max(z, nz) + r)
                if free(body(nx, f, nz)) and free(body(x, up, z)) and free(path): seen.add((nx, nz, f)); q.append((nx, f, nz)); break
    return seen
