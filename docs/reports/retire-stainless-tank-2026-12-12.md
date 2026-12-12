# Retire the stainless tank from play (0.52.19)

The stainless tank (`lidded_vessel`) is no longer obtainable. The block, block entity and item stay registered: the stirred
tanks (`StirredTankBlock extends LiddedVesselBlock`) share its logic, and tanks already placed in worlds keep working.

- Recipes: `lidded_vessel` and `stand_stainless_boiler` removed. `stirred_tank` takes an iron tank in the middle
  (7 stainless ingots, shaft, iron tank); `stainless_boiler` is crafted from an iron tank. Covered stirred tank unchanged.
- Creative tab: `lidded_vessel` removed. JEI: the item is hidden at runtime; the heat-only ("process heating") category's
  catalyst is the stirred tank.
- Heat-only processing: the stirred tank already runs it without a stirrer (same block entity, `module() == NONE`);
  covered by the existing `closedStainlessTankBurnsSulfurWithOxygenAtSuperheat` (1x1 covered stirred tank, no rotation).
- Advancements: `guide/vessel` and the root/facility icons now use the stirred tank; the facility advancement still fires for
  any formed `LiddedVesselBlockEntity`, which includes stirred tanks.
- Ponder: every stainless-tank scene is registered on `stirred_tank`; the scenes place stirred tanks; 32 structure files had
  their `lidded_vessel` palette entries renamed to `stirred_tank`. Scene ids, structure file names and the
  `ponder.*.lidded_vessel.*` lang key family are unchanged (ids only).
- Lang (ja/en/zh): player-facing texts now say stirred tank; the block-name key `block...lidded_vessel` is kept.
- Gametests: crafting tests expect the iron-tank recipes and no stainless tank recipe; the survival audit lists
  `lidded_vessel` as legacy-only and uses the stirred tank for stirred/heated routes. 671/671 pass.
- Not checked in game: the converted Ponder scenes (3x3 stirred tanks show the stirrer bore).
