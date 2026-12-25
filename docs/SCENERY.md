# Scenery: custom meshes, floating text, pictures, ropes

Contract between the scenery engine, the mesh tool kit and the map teams. The engine team keeps this file true.

## Mesh file: `assets/paintedprophunt/scenery/<map>/<name>.json`
```
{ "groups": [ { "texture": "paintedprophunt:scenery/<map>/<file>",   -> assets/paintedprophunt/textures/scenery/<map>/<file>.png
                "mode": "solid" | "cutout" | "translucent" | "glow", "smooth": false,
                "vertices": [x,y,z,u,v,nx,ny,nz, ...] } ],            -> quads, 4 vertices each, counter-clockwise from outside; a triangle repeats its last vertex
  "collision": [ [x0,y0,z0,x1,y1,z1], ... ] }                          -> boxes in the same space; [] = decoration without body
```
Units are blocks, origin at the foot point, looking south (+z) at yaw 0. u and v are 0..1. Textures are pixel art at 16 texels per block (32 only where a face is seen from
very near), so a mesh looks like it belongs in Minecraft. "glow" ignores world light. Budget: 200 to 3000 quads per mesh, 40,000 quads visible at once, 150,000 per map.

## `map.json` additions (also valid in `desk.json`)
```
"scenery":  [ { "mesh": "<map>/<name>", "pos": [x,y,z], "yaw": 0, "pitch": 0, "scale": 1, "motion": { "type": "spin" | "swing" | "bob" | "orbit", "axis": "y", "degrees_per_second": 20, "degrees": 15, "height": 0.2, "seconds": 4, "phase": 0 } } ]
"texts":    [ { "text": "...", "pos": [x,y,z], "yaw": 0, "size": 1.0, "style": "hand" | "bold" | "marker", "color": "#ffcc33", "outline": "#2b2440", "depth": 0.12, "billboard": false, "glow": false, "motion": {...}, "phases": ["lobby","prepare","hunt"] } ]
"canvases": [ { "id": "...", "corner": [x,y,z], "facing": "north", "w": 6, "h": 4, "texture": "<map>/<file>" } ]
"ropes":    [ { "from": [x,y,z], "to": [x,y,z] } ]                     -> real numbers, a box in map coordinates
```
Moving meshes with collision may only spin or orbit slowly and must not crush; prefer collision on static parts only.
Meshes, pictures and texts cannot be copied by hiders. Real blocks and mobs can. So every place that has a mesh also needs plenty of real blocks around it to be.

## API
`Services.maps.canvases(level)`, `ropes(level)`, `solids(level, box)` on both sides. The eyedropper sees texels of meshes and pictures. Bullets, cameras, editor camera and time in view respect `solids`.
