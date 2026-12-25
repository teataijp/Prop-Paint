# Maps V3: open rooms

The owner played version 2.0.0 and said: *"make them feel more open and less crowded. Make sure that every custom mesh is properly sized and is not overlapping with blocks. The art museum
map in particular should highlight the paintings and shouldn't have many other items placed around the rooms. Redesign everything so that they arent overcrowded like they are now."*
This is a **redesign, not a tidy-up**. Taking away a tenth of the props fails. Where this document and Maps-V2.md disagree, this one wins.

## What is wrong now
Ceilings are low, piers and shelves stand in the middle of rooms, loose single blocks lie every two or three steps, floors, walls and ceilings are all patterned at once, lamps hang at head
height, and small rooms follow small rooms. The eye finds no rest and no subject.

## How every room is designed
1. **One subject.** Write down one sentence per room: what do I look at first? Everything else in it is quieter, smaller or gone. No subject: merge the room with its neighbour.
2. **Empty middle.** The middle of a room is floor. Furniture stands along walls or in one or two deliberate islands with walkways of at least 4 blocks round them.
3. **Sets, not litter.** Props come in sets that make sense (six equal crates in a stack, a row of four chairs, one long shelf). No lone blocks scattered over a floor. Between two sets there
   are at least 5 blocks of empty floor.
4. **Fewer, larger rooms.** Knock small rooms together. Main rooms are at least 6 high, better 7 to 10; corridors at least 4 wide and 5 high. No free-standing pier in a room narrower than 16.
5. **Quiet surfaces.** Per room one calm floor material (a border or one rug is fine), one wall colour with a plain dado, a plain ceiling. Pattern belongs to the subject only.
6. **Long views.** From every main room you see into at least one other main room or outside.
7. **Lamps and garlands** hang at least 4.5 above the floor, few and in a regular row; light comes mainly from skylights, windows and hidden light blocks.
8. It stays a hiding game and stays Minecraft: at least 85 % ordinary blocks, and hiders find things to become in every room: the sets, and the wall and floor materials themselves. A set of
   eight equal blocks is a better hiding place than thirty different ones. A calm room with a few good places makes painting matter more. Every main room offers at least 3 honest places.

## Numbers (tools/preview/open.py, compared with 2.0.0)
| Measure | Rule |
|---|---|
| Loose props per 100 m² of floor | at most **half** of 2.0.0; museum galleries: at most a **fifth** |
| Open floor: share of standing floor with at least 2 blocks free on every side | at least **55 %** of the map, 70 % in main rooms |
| Mean ceiling height over standing floor indoors | at least 6 |
| Different block kinds per room | at most 14, floor, walls and ceiling included (museum galleries 9) |
| Custom meshes | fewer than 2.0.0 and each one earns its place; one hero per main room |
| Size | unchanged rules: play area and standing floor at least 3 x the test arena |

## Meshes (tools/preview/fit.py)
- **No overlap.** No part of a mesh lies inside a block, another mesh, or a wall; no face lies in the plane of a block face (z-fighting; keep 0.01 to 0.03 distance). Feet stand on the floor,
  hanging things reach their ceiling, wall things touch their wall. No list of exceptions to silence the tool; fix the thing. Moving pieces are tested over their whole path.
- **Right size.** Everything is measured against people and blocks: 1 block = 1 m. Chair seat 0.5, table 0.75 to 1, door 2 to 3, bench 0.5, stanchion 1, bust 0.8, car 1.6 high and 4 long.
  Grandma's House uses ONE scale factor for all giant things, written in its document; an egg, a cup and a chair must agree with each other. Neighbouring things must agree with each other.
  A mesh that stands beside blocks doing the same job (block chairs beside mesh chairs) is one too many.
- The collision fits what is seen.

## Process
Plan first: one page per map with a new floor plan, the room list with its one-sentence subjects, and what goes. Then build, then **look at every main room at eye level** from the door
(offline renderer), before and after next to each other. Ask of each picture: "would I call this room crowded?" If you hesitate, take away more. Then audit, nooks, open, fit, fixtures
(`map/<map>`, `match/<map>`), design views updated, new preview.png, updated document.
