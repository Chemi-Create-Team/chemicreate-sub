# ガス検知器・ガス回収ダクトの削除（0.50.0）

Owner request: delete the gas detector and the gas recovery duct. The gas mask and filter, gas clouds, the toxic gas and acid burn effects, and raw process gas are kept.

## Deleted

- **Code:** `GasDetectorBlock`, `GasRecoveryDuctBlock` and `GasRecoveryDuctBlockEntity`. Their registrations in `CESafety` went too: block items, the block entity type, the capability hook, and the now-empty BLOCKS and BLOCK_ENTITIES registers.
- **Assets:** blockstates, models and textures for both blocks.
- **Data:** recipes, loot tables and the pickaxe tag entries.
- **Ponder:** the tutorials `industrial_gas_monitor` and `process_gas_recovery`, their `.nbt` files, their lang keys, and the `steamRecovery` scene.
- **Gametests:**
  - `IndustrialGasSafetyGameTests` (the whole class)
  - `ProcessGasRecoveryGameTests`: `fanRecoversFiniteSteamBehindAnOpenIntake` and `legacyDuctChargeStillWashesInTheAbsorptionTower`
  - `ToxicGasGameTests`: `aDetectorSensesAnUnseenGasButNotThroughAWall`

## Changed

- **`guide/gas_safety` advancement:** now triggers on the gas mask or the relief scrubber.
- **`toxic_gas` ponder:** step 3 no longer mentions the detector.
- **Lang:** 42 keys removed by hand from en_us, ja_jp and zh_cn.
- **Generator sources:** the references were dropped. The generators were not run.

## Old worlds

There is no legacy mapping. `CELegacyIds` only remaps renamed blocks, so placed detectors and ducts disappear from existing worlds.

## Checks

- `compileJava` passes.
- Core gametests: 667 complete, all pass. That is 671 minus the 4 removed tests.
