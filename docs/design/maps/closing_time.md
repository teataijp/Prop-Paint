# Closing Time

`paintedprophunt:closing_time`, 6 to 16 players. Generator `tools/assets/map_closing_time.py`, meshes `tools/mesh/closing_time.py`. Version 3, redesigned from the ground up after `docs/design/Maps-V3-Open.md`.

## 1. Idea
Pumpernickel's, the grandest store in town, a few minutes after closing, in the last golden light. The doors are shut, the floors are swept, and everything stands exactly where it should. Nearly everything.
It is a *grand* store: pale floors, high white ceilings, one colour per department, a few long low displays one can look across, tall shelves only along the walls. In the middle, with nothing round it but air, a balloon giraffe two storeys tall.

**What went** compared with 2.0.0: the third floor with café, baths and screens; the galleries for books, lamps and luggage; kitchens, fish counter, back rooms of the flats, fitting cabins; all 16 pillars; every aisle but one low row;
all lamps on chains; all patterned floors; two of the four escalators; the carousel, clouds, aeroplane, balloons, parasols, screens, bags, hats, tags; most signs.

## 2. Rooms, one sentence each
Two floors only. Ground feet 5, seven blocks clear. First floor feet 14, eight blocks clear. Atrium twenty-two blocks clear under a glass roof. One pale floor for the whole store, smooth quartz (sandstone in the garden). White ceilings with a regular grid of flush lamps; unseen light blocks fill one whole plane per storey, so walls and ceilings are lit evenly.

| Room | What do I look at first? | Colour | Sets to hide in |
|---|---|---|---|
| ATRIUM, 26 x 26, both floors | Gerald the balloon giraffe, alone on a round teal floor, two escalators sweeping round him | cream, teal | four planters against the walls, a bench, the balustrade, the floor and band blocks |
| PERFUME, ground south, 38 x 15 | the perfume bottle clock, turning on the axis between the doors and Gerald | pink | the low counter with the bottle as its middle, one wall shelf, the show windows |
| CLOTH, ground north, 38 x 15 | the rainbow wall: bolts of wool from red to violet over the whole width | wood, rainbow | the wall, two piles of wool in the corners |
| FOOD HALL, ground west, 24 x 56 | the pyramid of melons at the crossing of the aisles | white, yellow | tall wall shelves, one low row, the bakery with its ovens, two checkouts |
| STOCK and loading bay, ground east, 20 x 56 | the high rack of crates; the lorry | brick, grey | crates, barrels, pallets, lorry |
| TOYS, first north, 38 x 15 | the patchwork rabbit, big as a house, at the head of the atrium axis | light blue | castle in one corner, tower of cubes in the other, twelve equal red boxes, a shelf of toys with two places sold out in each row |
| FASHION, first south, 38 x 15 | three wax people on a red runway | red, white | folded wool in the wall shelf, sixteen suitcases, two rows of chairs |
| GARDEN, first north east, 20 x 27 | the old tree under the glass roof | green | round bed, one long flower table, a hedge |
| LIVING, first south east, 20 x 28 | three show rooms like three stage sets: blue bedroom, yellow kitchen, green study | one colour per set | beds, ovens, bookshelves, chests of drawers, a row of chairs |
| CAR PARK, roof of the food hall, 24 x 56 | the neon name on the wall above the cars | asphalt, pink neon | hedges, red and white barrier blocks, crates |

Show windows: two, each with one scene: the lady with her one suitcase, and a pyramid of parcels.

## 3. Plan and routes
`closing_time/plan_ground.png`, `closing_time/plan_first.png`.
- **Release.** The shutter of the security office opens west: one looks across the whole atrium at Gerald. A second one opens into the stock room.
- **Up and down.** Two escalators in the atrium, starting east and west and landing north and south, so that nothing stands between the shutter and Gerald; block stairs from the food hall to the car park and from the stock room to the garden.
- **Loops.** Ring round the atrium on both floors; food hall and stock wing each open in two places into the middle; car park and the eastern rooms each have two doors to the gallery.
- **Views.** Every department opens on the atrium across its whole width, so each is seen from the gallery opposite.
- **Crawling.** One service tunnel below the ground floor from the stock room to the food hall; under the lorry and the show beds.
- **Pillars**: none.
- **Signs**: one per department, one style.

## 4. Result
`tools/assets/map_closing_time.py check` runs audit, nooks, open and fit on the written package: all rules pass, 15 of 15 rooms. Fixtures `map/closing` and `match/closing_time` pass.

| | now | 2.0.0 | rule |
|---|---|---|---|
| Loose props per 100 m2 | 1.4 | 20.9 | half of before |
| Open floor | 72 % | 13 % | 55 % (main rooms 70 to 93 %) |
| Mean ceiling indoors | 8.7 | 6.8 | 6 |
| Meshes placed, kinds | 18, 13 | 92, 32 | fewer |
| Mesh findings of fit.py | 0 | | 0 |
| Kinds of blocks per room | 5 to 14 | | 14 |
| Play area, standing floor | 4704 m2, 7916 (6.5 x arena) | 4704, 8739 | 3 x |
| Darkest floor | light 7, nearly all 8 or more | 5 | 5 |

The escalator carries its own landing (a plate with skirts and glass) up to the edge of the gallery, so mesh and blocks meet edge to edge and never overlap; its body is a ramp in steps of an eighth. Sizes: car 1.8 x 1.44 x 4.15, wax people 2.0 to 2.1, forklift 2.3 high, rabbit 7, Gerald 18.7.
Pictures in `closing_time/`: atrium, landing, release, perfume, cloth, food_hall, checkouts, toys, fashion, garden, living, car_park.
