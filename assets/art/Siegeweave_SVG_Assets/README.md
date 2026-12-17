# Siegeweave — Frozen Frontier SVG art pack
31 standalone SVG assets: 20 required gameplay sprites and 11 optional identity/UI/title assets.

- Gameplay viewBox is 0 0 128 128; anchor at (64,64). Core is rendered across 2 × 2 tiles.
- Units face north; rotate the complete sprite about the anchor at runtime.
- Draw groups in their file order, identified by id. Treads are deliberately drawn behind hulls.
- Turret rotation pivot is (64,64). Rotate lance's glow together with the turret; modulate glow opacity independently.
- Suggested rotor/arm pivots are in asset_manifest.json. The controller may implement treads using a subtle travel/strobe effect; no keyframes are baked in.
- Swap the exact #2F9BFF and #1B5FA8 values for opponent orange #FF8A1F and #B3540A. The engineering ship uses #F4F7F9 on the canopy for pilot identification.
- Transparency and external shadows are left to the game; no gradients, raster images, clip paths, masks, nested groups, scripts, CSS or embedded fonts. Optional title artwork intentionally includes its own opaque terrain.
- Single-shape rotation is used for radial components. If needed, flatten these rotations when translating to Remote Compose.
- All graphics were rendered and structurally checked against the brief. They have not been imported into the actual Remote Compose character engine.
