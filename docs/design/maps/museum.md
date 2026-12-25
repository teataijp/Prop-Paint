# Do Not Touch (`paintedprophunt:museum`)

## 1. Concept
**Pitch.** Quarter to five on a sunny day at the municipal museum. The last visitors are gone, the café still smells of cake, and everything that is not nailed down is somebody.
A proper, slightly eccentric city museum: a dome with a paper whale, coloured picture galleries, a white cube upstairs where a single furnace is art, a sculpture court under glass, a skeleton that
smiles, a depot full of crates. Hiders sink into the pictures or stand on a plinth and hope to be taken seriously. Seekers are the night shift: they come out of the delivery dock and may not step past the ropes.

**Palette.** Dominant: warm stone and paper white (calcite, smooth quartz, birch, smooth sandstone). Support: one strong wall colour per gallery (teal, oxblood, mustard). Accent: brass and rope red.
**Hour.** 10500, clear. Low sun from the west through windows, dome and skylights, lamps for the corners.

**Landmarks.** 1 the dome with the whale (visible from hall, balcony, court, forecourt). 2 the glass roof of the court with the bridge across it. 3 the skeleton in natural history. 4 the topiary terrace. 5 the wall colours: whoever sees teal is in the west.

**The joke.** The museum takes everything seriously. A melon has a label. The blank canvas has the longest text. The jigsaw misses a piece, which is a perfect hiding place, and everybody knows it.

### Rooms
| Room | Place | For | Block families |
|---|---|---|---|
| Entrance hall | ground, centre south | orientation, twin stairs, long axis to the court | plant pots, benches (stairs), lanterns, carpets, ticket desk of quartz and barrels |
| Teal gallery | ground west | portraits, crowds, landscapes | benches, potted ferns, busts (heads) on quartz, chandeliers of candles |
| Oxblood gallery | ground north-west | market picture, still lifes | melons, pumpkins, pots, cake, barrels as exhibits below the pictures |
| Small Masters and cloakroom | ground south-west | children's pictures, coats | wool, coloured concrete, chests, barrels, lecterns, banners |
| Shop | ground south-west | densest room | bookshelves, decorated pots, glazed terracotta, wool, candles, lanterns, flower pots |
| Sculpture court | ground centre | long sightlines, plinths | quartz pillars, copper, armour of blocks, azaleas, leaves, stone, amethyst |
| Natural history | ground east, double height | skeleton, diorama, second stair | bone blocks, skulls, coral, moss, ores, mushrooms, turtle eggs |
| Café and garden front | ground south-east | tables, prone sightlines | stairs as chairs, slabs, cake, candles, barrels, smokers, pots |
| Restoration workshop | ground north | paint blocks, work tables | concrete, concrete powder, looms, cauldrons, scaffolding, buckets of colour |
| Depot | ground north | crates in aisles, crawlspaces | planks, barrels, chests, bales, wool, wrapped statues, pots |
| Delivery dock | ground north-east | release room, two shutters | crates, barrels |
| Mustard salon | upper south-west | patterns, jigsaw, city | benches, glazed terracotta, carpets, potted flowers |
| Modern wing | upper west | contemporary block art on plinths | furnace, melon, TNT-free single blocks, white concrete, quartz |
| Bridge, balconies | upper centre | views down, the loop | lanterns, pots, iron bars |
| Roof terrace | upper south-east | topiary, sun | leaves, azaleas, flower pots, barrels, benches, bee nests |
| Forecourt | south, outside | three doors, steps, fountain | leaves, flowers, lanterns, barrels |

**Hero meshes.** Paper whale under the dome (bobs), skeleton of a long-necked beast that never existed, bronze head with a missing ear in the court, giant mobile in the modern wing (spins), delivery van in the dock.
**Supporting.** Picture frames (gilded, oak, black, thin white, by size), rope stanchions and ropes, bench, column capital, chandelier, globe, ticket kiosk sign, easel, umbrella, picture lamp, crate label, moose head without moose.

### Pictures
All compositions are invented for this map. Every picture carries things of the size of a half-size hider (8 x 16 texels) or of a block (16 x 16 texels).

## 2. Plan
Interior grid, walls two blocks thick. Ground feet level 4, upper 13. x runs east, z south.
```
        x 2      27  30   43 46       63 66      85
 z 2    | OXBLOOD  | WORKSHOP | DEPOT    | DOCK     |      upper: roof (closed)
 z 15   |----  ----|--  ------|-----  ---|---====---|
 z 18   | TEAL     |  SCULPTURE COURT    | NATURAL  |      upper: MODERN | bridge over the court | history balcony
        |          =                     = HISTORY  |
 z 37   |--  ------|------  door  -------|-------  -|
 z 40   | SMALL M. =  ENTRANCE HALL      = CAFE     |      upper: MUSTARD | balcony round the hall | ROOF TERRACE
        | SHOP     |  dome, twin stairs  |          |
 z 57   |---  -----|------  door  -------|----  ----|
 z 60   |            FORECOURT                      |
```
Ground loop west: hall, small masters, teal, oxblood, workshop, court. Ground loop east: hall, café, natural history, court. South loop: shop, forecourt, café. Upper loop: balcony, mustard, modern, bridge, history balcony, terrace, balcony.
Ways up: twin stairs in the hall, history stair, outer stair from the forecourt to the terrace. Release: the south shutter opens into natural history, the west shutter into the depot, both at once.
Ropes run the whole length of every picture wall, 1.5 blocks deep, and end at corners or at pilasters which stand one block proud, so nobody can look along a picture from a doorway.

## 3. As built
Generators: `tools/assets/museum_art.py` (pictures), `tools/mesh/museum.py` (meshes, reads the frame list of the map), `tools/assets/map_museum.py` (map; `check` = numbers, sight and wall checks per picture, `look DIR` = renders).
Order after a change of pictures or frames: art, mesh, map.

| Measure | Value |
|---|---|
| Play area | 86 x 69 blocks, 5934 m2 |
| Reach (`audit.py`) | standing seekers 6622 (5.4 x test arena; 5879 or 4.8 x without the floor behind ropes), crawling 6823, hiders 6819 |
| Props | 3003 blocks of 207 kinds, 68 kinds with 8 or more; 96 % of the reachable surface is ordinary blocks |
| Scenery | 284 meshes of 63 kinds, 39,114 quads in the whole map, about 6,100 in view at most |
| Pictures | 39, four of them blank; 38 carry a title sign, "Untitled" in the teal gallery has none |
| Ropes | 25 strips, 1.5 deep, up to the ceiling so nobody climbs along the top. Nearest seeker eye 1.45 in front of a picture plane, flattest look about 3 degrees and only from far away |
| Light | darkest reachable floor 5; unseen `light` blocks under the ceilings and before every picture |
| Fixture | `map/museum`: loads, spawns, two solid blocks behind and clear air before every picture, rope in front, both shutters |

**Every wing by colour.** Teal: warped wood and dark prismarine. Oxblood: mangrove and red nether brick. Mustard: yellow terracotta and bamboo. Small Masters: wool sky. Shop: cherry. Depot: brick over a teal and yellow band. A polished border with corner dots repeats the colour in the floor, thresholds announce the next wing.
**Known and accepted.** The history balcony has one narrow passage at its north end. The forecourt is the emptiest place.
