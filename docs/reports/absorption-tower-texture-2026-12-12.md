# 吸収塔テクスチャ差し替え（0.50.1）

The owner supplied a contact sheet. From it, `absorption_tower/shell` and `absorption_tower/deck` (32×32) were resampled to native size (the median of each texel cell) and replaced. The original alpha was kept.

The new pipe tile differs from `transport/stainless_steel_pipes`, which 6 other models share. It is saved as `absorption_tower/pipes`, and only the absorption tower models point to it:

- large_absorption_tower
- base
- body
- cap
- stub

Other stainless pipes are unchanged.

## Checks

- The model JSON files parse.
- No in-game render was made for this change.
