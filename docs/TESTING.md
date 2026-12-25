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

`harness/places` tests the helpers with which tours find their places. `perf/painting-16` lets 16 bots join, measures idle and painting ticks, and prints `PERF` lines for `docs/PERFORMANCE.md`: tick time of all
modules without the bots' own cost, time spent handling the payloads, allocation per tick, heap after GC, and network bytes encoded with the
real codec (plain, and compressed above 256 bytes like a vanilla server). Painting needs the paint module's payloads: its `PaintTests.register()` sets
`PerfTests.painter`. Without it the fixture reports idle cost and ends as SKIP. Measure on an otherwise idle machine, or on GitHub with `server:perf`.

## Real clients on GitHub

`.github/workflows/client.yml` starts a dedicated server and real clients on software OpenGL (Mesa llvmpipe, Xvfb, 1280x720). The world is our
preset `paintedprophunt:painted_prop_hunt` as soon as the jar contains it, otherwise a flat world where an operator uses `/paint lobby`.
"Actor" plays, "Camera" is the second player and films. Every tour is its own job and replaces its own results branch.

| Tour | Source | Branch | Content |
|---|---|---|---|
| `tour/smoke` | `TourSmoke` | `ci-smoke` | joining, desk; self-check of the remote control (projection, keys, mouse, widgets, window, GUI scale) |
| `tour/core` | `TourCore` | `ci-core` | milestone 2: copy a furnace, paint the front, live on the second client, white back, flush lock, shot stopped by a wall, hit, body stays, results, gallery |
| `tour/forms` | `TourForms` | `ci-forms` | twelve kinds of blocks, cow and villager: copied by click, locked beside the original, photographed as a pair |
| `tour/editor` | `TourEditor` | `ci-editor` | every tool, shortcuts, orbit, model rotation, scales 1 to 4 and small windows, limbs, seeker in the waiting room, a hit in the middle of a stroke |
| `tour/hud` | `TourHud` | `ci-hud` | host panel, map browser, both roles, minimal HUD, waiting room, countdown, pause, taunt warning, results; records what Camera hears (`Camera.ogg`) |
| `tour/seeker` | `TourSeeker` | `ci-seeker` | zoom, camera at a wall, rifle from outside, firing cycle in slow motion, prone, blocked standing, stairs |
| `tour/spectate` | `TourSpectate` | `ci-spectate` | three clients: follow, both directions, orbit, free, infection |
| `tour/solo` | `TourSolo` | `ci-solo` | one client creates a singleplayer world: integrated server, refused start, `/paint test` |

`+sodium` after a tour (`tour/core+sodium`, branch `ci-core-sodium`) installs Sodium 0.8.15 and Iris 1.8.14 on the clients, fetched by SHA-512
(`tools/test-mods.lock`). They are never bundled or committed. No shader pack is loaded.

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

Status is one of pass, fail, untested, with run id and date. Tour steps are written `tour:step`. Fixture prefixes are the modules' own files; the
exact fixture names go in when they are merged.

| ID | Item | Real clients | Server fixtures, pure tests | Status |
|---|---|---|---|---|
| 01 | Integrated and dedicated start | smoke:joined, solo:world, both flavours | `smoke/`, build job | |
| 02 | One player refused, test mode | solo:normal-start-refused, test-mode, phases | `game/` | |
| 03 | Preparation 180, 600, 601 | none | `game/` | |
| 04 | Invalid map, external package | hud:map-browser, countdown | `map/` | |
| 05 | Placed or dropped lantern, item display, cow, player | solo:hider, dropped-lantern-ignored, forms:form-lantern-hanging, form-cow | `form/` (item display, player) | |
| 06 | Four furnace faces separately, live | core:paint-front, white-back, editor:fill-one-face, rotate-model-underside | `paint/` | |
| 07 | Stairs, slabs, fence, trapdoor, pot, limbs | forms:form-*, editor:limbs-independent | `form/`, `render/` | |
| 08 | Switching forms, undo, redo | editor:undo-redo, limbs-independent | `paint/` | |
| 09 | Colour picking, copy/paste, collaboration | editor:eyedropper | `paint/`, `editor/` (light and shadow, both toggles) | |
| 10 | Lock timing and rotation | core:lock-flush | `form/` | |
| 11 | Button, stair, stacking | forms:form-button-wall | `form/` | |
| 12 | Larger form below a ceiling, blocked turn | none | `form/` | |
| 13 | Hits on button and flower | none | `form/`, `seeker/` | |
| 14 | Zoom, corner shot, crawling | seeker:zoom, prone, right-click-nothing, core:shot-blocked-by-wall | `seeker/`, `camera/` | |
| 15 | Fire cycle, limited ammunition | seeker:two-second-cycle, firing-cycle | `seeker/`, `game/` | |
| 16 | Manual and forced taunts | hud:taunt-warning, manual-taunt, `Camera.ogg` | `taunt/` | |
| 17 | Shot in the middle of a stroke | editor:shot-mid-stroke, core:hit, body-stays | `paint/`, `remains/`, `scenario/` | |
| 18 | Elimination modes | spectate:cycle, free, infection | `game/`, `seeker/` | |
| 19 | Reconnect alive and after being shot | none | `game/`, `scenario/` | |
| 20 | Only seeker disconnects | none | `game/` | |
| 21 | Host leaves, late joiner | none | `game/`, `paint/` | |
| 22 | Time in view | none | `view/` | |
| 23 | Results, Continue, 30 seconds, gallery | core:results, gallery, hud:results, results-timeout | `game/`, `lobby/` | |
| 24 | Two matches, pause, reload | hud:pause, spectate (three matches in a row) | `scenario/`, `game/` | |
| 25 | HUD, waiting room, gallery at GUI scales | hud:*, editor:layout | none | |

Items with "none" under real clients rest on bots alone until somebody plays them.
