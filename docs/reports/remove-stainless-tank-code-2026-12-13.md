# Remove the stainless tank from the code (0.52.20)

Follows 0.52.19 (unobtainable). The `lidded_vessel` block, item and block entity type are gone; its logic now lives in the
stirred tank, which it used to be the base of.

- Java: `LiddedVesselBlock` merged into `StirredTankBlock`; `LiddedVessel*` classes renamed to `StirredTank*` (block entity,
  CT behaviour, interior, renderer, window model, item, gametests, Ponder scenes). `CETransport` drops `LIDDED_VESSEL`/`_ENTITY`
  and adds registry aliases `lidded_vessel -> stirred_tank` (block, item, block entity type) so old worlds load them as stirred tanks.
  `stirredType()` is always true now. ProductionMonitor tracks the stirred tank types instead of the removed type.
- Resources: textures `block/lidded_vessel/` -> `block/stirred_tank/`; the 42 shared models -> `models/block/stirred_tank/parts/`;
  stainless-only blockstate, item model, loot and pickaxe tag entry deleted; the stirred tank item models no longer parent it.
  Facility advancement `facilities/lidded_vessel` -> `facilities/stirred_tank`. Ponder structures `plant/lidded_vessel*` ->
  `plant/stirred_tank_vessel*`; lang keys `*lidded_vessel*` -> `*stirred_tank_vessel*`, `stainless_tank_sulfur` -> `stirred_tank_sulfur`.
- Tools: generators renamed/updated to the new paths and ids (`generate_stirred_tank_vessel*.py`); stainless-only outputs removed;
  `update_stirred_tank_ponder.py` (stainless -> stirred conversion) deleted. Generators were not run.
- Gametests: tests that placed the stainless tank use the covered stirred tank. Removed: the stirrer-idles-on-a-stainless-tank test
  and the 3x3 hatch test (a 3x3 stirred tank has a bore, no hatch); trimmed hatch/capacity checks that only held for the stainless
  tank; the four-high stacking test now checks the stirred tank's three-high limit. 669/669 pass.
- Checked in game: 3x3, 2x2 and 1x1 covered stirred tanks render with all textures (fixed texture paths that had been pointed
  at the model `parts/` folder).
