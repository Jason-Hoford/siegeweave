# Siegeweave art brief

20 SVGs needed, 11 optional. Save them in this folder under the names below. They become animated
RemoteCompose documents; the file names are the contract, and stand-ins with the same names are used until then.

## Overall look

**Heavy mining machinery on a frozen frontier, seen from directly overhead at dusk.** Think open-cast mine, not
space navy: riveted plate, hazard edges, winches, vents, work lamps. Chunky, practical, slightly toy-like, with
one bright energy glow per machine. Cold and industrial, so it looks nothing like Red Signal's orange Mars.

- **Ground (drawn by the game, no files needed):** near-black blue basalt with frost, and pale worn roadway.
  Art must read against dark blue-grey.
- **Bodies:** mid-to-light warm greys, so they lift off the ground. Both teams share the same machines.
- **Team colour:** one large, obvious area per machine, about a quarter to a third of it.
- **Readable at 30 pixels.** A unit is 25 to 60 px on a phone and there may be hundreds. Silhouette first: you
  should be able to name each one filled in solid black. Few, big shapes; no fine detail.

| Use | Colour |
|---|---|
| Outline, 4 px, round joins (2 to 3 px inside) | `#10151C` |
| Body light / mid / dark / deep | `#D9DDE0` `#9AA5AE` `#5F6B76` `#343D47` |
| Team colour (game swaps it to rival orange `#FF8A1F`) | `#2F9BFF` |
| Team colour, shaded (swapped to `#B3540A`) | `#1B5FA8` |
| Flux energy, minerals, lamps | `#5CF2C2` |
| Rich mineral | `#C58BFF` |
| Hazard accent, sparingly | `#F2C230` |

## File rules

- `viewBox="0 0 128 128"`, centred on (64, 64), transparent background. 128 units is one map tile; the core's
  128 units cover 2 x 2 tiles.
- **Straight overhead. Anything that moves or turns points up** (nose at the top). The game rotates it.
- Use only `rect`, `circle`, `ellipse`, `line`, `polyline`, `polygon` and `path`, with plain `#RRGGBB` fills
  and strokes and `opacity`. **No** gradients, filters, masks, clips, text, CSS, `<use>`, or transforms on groups
  (`rotate(a x y)` on a single shape is fine).
- Use the two team colours exactly as written: they are found by value and recoloured.
- Put moving parts in their own top-level `<g id="...">`, named as below. Groups can't be nested.
- No drop shadows, no damage or level versions: the game adds shadows, level pips, hit flashes and explosions.

## Needed

### Structures (fill the tile to about 112 units; they stand edge to edge to form walls)

| File | What it is | Groups |
|---|---|---|
| `barrier.svg` | Squat armoured block. Must look good in long rows; the quietest of the set | `base` |
| `sentinel.svg` | Basic rapid gun: twin short barrels on a round mount | `base`, `turret` |
| `scatter.svg` | Mortar: one wide, stubby barrel, shells racked round it | `base`, `turret` |
| `lance.svg` | Long-range rail gun: one very long thin barrel with a glowing slot | `base`, `turret`, `glow` |
| `drag_field.svg` | Slow field: a coil or gravity plate, plainly not a gun | `base`, `rotor`, `glow` |
| `interceptor.svg` | Anti-air: a four-cell missile rack or dish aimed at the sky | `base`, `turret` |
| `fabricator.svg` | Factory: open assembly bay with a moving arm and a hatch | `base`, `arm`, `glow` |
| `refinery.svg` | Furnace with a round intake mouth that swallows minerals | `base`, `rotor`, `glow` |

Turrets turn about (64, 64).

### Units (leave space round them; they overlap in swarms)

| File | What it is | Size | Groups |
|---|---|---|---|
| `skimmer.svg` | Fast and cheap: a small dart on skids. Seen by the hundred | 60 | `body`, `glow` |
| `bulwark.svg` | Slow armoured slab, wider than long, big front shield | 90 | `body`, `treads` |
| `breaker.svg` | Wall-smasher: huge tracked rig with a ram or drill in front. The biggest | 112 | `body`, `treads`, `drill` |
| `wisp.svg` | Flyer: thin wings or rotors, clearly airborne | 70 | `body`, `rotor` |
| `disruptor.svg` | Jammer: antenna ring on a light chassis | 76 | `body`, `rotor`, `glow` |
| `aegis.svg` | Shield carrier: domed projector on treads | 84 | `body`, `treads`, `glow` |

### The rest

| File | What it is | Groups |
|---|---|---|
| `core.svg` | Command core, 2 x 2 tiles: the thing both sides fight over. Bright reactor in the middle | `base`, `rotor`, `glow` |
| `ship.svg` | The player's engineering craft: a tug with a winch and two engines. The hero of the set. Make one clear canopy or stripe `#F4F7F9`; the game tints it to tell two pilots apart | `body`, `engines`, `glow` |
| `ore.svg` | Mineral: a cluster of glowing crystal, flux green | `rock`, `glow` |
| `ore_rich.svg` | Rich mineral: bigger, violet, a different outline from the other | `rock`, `glow` |
| `relay.svg` | Bridge console on the ground, with a lamp | `base`, `glow` |
| `bridge.svg` | One tile of bridge deck. Must tile edge to edge both ways (fill 0 to 128) | `base` |

## Optional, in this order

1. `logo.svg`: the Siegeweave wordmark as paths, 800 x 240. Idea: the letters' crossbars form a woven maze.
2. `launcher.svg`: app icon, 108 x 108, everything that matters inside the middle 66.
3. UI icons, 64 x 64, one colour (`#F4F7F9`), solid shapes: `ic_flux`, `ic_grab`, `ic_drop`, `ic_build`,
   `ic_switch`, `ic_launch`, `ic_upgrade`, `ic_recycle`.
4. `title_art.svg`: wide scene for the title screen, 1600 x 720: a lit maze of guns, a swarm pouring in.

## If you only do five first

`ship`, `skimmer`, `sentinel`, `barrier`, `core`. They are on screen all the time and set the style for the rest.

`standin/sheet.png` shows the current stand-ins in both team colours, large and at play size. To see yours: `python3 assets/tools/build_art.py --sheet`.
