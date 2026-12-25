# Lobby V2: the artist's desk

**Pitch.** You are as tall as an eraser and stand on a sunny artist's desk. In front of you an open sketchbook, large as a cinema screen, over it the name of the game in dripping paint.
Four places, four floating words: PRACTICE, START, TAUNT, GALLERY. The room behind is painted out of focus, the way a camera sees a desk from very near.

**Palette.** Honey wood (dominant), teal (support), coral red and mustard (accents), paper white for everything one reads.

## Composition: three sketches (`lobby/sketches.jpg`, A, B, C from top)
- **A, frontal**, spawn in the middle: strong book, but the gallery lies behind the arriving player and mat and bell are cut off.
- **B, diagonal**, spawn in the south-west corner, book turned by 43 degrees: mat, book, button, bell and the whole line of the gallery are in the first picture; the gallery makes the depth. **Chosen.**
- **C, horseshoe**, gallery along the east side: calm, but bell outside the picture and the gallery hidden behind its own first works.

## Plan (x east, z south, table top y = 12, feet y = 13)
| Place | Where | Walk from the spawn (4.3 blocks/s) |
|---|---|---|
| Spawn, 16 seats within 4.3 blocks | 6.8, 29.6, looks north-east | |
| Practice mat 18 x 15 | 2..19, 11..25 | 1 s |
| Sketchbook, red button 7.6 in front of it | foot 37, 13.5; button 31.8, 19.1 | 6 s |
| Bell on a sticky note | 44.4, 27 | 9 s |
| Gallery, 12 stands in two steps, page buttons at the end | 11..50, z 31..35; 52 and 54 | 1 to 11 s |
| Backstage behind the book: lamp foot, paper balls | north-east corner | nothing to do there, nice to find |

Behind the mat stand paint tin and mug, over bell and gallery hangs the lamp. Pencils lie along the edges; invisible walls stand outside them.

## Blocks and meshes
Real blocks: table top, mat with everything on it (furnace with a gap beside it, planks, bricks, bookshelves, stone, stairs, slabs, barrels, cake, pumpkin, concrete cubes, flowers, fence, lantern, three animals) and the gallery stands.
Meshes (`tools/assets/lobby_things.py`): sketchbook with curved leaves and spiral, button, bell, note, mug, steam, paint tin with brush and glossy run, lamp and its light, four pencils, tape, two paper balls, two cards,
two title lines, sunbeams, studio. They use their own small library (`lobby_mesh.py`) instead of the kit, because they need one painted texture wrapped round a whole body (glaze, drips, highlights, defocused walls);
the files pass the kit's `check()`.

- **Studio**: 210 large quads that ignore the world's light, 4 pixels per block, blurred on purpose. It replaces more than 100,000 blocks. Cut into a 7 x 5 net per side so distance fog lies on it correctly.
- **Pages**: the paper rises in a curve; `lobby/client/Page` lifts every letter and picture onto the same curve. `BoardsTest` measures the mesh against the formula, so both cannot drift apart. Paper ignores light: the lamp shines on it.
- **Aiming**: button, bell and pages are no blocks. `LobbyClient.aimed` tries the view line against their outlines; blocks in front of them still count.
- **Gallery**: a low step runs behind the front row; without it there were holes one could drop into and not leave.

## Numbers
| | before | now |
|---|---|---|
| Table top | 104 x 70 | 56 x 38 (29 %) |
| Blocks | 119,958 | 5,069 (2,167 of them the invisible edge) |
| Server time of the first opening, same busy machine | 1119 ms | 255 to 297 ms |
| Mesh quads placed | 0 | 10,382 in 22 meshes, about 3,500 moving |

## Rounds of criticism
1. Practice card and tape stood in the first view; labels near the spawn were too large. Moved, smaller.
2. Paper looked grey, START covered the settings. Paper glows, START in cream because red on red was lost.
3. TAUNT touched the settings page, GALLERY was hidden by the works. Bell moved east, label raised.
4. Pockets behind the stands and in the corners without a way out: found by `lobby.py check`, closed.
5. Fog across giant wall quads, room pulled in.
6. Lead's review: six settings in large letters instead of eleven, START over the button at head height with the lowest fifth of both pages kept free for it, TAUNT clear of the book, free stands carry a blank sheet and "Reserved for the next match", long map names in two lines.
7. Real clients: the light cone and the sunbeams wrote depth and hid setting values, plate corners and whole works behind them. Translucent scenery leaves no depth now. Map lines have at most 60 letters, the number of players is a note on the picture, faint pencil is opaque (Iris may draw letters before their paper), the button pops. `tour/lobby` counts the ink of every value and looks at every plate; replayed on the broken pictures, it finds nothing where the values belong.
8. V3, `tools/preview/fit.py`: lamp shade stood in the book, its foot in a pencil, its upper arm was two rods inside each other, a page button stood in a pencil, the title lines touched, light passed through everything. All moved or rebuilt; light now ends in the air. One block is one centimetre here: pencils were 1.8 thick, now 1.4. The mat lost the steps, the flower patch and the odds and ends on its wall.

Seen at player height, at half size (`half*.jpg`) and with sixteen people at the spawn (`crowd.jpg`): title, pages and all four words stay readable over the heads.

## Commands
`tools/assets/lobby.py` writes everything and runs the walk check; `lobby.py look DIR [view] --boards=DIR --crowd` renders; `tools/server.sh lobby/` is the fixture, `tour/lobby` the real-client tour with the same camera positions (GitHub, started by the lead).
The owner's wish for meshes in the lobby replaces "vanilla blocks only" of Master-Prompt §3 here.
