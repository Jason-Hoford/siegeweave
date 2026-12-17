# SIEGEWEAVE

**Build the maze. Unleash the swarm.**

## Game design and implementation plan — v0.1

**Status:** Proposed specification for a playable prototype. All numbers are starting parameters, not validated balance targets. Name is a working title; trademark and storefront availability have not been checked.

## 1. Vision

Siegeweave is a top-down science-fiction action strategy game for one or two players on phones. Two engineering pilots share a command core on an industrial frontier, gather minerals, reshape the battlefield with defensive installations, manufacture autonomous offensive units and coordinate assaults against an AI-controlled rival core.

The inspiration is the combination of active resource gathering, player-built mazes, simultaneous defense and offense, and accumulating armies found in Comet Crash. Siegeweave will use original art, maps, terminology, characters, unit designs and implementation. Its identity emphasizes industrial engineering, energy networks and team-directed logistics rather than reproducing the original game.

**Design promise:** A player is never merely watching a tower defense wave. There is always a useful choice to make: harvest, build, strengthen, scout, coordinate, manufacture, attack or recover.

## 2. Product scope

| Area | MVP target |
|---|---|
| Platform | Android first; architecture portable to iOS or desktop |
| Players | Two cooperative players on separate phones, or solo |
| Match | Shared allied core vs. one AI opponent |
| Orientation | Landscape, freely panning top-down camera |
| Match length | 8–15 minutes initially; no hard timer |
| World | 48 × 30 tiles, 1 tile = 1 simulation distance unit |
| Graphics | Original 2D/2.5D industrial sci-fi; direct overhead readability |
| Simulation | 30 fixed ticks/s; 60 FPS rendering target |
| Multiplayer | LAN over Wi-Fi first; internet relay later |
| Controls | Ship movement with floating thumb stick, contextual build/action controls |
| Victory | Destroy enemy command core before the allied core is destroyed |
| Prototype visuals | Procedural materials, vector/instanced sprites, minimal original sound effects |
| Authoring | Data-driven maps, structures, units and AI profiles |

### Non-goals for MVP

PvP, online matchmaking, monetization, complex character progression, detailed narrative, Internet NAT traversal, 3D world geometry, cloud services, and a complete campaign. Keep these outside the initial build until the two-player loop is proven enjoyable.

## 3. Match loop and victory conditions

1. Start with an allied command core, two engineering craft and a shared resource reserve. The opposing AI has a core and equivalent opening infrastructure, adjusted by difficulty.
2. Fly toward mineral deposits and transport them to refineries; receive Flux when processed.
3. Use Flux to build defenses, factories, refineries and supporting infrastructure; construct winding ground paths and defend against raids.
4. Factories accumulate reserve units over time. Assign factories to different unit classes.
5. Launch an army, choosing the composition and percentage of reserve to commit. Units navigate autonomously toward the hostile core or temporary assault objective.
6. Defend and expand while the army is deployed. Repair, upgrade, recycle or replace structures as needed.
7. Coordinate a decisive breakthrough. A core that reaches zero HP ends the match; simultaneous destruction in a tick is a draw.

Players must not win merely by surviving. Enemy pressure must remain meaningful after early attacks are defeated, and an overly defensive strategy should eventually lose economic initiative. If neither side makes progress, the value of contested resources increases in later match stages (tune in playtests).

### Initial match parameters

| Parameter | Initial value |
|---|---:|
| Core HP | 1,000 |
| Starting shared Flux | 300 |
| Starting passive income | 2 Flux/s per team |
| Ship HP | 100 |
| Ship speed | 5 tiles/s |
| Loaded ship speed | 3 tiles/s |
| Respawn delay | 8 s |
| Construction radius | 2.5 tiles |
| Resource deposit yield | 60 Flux |
| Refining duration | 3 s |
| Active unit cap | 1,000 global (performance target) |
| Reserve cap | 300 per team initially |
| Core size | 2 × 2 tiles |
| Standard building footprint | 1 tile |

Use the same economic baseline for solo/co-op testing at first, then tune by player count. Avoid doubling the opening economy just because two people are present.

## 4. Battlefield model

- A tile map stores terrain cost, blocked cells, construction availability, structure references, owners and optional features such as bridges.
- World positions use continuous coordinates; structural footprints are aligned to tile boundaries.
- Ground navigation uses four-connected neighbors for the initial prototype. No diagonal corner cutting. A core has clear adjacent ingress cells that serve as assault goals.
- Engineering ships and air units ignore most ground obstacles, but remain bounded by the map and vulnerable to appropriate weapons.
- Terrain provides fixed natural chokepoints. Neither side may completely wall off a ground route from each core's exit to the other core's ingress.
- Walls and infrastructure have meaningful path-blocking effects and can be destroyed. Define exceptions explicitly: air units can ignore ground occupancy, and core tiles are never normal traversable cells.
- Placement uses a preview: cost, footprint, range and the predicted ground route. Valid = green; invalid = red with a reason. Revalidate against authoritative state at commit.
- Initially allow building anywhere within the ship's radius except forbidden tiles and occupied unit cells; a later territory mechanic may require powered construction sites.

### Original strategic mechanics (after MVP)

1. **Switchable bridges:** power relays enable or disable neutral crossings for both sides. Any change must preserve at least one legal ground route per core pair. Bridges reconfigure battles without changing the entire map.
2. **Relay networks:** a forward relay links defensive facilities into a local repair/protection field, encouraging defendable logistics rather than isolated towers.
3. **Contested deposits:** rich mineral sites emerge near the frontier, rewarding well-timed expansion instead of endless turtling.

These are differentiators. Implement bridges first after the core game is working; avoid introducing all three simultaneously.

## 5. Player craft and resources

Each pilot independently controls an engineering ship with movement, construction, salvage, mining and an inspect/upgrade action. Ships can be destroyed by compatible enemy weapons; they respawn at the allied core after eight seconds. The match continues while either pilot is respawning. A destroyed ship drops its carried deposit at the destruction position; avoid permanent player loss.

### Flux economy

- Each team shares one wallet. A small passive income prevents deadlock after a poor start.
- Neutral deposits appear in authored spawn zones at scheduled or seed-driven intervals. At most a configurable number of unclaimed deposits exist at once.
- A ship within collection distance can tether a deposit (one deposit per ship). Bring it within the intake radius of an allied refinery. An accepted deposit is processed, then its Flux is credited once.
- No hidden currency generation from pickups: debit/credit events are recorded by the simulation.
- Upgrades cost Flux. Recycling refunds 50% of the original building and paid upgrade costs, rounded down; first exclude destroyed structures and prohibit sale during the destruction event.
- Two players always see the same authoritative wallet. Simultaneous transactions are resolved in ordered simulation ticks; invalid purchases receive a rejection and never overdraw the account.
- Later add short-lived reservations for large purchases only if accidental shared-wallet conflicts prove frequent.

## 6. Structures and balancing data

Starting fields: id, cost, footprint, build duration, HP, attack range, attack cooldown, damage, target mask, area radius, upgrade costs, icon, rendering parameters. Keep all values in JSON or equivalent data tables, not scattered magic constants.

| Structure | Cost | HP | Range | Base effect |
|---|---:|---:|---:|---|
| Barrier | 15 | 180 | — | Cheap ground-path blocker; no weapon |
| Sentinel | 50 | 100 | 3.0 | 6 damage every 0.30 s; ground only |
| Lance | 120 | 110 | 5.0 | 55 damage every 2.0 s; ground only |
| Scatter | 100 | 110 | 3.5 | 14 area damage every 1.1 s; ground radius 0.75 |
| Drag Field | 75 | 90 | 2.5 | Ground speed × 0.60; strongest slow wins |
| Interceptor | 90 | 100 | 4.0 | 12 damage every 0.65 s; air only |
| Fabricator | 150 | 150 | — | Produces selected unit into shared reserves |
| Refinery | 80 | 140 | 1.5 | Processes mineral deposits |
| Shield Relay (post-MVP) | 125 | 130 | 2.5 | Regenerating shared protection within range |

MVP structure subset: Barrier, Sentinel, Scatter, Drag Field, Fabricator and Refinery. Add specialised air/armour interactions after the core loop is fun.

### Combat rules

- Structures auto-target valid enemy units, ships and (where allowed) structures. Target masks must specify ground/air/structure/core. Initially, weapon turrets prioritize hostile mobile units nearest their defended core, then structures if no mobiles are in range.
- Calculate damage in simulation ticks; visual projectiles may interpolate without affecting hit outcomes. Use explicit timed hit events for weapons where projectile travel matters; do not let rendering decide damage.
- Upgrades: level 2 costs ~0.8× original cost and improves main effectiveness by ~50%. Level 3 costs ~1.2× original and unlocks a defined specialty. Test HP, DPS, area and production modifiers independently.
- Placement initially instant after validation, with a brief cosmetic construction effect. Introduce actual build time only if forward construction is too strong. Revalidate when any future queued structure completes.
- Enemy structures can be attacked and destroyed. Recompute routes after topology changes. No damage to allied structures unless a later game mode explicitly introduces friendly fire.

## 7. Army production and assault rules

| Unit | HP | Speed (tiles/s) | Production | Core impact | Function |
|---|---:|---:|---:|---:|---|
| Skimmer | 20 | 3.5 | 1 s | 6 | Fast, inexpensive ground swarm |
| Bulwark | 150 | 1.1 | 5 s | 18 | Absorbs incoming fire |
| Wisp | 35 | 3.0 | 3 s | 8 | Airborne bypass; post-MVP |
| Disruptor | 60 | 1.8 | 6 s | 4 | Suppresses nearby hostile towers; post-MVP |
| Aegis | 100 | 1.3 | 8 s | 6 | Supports adjacent allies; post-MVP |
| Breaker | 250 | 0.8 | 12 s | 35 | Attacks opposing structures along assault line |

Prototype with Skimmer, Bulwark and Breaker. Production requires the factory construction cost (no per-unit Flux charge initially); later add a modest production cost if mass factory spam dominates. Factories stop cleanly at the shared reserve limit and resume when capacity becomes available. Changing factory class discards or resets incomplete production rather than allowing progress transfer exploits.

### Deployment

- The reserve is per team; the army panel shows current counts by type. Each pilot can request deployment; the host validates available units and the global active cap atomically.
- Deploy 10–100% or set counts per class. Preview exact counts and total. Reserve deductions and scheduled spawns are one authoritative transaction; if capacity is insufficient, reject with a useful message rather than silently losing units.
- Units enter via clear allied core staging cells at a controlled spawn cadence. They follow the selected valid objective flow field. The first implementation uses an enemy core objective only.
- Most ground units rush the core rather than stopping to individually attack every structure. Breakers may attack a nearby blocking/hostile facility, then resume pursuit. Reaching an enemy core ingress cell triggers one impact event and consumes that unit.
- Anti-air towers counter Wisp formations. Area weapons counter dense swarms; heavy units absorb many rapid low-damage hits; high-damage Lance weapons counter armour. Support effects have caps and cooldowns to avoid permanent shutdowns or invulnerability.
- If all units of a wave are destroyed, production continues. Preserve meaningful reserves and recovery options after a failed assault.

## 8. Two-player cooperation and mobile UX

Both pilots have equal capabilities, can act anywhere, and share core health, resources, factories and tactical knowledge. They naturally divide work: one develops the defensive geometry, another gathers resources or prepares the counterattack. The game must remain enjoyable if their roles change spontaneously.

### Landscape HUD

- Top: allied/enemy core health, shared Flux, connection indicator, minimap.
- Center: unobstructed battlefield, teammate ship marker and tactical pings.
- Lower left: floating movement joystick; allow mirrored controls for left-handed players later.
- Lower right: contextual harvest/build/upgrade button.
- Bottom strip: selected building palette, cost, placement mode, army button.
- Army panel: reserve counts by class, deployment amount, ready/launch control, committed counts.
- Camera: follow craft by default; manual pan/pinch zoom disengages follow; recenter button resumes. Each player has an independent camera.

### Touch interaction requirements

1. Touch a building palette button to enter a selected building mode (do not spend resources yet).
2. The placement ghost follows a tile cursor near the ship; tap Build to confirm. Invalid placements explain the rejection (blocked path, occupied, out of range, insufficient Flux).
3. Drag-placement can queue several adjacent barriers/towers in a later iteration; validate each placement independently.
4. Tap a friendly structure to inspect/upgrade; confirm salvage to prevent accidental deletion.
5. Harvest button appears when an eligible deposit is near; tap to tether/drop. No requirement to hold multiple buttons while navigating.
6. Tap a minimap/ground position in ping mode for target, resource or help markers. Pings expire and are rate limited.
7. Attack panel is not modal to the entire team. A coordinated launch can be proposed and confirmed by both players, with a short countdown; optional post-MVP. Immediate solo launch remains available.

Controls must be tested on actual phones with both thumbs. Keep essential buttons reachable, large, and never cover the player's ship or key tactical information. Prioritize color-independent symbols and shape silhouettes in addition to blue/orange affiliation colors.

## 9. Software architecture

Keep simulation independent of UI, network and rendering so deterministic tests, headless AI games and future ports remain practical. Suggested Android-first implementation is Kotlin/JVM, with primitive or packed arrays for hot simulation state, a GPU-backed renderer for entities/terrain, and a thin UI layer. Use Remote Compose for HUD, menus, lobby and tactical panels if integration is convenient; keep the high-frequency simulation and entity rendering decoupled from RC document generation. Benchmark whether RC can also render the battlefield efficiently before committing to that choice.

```text
siegeweave/
  sim/            # fixed tick, world state, rules, economy, combat
  navigation/     # occupancy, connectivity, flow fields
  ai/             # budgets, planning, attack selection
  protocol/       # commands, snapshots, encoding, versioning
  transport/      # LAN discovery, host/join, session management
  renderer/       # terrain, sprites, particles, camera, effects
  ui/             # touch input, HUD, build/army panels, lobby
  content/        # original maps and balanced JSON definitions
  tests/          # headless simulation, network, perf, replays
```

### Simulation tick order (fixed 30 Hz)

1. Collect and validate ordered player/AI commands; apply atomic economy/placement transactions.
2. Rebuild navigation only when grid topology changed.
3. Advance movement, harvesting/refining, production and spawn schedules.
4. Update combat targeting and hit events; apply damage in a stable order.
5. Resolve destruction, refunds if eligible, ship respawn and core outcomes.
6. Publish immutable render/network state and events.

If combat destroys a route-blocking structure, its navigation change is applied at the next tick before moving. A fixed tick and seeded PRNG allow reproducible headless tests. Deterministic lockstep across all platforms is not required for authoritative-host networking; record ordered commands and seeds to support repeatable replays on the same simulation version. Clamp frame catch-up work and avoid per-tick allocations in hotspots.

### Navigation implementation

For each ground objective, generate a reverse BFS distance field over walkable cells (Dijkstra if terrain weights are introduced). Store a preferred lower-distance neighbor per cell; all same-destination units share the field. The goal set is valid core ingress cells, not blocked core cells. Validate a hypothetical placement with an occupancy copy or reversible edit and verify both cores have a required route; discard invalid placements without mutating world state. Recompute all affected fields after committed topology edits, batch when multiple edits occur in one tick. Use continuous steering with small spatial-hash separation to avoid overlap. Air units can steer directly using a separate navigation mask. Debug overlay: distances, arrows, invalid cells, active target and unreachable units.

### Combat and rendering scale

Use a uniform spatial hash for nearby target queries and separation. Avoid N × M target scans. Keep render effects independent of hit logic; pool or reuse projectile visual records and particle buffers. Build terrain in a cached mesh or procedural shader, draw sprites or instanced quads with atlas batching, and cull offscreen objects. Prefer strongly distinguishable silhouettes and readable health/status effects over geometric detail. Draw the same shape for a unit at all zoom levels, with simplified icons when very small.

## 10. Multiplayer protocol

A local player hosts the authoritative simulation; the guest sends intent commands. Host and guest each control one craft. The host validates player ownership, ranges, cooldowns, expenses, and allowed targets. A solo game uses the same simulation and input commands without network transport. Begin with a simple reliable LAN connection (TCP/WebSocket if appropriate for the chosen platform). Measure latency and head-of-line blocking before adding an unreliable snapshot channel; preserve reliable lifecycle messages. Internet connectivity, authentication and relay infrastructure are separate later work.

```text
Command { protocolVersion, sessionId, playerId, sequence, requestedTick, kind, payload }
Kinds: MOVE, BUILD, UPGRADE, RECYCLE, TETHER, DROP, SET_PRODUCTION, DEPLOY, PING
HostAck { sequence, accepted, appliedTick, rejectionReason? }
Snapshot { tick, worldVersion, wallet, cores, structures, ships, reserves, changedUnits }
Event { tick, eventId, kind, payload }
```

- Use fixed-width, quantized positions for compact state if desired. Validate a simple full snapshot first; add delta updates/entity masks and interpolation if measured traffic requires it.
- Send movement intent at ~15–20 Hz and reliably send zero movement on release; host times out stale movement. Render remote entities by snapshot interpolation; predict local spacecraft movement and reconcile with host corrections. Do not predict irreversible purchases or damage outcomes as confirmed before acknowledgement.
- Start snapshots at 10 Hz, test 10–20 Hz. Send initial state and occasional complete keyframes; include tick ordering and session/protocol version checks. Avoid dependence on a player's UI rendering cadence.
- Lobby: Host creates session, join via local discovery or manual IP/QR fallback. Verify discovery permissions/platform limits on devices. Paused match on guest disconnect with a bounded reconnect window (e.g. 30s), then allow host to continue solo or quit. Rejoin receives authoritative world and resumes control.
- Test wrong/outdated versions, duplicate/reordered commands, stale commands, connection loss, spending races, invalid placement and disconnect during deployment. Never trust guest-provided resource totals or positions.

## 11. AI opponent

Use the same construction, resource and production rules as players. For initial AI, give it predictable plans and explicit difficulty parameters, not hidden omnipotence.

Every 1–2 seconds it estimates resource income, reserve counts, core health, defensive path length, exposed sections and enemy unit composition. An AI policy generates legal commands for one or more of these goals:

- Maintain minimum defensive strength around its core; choose tower sites that extend path length and improve coverage.
- Harvest with its own engineering craft and secure accessible deposits.
- Build at least one working factory once it has a safe opening.
- Produce unit mixes based on available classes and known enemy defenses.
- Commit a raid when reserves reach a threshold; save a minimal defensive/economic reserve.
- After failure, adjust composition or exploit alternative routes instead of repeating the identical strategy forever.

Difficulty: easy AI has slower decisions and a lower army cap; standard uses the shared rules; hard adds stronger planning and faster responses. Additional personalities (aggressor, architect, industrialist, swarm) are authored weighting profiles. Avoid changing unit mechanics across difficulty modes. Seeded randomness creates variety while keeping test cases reproducible.

## 12. Maps and campaign progression

Author all level geometry from scratch. Maps should be small data files with explicit core positions, terrain costs, resource spawns, initial structures, AI profile, available unit/structure types and difficulty parameters. Run a headless map validator: spawn cells legal, routes valid, resource economy attainable and no invalid structure intersections.

| Mission | Teaches |
|---|---|
| 1. First Outpost | Flight, tethering, refining, first turret |
| 2. The Bend | Paths and maze construction |
| 3. Counterstrike | Factories, reserves and attack timing |
| 4. Crosswind | Air threats and counter-units (when added) |
| 5. The Divide | Contested deposits and coordinated expansion |
| 6. Relay Junction | Switchable bridge tactics |
| 7. Twin Foundries | Asymmetric logistics and an adaptive enemy |

Use only one original skirmish map initially. Add tutorial and missions after the vertical slice succeeds. Each subsequent level should add a new tactical problem, not primarily multiply enemy HP.

## 13. Development milestones and acceptance gates

Use gates rather than fixed deadlines; estimates depend on reuse of existing Android/RC components. Approximate solo-developer effort ranges are working guesses for a first implementation, not commitments.

| Milestone | Deliverables | Exit condition |
|---|---|---|
| M0 — Headless rules (2–4 days) | Grid, command cores, tick, entity store, data schema, tests | Same seeded test/replay yields same result on same build; victory/defeat works |
| M1 — Mobile flight and construction (3–5 days) | Camera, joystick, mineral transport, wallet, build ghosts, structure placement | Ship movement responsive; valid placement succeeds; invalid placement never spends Flux |
| M2 — Navigation and defense (3–6 days) | BFS flow fields, blockers, enemy spawner, towers, projectiles, core impacts | Live route changes correct; fully blocked routes rejected; 200 moving units render smoothly on target phone |
| M3 — Offensive vertical slice (4–7 days) | Fabricators, reserve controls, three ground units, simple AI economy and attacks | Solo player can finish a complete 8–15 min match through defending and attacking; no required debug tools |
| M4 — Two-phone co-op (4–8 days) | Host/join, command protocol, interpolation, shared wallet/reserve, pings, reconnect | Two real phones complete multiple matches; purchases and launches never diverge; host handles guest loss |
| M5 — Tactical depth (3–7 days) | Improve AI, upgrades, balance, additional maps, original bridge or relay mechanic | At least two distinct winning strategies demonstrated; both players remain useful across a full match |
| M6 — Polish and performance (3–7 days) | Art pass, audio feedback, settings, profiling, tutorial, UI accessibility | 60 FPS target on baseline test hardware with normal load; no crash or runaway memory during 30 min soak; 1,000-unit stress test characterized |

Estimated initial prototype: roughly 23–44 developer days, highly dependent on current libraries and implementation quality. Stop at M3 if solo core strategy is uninteresting; stop at M4 if cooperative gameplay is not an improvement, then revise the systems before adding content.

## 14. Testing and instrumentation

### Automated functional checks

- Same map seed and ordered commands reproduce results on the same build.
- BFS returns correct distances and all arrows point toward a reachable goal; completely blocked placements are rejected; recycle/destruction restore route connectivity.
- Wallet never negative. Two simultaneous purchases when funds cover only one yield exactly one successful transaction.
- Resource deposits cannot be credited twice, even with interrupted tether/refinery events.
- Units entering a core are consumed and apply damage exactly once. Core defeat stops new gameplay commands. Both cores destroyed in one tick resolves to draw.
- Production pauses at reserve capacity and restarts; deployment preserves reserve/active/spawn counts and handles cap rejection.
- Upgrade/sale/destruction cannot create resources or upgrade a missing structure; invalid client messages do not mutate state.
- Guest receives authoritative state after reconnect. Duplicate commands do not execute twice. Host/guest views agree on core HP and wallet after latest acknowledged state.
- A 30-minute headless simulation without player input produces no invalid positions, NaN values or unexpected stuck entities.

### Performance targets and measurements

Test on a representative device (Pixel 7a or similar baseline) and a higher-end Pixel. Verify actual performance; these are goals, not guarantees.

- Normal play: 200–500 active units, 60 FPS target, p95 frame time near 16.7ms or better; log p50/p95/p99 frame and simulation time.
- Stress: 1,000 active units, no simulation backlog, record frame rate, memory allocation, network throughput and thermal behavior.
- Worst case: multiple placements that trigger route rebuilds while armies are moving; no visible long freezes. Profile first and consider batching or bounded placement frequency.
- LAN tests: baseline, synthetic 100ms latency, jitter and dropped/reordered messages if using datagrams. No negative currency or duplicated actions.

Record match duration, expenditures by category, unit production and survival, base damage over time, resource collection, time spent idle per player, invalid placement rate, and army deployment history. Retain locally for development rather than collecting player telemetry by default.

### Playtest questions

- Can two players naturally split work without explicit assigned roles?
- Do they communicate or coordinate without prompting?
- Does a defensive maze produce a visible tactical payoff?
- Is choosing when to release armies a difficult and interesting decision?
- Can losing a large assault be recovered from, or does it create a boring irreversible outcome?
- Do players understand why a placement, attack or purchase failed?
- Does the game reward more than one winning strategy?
- When a match ends, do both players want to play again?

## 15. Risks and decisions to revisit

| Risk | Mitigation |
|---|---|
| Defensive stalemates | Contested resources, viable siege/air counters, economy escalation after sustained stagnation |
| Tower maze shape becomes solved | Varied authored terrain, bridge mechanics, alternative AI styles |
| Mobile screen too crowded | Camera zoom, contextual UI, unit silhouette, visibility hierarchy |
| Shared resources frustrate teammates | Authoritative transactions, visible recent spend, optional resource reservation |
| Slow navigation updates | Small grid, reverse BFS, batch committed edits and profile before optimizing |
| Excess entity/network cost | Packed simulation arrays, spatial hash, instanced graphics, interpolation and delta compression only when needed |
| AI cheating feels unfair | Shared rules, visible production/harvest, explicit difficulty modifiers |
| Scope creep | Exit criteria for M0–M6; defer PvP, Internet service, content and cosmetic features |
| Existing game resemblance | Original name, visual identity, maps, units, world and differentiated logistics/bridges |

## 16. Immediate implementation checklist

- [ ] Initialize project, source modules and build/test workflow.
- [ ] Implement map loader, entity IDs, fixed tick and command dispatcher.
- [ ] Create one 48 × 30 original test map with two cores and legal ground routes.
- [ ] Implement BFS distance field, hypothetical placement validation and debug visualization.
- [ ] Add two independently controllable engineering craft, camera and simple touch HUD.
- [ ] Add mineral collection, refinery, wallet and atomic building purchases.
- [ ] Implement barriers, Sentinel and Scatter, enemy ground units and core impacts.
- [ ] Add Fabricator, three unit classes, reserve counts and army deployment UI.
- [ ] Implement a basic AI resource plan, defense and staged counterattack.
- [ ] Complete one solo match; playtest defensive geometry and attack dynamics.
- [ ] Add LAN host/join and authoritative guest input/state protocol.
- [ ] Complete a match with two phones; profile and revise touch UX.
- [ ] Add upgrades, bridge mechanic, AI variety and a small original campaign.

## 17. Definition of MVP done

Two people can launch the application on two phones, join a local cooperative session, fly independently, collect shared resources, build a legal maze, repel an opponent, accumulate and deploy multiple kinds of units, and finish a match by destroying either command core. Both players see consistent game state. Losing a craft does not eliminate a player. The game is responsive at normal load, can recover reasonably from a guest disconnect, and at least two different play styles can defeat the AI. Original visual assets and content are sufficient to distinguish the game from its inspiration.

Do not mistake a large feature list for a finished game. The decisive benchmark is a fun, repeatable two-phone tactical match.
