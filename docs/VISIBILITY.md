# Time in seekers' view

§10 asks for the time in which any part of a disguise was really on a living seeker's screen. The seeker's client measures, the server checks and adds up.

## Why lines and not occlusion queries

The measurement traces sight lines on the CPU, from the camera of the frame just drawn (`CameraFrame`) to points on the posed disguise (`ClientServices.forms.posed`, the geometry that is also drawn, painted and hit).

| | GL occlusion query | Sight lines (used) |
|---|---|---|
| Depth buffer | Sodium and Iris bind their own framebuffers; a shader pack may keep depth elsewhere, at another size | not needed, same result with any renderer |
| Own surface | the disguise has already written its depth, so the proxy needs an offset, which leaks around thin cover | the tested face is known and skipped |
| Glass, water | depends on whether the pack writes depth for blended blocks | decided per block: blended lets sight through |
| Answer | one or more frames late, sometimes never | in the same frame |
| Tests | needs a GPU | analytic scenes, no game client |
| Weak side | exact to the pixel | sampled, see the error table |

A query pass as refinement was left out: it would bring back the dependence on the renderer and gain only slivers below about 1 % of the disguise.

## Measurement

Once per frame, at most 160 times a second, during HUNT and not in a pause, only with the gameplay camera of a living seeker. Editor, spectators, preparation and countdown never count.

1. Ball around the form against range (250 blocks) and the four sides of the view. Nothing else happens for hiders off the screen.
2. Faces turned to the camera and not entirely off the screen, weighted by projected size (85 %) and equally (15 %, so a tiny face gets its share).
3. Lines to points on opaque texels, stratified over these faces, with a new low-discrepancy set every frame: 8 to 32 per hidden hider (320 per frame for all together), 256 when a hider enters the view or was visible a frame ago.
   The first free line decides. Seen points are remembered and tried first, then their neighbourhood. A hider in plain view costs three lines.
4. A line is stopped by the disguise itself, by blocks, by other participants (the seeker's own body included when it is drawn) and by mobs.

Blocks: a block that fills its cell stops the line. Others use the quads of their own model with the holes of the texture on the 64-per-block paint grid, block entities included, and the model offset of flowers. Faces between joined
glass blocks are left out as the game does. Blocks in the translucent layer (stained glass, ice, slime, honey) and fluids let sight through. Translating new block states is limited to about 2 ms per frame; outline boxes stand in for that frame.

Points keep 3 mm distance from face edges (more beyond 8192 blocks from the origin, where float coordinates get coarse), so a shared edge between two blocks can never count as visible.

## Error

`SightTest table`, 400 random runs per line: the front of a full block, 6 to 14 blocks away, 60 frames per second, swaying camera, a wall that leaves exactly this share of the front in sight. Quiet search of 32 lines per frame before.

| Share in sight | First seen after: mean / 95 % / worst | Frames missed afterwards | Counted of 2.00 s: mean / worst |
|---|---|---|---|
| 50 % | 0 / 0 / 0 ms | 0 | 2.00 / 2.00 |
| 10 % | 1 / 17 / 17 ms | 0 | 2.00 / 1.98 |
| 5 % | 5 / 17 / 17 ms | 0 | 2.00 / 1.98 |
| 2 % | 9 / 33 / 50 ms | 0 | 1.99 / 1.95 |
| 1 % | 38 / 117 / 117 ms | 0 | 1.96 / 1.88 |
| 0.5 % | 142 / 367 / 417 ms | 0.07 % | 1.86 / 1.58 |
| 0.2 % (2 mm) | never | | 0 |

With more than ten hidden hiders on the screen at once each gets fewer lines, down to 20 with 16, and the search takes up to 1.6 times as long. The error is one-sided: hidden bodies are never counted (0 of about 48000 frames behind walls, enclosed, and
around corners, near the origin and at 20000 blocks). Time resolution is one frame, stored in 1/16 tick (3 ms). A picture counts until the next one replaces it.

## Reports

`paintedprophunt:view/report`, client to server only; the server sends nothing back. Every two ticks while somebody is in view, nothing otherwise. It holds match id, sequence number, a window of hunt time, and per hider start, end, whether still
visible, and one seen point with its camera position. About 50 bytes at one hider, 694 at 16. Times come from the hunt clock the server distributes, never from the wall clock.

The server accepts a report only from a connected living seeker in the running hunt, with a rising sequence number, at most 20 per second on average (burst 120), for a window of at most 2 s that ends no more than 1 s ahead of and 10 s behind the
server's clock and does not overlap an earlier window. So nobody can claim more time than has passed. Per hider it checks with its own positions:

- the seen point lies on or near the hider's body, the camera within 14 blocks of the seeker's eyes, both at most 256 blocks apart;
- the direction is within 82 degrees of where the seeker looks (field of view 110 on a 32:9 window has a half diagonal of 79);
- no block that fills its cell is between camera and point, or between camera and seeker.

Positions lag, so failed checks are tolerated for half a second after the last good one. An interval that never passed does not count at all. What remains possible for a modified client: claiming a view that a camera behind the seeker could have
had, for instance through a fence or with a wider angle.

## Accounting

`ViewLedger`, pure and exact. One interval per seeker and hider from the first exposure to the last frame; below 5 ticks it is dropped, otherwise it counts from its beginning; the union per hider is summed. Pauses do not exist on the hunt clock.
At an elimination or at the end a running interval is taken to last until that instant if the last report is at most 10 ticks old, otherwise to the end of that report. A seeker who leaves gets no extension.
The value is final from the elimination on and never exceeds the survival time. A disconnected hider's stand-in is still a visible disguise and goes on counting.

## Cost

`SightTest table` in the headless test, thread CPU time on the 2-core build machine, 16 hiders in a town of 900 mixed blocks and walls, 6000 frames after warm-up. Not included: `posed()` itself, and the lookup in a real client's chunks. Two seekers are two clients.

| Situation | Lines per frame | Mean / 95 % / 99 % |
|---|---|---|
| 16 cubes, all hidden | 320 | 0.07 / 0.10 / 0.13 ms |
| 16 forms of 96 faces, all hidden | 256 | 0.30 / 0.38 / 0.45 ms |
| 16 cubes, 8 visible | 274 | 0.22 / 0.29 / 0.34 ms |
| 16 forms of 96 faces, 5 visible | 179 | 0.41 / 0.60 / 0.70 ms |

If all 16 vanish in the same frame, up to 4096 lines are traced once. Server, `view/cost`: two seekers who both see all 16 hiders cost 0.02 ms per tick, worst tick 0.3 ms.

Fixtures: `tools/server.sh view/` (`example` is the case of §10.4 through real payloads, `lifecycle`, `invented`, `cost`). Table and cost: run `com.paintedprophunt.view.SightTest` with the argument `table`.

## Limits

- Not measured in a real client yet: agreement with the picture, `posed()` cost, shader packs.
- Mobs that stand in the way use their resting pose; babies, items, armour stands, item frames, fallen bodies and the held rifle do not hide anything. Darkness and fog do not either.
- Block entities whose look depends on their data (banner patterns, an open chest) use the default look. Moving pistons let sight through.
- Menus and chat over the picture do not interrupt the view.
- A strip narrower than 3 mm of a disguise is never found.

# What a client can know

Hiding is a matter of the picture. Every participant's client is sent each body's name, role, shape, lock and entity id, all paint strokes, and the arena's chunks, seekers in the waiting room included, because it draws them itself. The shipped
client shows none of it to seekers. A modified client, an X-ray resource pack or a mod that lists entities can. Vanilla's own channels are closed where the server controls them: steps, swings, dust, splashes, sneak and sprint flags of hiders
are not sent (`scenario/fairness`). Play with people you trust.
