# Do Not Touch (`paintedprophunt:museum`), version 3: a calm museum

The owner: *"should highlight the paintings and shouldn't have many other items placed around the rooms."* So: few large galleries under skylights, one colour per room, one plain floor, big pictures with air between them, nothing else.

## What goes
Upper floor with its two galleries, bridge and balconies; the partitions; natural history with skeleton, cave and cabinets; Small Masters corridor, shop, workshop as rooms of their own; all plinths, plants, busts, benches in rows, carpets, floor inlays,
chandeliers, picture lamps, beams, cornices, wall stripes, stuffed animals, trees in the hall, both hall stairs, hand, mobile, moose, globe, clock, easels, coat racks, magnifiers, parcels on the way, the flower stall.

## Plan (x east, z south, floor at 4)
```
   x 2           27 28 30                 57 58 60            85
z2  | MUSTARD       |   DEPOT               ||  NIGHT DOCK       |   = open door   || shutter, opens at release
    | city W wall   =                       ||        van        |
z15 |------------==-|==----  SEA  -------==-|------||||||--------|
z18 | TEAL          |  SCULPTURE COURT      |  WHITE             |
    | AUDIENCE <----=-----------------------=----> SNEEZE        |   the long axis, 84 blocks, a great picture at each end
z37 |------------==-|------=========--------|==------------------|
z40 | OXBLOOD       |  HALL, whale          |  CAFE, terrace on  |
    | MARKET <------=                       =       the roof     |
z57 |---------------|------=========--------|==---------stair----|
z60 |                 FORECOURT, fountain, lawns       stair     |
```
The second axis runs from the street through hall and court to THE SEA. Every gallery is 9 high with glass over its whole middle, court and hall are higher.
Loops: hall, oxblood, teal, court; teal, mustard, depot, court; hall, café, white, court; forecourt, terrace, café.

## Rooms, one sentence each
| Room | Size | What you look at first | What else is there |
|---|---|---|---|
| Hall | 28 x 18 x 17 + dome | the paper whale under the dome | a wall painting over the arch, ticket desk, two benches, lockers, a row of pots, two founders on the wall |
| Oxblood | 26 x 18 x 9 | Market Day, 14 x 7, across the west wall | Savannah, Balloons, Melon, a blank, one bench |
| Teal | 26 x 20 x 9 | The Audience, 12 x 6, looks back at you | Harbour, Storm, Cows, Mountain, Lady with cake, a blank, one bench |
| Mustard | 26 x 14 x 9 | City of Other People at the west end | Night Train, Birches, Jigsaw, Quilt |
| White | 26 x 20 x 9 | Somebody Sneezed, 14 x 7 | Argument, White Cat, Stairs, Sunset, a blank, one bench |
| Court | 28 x 20 x 13 | The Sea, 14 x 7, straight ahead | bronze head and four sculptures of equal blocks, all near the walls |
| Café and shop | 26 x 18 x 7 | the children's three pictures over an open floor | bar, three tables in a row, one wall of books |
| Depot | 28 x 14 x 7 | the picture half cleaned | one long tidy row of crates, barrels and wool, one wrapped statue |
| Terrace | 26 x 18 | the view and three parasols | four equal hedge cubes, a hedge |
| Forecourt | 86 x 10 | the portico | fountain, two lawns, benches in a row |

## Rules used for the pictures
Lower edge half a block above the floor, 3 to 4 blocks of bare wall between two, plain frames for strong pictures and gilt ones for the old. Doors in picture walls are portals that stand one block proud: nobody can look flat along a picture from a doorway.
Ropes 1.5 deep along every picture wall. Walls behind pictures are two solid blocks.

## As built
| Measure | 2.0.0 | now |
|---|---|---|
| Loose props per 100 m2 | 19.7 | about 3 |
| Meshes | 284 of 63 kinds | 154 of 50 kinds |
| Kinds of blocks per gallery | 33 to 39 | 7 or 8 |
| Standing floor | 5.4 x test arena | 4.5 x |
| Pictures | 39 | 32, three of them blank and each to be seen from the bench of its gallery, four of them repainted larger (Market, Sea, Sneeze 14 x 7; Audience 12 x 6) |
| Darkest floor | 5 | 9 |

`open.py`: 11 of 11 rooms keep their rules. `fit.py`: nothing overlaps, flickers or floats. `nooks.py`: every place can be hit, nobody gets stuck.
**Light.** Whole planes of unseen `light` blocks in every room, so brightness changes only from floor to ceiling.
**Where to be in a gallery.** The pictures themselves, with people, animals or patterns down to the lower edge. Teal: Audience, Harbour, Cows. Oxblood: Market, Savannah, Balloons. Mustard: City, Night Train, Jigsaw, Quilt, Birches. White: Sneeze, Stairs, Argument, White Cat. Besides them only the bench and the wall and floor blocks.
**No sign** beside The Sea, Sunset and Soup: the wall between portal and frame is too narrow.
**Order of the generators**: pictures (`museum_art.py`), meshes (`tools/mesh/museum.py`), map (`map_museum.py`), then `tools/tour_views.py`.
