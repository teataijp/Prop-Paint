# Compliance with the master prompt

Independent review of branch `review/revA` against `docs/design/Master-Prompt.md`, 2026-12-24. Paths are below `src/main/java/com/paintedprophunt/`.

Evidence: `S:x` server fixture group `x/`, run on this branch with `tools/all_servers.sh`. `U:X` pure test `XTest`, run with `tools/unit.sh`. `R:x` step of client tour `x`, passed in the GitHub run of commit
`b6007b5` (main plus one QA commit, so without this branch's fixes); read from its `SUMMARY.txt`, not run by this review. `read`: code read, never executed for this point.

Status: **done** = implemented and executed as named. **partial** / **missing** = see the gap list. **client** = implemented, but no real client has shown it.

## Open gaps

| # | § | Gap | Where |
|---|---|---|---|
| 1 | 1, 12 | No README: installation, dependency order, first match, operator guide with the command list, limitations. The acceptance table in `docs/TESTING.md` has no statuses | repository root, `docs/TESTING.md` |
| 2 | 5, 11.11 | Lock preview was never drawn; fixed here, needs one look on a real client | `form/client/LockPreview.java` |
| 3 | 5 | A copied lit furnace is up to 41 of 255 darker than the real one, which lights its own surroundings. Tour step `forms:same-light-lit-furnace` fails | `render/client/BlockForm.java`, `WorldLight` |
| 4 | 6 | With copy/paste on, the server cannot tell that pasted pixels came from an authorised painting: the payload carries free pixels. A modified client can paste any picture | `paint/PaintServer.java`, `draw` |
| 8 | 5 | Mob forms are hit by the mob's box, not its model (ruling 2 in `TEAM.md`): empty corners of a cow count as a hit | `form/Trace.java`, `hit` |
| 9 | 12 | Not profiled: mobs with multipart forms on real clients, active ragdolls, real frame times. Server side is measured, two matches in a row included | `docs/PERFORMANCE.md` |

Decisions worth knowing, not counted as gaps: the hider count is not drawn in the editor (undo and redo sit there); moving hiders step, splash and land audibly, locked ones make no sound; a stroke that leaves its face and returns goes on in the same undo step without a line
between; a painting seeker collects no time in view; results use pages when cells would get unreadable; no forced taunt sounds at the very end of the hunt.

## Closed after the review

Numbers are those of the gap list at the time of the review.

| # | § | Now | Evidence |
|---|---|---|---|
| 5 | 1, 11 | `config/paintedprophunt.toml` with comments and ranges, read at server start and by `/paint reload`; `docs/CONFIGURATION.md` | U:Config, S:scenario config |
| 6 | 2, 7 | The countdown is drawn beside or on the upper edge of every open sheet of the mod | offline pictures `panel-taunt`, `players-taunt`; no real client yet |
| 7 | 9, 10 | Snapshots carry head turn, pitch and walking cycle; results and gallery draw them, older gallery files open without. The cycle is the server's own count, so legs may be at another point of the step than on a seeker's screen | S:scenario pose (data only), drawing not seen on a real client |
| 10 | 3 | A map without a preview is refused with "preview is missing" | S:map external |

## Fixed in this review

| § | Was | Test |
|---|---|---|
| 3, 6 | Copied pixels survived into the next match, also from desk practice | `U:ClipScope` |
| 11 | No pause when the only seeker with rounds left was the disconnected one | `S:game` last-armed-seeker |
| 11 | Settings changed in the panel and Continue were not logged | `S:game` log |

## §2 Match rules

| Requirement | Where | Evidence | Status |
|---|---|---|---|
| Defaults: 1 seeker, 180 s, 600 s, infinite, taunts on, 60 s, 32 blocks, follow, identification, paste and collaboration off | `core/MatchSettings` | read, S:game | done |
| Preparation up to 600; 601 refused by command, clamped in the panel | `game/PaintCommand`, `core/MatchSettings` | S:game rules | done |
| Random distinct seekers, no weighting | `game/Match.draw` | U:Match | done |
| Start refused with reasons: players, seekers, map | `game/Engine.findProblems` | S:game, R:solo, R:hud | done |
| Host edits in the lobby only, checked by the server, shown to all, kept, frozen at Start | `game/Engine.change`, `game/Store` | S:game | done |
| Arena built before anybody moves; failure stays in the lobby | `game/Engine.arenaDone`, `map/Stage` | S:game, S:map | done |
| Separate waiting room, no shots, taunts or statistics before release | `map/Limits`, `seeker/RifleServer.mayFire` | S:scenario furnace, S:map | done |
| 3, 2, 1; doors, rifle, hunt and taunt clock start together; release text | `game/Match`, `ui/client/Moments` | S:game, R:hud countdown | done |
| Shot order: spend, eliminate, zero hiders, conversion, ammunition; one result | `game/Match.shot` | U:Match, S:game shots, modes | done |
| Results: Continue or 30 s; aborted match leaves the gallery alone | `game/Match`, `game/Engine.entered` | S:game, S:scenario, R:hud | done |

## §3 Desk and maps

| Requirement | Where | Evidence | Status |
|---|---|---|---|
| Physical panel and key H open the same panel; map pop-up; start last | `lobby/client/LobbyClient`, `ui/client/HostScreen`, `MapScreen` | U:UiScreens; tour steps host-panel and map-browser fail | client |
| Practice, trial taunt, map display, settings board, no range | `lobby/`, `game/Engine.practise` | S:scenario practice, S:lobby, S:taunt | done |
| Gallery of final forms with paging, replaced only by a completed match | `lobby/Gallery` | S:lobby, S:scenario, R:core | done |
| Reset of equipment, paint, bodies, size; belongings returned | `game/Engine.cleanUp`, `game/Baggage` | S:game belongings, S:scenario | done |
| Versioned manifest, all five groups, multiple pieces, checks, lobby reload | `map/Manifest`, `map/Catalogue` | U:Manifest, S:map | done |
| Packaged and external maps through one loader; sample | `map/MapSource`, `examples/maps` | S:map external, S:scenario maps | done |
| Rules of the two levels only: spawning, weather, time, hunger, blocks, damage | `map/WorldRules`, `game/Protection` | S:map rules, isolation | done |
| Test arena with every listed element | `examples/maps/test_arena` | block list read from the structure file | done |

## §4 Input and camera

| Requirement | Where | Evidence | Status |
|---|---|---|---|
| Rebindable F, R, G, H; vanilla keys for the rest; F does not swap hands | `camera/client/Keys`, `Controls` | U:InputRouter, R:editor, R:solo | done |
| Held keys do not leak across screens, phases, pauses | `camera/client/InputRouter` | U:InputRouter | done |
| Copy within ordinary reach from the eyes, not the camera | `form/Sources.look`, `client/Aim` | S:form | done |
| A/D one quarter turn; W, S, jump unlock; releasing Shift does not | `form/client/FormClient`, `form/FormServer` | S:form | done |
| Third person start, zoom to first person and back, wall never changes the zoom | `camera/Rig` | U:Rig, R:seeker | done |
| F5 suppressed; gameplay zoom kept by the editor | `camera/client/Controls`, `Director` | read | client |
| Right click does nothing for seekers | `seeker/client/SeekerClient`, `seeker/SeekerModule` | S:seeker, R:seeker | done |

## §5 Hiders

| Requirement | Where | Evidence | Status |
|---|---|---|---|
| 0.5 and 1.5 scale, equal speed, no creature abilities | `form/FormShape`, form size event only | S:scenario | done |
| Eligible sources; whole objects; no size blacklist; source stays | `form/Sources` | S:form, S:scenario sources, R:forms | done |
| White on first use, cutouts and state kept, no biome tint | `render/client/BlockForm` | R:core white-back, R:forms | done |
| Refusal keeps form, lock, paint and place, and says why | `form/FormServer.become`, `form/Reason` | S:form fit, S:scenario stacking | done |
| 40 uninterrupted ticks, recheck at commit, progress reset | `form/FormServer.hold` | S:form | done |
| Preview of cell and support face | `form/client/LockPreview` | U:LockPreview | client |
| Natural collision, stairs, stacking, no cycles, release without support | `form/Bodies`, `form/Placement`, `settleSupports` | S:form, S:scenario | done |
| Hits on the copied shape, nothing inflated | `form/Trace` | S:form, S:seeker | partial (8) |
| No names, shadows, hitboxes, glow, dust, sounds, swings | `render/client/Bodies`, `game/mixin/Quiet*` | S:scenario fairness, R:editor invisible-to-others | done |
| Light like the surroundings | `render/client/BlockForm`, `Ghosts` | R:forms same-light-bookshelf | partial (3) |
| Client-side limits documented | `docs/VISIBILITY.md`, last section | read | done |

## §6 Painting

| Requirement | Where | Evidence | Status |
|---|---|---|---|
| Pencil, eraser, eyedropper, face fill only | `editor/EditorState` | U:Editor, R:editor | done |
| 256 swatches, wood and stone, active colour; recent colours | `editor/Swatches`, `client/RecentColors` | U:Editor | done |
| Undo, redo, Ctrl+Z, Ctrl+Y | `editor/client/EditorScreen` | S:paint, R:editor | done |
| Left, right, middle drag, wheel, limits by world collision | `editor/Orbit`, `StrokePath` | U:Editor, R:editor | done |
| Local rotation incl. underside, Shift + right drag, reset | `editor/Turn` | U:Editor, R:editor | done |
| Alt + click, back to the previous tool | `editor/client/EditorScreen.pickColour` | R:editor eyedropper | done |
| Brush 1 to 32, brackets; Space check; F and Escape close | `editor/client/EditorScreen` | R:editor | done |
| Clock and taunt warning in the editor | `ui/client/Hud` | U:Editor layout | client |
| No sampling where the true world is hidden | `editor/client/Easel.sample` | read | client |
| 64 per block, independent faces, stable ids | `render/FaceGeo`, `core/SurfaceId` | U:FaceGeo, R:editor limbs-independent | done |
| One painting per type, humanoid separate, oak and birch differ | `api/Appearance.formKey` | S:paint | done |
| Exact unlit colour, light and shadow alike | `render/client/Sampler` | read | client |
| 50 undo steps per form, survive closing, forms, reconnect; drag = one step | `core/paint/PaintLedger` | U:PaintCore, S:paint, S:scenario away | done |
| Paste refused by the server while off; copies independent, clipped | `paint/PaintServer.draw` | S:paint, U:Editor | partial (4) |
| Collaboration: acceptance per session, undo spares others, ends on form change, elimination, leaving, switch-off | `paint/PaintServer`, `core/paint/PaintLedger` | S:paint collaboration | done |

## §7 Presentation and taunts

| Requirement | Where | Evidence | Status |
|---|---|---|---|
| HUD tables for hider, minimal, seeker, spectator; vanilla bars hidden | `ui/client/Hud`, `UiClient` | U:UiLayout, U:UiScreens, R:hud | done |
| Seeker outline for hiders, only visible portions | `render/client/Bodies`, `PaintTypes.HULL` | depth test read | client |
| None of: heartbeat, recording mode, votes, rankings, grid, colour wheel, extra tools, hit hints | whole tree | text search and reading | done |
| Common schedule, independent sounds, manual does not shift it, off, pause, stand-ins | `taunt/TauntServer`, `TauntClock` | U:TauntClock, S:taunt | done |
| Countdown in the last 10 s only, hiders only | `taunt/TauntServer.warn` | S:taunt, R:hud; over open sheets: pictures only | client |
| Built-in pool, clip folder, checks, delivery, fallback | `taunt/TauntFolder`, `client/ClipStore` | U:OggVorbis, U:ClipDecode, S:taunt | done |

## §8 Seekers

| Requirement | Where | Evidence | Status |
|---|---|---|---|
| Hitscan from the muzzle to the camera's aim point, server decides, never a client victim | `seeker/Ballistics`, `RifleServer` | U:Ballistics, S:seeker, R:core | done |
| 40 active ticks, whole bolt cycle inside, one round per shot | `seeker/ShotClock`, `Motion` | U:ShotClock, S:seeker, R:seeker | done |
| Prone at 40 %, lower body, eye and muzzle, blocked standing waits | `seeker/Prone` | S:seeker prone, R:seeker | done |
| Rifle model and all animations | `seeker/client/` | R:seeker firing-cycle | done |

## §9 Elimination and spectating

| Requirement | Where | Evidence | Status |
|---|---|---|---|
| Freeze paint, times, shape; close editors; one event | `game/Engine.lifeOver`, `resolveShot` | S:scenario furnace, pose, R:editor shot-mid-stroke | done |
| Burst, original skin, independent ragdoll until the end, reconnect | `remains/` | S:remains, S:scenario, R:core body-stays | done |
| Follow, both directions, own orbit, target disappears | `camera/client/Spectate` | S:game, R:spectate | done |
| Free inside bounds | `game/Engine.upkeep`, `map/Limits` | S:game, R:spectate | done |
| Infection: fresh rounds, showcase entry kept, conversion spot, offline convert waits | `game/Engine.cast` | S:game, S:scenario, R:spectate | done |
| Late joiners spectate | `game/Engine.join` | S:game | done |

## §10 Results

| Requirement | Where | Evidence | Status |
|---|---|---|---|
| Survival on the hunt clock; union of intervals from 0.25 s, from first exposure, clamped | `view/ViewLedger` | U:ViewLedger, S:view (5 s example) | done |
| Visible shape sampled from the true camera, error table | `view/Sight`, `docs/VISIBILITY.md` | U:Sight | client |
| All hiders together, winner above, no ranking or replay | `ui/client/ResultsScreen` | U:UiScreens, R:core, R:hud | done |
| Final pose of head and limbs in results and gallery | `api/FinalPose`, `render/client/FormsImpl.draw` | S:scenario pose; drawing not executed | client |

## §11 Recovery and commands

| Requirement | Where | Evidence | Status |
|---|---|---|---|
| 60 s slot, one stand-in, solid, hit, taunting; exact return | `game/StandIn`, `Engine.join` | S:game, S:scenario away, phases | done |
| Only seeker gone: pause, own grace clock, separate from the admin pause, no winner on expiry | `game/Engine.seats`, `expire` | S:game | done |
| Host to the longest connected, not handed back, also in results | `game/Match.longest` | U:Match, S:game host | done |
| Pause freezes play and queues nothing | `game/Match`, each module | S:game, S:seeker, S:paint, S:taunt | done |
| Restart, empty server, cancelled load | `game/Engine` | S:game, S:scenario restart | done |
| Twelve commands, permissions, phase and argument checks | `game/PaintCommand` | S:game, S:scenario | done |
| `/paint time`: 600 s preparation, 3600 s hunt, 30 s results; none in the countdown | `game/Match.time` | U:Match, S:game | done |
| Test mode, separate from the gallery | `game/Match.testing` | S:game, S:scenario solo, R:solo | done |

## §12 Delivery

| Requirement | Where | Evidence | Status |
|---|---|---|---|
| Readable configuration (§1), applied by `/paint reload` | `api/Config`, `docs/CONFIGURATION.md` | U:Config, S:scenario config | done |
| Client code never loaded by a dedicated server | dist checks | every server fixture boots one | done |
| Protocol version, match id, sequence numbers, stale edits refused | `*Net` | S:paint refusals | done |
| Sparse paint, ordered strokes, bounded resync, prediction | `core/paint/PaintReplica` | U:PaintReplica, S:paint | done |
| Performance record | `docs/PERFORMANCE.md` | read, `perf/painting-16`, `perf/two-matches` | partial (9) |
| Handoff documents | map and taunt guides exist | read | partial (1) |

## Acceptance rows

| ID | Evidence | Status |
|---|---|---|
| 01 | S:smoke, R:smoke, R:solo | done |
| 02 | S:game, S:scenario, R:solo | done |
| 03 | S:game rules | done |
| 04 | S:map, S:scenario maps; map-browser tour step fails | client (browser) |
| 05 | S:form copy-eligibility, S:scenario sources, R:solo, R:forms | done |
| 06 | S:paint live, R:core, R:editor | done |
| 07 | S:form, R:forms; form-slab-bottom fails, its slabs lie on the protected garage roof, so it says nothing about slabs | client (bottom slab) |
| 08 | S:paint, S:scenario, R:editor | done |
| 09 | S:paint for the switches; colour in light and shadow never executed | client |
| 11 | S:form, S:scenario stacking | done |
| 12 | S:form fit | done |
| 13 | S:form precise-hits, S:seeker, S:scenario | done |
| 14 | S:seeker, U:Rig, R:seeker, R:core | done |
| 15 | S:seeker, S:game shots, R:seeker | done |
| 16 | S:taunt, R:hud taunt-warning | done |
| 17 | S:scenario furnace, S:remains, R:editor, R:core | done |
| 18 | S:game modes, S:scenario infection, R:spectate | done |
| 19 | S:game reconnect, S:scenario away; bots, no real reconnect | client |
| 20 | S:game sole-seeker; bots | client |
| 21 | S:game host, S:paint sync; bots | client |
| 22 | S:view example, U:Sight | client (against the picture) |
| 23 | S:game, S:scenario, S:lobby, R:core, R:hud | done |
| 24 | S:game two-matches, S:scenario; reload only tried in lobby and pause | done |
| 25 | U:UiLayout, U:UiScreens, R:hud scales; host-panel step reports an overlap at 1280 gui 3, 854 gui 2, 640 auto | client |
