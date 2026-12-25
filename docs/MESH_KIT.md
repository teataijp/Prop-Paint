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

Everything in one picture: `look.py --contact museum out.png`. Experiments that should not land in the resources: `PPH_ASSETS=/tmp/x`, for the script and for `look.py`. The shapes: [shapes](mesh/shapes.jpg), materials: [materials](mesh/materials.jpg).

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

Fields see `c.x c.y c.z` in the finished mesh's own space, so `.band(b, .4, .5)` means 40 to 50 cm above the ground of the piece, wherever the part was built.

## Shared pieces (`common.py`, [picture](mesh/common.jpg))
Place them directly as `common/<name>`: `stanchion velvet_rope_2 velvet_rope_3 velvet_rope_blue frame_baroque_3x2 frame_baroque_2x3 frame_classic_2x2 frame_classic_1x1 frame_modern_3x2 frame_white_2x2 frame_rustic_2x1 frame_poster_1x2
lamp_dome_teal lamp_dome_red lamp_dome_mustard lamp_globe lamp_cage lamp_paper_red lamp_paper_mustard lamp_chandelier bunting_4 bunting_6 bunting_8 curtains_3x4 curtains_teal_3x4 arrow_sign arrow_signpost clock spotlight spotlight_tripod
bench bench_teal table_round urn_blue urn_red fern fern_small palm box_pile carton carton_open trolley cable cable_coil cloud_1..3 balloon_red balloon_mustard balloon_teal balloons`.
Lamps, buntings and the hanging spotlight have their origin at the hook. A velvet rope of 2 or 3 goes in the middle between two stanchions that far apart (rope along x). Frames stand on the lower edge of their moulding, back at z = 0:
the opening starts .3 above it for baroque, .21 classic, .14 white, .17 rustic, .05 modern, .03 poster.
Other sizes and colours: `from common import *` in your own script, then `k.add('frame_hall', picture_frame(6, 4, 'baroque'))`, `lamp_dome(2.5, NAVY)`, `bunting(12, 1.2)`, `arrow_sign(4, 1.6, RED, 'EXIT')`, `curtains(5, 6, TEAL)`, `urn(1.8, '#f3e6cf', '#2b5a8c')`, `carton(...)`, `fern(seed, radius)`.

## Collision
`'skin'` follows the surface closely with up to `most` boxes (no filling in), for heroes people shoot past; person-sized things always get a body, or players walk through them.
`collision=[(x0, y0, z0, x1, y1, z1), ...]`, `'fit'` (finds boxes, `res=.25`, `most=16`), or nothing plus `.solid(...)` / `.solid_bounds()` on parts, which move along with them. Decoration above head height or thinner than a hand needs none.
Boxes are axis aligned; at odd angles the game cuts them into strips of a quarter block, so place big meshes at yaw 0, 90, 180, 270 when you can.

## Budget
200 to 3000 quads per mesh, 40,000 in view, 150,000 per map. Twelve segments are enough for a barrel, eight for a lamp, six for a pipe, four for wire. `k.add(..., budget=4500)` if a hero really needs it; the game refuses more than 6000. Leave out what nobody sees: `.drop(lambda centre, normal: normal[2] < -.5)` for things on a wall. Closed-in faces go by themselves (`hidden=False` keeps them).

## Seeing it in the map
`tools/preview/render.py out.png --map museum --cam ex,ey,ez,tx,ty,tz,fov [--fast]` draws blocks, meshes, pictures, texts and ropes together. `--fast` for layout, full quality for judging. `VANILLA_LIGHT=1` shows the plain game's light.
Shots from Python: `render.Scene().add_map('museum').shoot([(path, (ex, ey, ez, tx, ty, tz, fov), None), ...], (960, 540), time)`; many shots in one call are much cheaper than many calls. Blocks are cached, unchanged maps load at once.
`--boxes` shows mesh collision in red (also in `look.py`). `--plan 8` cuts at y = 8.

## Checking a map
`tools/preview/audit.py --map museum --png out/audit.png` measures the safety and size rules: footprint and floor against the test arena, connected spawns, light, crawlspaces, dead ends, empty walks, props and block families per area,
hider spots nobody can see, quads in view through walls and doors, share of ordinary blocks, file size. The pictures mark the places. `tools/preview/reach.py --map museum` lists where the three bodies get to. Both open the doors and respect mesh collision. `--map` also takes the folder of a map in another checkout and then uses the meshes from there.
`tools/preview/nooks.py --map museum` follows hiders who lock themselves onto ledges and let go there, and lists cells no bullet from any seeker's eye reaches, pits nobody walks out of, blocks nobody can see behind or inside meshes, and meshes whose collision differs from what is drawn.
WARN is a hint for your eyes, FAIL breaks a rule. `dead ends` names a spot and how much floor lies behind it: a doorway that is the only way into a room.

`tools/mesh/test.py [folder]` checks the kit after a change to it, `tools/mesh/common_check.py` the shared pieces with fit.py.
The kit pulls faces of one mesh that lie on each other in one plane 0.006 apart by itself; write the meshes again to profit.

## Does it fit? (`tools/preview/fit.py`)
```
python3 tools/preview/fit.py --map museum                     every finding, worst first, [x,y,z] is the place. Must end with PASS
python3 tools/preview/fit.py --map museum --piece bench       only pieces whose name contains "bench" (seconds)
python3 tools/preview/fit.py --map museum --sizes             plus the real size of every mesh kind, to judge the scale
python3 tools/preview/fit.py --map museum --shots out/fit     plus close-ups of the worst findings
```
`--map desk` is the lobby. Blocks count with their real model (a stair is two boxes, a lantern is small, plants count where they have texels), props like paintings, armour stands, people who stand, and sliding doors with their whole way too.
| Word | Meaning | Usual cure |
|---|---|---|
| OVERLAP | more than 0.005 inside a block, prop or other mesh, or a block swallowed by a mesh; moving pieces over their whole path | move it, shorten it, take the block away. Joints touch, they do not go into each other: end an axle at the hub, a rope at its ring, a carpet before the foot |
| FLUSH | a face within 0.004 of the plane of a visible block or mesh face, looking the same way: it flickers | 0.01 to 0.03 in front |
| FLOATS | nothing within 0.03: no floor, wall, ceiling, no standing mesh | hang it higher, add a rod or chain up to the ceiling, move it to the wall. Bobbing and orbiting things and texts may fly |
| FEET | it stands, but some lowest points have nothing below | off the edge of a rug or step, or a crooked foot in the mesh |
| WALL | a picture without full blocks behind it, or with blocks right in front | |

`fit.py` is content when any part of a piece touches something. `tools/preview/parts.py --map museum` lists the parts that hang in the air on their own: a hand without an arm, a wheel without an axle. `tools/preview/inside.py --map museum` lists cells inside a piece where a hider could lock itself and vanish. `tube(radii=)` takes factors of `r`, not blocks.

Light cones and sun beams (translucent) may touch but not enter blocks and meshes: end them at the first thing they meet. Shading laid flat on a floor may run under other things.

## Is it open? (`tools/preview/open.py`)
```
python3 tools/preview/open.py --map museum --rooms --png out/open.png        the numbers of docs/design/Maps-V3-Open.md against 2.0.0, per room, and floor plans before and after
python3 tools/preview/open.py --map museum --props hall                      every loose prop and every block kind of one room, to decide what goes
```
**Rooms.** Write them into `map.json` from your generator; keys that start with `_` are ignored by the game:
```
"_rooms": { "hall": { "box": [30,4,40, 57,12,57], "kind": "main" }, "teal": { "box": [2,4,18, 27,11,37], "kind": "gallery" } }
```
`box` = block corners, both inclusive: inside of the walls, y from the feet level to just below the ceiling. `kind`: `main` and `gallery` (open 70 %, ceiling 6), `side`, `corridor` (ceiling 5), `outdoor`. At most 14 block kinds per room, 9 in a gallery;
stairs, slabs, fences and walls of a material count as that material. Without `_rooms` you see areas of 16 x 16.

**Loose prop**: stands on the floor and ends below the ceiling, less than 4 high. A group of touching equal blocks is one prop, a mesh is one prop, equal meshes at most 4 apart (a row of posts, of chairs) are one: six equal crates in a stack are 1, six different things are 6, a cake on a table is table + cake.
Walls, piers, carpets, wild grass and everything fixed to a wall or ceiling do not count. Piers and floor-to-ceiling shelves in the middle of a room are counted separately.
**Open** is measured against the same rooms when empty: the two rows of floor along a wall can never have two free blocks, so "70 %" means 70 % of what the walls allow. The plain share of all floor stands beside it as `(all)`.
In the plan red spots touch something, orange have one free block, green two and more; dark squares are loose props, violet ones sets of four or more, cream dots meshes, white crosses lamps lower than 4.5.
