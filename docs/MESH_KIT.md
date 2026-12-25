# Mesh kit: making scenery meshes

`tools/mesh/kit.py` builds meshes in Python and writes them in the format of `docs/SCENERY.md`. You describe shapes and give them materials; the kit does texture coordinates (16 texels per block),
paints a chart for every face, adds light edges and baked occlusion, removes faces nobody can see, packs one texture per sheet, fits collision boxes and validates the result.

## First mesh
```python
# tools/mesh/museum.py
import os, sys; sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from kit import *

def table():
    top = cylinder(.7, .08, wood('#7a4b2a'), 14, bevel=.03).at(0, .72, 0)
    leg = tube(curve([(.12, .72, 0), (.2, .4, 0), (.12, .2, 0), (.42, .03, 0)]), .035, brass(), 6)
    return top + leg.radial(3)

k = Kit('museum')                              # assets/paintedprophunt/scenery/museum + textures/scenery/museum
k.add('table', table(), collision=[(-.6, .7, -.6, .6, .8, .6)])
k.write()                                      # prints quads, boxes, size and every problem; stops with an error when the contract is broken
```
```
python3 tools/mesh/museum.py && python3 tools/mesh/look.py museum/table out/table.png        # then LOOK at it
```
`look.py` shows four views on a one block checker floor with a seeker and a hider for scale. `--boxes` draws the collision, `--zoom 2` goes nearer, `--night`, `--alone`, several meshes give several rows, `look.py --all museum out/dir` does a whole folder.

## Space
Blocks, y up, the front looks to +z (south, yaw 0). Shapes stand on y = 0 and are centred on x and z unless noted. Everything returns a new mesh, so chain freely:
`.at(x, y, z)`, `.rot('x'|'y'|'z', degrees)`, `.yaw(d)`, `.aim(direction)` (turns +y there), `.scale(x, y, z)`, `.mirror('x')`, `.both('x')` (mesh and mirror), `.array(n, dx, dy, dz)`, `.radial(n)`, `a + b`, `sum([...], Mesh())`.

## Shapes
| Call | Gives |
|---|---|
| `box(w, h, d, mat, bevel=0, top=, front=, bottom=)` | box; a bevel of `.03` to `.0625` makes almost anything look finished |
| `boxes([(x0, y0, z0, x1, y1, z1), ...], mat)` , `tray(w, h, d, wall, mat)` | many boxes; an open container |
| `cylinder(r, h, mat, seg=12, r2=, bevel=, top=, bottom=)`, `cone`, `disc` | round bodies, `r2` is the upper radius |
| `lathe([(r, y), ...], mat, seg)` | turned body, profile from top to bottom; `mat` may be a list, one per step |
| `sphere(r, mat, seg, rings, ry=)`, `dome(r, mat)`, `torus(R, r, mat, seg, tseg, arc=360)` | |
| `tube(path, r, mat, seg=6, closed=, radii=[...])` | pipe along points; `radii` tapers it |
| `sweep(section, path, mat, up=(0, 1, 0), scale=[...], turn=0)` | any section along any path: rails, frames, leaves, gutters |
| `curve(points, n=6)`, `sag(a, b, drop)`, `helix(r, h, turns)`, `ring_pts(r, seg)` | paths and sections |
| `extrude(outline, depth, mat, side=, bevel=0, holes=[...])` | flat outline (list or shapely shape) with thickness, front at z = depth |
| `letters('CAFE', size, depth, mat, side, font='marker', bevel=)` | solid letters in the mod's fonts (`hand`, `bold`, `marker`); `outline()` gives the bare shape |
| `arch(w, h, depth, thick, mat)`, `stairs(n, w, rise, run, mat)`, `spiral(r0, r1, h, turns, steps, mat)` | |
| `curtain(w, h, mat, folds, gather=)`, `flag(w, h, mat)`, `drape(w, d, drop, mat)`, `sheet(fn, nu, nv, mat)` | cloth, `sheet` takes your own function |
| `cord(a, b, drop)`, `chain(a, b, drop)` | hanging rope and chain |
| `surf(grid, mat)`, `quad(points, mat)` | free surfaces |

Changing shapes: `.fine(size)` splits long faces, then `.bend(deg)`, `.twist(deg)`, `.warp(lambda x, y, z: (...))`. `.jitter(.01)` for a hand-made feel. `.cut(point, normal, cap=mat)` keeps the part behind a plane.
`a.minus(b)`, `a.union(b)`, `a.inter(b)` for closed shapes of moderate size. `.smooth()` rounds the shading of balls and pipes; leave it off for a faceted toy look.

## Materials (`mats.py`)
`wood plastic painted metal iron brass gold copper porcelain marble stone concrete plaster fabric velvet wool plush paper cardboard leather leaf chalk cloud rope soil glass neon bulb bricks tiles`: all take a colour (`painted('#2a9d8f')`).
`wood(col, along='u', plank=4)` lies across and has plank joints. `Block('oak_planks')` is the vanilla texture itself, use it where a mesh touches real blocks. `Pic('sign.png')` puts a picture on a flat face. `neon`, `bulb` and `.glow()` ignore the world's light, `glass` is translucent.
- Combine: `a.stripes(b, 3)`, `a.check(b, 4)`, `a.dots(b, 6, 1.5)`, `a.band(b, y0, y1)`, `a.on(lambda c: c.v % 8 < 2, b)`, `a.worn(b, .6)` (paint off at the edges), `.grimy(1.5)` (dirt at the ground), `.tint(col, .3)`.
- Options: `edge` light at outer edges, `ao` depth of baked shadows, `dith`, `rough`, `dirt`. `.paint(mat, where=lambda centre, normal: normal[1] > .9)` changes chosen faces, `.shift(u, v)` moves a pattern, `.dense(2)` doubles the texels for things seen from very near.
- Your own: `Mat('#884422', lambda c: ...level per texel...)`, `paint(lambda c: rgb_array)`. `palette('gold_block')` gives a ramp sampled from a vanilla texture.
Pick two or three materials per piece: one calm, one with pattern, one accent. Colours next to vanilla blocks look right at medium saturation; keep white at `#f2efe6` and black at `#2a2733`.

## Collision
`collision=[(x0, y0, z0, x1, y1, z1), ...]`, `'fit'` (finds boxes, `res=.25`, `most=16`), or nothing plus `.solid(...)` / `.solid_bounds()` on parts, which move along with them. Decoration above head height or thinner than a hand needs none.
Boxes are axis aligned: place big meshes at yaw 0, 90, 180, 270.

## Budget
200 to 3000 quads per mesh, 40,000 in view, 150,000 per map. Twelve segments are enough for a barrel, eight for a lamp, six for a pipe, four for wire. `k.add(..., budget=4500)` if a hero really needs it.

## Seeing it in the map
`tools/preview/render.py out.png --map museum --cam ex,ey,ez,tx,ty,tz,fov [--fast]` draws blocks, meshes, pictures, texts and ropes together. `--fast` for layout, full quality for judging. `VANILLA_LIGHT=1` shows the plain game's light.
Shots from Python: `render.Scene().add_map('museum').shoot([(path, (ex, ey, ez, tx, ty, tz, fov), None), ...], (960, 540), time)`; many shots in one call are much cheaper than many calls. Blocks are cached, unchanged maps load at once.
`--boxes` shows mesh collision in red (also in `look.py`). `--plan 8` cuts at y = 8.

## Checking a map
`tools/preview/audit.py --map museum --png out/audit.png` measures the rules of Maps-V2: footprint and floor against the test arena, connected spawns, light, crawlspaces, dead ends, empty walks, props and block families per area,
hider spots nobody can see, quads, share of ordinary blocks, file size. The pictures mark the places. `tools/preview/reach.py --map museum` lists where the three bodies get to. Both open the doors and respect mesh collision.
WARN is a hint for your eyes, FAIL breaks a rule. `dead ends` names a spot and how much floor lies behind it: a doorway that is the only way into a room.
