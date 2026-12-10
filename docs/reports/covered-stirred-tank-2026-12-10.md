# Covered stirred tank and the open tank's venting (0.43.0)

Request: add a stirred tank with a lid, and let gas leak naturally out of the one without a lid.

## Changes
- New block `covered_stirred_tank` (蓋付き撹拌槽 / 带盖搅拌槽) with its own block entity type, so it never joins a plain stirred tank.
  Recipe: stirred tank + stainless steel plate (shapeless). Same models, Ponder scenes, JEI catalyst, display source, gas pass-through and wear rules as the stirred tank.
- `LiddedVesselBlockEntity.open()` is now true for the plain (uncovered) 3x3 stirred tank. This reuses the open-hatch rules:
  atmospheric pressure, gas input refused, gas lighter than air released by `vent()` (heavier gas settles up to the volume),
  steam vented to the air, gas ports closed. `batchGasLimit()` is unlimited when open, so process gas (e.g. steam from crystallisation) no longer blocks the batch with `gas_full`; it leaves through the bore.
- Covered tank: `open()`/`openTop()` false, no hand loading or thrown-item catching through the roof. A bolted lid plate (`stirred_cap_covered.png`, from `generate_lidded_vessel.stirred_cap(True)`) is rendered over the bore, and the top layer gets a 2 px octagonal lid collision.
- Goggles keep showing the process status of the open stirred tank (the HATCH reason stays for hinged hatches only).

## Tests
- Gametests that need a closed gas space now build the covered tank; open-top tests (hand bucket, thrown items, 40 px opening shape) keep the plain one.
  The poured-sulfate test now expects its steam to leave through the open bore.
- New `theOpenStirredTankLetsItsGasOutAndTheCoveredOneKeepsIt`.
- `runGameTestServer`: all 677 required tests passed.
- In-game screenshot: both tanks with stirrers side by side; the covered one shows the lid plate.
