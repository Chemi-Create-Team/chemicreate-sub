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

## 0.50.2 — 2枚目のシートを反映

The owner sent a revised sheet. Tiles were resampled the same way as before. Alpha comes from the sheet background: pixels close to (40,40,44) are transparent.

- **Replaced:**
  - Absorption tower: shell (a new riveted design with a lower flange band) and deck (a new manway ring).
  - Cooling tower: wet_end_sheet(_connected), wet_zinc, wet_case_steel, fan_deck_side, fan_deck_corner, exhaust_cowl.
- **Kept as is:** the tiles that matched the current files within resampling noise, mean difference ≤ 4:
  - wet_louver, fan_shroud_wall
  - tower_hem, tower_stainless
  - fan_blade, fan_hub
  - wet_frame, process_copper, water_band
  - absorption_tower/pipes
- **Checks:** finFanClientCheck side view. There is no client scene for the absorption tower.
