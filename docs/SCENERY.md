# Scenery: custom meshes, floating text, pictures, ropes

Contract between the scenery engine (`com.paintedprophunt.scenery`), the mesh tool kit and the map teams. The engine team keeps this file true. A sample with every feature:
`tools/assets/scenery_demo.py` and `src/dev/resources/scenery_demo/extra.json`.

## Mesh file: `assets/paintedprophunt/scenery/<map>/<name>.json`
```
{ "groups": [ { "texture": "paintedprophunt:scenery/<map>/<file>",   -> assets/paintedprophunt/textures/scenery/<map>/<file>.png
                "mode": "solid" | "cutout" | "translucent" | "glow", "smooth": false,
                "vertices": [x,y,z,u,v,nx,ny,nz, ...],               -> quads, 4 vertices each, counter-clockwise from outside; a triangle repeats its last vertex
                "shade": [1, 0.8, ...] } ],                          -> optional: baked shadow, one number 0..1 per vertex, multiplied with the colour
  "collision": [ [x0,y0,z0,x1,y1,z1], ... ] }                          -> boxes in the same space; [] = decoration without body
```
Units are blocks, origin at the foot point, looking south (+z) at yaw 0. u and v are 0..1, (0,0) is the upper left texel. Textures are pixel art at 16 texels per block (32 only where a face is seen from
very near), so a mesh looks like it belongs in Minecraft. Budget: 200 to 3000 quads per mesh, 40,000 quads visible at once, 150,000 per map.
- **Modes.** solid ignores alpha. cutout and glow cut holes where alpha is below one half. translucent blends, leaves no depth (what is drawn later is never hidden by it) and is not sorted inside a mesh: keep it to simple convex panes. glow ignores world light and shade.
  Only front sides are drawn; a leaf needs two quads.
- **smooth**: true shades with the normals of the file, false with the flat normal of each quad.
- **Mip levels**: textures have two smaller levels for the distance. Start islands of an atlas at multiples of 4 texels and extend their edge colour over the gap, or neighbours bleed in from about 50 blocks away.
- `texture` may also be a vanilla one, for example `minecraft:block/white_concrete` (not animated ones).
- **Limits** (refused): 6000 quads or 256 boxes per mesh, vertices more than 96 blocks from the origin, u or v outside 0..1.

## `map.json` additions (also valid in `desk.json`)
```
"scenery":  [ { "mesh": "<map>/<name>", "pos": [x,y,z], "yaw": 0, "pitch": 0, "scale": 1, "solid": true, "motion": { ... } } ]
"texts":    [ { "text": "...", "pos": [x,y,z], "yaw": 0, "pitch": 0, "size": 1.0, "style": "hand" | "bold" | "marker", "color": "#ffcc33", "outline": "#2b2440", "depth": 0.12,
                "billboard": false, "both_sides": true, "glow": false, "motion": {...}, "phases": ["lobby","prepare","hunt"] } ]
"canvases": [ { "id": "...", "corner": [x,y,z], "facing": "north", "w": 6, "h": 4, "texture": "<map>/<file>" } ]
"ropes":    [ { "from": [x,y,z], "to": [x,y,z] } ]                     -> real numbers, a box in map coordinates
"motion":   { "type": "spin" | "swing" | "bob" | "orbit", "axis": "y", "degrees_per_second": 20, "degrees": 15, "height": 0.2, "seconds": 4, "phase": 0, "radius": 1, "pivot": [0,0,0] }
```
Everything but `mesh`, `text`, `pos`, a motion's `type` and the fields of canvases and ropes is optional; the values above are the defaults, except where noted below. Problems are reported by `/paint reload` like any other. A folder map may use
meshes and pictures that ship with the mod.
- **yaw** turns clockwise seen from above (0 south, 90 west, 180 north), **pitch** tilts the front down.
- **solid** `false`: this copy has no collision. Up to 2000 pieces, 64 texts, 96 canvases, 64 ropes. Pieces and texts may stand up to 48 blocks outside `bounds` (backdrops; draw distance and fog apply).
- **Texts.** `pos` is the middle of the text, `size` the height of a capital letter in blocks; `\n` starts a new line. Default style `marker`. Without `outline` a letter has only darker sides; with it, it sits raised on a rim of that colour.
  `both_sides` (default true): somebody behind the text sees it turned around, so it never reads mirrored; false for the honest back of a sign. `billboard` turns it towards each player. `phases`: lobby, prepare, release, hunt, results;
  prepare includes the countdown unless release is listed. Without the field it is always there. About 60 to 200 quads per letter.
- **Motions** turn clockwise seen against the axis (from above for y, from the front for z). `phase` is a fraction of one cycle. `spin` and `swing` turn around `pivot`, given from the mesh's origin in blocks after scaling. `swing` defaults to axis z.
  `orbit` circles at `radius` around `pos` with the front looking outwards; round x or z it stays upright, like the cabins of a ferris wheel. For another facing use `spin` with a `pivot` beside the mesh. `height` (default 0 except for bob) adds up and down with `seconds` to any motion.
  All clients show the same moment; motion stands still while the match is paused. Moving pieces are computed in every frame: at most 12,000 quads per map.
- **Moving bodies.** A mesh with collision may only spin or orbit around y, without pitch and height. Its body is everything it passes, standing still, so nobody is pushed or crushed. Otherwise write `"solid": false` or split off the still parts.
- **Collision follows the turn.** Quarter turns are exact. Other angles become strips of a quarter block: fine for small things, rough to slide along for long walls. Keep boxes within 0.2 blocks of what one sees, or bullets hit thin air
  and the server doubts honest sight. At most 20,000 boxes per map after turning.
- **Canvases** need a picture of exactly 16 texels per block; `w` and `h` are multiples of 1/16. `corner` is the lower left corner for somebody looking at it, exactly on the face of the wall blocks behind.
- **Performance.** Pieces that stand still cost next to nothing until they are in view. Few textures per map are better than many: one draw call per texture, mode and visible neighbourhood.

Meshes, pictures and texts cannot be copied, and nothing can be locked onto a mesh. Real blocks and mobs can. So every place that has a mesh also needs plenty of real blocks around it to be.

## What the engine does with it
- **Light.** Every vertex takes smooth sky and block light, soft corner shadows and vanilla's directional shade from the world around it, renewed when blocks or light change. Long faces are cut every two blocks for it. A mesh face that lies like a
  block face is lit like one. With a shader pack meshes go through the pack's terrain programs; they receive shadows but cast none.
- **Solids** stop every body in the game levels (also in the lobby), bullets, all cameras, aim, copying and locking, sight for the time in view (client: the drawn quads, holes included; server: the boxes, 0.2 smaller) and fallen bodies (Ragdollified).
  Vanilla particles and entity shadows only know blocks. The waiting room check of the loader sees blocks only, so close that room with blocks.
- **Eyedropper**: the unlit texel of meshes (times letter colour for texts) and pictures. What is drawn in front wins; a picture wins over the wall it lies on.

## Pictures and hiders (module form, for map builders)
- A hider within reach (4.5 blocks) holds Shift on a canvas and lies in it, less than a pixel deep. The body has to fit inside `w` x `h`: the white figure needs 0.5 x 0.9, a full block 1 x 1, a cow from the side 1.6 x 1.6. Two hiders never overlap.
- Nothing of a hider reaches into the wall, one block of any solid wall is enough. Frames with collision may stand out up to 0.13 blocks from the picture plane, not more, or the picture cannot be aimed at.
- Leave 1.3 blocks of free air in front, or nobody can step out again.
- **Seekers keep one block away from every canvas by themselves**: to the front, to both sides, above, and down to the floor (up to 3 blocks). Keep doorways and stairs at least 2 blocks beside a picture, corridors with pictures at least 2.2 blocks wide on one side
  and 3.2 with pictures on both, and at least one full block of wall or floor to the next room, or the zone reaches into it.
- `ropes` add to that. They are solid for living seekers only. Start them on the floor and make them 4 high: a low one can be jumped onto. No seeker spawn, conversion spot or safe point inside.
- Vanilla `painting` entities can be copied in every size up to 8 x 8 blocks as a blank picture, and hang on any solid block wall (not on meshes). They get no rope.

## API
`Services.maps.canvases(level)`, `ropes(level)`, `solids(level, box)`, `solidHit(level, from, to[, shrink])` on both sides. Ropes are data: who may not pass is the business of the module that asks. `Canvas.texture()` is the full file location.
`ClientServices.decor.sample(...)` and `hides(...)`: lines against what is drawn. `client.SceneryLight`: light and shade for things that must look like blocks; `at(level, facing, point)` gives exactly what a full block face shows there and what canvases
are drawn with (one quad per block cell, polygon offset -1/-10 against the wall).
