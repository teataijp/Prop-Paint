# Testing Painted Prop Hunt

Three layers, cheapest first. "Local" is the development machine with `/home/claude/mcdev`; it cannot run a game client.

| Layer | Command | Proves |
|---|---|---|
| Pure logic | `tools/build.sh && tools/unit.sh` (CI: `./gradlew build`) | maths, clocks and state machines without Minecraft |
| Server with bots | `tools/server.sh <prefix>[,<prefix>] [seconds]` | real dedicated server, real join path, real payload handlers |
| Real clients | GitHub workflow `client` | rendering, input, HUD, two or three remote clients, integrated server |

A fixture ends as `PASS`, `FAIL` or `SKIP`. SKIP means something it needs is still an inert default, or that some steps of a tour could not
run; it is never a pass, but it does not turn a job red. Read `SUMMARY.txt`, not only the colour. Bots prove nothing about rendering or latency.

## Server fixtures

`tools/server.sh all 1500` runs everything except fixtures registered with `addManual` (tours, `perf/`, `restart/`). Log: `run/out.log`.
A second boot of the same world: `tools/server.sh restart/a 200`, then `KEEP=1 tools/server.sh restart/b 200`.

`harness/places` tests the helpers with which tours find their places. `perf/two-matches` measures two whole matches in a row and the heap after each. `perf/painting-16` lets 16 bots join, measures idle and painting ticks, and prints `PERF` lines for `docs/PERFORMANCE.md`: tick time of all
modules without the bots' own cost, time spent handling the payloads, allocation per tick, heap after GC, and network bytes encoded with the
real codec (plain, and compressed above 256 bytes like a vanilla server). Painting needs the paint module's payloads: its `PaintTests.register()` sets
`PerfTests.painter`. Without it the fixture reports idle cost and ends as SKIP. Measure on an otherwise idle machine, or on GitHub with `server:perf`.

## Real clients on GitHub

`.github/workflows/client.yml` starts a dedicated server and real clients on software OpenGL (Mesa llvmpipe, Xvfb 2560x1440, window 1280x720). The world is our
preset `paintedprophunt:painted_prop_hunt` as soon as the jar contains it, otherwise a flat world where an operator uses `/paint lobby`.
"Actor" plays, "Camera" is the second player and films. Every tour is its own job and replaces its own results branch.

| Tour | Source | Branch | Content |
|---|---|---|---|
| `tour/smoke` | `TourSmoke` | `ci-smoke` | joining, desk; self-check of the remote control (projection, keys, mouse, widgets, window, GUI scale) |
| `tour/core` | `TourCore` | `ci-core` | milestone 2: copy a furnace, paint the front, live on the second client, white back, flush lock, shot stopped by a wall, hit, body stays, results, gallery |
| `tour/forms` | `TourForms` | `ci-forms` | twelve kinds of blocks, cow and villager: copied by click, locked beside the original, photographed as a pair |
| `tour/editor` | `TourEditor` | `ci-editor` | every tool, shortcuts, orbit, model rotation, scales 1 to 4 up to 2560x1440 and small windows, limbs, seeker in the waiting room, a hit in the middle of a stroke |
| `tour/hud` | `TourHud` | `ci-hud` | host panel, map browser, both roles, minimal HUD, waiting room, countdown, pause, taunt warning, results; records what Camera hears (`Camera.ogg`) |
| `tour/seeker` | `TourSeeker` | `ci-seeker` | zoom, camera at a wall, rifle from outside, firing cycle in slow motion, prone, blocked standing, stairs |
| `tour/spectate` | `TourSpectate` | `ci-spectate` | three clients: follow, both directions, orbit, free, infection |
| `tour/solo` | `TourSolo` | `ci-solo` | one client creates a singleplayer world: integrated server, refused start, `/paint test` |
| `tour/play` | `TourPlay` | `ci-play` | lock preview, stacking from the floor, support leaves, standing on a disguised stair, seeker outline at cover, time in view |
| `tour/canvas` | `TourCanvas` | `ci-canvas` | a hider in a picture: white, painted with its texels, difference pictures, from the side, sliding, turning, stepping out; hanging as a painting; ropes |
| `tour/museum-play` | `TourMuseumPlay` | `ci-museum-play` | the museum with three clients: a hider walks to `market` and `audience`, sinks, paints, matches as figure and as block, a blank canvas; the rope before every picture; looks from the rope line; stepping out in the hunt; shot in the picture |
| `tour/reconnect` | `TourReconnect` | `ci-reconnect` | client processes are killed and started again: late joiner, back alive, shot while away, only seeker leaves, host leaves |
| `tour/lobby` | `TourLobby` | `ci-lobby` | the desk at eye level and at half size, empty and full gallery, paging, button, pages and bell clicked through the crosshair, every installed map on the left page, frame time |
| `tour/scenery` | `TourScenery` | `ci-scenery` | custom meshes, letters and pictures of a folder map: light beside real blocks, motion, bodies, bullets, eyedropper, resource reload, cost of 100,000 quads |

`+sodium` after a tour (`tour/core+sodium`, branch `ci-core-sodium`) installs Sodium 0.8.15 and Iris 1.8.14 on the clients, fetched by SHA-512
(`tools/test-mods.lock`). They are never bundled or committed. No shader pack is loaded.
`+shaders` (`tour/forms+shaders`, branch `ci-forms-shaders`) also turns on the pack in `tools/test-shaders.lock`, fetched the same way. Tone mapping changes
every colour, so only the comparison with real snow is measured there; the rest is for the eyes.

A tour starts and kills processes through server log lines `[PPCTL] prepare|kill|expect LABEL`, which `tools/client_run.sh` obeys. `Actor2` is the second process
of player `Actor`; it waits at the title screen until the tour lets it in. A client that dies without `expect` ends the run as a failure.

Start tours from any branch:

    echo "tour/core,tour/forms,tour/core+sodium $(date +%s)" > .github/client-run      # name only what you need
    git add .github/client-run && git commit -m "Client tours" && git push origin <branch>
    gh workflow run client -R teataijp/Prop-Paint --ref <branch> -f tour=tour/core      # or without a commit
    gh run watch -R teataijp/Prop-Paint <run id>
    tools/fetch_ci.sh core forms core-sodium       # out-ci/<name>/SUMMARY.txt, Actor/*.jpg, Camera/*.jpg, logs

Server fixtures run there too: `server:perf`, `server:all` or `server:restart` (both boots) instead of a tour list, one per run.
Two branches share the results branches, the last run wins; the commit is in the first line of `SUMMARY.txt`.

A failed step does not stop its tour. `client/ClientRunner.java` executes the operations: keys, buttons, cursor and wheel go through Minecraft's
own GLFW handlers. `stroke` finds a paintable face on screen through `ClientServices.forms.posed` and drags over it; the check is always
the server's pixels (`PaintSum`), then that the other client holds the same.

**Controls of self-drawn screens.** Tours click by name. Vanilla widgets are found by their message. A screen that draws its own controls adds

    public Map<String, int[]> controls()   // name -> {x, y, width, height} in GUI pixels, only what is visible now

Names in the editor (`EditorLayout`): tools `pencil`, `eraser`, `eyedropper`, `fill`; brush `larger`, `size` (drag or wheel), `smaller`; `undo`, `redo`, `help`; palette `fold` and 256 swatches as `#rrggbb`
(absent while folded); `recent 1` to `recent 16`, as many as fit; turning the model `turn_left`, `turn_right`, `turn_up`, `turn_down`, `turn` (a pad to drag) and, only while turned or panned, `reset`.
With copying allowed: `select`, `copy`, `paste`, `flip_h`, `flip_v`, `rotate`. With painting teammates allowed: `partners` opens the list with `ask NAME`, `accept NAME`, `decline NAME`, `paint NAME`, `stop NAME`; `own` goes
back to the own disguise. Nothing is listed while Space is held. `tools/editor_preview.sh` draws the editor offline in many sizes with the shipped code. On the host panel anything
containing `map` opens the browser; results have `continue`. `LAYOUT` lines report controls outside the window or on top of each other.

Limits: about 25 frames a second in an empty world and far fewer in a full one, so pictures at an exact tick can miss it; `pace` slows both sides
down. `PERF` lines of clients compare runs, they are not player frame rates. Sound is recorded, not judged. Taste needs eyes: look at the pictures.

## Builds

`.github/workflows/build.yml` compiles with Gradle on every branch, runs the pure tests, checks that the jar has no developer classes, no
third-party classes and no bundled jars, and on `main` only puts the jar on branch `builds`.
`tools/fetch_deps.sh` fills `libs/` from `tools/deps.lock`, looked up on Modrinth by content hash, or from the official CurseForge links
(override with the repository variables `URL_RAGDOLLIFIED`, `URL_ZARITH`), and verifies every file. If neither serves a file, a signature-only stub
takes its place (a warning in the job): it compiles and boots but has no physics, so ragdoll pictures from such a run are not evidence.
Locally: `MODS_DIR=/home/claude/mcdev/mods tools/fetch_deps.sh`.

## Acceptance checklist

Real clients: client run 51734598668, commit 6596527, 2026-12-25, all twelve jobs without a failed or skipped step. Server fixtures: commit 79d7f90, all pass (`mappreset/` needs
`LEVEL='paintedprophunt\:painted_prop_hunt' tools/server.sh mappreset 200`). "Fixtures only" means bots proved the rule on a real server and nobody has
watched it with real clients yet. Tour steps are written `tour:step`.

| ID | Item | Real clients | Server fixtures, pure tests | Status |
|---|---|---|---|---|
| 01 | Integrated and dedicated start | smoke:joined, solo:world, both flavours | `smoke/`, build job | pass |
| 02 | One player refused, test mode | solo:normal-start-refused, test-mode, phases | `scenario/solo`, `game/test-mode` | pass |
| 03 | Preparation 180, 600, 601 | none | `game/rules` | pass, fixtures only |
| 04 | Invalid map, external package | hud:map-browser, countdown | `map/external`, `scenario/maps`, `map/doors` | pass; invalid and external packages by fixtures only |
| 05 | Placed or dropped lantern, item display, cow, player | solo:hider, dropped-lantern-ignored, forms:form-lantern-hanging, form-cow | `form/copy-eligibility` | pass |
| 06 | Four furnace faces separately, live | core:paint-front, white-back, editor:fill-one-face, rotate-model-underside | `paint/live` | pass |
| 07 | Stairs, slabs, fence, trapdoor, pot, limbs | forms:form-*, editor:limbs-independent | `form/copy-whole-objects`, FaceGeoTest | pass |
| 08 | Switching forms, undo, redo | editor:undo-redo, limbs-independent | `paint/forms-reset`, PaintCoreTest | pass |
| 09 | Colour picking, copy/paste, collaboration | editor:sample-light-and-shadow, eyedropper, copy-paste, collaboration, extras-hidden | `paint/refusals`, `paint/collaboration` | pass |
| 10 | Lock timing and rotation | core:lock-flush | `form/lock-timing-and-turns` | pass |
| 11 | Button, stair, stacking | forms:form-button-wall, play:stack, support-leaves, stand-on-disguised-stair | `form/lock-attachments`, `form/stack-and-stairs`, `scenario/stacking` | pass |
| 12 | Larger form below a ceiling, blocked turn | none | `form/fit` | pass, fixtures only |
| 13 | Hits on button and flower | none | `form/precise-hits`, `seeker/cover` | pass, fixtures only |
| 14 | Zoom, corner shot, crawling | seeker:zoom, prone, right-click-nothing, core:shot-blocked-by-wall | `seeker/corner`, `seeker/at-the-wall`, `seeker/prone`, RigTest | pass; corner shot and wall also seen in pictures |
| 15 | Fire cycle, limited ammunition | seeker:two-second-cycle, firing-cycle | `seeker/cycle`, `seeker/ammo`, `game/shots` | pass; limited ammunition by fixtures only |
| 16 | Manual and forced taunts | hud:taunt-warning, manual-taunt, `Camera.ogg` | `taunt/schedule`, `taunt/clips` | pass |
| 17 | Shot in the middle of a stroke | editor:shot-mid-stroke, core:hit, body-stays | `paint/freeze`, `remains/bodies`, `scenario/furnace` | pass |
| 18 | Elimination modes | spectate:cycle, free, infection | `game/modes`, `scenario/infection` | pass |
| 19 | Reconnect alive and after being shot | reconnect:* | `game/reconnect`, `scenario/away`, `form/stand-in` | pass |
| 20 | Only seeker disconnects | reconnect:* | `game/sole-seeker` | pass |
| 21 | Host leaves, late joiner | reconnect:host-leaves and the late joiner | `game/host`, `paint/sync` | pass |
| 22 | Time in view | play:time-in-view (a look of 3.0 s counted within 0.1 s) | `view/example`, `view/invented`, SightTest | pass |
| 23 | Results, Continue, 30 seconds, gallery | core:results, gallery, hud:results, results-timeout | `game/two-matches`, `lobby/exhibit`, `lobby/match` | pass |
| 24 | Two matches, pause, reload | hud:pause, spectate (three matches in a row) | `game/two-matches`, `scenario/phases`, `game/restart` | pass; reload by fixtures only |
| 25 | HUD, waiting room, gallery at GUI scales | hud:*, editor:layout | UiLayoutTest, UiScreensTest | pass |

Not tested anywhere: a hardware graphics card, more than one shader pack, Essential, the internet between players, more than three real clients.
Known and cosmetic: hairlines between the blocks of the garage door while it moves.
