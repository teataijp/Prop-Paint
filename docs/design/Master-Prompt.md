# Painted Prop Hunt

## Master development prompt for Minecraft Java Edition 1.21.1 · NeoForge

Build an original multiplayer Minecraft mod provisionally named **Painted Prop Hunt**. Act as the lead developer and implement the working project, original interface, models, animations, configuration, documentation and tests. Work through the milestones below in order. Start by inspecting the existing repository and dependencies. Preserve unrelated work. If there is no project, initialize one. Keep the project runnable between milestones.

**The central joke is the unfinished side of a disguise.** A hider copies the shape of a furnace, paints a convincing front, then has to watch a seeker walk around to the completely white back. Another hider can fool someone for minutes by painting a plain cube into something else. Make this moment possible in a real multiplayer match. The source supplies shape and visual state. The player supplies the paint, one surface at a time.

Use the manual camouflage premise of Meccha Chameleon and the rules of prop hunt as inspiration. Create original artwork and interfaces. The instructions below are self-contained. Do not require access to a previous conversation. Preserve all decisions in this document across milestones. Where implementation details are open, favor simple, testable solutions and record them.

## 1. Deliverable and scope

- Target **Minecraft Java 1.21.1**, **NeoForge 21.1.x at least 21.1.209**, **64-bit JDK 21**. Pin an exact compatible build and supply the Gradle wrapper. Use the matching 1.21.1 mappings and APIs. Support both an integrated server and a dedicated server with modded clients.
- Use the supplied `ragdollified-neoforge-1.21.1-1.2.2(2).jar` and a compatible **Zarith 0.1.0 or newer** on server and clients. See §9. Document how to install separate dependencies. Keep third-party binaries separate from the mod distribution.
- Build the complete artist's desk lobby, game loop, paint editor, renderer, gun, physics integration, map loader, practice systems, host controls, results, gallery and recovery behavior now.
- **Save the three production maps for separate projects.** Their planned names are **Grandma's House**, **Closing Time** and **Detention**. Implement the import contract and one compact playable **test arena** to prove the systems without building or presenting placeholders as those three finished maps. Make future bundled and external maps use the same loader.
- Deliver buildable source, a compiled mod JAR when the build can be run, readable configuration, a sample map package, installation and play instructions, an operator guide, a short map-authoring guide and a verification report. List actual commands, outcomes and outstanding blockers. Distinguish a successful build from single-player, dedicated-server and real multiplayer verification.
- If an external dependency is missing, identify it precisely, finish unaffected work and isolate the integration behind a small adapter. Keep any test doubles confined to tests. Do not report untested physics, rendering or multiplayer features as working.

## 2. Match rules at a glance

| Setting | Initial value | Behavior |
|---|---|---|
| Map | Host selects a valid arena | Pop-up browser with preview, name, description and suggested player count |
| Seekers | 1 | Host sets a count. Randomly select distinct connected players without role weighting or repeat prevention |
| Preparation | 180 seconds | Host adjustable up to 600 seconds |
| Hunt | 600 seconds | Independent host setting. Preparation and release countdown consume none of it |
| Ammo | Infinite | Alternatively a positive number of shots per seeker, including the chambered round |
| Forced taunts | On | All surviving hiders taunt together on one server schedule |
| Interval and radius | 60 seconds, 32 blocks | Independently adjustable. Warn during the last 10 seconds above the hotbar |
| Elimination mode | Follow spectator | Host may instead select free spectator or Infection |
| Hider identification | Off | Host may enable direct-look names, persistent teammate names or teammate outlines through walls for hiders only |
| Copy and paste | Off | Host can allow rectangular selection, copy, flip, rotate and paste |
| Painting teammates | Off | Host can enable collaborative painting |
| Match length | One round | Simultaneous results, then the lobby. No automatic rematch |
| Results | Host selects Continue | Automatically continue after 30 seconds |
| Ragdoll | High launch force | Remains through the end of the round |
| Host succession | Longest continuously connected remaining player | Operators can transfer ownership |

The host changes the next match's settings in the lobby. Validate changes on the server, broadcast a read-only summary to everyone and preserve the choices between rounds. Snapshot the settings at Start. Reject a normal match with fewer than two participants, no hider, no seeker or an invalid arena. Explain exactly what needs fixing in the host panel. Single-player testing is a separate exception.

### Lifecycle

1. **Lobby.** Everyone arrives on the artist's desk. The first player to join becomes host. The host selects a map, adjusts settings and presses Start Game. Reset practice paintings before assigning roles.
2. **Prepare.** Load and validate an isolated map instance before teleporting anyone. Announce roles privately. Place hiders at the map's hider spawns. Confine seekers to a separate enclosed waiting room with no view into the play area. Both teams can paint. Suppress firing, hunt statistics and forced taunts. There is no ready-up or early start by player vote.
3. **Release.** At preparation expiry play a large animated 3, 2, 1 countdown for everyone. Physically open the waiting-room doors at zero, notify hiders with “THE SEEKERS HAVE BEEN RELEASED”, enable the rifle and start the full hunt and taunt clocks together. Keep waiting-room boundaries secure until release.
4. **Hunt.** Seekers win by eliminating every hider. Hiders win if anyone survives the hunt clock or every remaining seeker runs out of limited ammunition. Use the same rules for the final hider. Do not speed up taunts, change the timer or reveal a position. Keep painting and manual taunts available. Suppress general world interaction and every damage source except validated rifle hits.
5. **Results.** Stop gameplay once, capture survivors and display every hider's final painted form together. Show the winning side. Continue on the host's button or after 30 seconds, whichever comes first.
6. **Reset.** Restore lobby state and exhibit the last match's disguises. A stopped or aborted match must safely reset without replacing a completed exhibition with incomplete data.

Resolve accepted shots in server order. Apply the shot, save the elimination, then check for zero hiders **before** checking ammunition. If hiders remain, complete any Infection conversion and allocate the new seeker's shots before checking ammo. Reject shots received after hunt expiry. If the team’s last bullet finds the last hider, the seekers win. If that bullet misses while any hider is alive, the hiders win. Never issue two results.

## 3. The desk lobby and map files

### Lobby

Build a miniature player's view of a giant artist's desk. Oversized pencils can form a railing, a sketchbook can hold the physical control panel, a paint tin can overlook the practice area and the desk edge can carry the exhibition. Use original vanilla-block construction for environmental forms. Reserve custom artwork and models for UI, effects and equipment.

- The host can interact with the physical panel or press a configurable host key. Neither requires a hotbar item. Show the same controls and selected map in both entry points. Show map and settings first, then Start Game. The map selector is a centered pop-up with the world still visible around it. Provide a clear Start Game action and return path.
- Provide transformation and painting practice, trial taunts, a selected-map display and a live settings board. Keep lobby tools separate from match state. No shooting range.
- Each completed round updates a gallery of individually inspectable painted models on pedestals. Retain immutable final snapshots until a later completed match replaces them. Support larger groups by adding display space or paging the exhibition.
- On reset, remove round equipment, paint histories, effects, proxies, temporary entities, ragdolls and world changes. Restore ordinary scale, normal skin, controls and lobby rules. Preserve pre-game inventories and unrelated player data safely. Clear only mod-owned temporary state.

### Arena loading

Support packaged maps and external server-side map folders. Use a documented versioned manifest and prebuilt vanilla structure data with an origin. Support multiple structure pieces for large builds. Validate before use, allow safe reload in the lobby and keep an active match on its initial version. Provide a sample using the actual format implemented.

| Manifest group | Required data |
|---|---|
| Identity | Stable ID, format version, display name, description, preview and recommended player range |
| Build | Piece files, relative origins, overall bounds, safe return point, fixed time of day and weather |
| Spawn and release | Hider spawn list, seeker spawns, enclosed waiting area, door regions and their closed/open states |
| Playable area | Play and spectator limits, protected regions, out-of-bounds recovery and a safe place for Infection conversions |
| Dressing | Optional preset mobs, NPCs, static props and scripted moving features with explicit reset behavior |

Use vanilla blocks, placed decorations, mobs and NPCs. Exclude dropped or displayed item disguises, inventory forms, custom transformable models and randomized prop layouts. An actual placed block such as planks, a lantern or a lamp is eligible. A loose stack or an item-frame display of the same thing is ineligible. Preserve fixed placement between matches. Allow occasional map-controlled movement and scripted doors. Disable natural spawning, weather changes, daylight progression, hunger, ordinary block changes and hazards. Scope these rules to the minigame.

Map sizes vary. Support traditional builds, oversized settings and elaborate vanilla constructions. Natural boundaries and unobtrusive invisible limits prevent escape. Leave room for 1.5× seekers, under-furniture gaps, crawlspaces and narrow routes. Supply inspection and shooting angles for small hiding places, including prone sightlines. No in-game map editor.

The test arena must contain a working release room, an open lane, a blind corner, a crawlspace, an overhead surface, a one-block ledge, stackable cubes, stairs, top and bottom slabs, a fence, wall buttons, a hanging lantern, an open trapdoor, a lit furnace, flowers, a potted plant and an animated animal. Include a placed block beside its dropped/displayed counterpart to test eligibility. Protect the source build from match edits.

## 4. Input and camera

Use rebindable actions with explicit precedence. Menus take priority over gameplay. Held keys must not leak across state changes. Suppress conflicting vanilla actions such as F swapping hands only while the matching mod action owns that input.

| Context | Default input | Action |
|---|---|---|
| Hider | Right-click | Copy a valid placed block, mob or NPC within ordinary Minecraft interaction reach |
| Hider | R | Return to the half-size humanoid, restoring that form's painting |
| Hider | G | Play one random spatial taunt |
| Hider | Hold Shift for 2 seconds | Fill a circular crosshair indicator, then attach to a valid targeted surface |
| Locked hider | A / D | Rotate left / right in discrete 90° steps, one per press |
| Locked hider | Other movement, including W, S or jump | Unlock and honor the movement. Releasing Shift alone leaves the lock intact |
| Both roles | F | Open painting or close it and keep edits |
| Gameplay camera | Scroll wheel | Zoom around the character. At the inward limit enter first person. Scroll out to return |
| Seeker | Left-click | Fire when ready during the hunt |
| Seeker | Right-click | No action |
| Seeker | Hold Shift | Go prone. Release to stand when there is room |
| Follow spectator | Left / right click | Cycle backward / forward through living participants |
| Lobby host | Rebindable panel key | Open the same panel as the physical control |

Start active players in third person. Use smooth zoom and geometry collision, including around corners, ceilings and small disguises. A wall pushing the camera forward must not permanently change the chosen zoom. Hide the local player's obstructing body in first person while retaining the appropriate rifle view. Suppress ordinary perspective cycling during controlled play so it cannot bypass these rules. Follow spectators remain in third person with independent orbit. The editor uses its own camera. Preserve the player’s gameplay zoom when the editor closes.

Make the camera's aim consistent with actual interaction reach and muzzle clearance. Interactions use the legitimate player origin even when the camera is many blocks away. Never let a long camera boom confer extra reach. Keep the near plane, eye height, camera pivot and movement collision consistent with every disguise and pose.

## 5. Hiders, surfaces and physical disguises

### Forms and movement

- Begin each round as a **0.5× humanoid** with a fully white paintable body. Every side of the head, torso, left and right arms, and left and right legs has independent paint. Suppress ordinary skin details, armor, held items and cosmetics that would reveal a hider.
- Transform instantly with right-click. Leave the source intact. Copy its natural dimensions, visual geometry, orientation and full relevant visual state. Remove the source's color and pattern so all paintable parts start white on first use. Preserve cutouts, silhouettes, holes, lighting and animation. Never flatten a flower into a white square or tint a white surface with the original biome color. No transformation particles.
- Eligible sources include small or complex placed blocks, connected and multipart blocks, plant contents and living mobs or NPCs. Support open and closed forms, facing, slab half, waterlogging, connection masks and lit variants. Capture visual state without creating an active container, light source, fluid source, AI, inventory or working redstone circuit. Exclude players, other disguises, spectators, corpses and loose or displayed items. Never implement a minimum-size blacklist.
- When a source uses several blocks, resolve the whole object and its anchor. Check whether the new form fits before accepting it. If obstructed, refuse it and give a brief local reason. Leave the old form, lock, painting and position intact. Apply the same safe-fit rule to reverting or rotating.
- Unlocked block forms slide normally and follow horizontal camera rotation relative to their copied facing. No bouncing. Mob forms have their ordinary walking and idle animations. Both teams have equal normal travel speed. Scale alone grants no speed change or ability of the copied creature.
- Use a consistent geometry definition for rendering, painting, attachment, movement and hit testing. Maintain separate collision, selectable and visual shapes where the source differs. For instance, a flower has no solid support volume yet must remain shootable. Check against the copied form, with no inflated minimum, invisible humanoid target, aim assist or through-wall hits.

### Surface locking and stacking

1. While holding Shift, trace from the hider to the crosshair-selected nearby surface. Preview the valid grid cell and support face locally. Floors, walls, ceilings and valid locked disguises can be supports. Verify the form's placement constraints. A wall button must sit flush, a hanging lantern must attach overhead and a cube must occupy a free cell.
2. Require 40 uninterrupted active server ticks on a valid placement. Reset progress on early release or invalidation. Recheck occupancy and support at commit. Snap to the selected anchor, maintain the correct attachment and show the owner a small lock icon. Avoid even a visible fractional offset from adjacent blocks.
3. While locked, camera motion cannot turn the body. A or D attempts a quarter turn about the appropriate axis. Rotate paint with the physical surface. Validate the new orientation, reject invalid turns cleanly and update connected support geometry.
4. A locked form uses the equivalent block's natural collision. Players can stand on a disguised staircase or collide with a painted wall. Thin and non-solid shapes remain thin or non-solid. Do not place a real block over the player. Remove ordinary player pushing that would dislodge a lock.
5. Track support relationships between stacked hiders. Prevent cycles and overlapping placements. Revalidate dependents when a support moves, changes shape, disconnects beyond grace or is eliminated. Unlock and apply normal gravity where unsupported. Avoid suffocation, teleporting into walls and stale invisible barriers.

### Fairness

Suppress names, identity overlays, visible player equipment, player-only shadows, selection cues, debug hitboxes, particles, targeting hints and interaction prompts that expose hidden players on participating clients. Match adjacent environmental lighting, shading and depth behavior. Opening the editor creates no visible signal to other players. Preserve intended solid collision. Suppress hider identification by default even for teammates. Apply optional teammate cues only to eligible active hiders. Seekers get no disguise indicators. Scope these controls to the game, and document any client-side limitations.

## 6. Painting is the core feature

### Interface and gestures

Open a direct 3D editor in the actual scene. Keep the active player's position and real orientation fixed while editing. Restore ordinary input on exit. Both roles may paint throughout preparation and hunting. Opening the editor during preparation must never reveal the arena to a confined seeker. During the hunt they remain vulnerable to applicable game events, all clocks continue, and everyone sees accepted paint strokes live. A seeker's base is their actual skin at 1.5× scale. They can paint over it without gaining transformation abilities.

| Area or gesture | Required behavior |
|---|---|
| Left toolbar | Pencil, eraser, eyedropper and face fill only. Highlight the selected tool clearly |
| Right panel | 256 predetermined swatches grouped by hue and brightness, including useful wood and stone ranges. Show the active color |
| Bottom | Recent colors, including sampled colors outside the palette |
| Upper left | Undo and redo buttons. Ctrl+Z and Ctrl+Y operate on the current painting |
| Top center | Current phase and remaining time. Keep relevant taunt warnings visible |
| Left drag | Paint continuously across the selected face without gaps between input events |
| Right drag | Orbit the editor camera around the actual position with world collision |
| Middle drag | Pan within a small constrained inspection area |
| Wheel | Zoom toward the model's center, independent of gameplay zoom |
| Model rotation | Rotate the editable model locally to expose any side, including the underside and wall-facing faces. Provide an obvious reset |
| Alt + click or eyedropper | Sample the original unlit color of an actually visible surface and return to the previous tool |
| Bracket keys or size control | Adjust square pencil or eraser from 1 through 32 paint pixels |
| Hold Space | Hide the editor chrome for an in-world camouflage check |
| F or Escape | Close immediately and retain changes. No submit step |

For local model rotation, temporarily display an isolated rendering of the **current painted form** over its real location so the player can reach hidden faces without moving the actual entity or seeing through walls. Keep the environment visible. Temporarily restore the true pose and normal occlusion when Space is held for the camouflage check. Disable world sampling through the rotated inspection view wherever the true world is occluded. The editor never displays a fully textured reference model.

### Surface identity and brush rules

- Use **64×64 paint pixels per full block face**. Preserve comparable density on partial surfaces, limbs, and large forms. Keep each addressable surface independent even where the original model reuses, mirrors or overlaps UVs. No paint layers, grid overlay, automatic texture borrowing, full-form fill, shape tools, spray tool, freeform color wheel or flat texture editor.
- Treat the copied block or entity type as a per-round painting key for each player. Keep the humanoid separate. Within each painting use stable part, primitive and face IDs and local coordinates. A painted front follows the form during rotation. Two opposite faces and two identically shaped legs must never share mutable pixels.
- Block-state changes reuse the same type's painting. Map corresponding surfaces by their logical identity. Preserve temporarily absent parts and initialize new unmatched parts white. Never spill art into unrelated geometry. Store variants safely when topology changes. Keep oak and birch separate even when both are cubes.
- A practicable renderer can extract surface geometry from baked faces and animated model parts, then use independent atlas regions or equivalent per-surface storage. Provide explicit adapters for special renderers, block entities, multipart shapes and moving limbs. Use stable local coordinates so paint follows animations. Avoid sending camera frames or rebuilding geometry on every stroke.
- Inverse-transform editor rays into posed geometry, resolve the nearest visible face and derive local paint coordinates from that hit. Clip the whole square brush to the initial face. A stroke ends at a boundary. Require a new stroke on an adjoining surface. Face fill colors exactly one selected surface. Erasing restores white for hiders and the original skin underneath for seekers.
- Sample the base texture texel before world lighting, shadows and postprocessing. Support sampling visible paint as well. Return exactly the picked color, even outside the palette. Do not add any action that harvests an entire environmental texture.
- Preserve independent undo/redo history per form across editor closures and transformations until round reset. Group an entire drag, fill or paste into one undo action. Reopening a form restores its actual pixels. A fresh edit invalidates that form's redo branch. Keep a bounded history using changed regions.
- If the host enables copy/paste, provide rectangular selection, copy, flip, rotation, a placement preview and paste across independent painted surfaces. Copy from the authorized painting only. Clip to destination boundaries and keep source and destination independent after paste. Hide tools and reject requests server-side while disabled.
- If collaborative painting is enabled, provide an explicit way for one hider to work on another hider's current form. Both see the same live model. Serialize edits on the server, keep each artist's undo from reverting later work by the other painter and end access on a form change, elimination, disconnect or round change. Apply the host toggle on both sides.

## 7. Presentation, HUD and taunts

Combine an illustrated art studio with a colorful party game. Use warm paper, penciled edges, small strips of tape, clear saturated accents and playful readable lettering. Prioritize the model and the world. Keep decoration outside interaction areas. Use distinct shapes as well as colors for role and lock states. Scale to common aspect ratios, GUI scales and low resolutions. Hide unused vanilla armor, food, XP and inventory displays during play.

| HUD | Contents |
|---|---|
| Shared | Timer at top center, live hider count at upper left, role at upper right |
| Full hider | Disguise name at lower left, contextual keys at lower right, lock progress near crosshair, taunt countdown directly above the hotbar area |
| Minimal hider | Time, hider count, approaching taunt and indispensable interaction feedback, toggled locally |
| Seeker | Ammo or ∞ at lower right, neutral crosshair with firing readiness, elimination notifications at bottom center |
| Spectator | Followed player and controls, match clock and status, no playable actions |

No panic heartbeat, exaggerated footsteps, recording mode, final-hider modifier, object highlighting or hit hint before shooting. Hiders see seekers' original or painted skins with a clear outline **only on unobstructed visible portions**. Depth-test it. It must disappear behind solid cover. A seeker's paint never removes this rule.

### Taunts

- G requests a random taunt from the available pool. No wheel. Emit from the hider's actual position with spatial direction and distance attenuation. Manual taunts do not reset or postpone forced taunts.
- A shared server clock triggers all remaining hiders simultaneously, including painters. Start a full interval at release. Each hider gets an independent random sound choice at the same instant. Show each hider the countdown only during the final 10 seconds, above the hotbar even in the editor. No warning when the host disables forced taunts. Stop on results and suspend during pause.
- Supply a usable built-in sound pool using appropriate existing Minecraft sound events. Support a documented host-managed folder for custom nonmusical sound clips. Provide equivalent setup on integrated and dedicated servers. Preload or distribute approved clips to participants so they need no manually matching local folder. Validate supported files, size and duration. Handle duplicate names, absent assets and late joiners with a built-in fallback. Never stall gameplay waiting for audio. Brief anti-spam safeguards for manual input may not suppress the scheduled event.

## 8. Seekers, rifle and prone movement

Seekers are **1.5× normal player scale** with their original paintable skin. Give them an original artist-themed, single-shot hunting rifle. Use a paint-stained stock, chunky pencil-inspired barrel details and a visible working bolt. Make the silhouette legible in both camera modes. Show equip, breathing, walking, sprinting, firing, recoil, bolt travel, cartridge ejection, chambering and transitions into and out of prone. No scope, aiming-down-sights animation, zoom action on right-click, weapon switching or interaction with props.

- A valid shot produces instant hitscan and a brief visible tracer terminating at the first impact. One hit eliminates a hider. No health cost, overheat, time penalty, paint splatter, map damage or other wrong-shot punishment. Use **40 active ticks between shots**. Fit the entire cocking and reload sequence within that two-second cycle. In limited mode spend exactly one shot per accepted trigger and stop at zero.
- For third-person targeting, resolve the center-camera aim point using validated camera constraints. Trace from the actual firing origin toward that point, accounting for intervening world geometry and physical disguises. Handle a muzzle against a wall without letting it protrude around cover. The nearest valid impact wins. Enforce on the server. Never accept a client-declared victim. Keep the crosshair neutral over possible targets.
- Hold Shift for a smooth prone transition at **40% of normal travel speed**. Reduce collision height, eye height, muzzle height and camera pivot together. Permit full firing while prone. Releasing Shift attempts to stand. If blocked, stay prone and stand once clearance returns. Test under furniture and around steps. Use normal footsteps.

## 9. Elimination, physics and spectating

Treat elimination as a server-owned gameplay event. Avoid double-processing from ordinary death handlers. One accepted event must produce the following sequence.

1. Freeze the final form, exact accepted paint revision, pose, survival duration and visible duration before removing the disguise. Immediately close open editors targeting that hider. Stop movement, support, counting and further edits for that life.
2. Burst the painted form into a short spray of particles drawn from the actual painted surfaces. Restore the original Minecraft character appearance for the body and launch it several blocks along the shot direction using **Ragdollified** at high intensity. Prioritize a readable comic impact and physical contact with the environment.
3. Keep one independent ragdoll visible until round end. Switching cameras, spectating, reconnecting or becoming a seeker must not move the body to the new player location. Exclude corpses from transformation, bullets, taunts, statistics, solid support and player interactions. Remove them on cleanup.
4. Apply the selected elimination mode. The active player record and remains have independent lifetimes. A survivor's end pose is captured at the winning instant.

### Ragdollified integration notes

The supplied NeoForge JAR identifies itself as `ragdollified` version `1.2.2`. Its metadata requires NeoForge ≥21.1.209 and `zarith` ≥0.1.0 on both sides. The following names were found by static inspection of the supplied file. Verify behavior with the installed dependencies on a dedicated server before claiming that the integration works.

- In `com.raiiiden.ragdollified.api`, inspect `RagdollifiedServerApi.startPlayerRagdoll(ServerPlayer, Vec3 position, float bodyYaw, float pitch, Vec3 velocity, int lifetimeTicks)` and `stopRagdoll(int entityId)`. Check its association with a live player before selecting this path.
- For independent remains evaluate `RagdollifiedApi.spawn(LivingEntity, SpawnOptions)`, persistent handles and removal with a separate visual proxy carrying the original skin. Ensure any client-only calls stay out of dedicated-server class loading. Use one creation path per elimination. Do not assume a live-player ragdoll automatically survives a role change.
- Give each elimination a unique ID within its round. Retain enough state to reconstruct settled bodies for reconnects and late spectators. Preserve bodies through pauses and time extensions. Verify no duplicate vanilla corpse, spectator camera takeover, invisible rejoining player or ragdoll from an earlier round.

### Elimination modes

| Mode | Behavior |
|---|---|
| Follow spectator, default | Follow a living participant in third person with independent camera rotation. Left and right clicks cycle in opposite directions through living players of either role. Switch cleanly when a target disappears |
| Free spectator | Fly inside spectator bounds, with no collision, world interaction, targeting, identity cues to players or effect on statistics |
| Infection | Preserve the eliminated hider's showcase entry and physical remains. Convert the participant into a full seeker with a **fresh individual ammo allowance**, including infinity when configured. Keep the existing round clock. A disconnected convert receives control only on a valid reconnect |

Late joiners are spectators for that round, even in Infection. Handle an empty spectator target list safely during transitions. Keep player state changes separate from the camera a spectator is following.

## 10. Results that tell the story

Measure survival from seeker release until the hider's first elimination or the successful end of the hunt. Exclude preparation, the countdown, pauses and time as a seeker. Use one consistent active-play clock for survival and visibility. A player eliminated while painting must appear exactly as the seeker saw them at impact.

**Time in view** means any actual portion of the visible disguise inside a living seeker's camera frustum and unobstructed by the scene for at least **0.25 continuous seconds**. It does not require crosshair contact or a shot. Use the true selected camera, zoom, aspect ratio and orientation. Never use the seeker's facing direction alone.

1. Track candidate visibility separately for each seeker–hider pair. Perform cheap range and frustum rejection first. Check the visible shape and occlusion, including thin objects, partial cover and gaps. A center-only ray is insufficient. Prefer a measured per-frame visibility signal from the renderer with bounded asynchronous reporting and a server plausibility check. Document measurement resolution and any sampling error.
2. Start a continuous interval at first exposure. Discard it if shorter than 0.25 seconds. At the threshold, include the entire qualifying interval from first exposure. End it when occluded, out of view, disconnected, eliminated or the hunt ends. Ignore spectator feeds and the isolated painting model. Count only actual arena views.
3. Count the **union** of qualifying intervals for each hider. Overlapping cameras count only once. Keep full precision internally and format only for display. Clamp to survival duration. Exclude pauses and finalize open intervals at round end.
4. Example test in active hunt seconds. Seeker A sees a hider from 2 to 5 and seeker B sees them from 4 to 7. A separate glimpse from 8 to 8.20 is discarded. The result is exactly **5 seconds**.

Show every participant who played as a hider together in one results view. Give each a labeled, gently rotating 3D display of their **final painted form**, survival time and time in seekers' view. Show the team result above the group. Use a responsive grid with equal visual importance and compact sizing for large groups. No source comparisons, rankings, votes, replay, location reveal or additional statistics. The host's Continue action and 30-second fallback lead to the same reset path and physical exhibition.

## 11. Recovery, continuity and testing

- Key authoritative round state by participant UUID and match ID. Keep role, alive state, transformation and visual state, all per-form paint revisions and history, anchor, support links, position, orientation, ammo, cooldown, timing, taunt status and statistics. Use absolute deadlines or counted active ticks, never client countdowns as authority.
- A disconnected active participant retains their slot for **60 seconds**. Keep one stationary world representation. A hider remains visible, solid where appropriate, vulnerable to shots and subject to forced taunts during an active hunt. A disconnected seeker cannot shoot or contribute observations. A returning player resumes exactly the current state, including any elimination that occurred while away. Never spawn a second participant or restore a previously eliminated life.
- If the only available seeker disconnects, immediately pause the round. Keep their 60-second grace clock running independently of the frozen match. Resume from the same game time if they return. End the match safely on expiry. Separate this pause reason from an administrator pause. Reconnection cannot clear an unrelated pause.
- For other expired slots, release their representation, resolve dependent supports and recheck victory. Users returning after grace join as spectators. Restore the previous player's identity only on a valid matching session. Keep host migration independent of role and disconnect grace. Transfer immediately to the longest-connected remaining player. Preserve settings and do not reassign control automatically when the former host returns.
- Pause freezes movement, firing, paint commits, cooldowns, taunts, gameplay animations, survival and observation accounting. Keep administrative controls, disconnect deadlines and resynchronization operational. Do not queue gameplay inputs for a burst on resume.
- Handle empty servers, transfer during results, map load failure, repeated starts and interrupted resets. Provide an idempotent cleanup path. If a round cannot be restored after server shutdown, restore players safely to lobby state on login. Never trap players at the wrong scale, camera or dimension.

### Administration

Provide the following command tree for the current authorized host and operators. Apply permission checks on the server to commands and GUI actions alike. Permit operators to recover or transfer ownership. Validate phase, arguments and targets. Log changes without excessive chat noise.

| Command | Effect |
|---|---|
| `/paint start` | Start with the current lobby settings |
| `/paint stop` | Safely abort and reset |
| `/paint pause` | Pause the active match |
| `/paint resume` | Clear the administrative pause |
| `/paint skip` | Advance the current phase once using normal transition safeguards |
| `/paint host <player>` | Transfer host rights |
| `/paint reload` | Validate and reload map and configuration data safely |
| `/paint role <player> <role>` | Switch roles with proper equipment, camera, pose and roster updates |
| `/paint test` | Enter an integrated single-player testing session without ordinary victory checks |
| `/paint lobby` | Return the session safely to the lobby |
| `/paint time add <seconds>` | Add time to the current timed phase within its limits |
| `/paint time set <seconds>` | Set the current phase's remaining time within its limits |

Test mode must let a solo developer load arenas, inspect layouts, change roles, paint, transform, practice locking, inspect animations and fire the rifle. A solo developer must be able to test the entire preparation and release sequence. Keep test results separate from the normal gallery.

## 12. Implementation and delivery plan

### Multiplayer and performance

- Separate common game rules, server state, client tools and rendering, map storage and the physics adapter. Never initialize client screens or graphics classes on a dedicated server. Inspect the chosen version's actual source and dependency APIs before using hooks.
- The server decides roles, eligibility, placement, reach, occupancy, shots, ammo, timestamps, timers, taunt triggers, permissions and outcomes. Clients supply input and locally predicted rendering. Validate phase, authorization, form, revision and bounds before mutation. Include a protocol version, match ID and sequence numbers. Reject stale edits after elimination or reset.
- Keep paint data sparse until first use. Send ordered stroke commands or changed regions during a drag, with stable surface IDs, the original paint color and a revision. Interpolate cursor samples. Never send full models or canvases every frame. Maintain snapshots for late observers, tracking changes, reconnects, role switches and the exhibition. On revision gaps request a bounded, chunked resync. Use deterministic paint operations or distribute the server's authoritative changed pixels.
- Keep UI input responsive under latency. Predict the owner's paint immediately, reconcile accepted edits, and ensure that the final snapshot reflects the server's last accepted stroke. Render with cached geometry and update only dirty texture regions. Reuse meshes where possible while keeping per-person pixels independent. Cap history and transient queues without losing an active painting. Release render resources on reset or resource reload.
- Profile simultaneous painting, combinations of complex mobs and multipart objects, visibility tracking, active ragdolls, snapshot transfers and two consecutive matches. Record measured conditions, memory, frame and tick costs and network use. Document real limitations and any unsupported visual edge cases. Never silently replace a complex form with a cube.
- Use the official [NeoForge 1.21.1 setup guide](https://docs.neoforged.net/docs/1.21.1/gettingstarted/) and [network payload guide](https://docs.neoforged.net/docs/1.21.1/networking/payload/) to check the toolchain and packet registration. Do not substitute later Minecraft versions.

### Implementation order

1. **Playable foundation.** Launch the client and dedicated server. Create a minimal version of the desk, working map loader, test arena, host settings, round transitions, commands, role scaling, cleanup and test mode.
2. **Prove the main interaction with two clients.** Copy a furnace, paint only its front, lock it flush to a wall, see it update from the second client, shoot it and display its last accepted paint. Demonstrate a third-person shot blocked by a nearby wall. Validate the Ragdollified integration early, especially retaining a body independent of the live player.
3. **Complete disguises and painting.** Extend the proven path to complex blocks, plants, mobs, NPCs, humanoids and painted seekers. Finish every editor tool, revision history, independent rotation, collaboration, placement and support checks.
4. **Complete the hunt.** Finish the rifle model, animations, posture, audio distribution, elimination modes, reconnection, host transfer, visibility tracking and result logic. Verify dedicated-server behavior with real clients.
5. **Finish presentation and release.** Complete the artist's desk, visual styling, HUD, pop-up browser, exhibition, map example, accessibility at multiple scales, performance checks and instructions. Build and report what passed. Continue through all milestones without treating the first prototype as the final deliverable.

### Explicit implementation defaults that can be tuned

Use these proposed choices where the design leaves mechanics open. Keep them isolated from confirmed rules so they can be adjusted easily.

| Open detail | Starting implementation |
|---|---|
| Project and panel | Use `paintedprophunt` as the mod ID and H for the host panel. Allow rebinding |
| Hidden-face rotation | Use a visible rotate control plus Shift + right-drag while editing. Reset with a dedicated button. Do not forward Shift to prone or lock |
| History | Target 50 undoable actions per form with a documented memory budget |
| Collaborative editing | When enabled require the owner's acceptance per session. Keep it off by default |
| Disconnect expiry | A hider whose grace expires forfeits that life with the saved disguise. If all available seekers time out, abort to lobby without inventing a winner |
| Infection placement | Spawn the converted seeker at a safe map-defined seeker position without a new preparation phase. Their body remains where they fell |
| Scope of statistics | Use active hunt time. Count the first quarter-second retroactively on a qualifying exposure. Pauses add nothing |
| Test content | Keep a small playable diagnostics arena available separately until the production maps are installed |

### Acceptance checklist

Run automated tests for deterministic logic and use real client sessions for rendering, camera, audio, physics and input behavior. Record pass, fail or untested for each item. Include reproduction steps for failures.

| ID | Test | Required observation |
|---|---|---|
| 01 | Launch integrated and dedicated installations | Both start with the stated dependencies. A dedicated server loads no client-only code |
| 02 | Start normally with one player, then enter test mode | Normal start explains the roster issue. Solo test mode permits role and phase inspection |
| 03 | Set preparation to 180, 600 and 601 seconds | The first two work and 601 is rejected or clamped. Countdown never subtracts from the 600-second default hunt |
| 04 | Load an invalid map, then a valid external package | Safe lobby recovery, useful validation, preview and functioning release doors |
| 05 | Click a placed lantern, dropped lantern, item display, cow and player | Only the placed lantern and cow work. No original is removed |
| 06 | Paint a furnace front, back, top and underside separately | No mirrored faces. Other clients see live paint. Rotating the editor never turns the real disguise |
| 07 | Test stairs, slabs, fence masks, trapdoors, potted plants and animated limbs | Shape and attachment persist. Paint follows motion and stops precisely at the first face edge |
| 08 | Switch forms and return, then undo and redo | Type-specific painting and history survive. Separate legs and separate players never share paint |
| 09 | Use color picking in bright light and shadow, then toggle copy/paste and collaboration | Identical source texels sample identically. Disabled actions fail server-side. Enabled copies remain independent |
| 10 | Lock for under two seconds, then complete a lock and rotate | No early lock. One quarter turn per A/D press. Looking around changes no world orientation. W, S or jump unlocks |
| 11 | Attach a button to a wall, stand on a disguised stair and stack two hiders | Correct occupied volume. Removing a support safely releases dependent hiders |
| 12 | Change to a larger form under a ceiling and rotate into an occupied cell | Both invalid changes preserve the last valid state and paint |
| 13 | Hide as a small button and a non-solid flower | A precise hit works. A near miss or shot through cover fails. No invisible full-player hitbox |
| 14 | Zoom from third to first person, fire from behind a corner and crawl below furniture | No camera exploit. Rifle works while prone and blocked standing is deferred. Right-click never aims |
| 15 | Fire repeatedly in infinite and limited modes | Two-second cycle, one tracer per accepted shot, no miss penalty or world edits. Last-shot win ordering holds |
| 16 | Manually taunt at 55 seconds, with a second hider painting | Both still taunt at 60 seconds. The final ten-second warning appears above the hotbar. Range defaults to 32 |
| 17 | Shoot a hider mid-stroke with other players watching | Editor closes, correct final art survives, one paint burst and one original-skin high-force ragdoll. The body persists until round end |
| 18 | Test each elimination mode, including limited-ammo Infection | Follow camera cycles both ways, free mode respects bounds, converted seeker receives a full allowance. No body duplication |
| 19 | Reconnect a locked hider while alive, then repeat after being shot offline | Exact live state restored on the first run. Elimination retained on the second. No duplicate hitbox |
| 20 | Disconnect the only seeker and return before grace, then let another trial expire | All play clocks pause. Resume cleanly on return, end safely at 60 seconds on expiry |
| 21 | Remove host during a match and join an additional client | Correct host transfer, current settings preserved, newcomer spectates with synchronized paintings |
| 22 | Reproduce the overlapping exposure example and a fully occluded target | Five seconds for the example and zero behind the wall. No time for sub-threshold glances or spectator views |
| 23 | Finish a match, use Continue, then repeat without clicking | All final painted hiders appear together. Return on click or automatically at 30 seconds. Gallery matches results |
| 24 | Play two matches, including a paused game and a reload attempt | Correct reset of world, identities, equipment, history, bindings, cameras and bodies. Host settings survive |
| 25 | Inspect ordinary and minimal HUD, the waiting room and desk gallery at varied GUI scales | No overlap, unreadable controls, hidden prompts, through-wall outlines or unintended identity leaks |

**Final handoff.** Provide the runnable project and build output, installation order for server and players, exact dependency versions used, a concise first-match walkthrough, sample map and taunt-folder instructions, the test report and an honest list of remaining limitations. Keep the three production maps as separate future work.
