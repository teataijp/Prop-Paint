# Map programme V2: creative direction and process

Owner's words: five new maps, each at least three times the current one, custom meshes in tasteful places so it feels like another game, still the feeling of Minecraft, with a
significant use of ordinary Minecraft blocks that players can become. One map is an art museum whose pictures hiders sink into. The lobby: more compact, yet less crowded, with custom meshes and
floating text. "The art direction is fantastic": keep the illustrated, saturated, warm, slightly toy-like look with teal, mustard, red and paper white accents.

## Measured size
Test Arena play box: 38 x 36 blocks footprint (1368 m2). Every new map: play footprint at least 4200 m2 and at least three times the arena's reachable floor (tools/preview/reach.py), and for 6 to 16 players.
Bigger must not mean emptier: no walk of more than 6 seconds without a decision, a hiding family or a view.

## What makes it a prop hunt map
- **Block families.** Every room has 3 to 6 families of real, copyable blocks used in believable repetition (crates, books, barrels, pots, lanterns, cake, carpets, slabs, wool, glazed terracotta, chests, bells,
  flower pots, candles, buttons, heads ...) and spots where one more would not be noticed. Meshes are the stage, blocks are the cast: at least 85 % of what a player can touch is ordinary blocks.
- **Painting.** Many surfaces with strong readable patterns nearby to sample from; plain cubes that can become something else; coloured walls to blend with.
- **Seekers** are 2.7 high, 0.9 wide, first person, crawl at 0.9. Every route 3 high; prone sightlines; no hiding place that cannot be seen and shot from somewhere legal. No unreachable ledges.
- **Flow.** Loops, at least two exits per room, 3 to 5 landmarks seen from afar that orient everybody, a mix of long sightlines and dense pockets, vertical play in at least two places, crawlspaces.
- **Hiders** (0.5 scale) should discover shortcuts seekers cannot use, never safe rooms.
- **Release room** with character, real doors with a show at release, no view out before.

## Custom meshes
Hero pieces (3 to 6 per map, a few hundred to 3000 quads), supporting pieces (8 to 15 smaller, reused), one or two gently moving. Low poly with pixel textures at 16 texels per block, bevels and silhouettes a block
cannot make: curves, slants, thin parts. Texel size and palette match vanilla, so blocks and meshes sit side by side. They carry collision boxes when big. Never a mesh where a player would expect to copy a block.
Everything original: no brands, no known characters, no copies of artworks.

## Floating text
Few, large, intentional: 3D letters that belong to the place (shop signs, a fairground title, room names). Short words. Never in the way, never hinting at hiders.

## Light, time, mood
Each map has its own time of day, weather and palette (one dominant, one support, one accent). Hiding spots in bright and dim light, never pitch dark (light level 5 or more on every reachable floor).

## Process, in this order. Commit at each gate, write it down in docs/design/maps/<map>.md
1. **Concept**: one page: pitch, palette, landmarks, room list with purpose, block families per room, hero meshes, what is funny here.
2. **Plan**: floor plans per level drawn as pictures, routes, loops, sightlines, spawns, release. Check against the rules above, revise.
3. **Blockout** in simple blocks from a Python generator (tools/assets/map_<map>.py using tools/preview/build.py), validated by the loader, reach.py run for 0.45x0.9, 0.9x0.9 and 0.9x2.7 bodies. Walk it in renders at eye height.
4. **Set dressing** with real blocks: gradients, wear, detail at eye level, no big flat areas of one block, believable stories.
5. **Meshes** with the mesh kit (tools/mesh, branch v2/meshkit, merge it when it is there), then texts.
6. **Polish**: at least 12 eye-level renders, look at each with Read, criticise like an art director, iterate for several rounds. Then `preview.png` (640x360), validation in game (`tools/server.sh map/`), a fixture in your own
   `src/dev/java/com/paintedprophunt/dev/Map<Name>Tests.java` (loads, prepares, doors open, all spawns fine, size rule, mobs) and the reach report in your design document.
7. Report with the 6 best render paths.

Assets: `src/main/resources/data/paintedprophunt/paintedprophunt_maps/<map>/`, `src/main/resources/assets/paintedprophunt/scenery/<map>/`, `.../textures/scenery/<map>/`. Keep a map below 6 MB. Structures in pieces of at most 48 per side.
