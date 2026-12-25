# Grandma's House · `paintedprophunt:grandmas_house`

## 1. Concept
**Pitch.** You are as tall as a teacup. It is a wet autumn evening, the fire is lit, the cat is asleep, and Grandma has knitted a cosy for everything that stood still. Then the grandfather clock strikes and opens:
that is where the seekers have been waiting.

**Scale.** One block is 20 cm of Grandma's world, so furniture is five times normal: seats 3 high, tables 5, doors 10, ceilings 14, the hall open to the ridge. Ordinary blocks stay their own size and play the small
things of the house: a barrel is a thread spool, a cake is a cake, a lantern a night light, a hay bale a loaf of bread. A doll's house at true Minecraft scale in the attic makes the joke explicit.

**Palette.** Dominant honey wood and cream; support deep teal; accent raspberry red, with mustard lamp light. Every room has its own wallpaper, so a screenshot always tells where it was taken.
Time 13200, rain. Outside it is blue and wet, inside every light is warm.

**Landmarks.** The clock (25 high, pendulum swinging, seen from hall, gallery and both doors) · the chimney breast · the red sofa with the granny-square blanket · the striped scarf that climbs from the sewing room
through the ceiling · the patchwork bed. Wallpaper colour and floor tell the rest.

| Room | Purpose | Wallpaper, floor | Block families to be | Up and around |
|---|---|---|---|---|
| Living room 39 x 32 | Heart, long views, soft cover | teal stripes, oak boards, round braided rug | bookshelves, wool cubes, granny squares, cakes and pots on the coffee table, toy bricks, candles on the mantel | ottoman, sofa seat, arm, back, shelf stair to the top of the bookcase, curtain rail |
| Hall 20 x 32, open to the roof | Hub, release, stairs | mustard stripes, dark parquet, runner | boots, parcels, umbrellas, post, flower pots | stairs to the gallery, cupboard under the stairs |
| Kitchen 26 x 24 | Terraces and small things | cream, red and white tiles | pots, cakes, melons, pumpkins, barrels, cauldrons, terracotta tiles | drawers as steps, counter, spice rack, fridge shelves |
| Pantry 10 x 20 | Dense pocket | whitewash, stone | jars of stained glass, barrels, hay, sacks, cheese | crates to the second shelf |
| Dining room 20 x 24 | Symmetry, view under the table | raspberry stripes, spruce parquet | plates, candles, cakes, decorated pots, chairs of stairs and slabs | chair, table, sideboard |
| Sewing room 26 x 20 | Colour and pattern | pink stripes, birch | wool in 16 colours, barrels as spools, looms, glazed terracotta swatches, buttons, carpets | the scarf to the attic, table, fabric rolls |
| Bathroom 26 x 12 | Bright, few but clear hides | blue and white tiles | quartz, white wool towels, candles, sea pickles, cauldron, pots | stool, tub rim, laundry chute from the attic |
| Bedroom 26 x 21 | Landscape of a quilt | lavender stripes, blue rug | patchwork wool, candles, chests, shoeboxes, glazed boxes | quilt hanging to the floor, bedside table, wardrobe, hatch |
| Attic 49 x 30 in an L | Dim, high, long rafters | raw spruce | trunks, barrels, crates, hay, white dust sheets, true-scale doll's house | hatches, gallery over the hall, eaves crawlspace |
| Behind the skirting | Shortcut for small ones | brick and lath | cheese, match boxes, a bed | holes to kitchen, living room, dining room, pantry |

**Hero meshes.** Sleeping cat (breathes), clock pendulum and dial, rocking chair (rocks), teapot, gramophone, rubber duck (bobs), toy train that circles its village. **Supporting.** Lampshade, yarn ball, buttons,
spool, teacup, knitting needles, bunny slipper, chandelier, scissors, spectacles, kettle, curtain swag.

**What is funny.** Everything is knitted, labelled and dusted. The teapot, the toilet roll and the cat bed wear cosies; there is a tin for GOOD BUTTONS and one for BAD BUTTONS; jars say SUGAR and NOT SUGAR; attic boxes say
STRING, TOO SHORT TO USE. The mouse behind the skirting has its own knitted rug and a label: TENANT. White, still unpainted hiders fit perfectly among the attic's dust sheets, and seekers know it.

## 2. Plan
![ground floor](grandmas_house_ground.png) ![attic](grandmas_house_attic.png)

- **Release.** Seekers wait inside the clock's plinth (7 x 11, fully opaque). At release the front opens to the hall and the back through the wall into the living room, a bell strikes and the hours on the dial light up. From the hall
  every room is one doorway away.
- **Loops.** West: hall, living room, kitchen, pantry, dining room, hall. East: hall, bedroom, bathroom, sewing room, dining room, hall. Both touch in the hall, so nobody is ever cut off. Vertical: stairs, attic, laundry chute (down only)
  or scarf (both ways), sewing room.
- **Sightlines.** Front door to dining window (55 blocks), living room arch to the hearth, attic ridge, gallery down to the front door. Every one is broken at eye height by a table, the sofa back or the banister, and opens again when prone.
- **Small bodies.** Kitchen, mouse flat, dining room in one straight line; under sofa, bed, tables, eaves. A flap (open trapdoor) in the tunnels stops seekers; the flat itself can be looked into through a grille and crawled into through a loose
  skirting board. The checks prove that no spot is invisible to seekers.
- **Spawns.** 18 for hiders across the rooms, 8 for seekers, 5 for conversions in the middle of rooms.

## 3. Built
- **Generator.** `tools/assets/map_grandma.py` (shell, package), `grandma_rooms.py` (furniture and stories), `grandma_props.py` (where meshes and letters go), `tools/mesh/grandma.py` (44 meshes), `grandma_check.py` (light placement), `grandma_plan.py` (plans).
  Rebuild: `tools/mesh/grandma.py`, then `map_grandma.py`. `map_grandma.py look DIR [view]` renders named views of the written package.
- **Release view.** The sofa faces north, so the back door of the clock looks across the whole living room to the hearth.
- **Light.** Main rooms 8 to 15, attic and skirting board from 5. Lamps are meshes; invisible light blocks carry their light. They keep off surfaces where there is room, because the lock code counts them as occupied cells.
- **True size.** Every room has something everybody knows beside the giants: furnace, crafting table, chest, bed, door, table with chairs.
- **Moving.** Cat breathes, pendulum and rocking chair swing, duck bobs, train circles. None of them has a moving body.

## 4. Audit (tools/preview/audit.py, all rules pass)
```
== paintedprophunt:grandmas_house  93x34x61
PASS footprint     5673 m2 (rule: 4200)
PASS floor         5522 m2 for standing seekers, 4.5 x the test arena (rule: 3); crawling 6649, hiders 6523
PASS spawns        all connected with open doors
PASS hiders only   9 spots no seeker comes near: 2 @ 31.5,11,14.5; 2 @ 101.5,11,52.5; 2 @ 68.5,11,14.5; 2 @ 41.5,11,59.5; 1 @ 38.5,8,34.5
INFO crawlspaces   714 spots only on hands and knees: 112 @ 32.5,8.1,59.5; 104 @ 79.5,24,25.5; 78 @ 92.5,28,46.5; 56 @ 89.5,24,58.5; 51 @ 46.5,8,35.5; 50 @ 15.5,13.5,32.5 ...
PASS light         darkest floor 5, spots per level 0-4:0 5-7:14 8-11:1629 12-15:4880
PASS dead ends     no part of 20 spots or more hangs on a single passage
PASS empty walk    longest 1.9 s without props around (rule: 6) around 32.5,11,59.5; empty floor 6%
PASS families      3466 props of 181 kinds, 75 kinds with 8 or more; most: red_carpet 301, white_carpet 234, yellow_carpet 170, cyan_carpet 123, stripped_oak_log 123, dark_oak_stairs 117, white_wool 113, orange_carpet 96
     props / families per 16 x 16 area (north on top, x from 11, z from 11), . = no floor
        153/17  132/18  155/17  245/10  105/8   117/14
         68/10   53/7   123/15  245/19  244/21  139/15
        180/12  217/10   92/8   250/12  198/23  161/19
         67/8    96/9   125/7   123/11  123/12   55/9 
PASS in sight      every hider spot is seen from somewhere legal; 9 spots from fewer than 6 places
PASS quads         22942 in 93 meshes of 44 kinds (rule: 150000), up to 7648 in view at 63.5,8.1,57.5 (rule: 40000)
PASS blocks        95% of the surface in reach is ordinary blocks (rule: 85)
PASS files         0.4 MB (rule: 6)
all rules pass
```
Server fixture `map/grandma` (MapGrandmaTests): loads, prepares, everybody fits, both doors open, the twelve hours light up.

Renders: `docs/design/maps/grandmas_house/`.
