# Iron tank: 2 px walls (0.52.16)

- `tools/generate_iron_tank.py` writes the 24 `models/block/iron_tank/` models from Create's fluid tank models (Create jar given as
  argument): wall planes 1 → 2 px and 15 → 14 px like the stainless tank, glass moved to the middle of the wall (1 / 15), and the
  1 px thickness faces' UVs widened to 2 px. Cullfaces are kept, so walls between connected blocks still vanish.
- The walls' inward faces use the stainless tank's side (`tank/ammonia_separator`, texture `#s`); the outer faces keep the iron
  sheet with Create's connected textures.
- `iron_tank_inner` and `iron_tank_inner_connected` (ceiling underside and floor) were recoloured to the stainless side's
  per-channel mean and spread so they sit with the stainless walls.
- Checked in game (single and 2×2×3 tanks). Models and textures only; gametests not rerun.
