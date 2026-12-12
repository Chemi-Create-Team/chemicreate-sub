# High-pressure separator: same octagonal tank as the gas tank container (0.51.1)

## Change
- `HighPressureSeparatorBlock` extends `GasTankContainerBlock` again and so takes over its 0.51.0 rules: frameless regular-octagon shell with dished heads, square sections 1×1 to 5×5, any length, lying along X/Z or upright.
- `HighPressureSeparatorBlockEntity` drops the fixed-size overrides (max width 3, lengths 2/5/7, own shaped/complete, incomplete goggle line).
- Ports: the steam outlet (UP) is on the top layer, which is the tank's height for an upright separator and its width for a lying one; water (DOWN) stays on the bottom layer, inlet on the sides.
- Its item is a `GasTankContainerItem`, so a block placed on an upright separator fills the whole layer.
- Assets from `tools/generate_high_pressure_separator.py` (rewritten on the new gas tank generator; blue-grey vessel steel with a sight glass and hazard band on the shell): 220 models, block state, item model, textures (frame.png, casting.png deleted), Ponder scene. Guide step_1 text (en/ja/zh) edited by hand.

## Checks
- `runGameTestServer`: all 669 required tests pass; the separator tests now cover a lying 1×1×2 split and an upright 2×2×3 with the steam outlet only on its top layer.
- In-game view of separators at 1×1×3, 2×2×4, 4×4×2 lying and 3×3×3, 5×5×2, 1×1×1 upright.
