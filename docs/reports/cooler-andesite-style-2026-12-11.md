# 冷却塔外装の安山岩ケーシング化 (0.48.2)

水冷式冷却塔（密閉式・開放式）の外装を、Createの安山岩ケーシングの意匠にそろえた。

## 変更したテクスチャ
- 筐体パネル（wet_end_sheet、48×48の連結シート）、上部の帯（fan_shroud_wall）、天板（fan_deck_side、fan_deck_corner）
  - 安山岩合金の枠に縦木目の板。
  - 連結シートは、3×3の面全体の外周にだけ枠を描く。
- ルーバー（wet_louver）
  - 羽板の表は明るい安山岩合金。
  - 奥は枠と同じ灰色で、黒にはしない。
- 柱（wet_zinc）と下の土台（wet_case_steel）: 安山岩合金。
- ファンの羽根（fan_blade）: Createのファンの羽根と同じグレー。
- ファンの軸（fan_hub）: 真鍮。
- 排気筒のリング（exhaust_cowl）: 安山岩合金。
- 奥の部材（wet_honeycomb、drift_sheets、fan_shroud_inner）: 安山岩合金の影色。

## 補足
- 色はCreateの andesite_casing、brass_casing、fan_blades から取った。
- fan_shroud_wall、fan_blade、fan_hub、exhaust_cowl、fan_deck_* は、冷却ファンのシュラウドと強制通風冷却器でも共有している。
- 生成スクリプトは `tools/create_style_cooler.py`。
  - 外装の板は手続き的に描く。
  - 色の置き換え部分は元の絵から作るので、元の絵に1回だけ実行する。
- どの面にどのテクスチャが使われているかは、テクスチャを色分けしてゲーム内で特定した。
- finFanClientCheck のスクリーンショットで確認した。

## 0.48.3 で直したこと
指摘を受けて次を直した。
- **面が格子状に分断される問題**
  - 端板ごとに2本ずつあった縦リブを削除した。
  - ルーバーのブロックごとの柱を削除した。
  - 羽板をブロック幅いっぱい（0〜16）まで伸ばし、隣のブロックとつながるようにした。
  - 柱はタワーの縦の角4本だけに置いた。モデルは corner_post で、ブロックステートの cell_x と cell_z で配置する。
- **ルーバーの羽板の色**
  - 羽板は wet_louver の1〜2px幅の帯だけを参照していた。そのため帯の暗い行が羽板全体の色になっていた。
  - 全行を明るい安山岩合金にし、暗さは羽板の隙間から出るようにした。
- **上部の帯**
  - fan_shroud_wall の枠を上下だけにした。
  - 隣のブロックとつながって1本の帯になる。
- **木目**
  - 板は16〜32pxごとに、高さをずらした継ぎ目で区切るようにした。
  - 縦に3ブロック分連結しても、単調な縞にならない。
- **排気筒**
  - 筒と上の縁を8px持ち上げた。モデルの上端は y=23.98。
- **ジェネレータ**
  - wet_tower_shell.py と generate_fin_fan_assets.py にも同じ変更を入れた。
  - ジェネレータはテクスチャも描き直すので、実行したら create_style_cooler.py をもう一度かける。

## 0.48.4 — 3段本体＋ファン筒

- The cooling fan shroud no longer draws a 4th tier. The skirt band (y 0–9), the deck and rim (y 9–11) and the side bracket are gone.
- Each shroud cell is now a flat 1 px top plate (`fan_deck_*` on top). It acts as the top of tier 3. The round exhaust stack stands directly on it at y 0.85–15.98, which is the old cowl moved down 9 px.
- The fan rotor (y 7–8 blades) now sits inside the stack, so the tower reads as a 3×3×3 body with a fan stack on top.
- `CoolingFanShroudBlock` shapes match: the plate plus the sliced stack wall (y 1–16), with the radial struts on side cells.
- `tools/generate_fin_fan_assets.py` `shroud()` was updated to emit the same models. It was not rerun, because rerunning it would overwrite the restyled textures.
- `RadiatorTemperatureGameTests.adjoiningRoofShroudsKeepSeparateExhaustRims` now checks the top-plate edges instead of the removed skirt.
- Checks:
  - Core gametests: 671 pass.
  - finFanClientCheck screenshots 0–2 were inspected.

## 0.48.5 — ファン筒の高さ復元と開口

- The stack foot stays on the tier-3 top plate. Its top is back at the old height, 23.98, and the sheet runs from 1.85 to 23. It is split into two 10.6 px courses so the texture does not stretch.
- The top plate is now open inside the stack, radius 17.8 px around the hub. The new textures `fin_fan/fan_top_plate_{side,corner}` cut the hole by alpha, and `fan_deck_lining_*` gets the same hole. Looking through the fan you now see the drift eliminators inside tier 3.
- `generate_fin_fan_assets.py` `shroud()` was updated to match. It was not rerun.
- Checks:
  - Core gametests: 671 pass.
  - finFanClientCheck screenshots 0 and 2 were inspected.

## 0.48.6 — ファン筒を6pxに

- The stack is now a short collar about 6 px tall on the top plate:
  - foot hem at 0.85–1.9
  - one sheet course from 1.85 to 6
  - top hem at 5.95–6.98
- The stack-wall collision slices end at y 7.
- The gametest rim probe moved from y 0.9 to y 0.3.
- `generate_fin_fan_assets.py` `lowered()` was updated to match. It was not rerun.
- Known issue: the fan blades sit at y 7–8 in the fan block, so they now stand just above the collar rim.
- Checks:
  - Core gametests: 671 pass.
  - finFanClientCheck screenshots 0 and 1 were inspected.

## 0.49.0 — 本体4マス（石台座＋3マス＋安山岩合金帯）

The block layout is unchanged: 3 radiator layers plus the fan/shroud layer. Only the visuals moved, so the tower reads as 4 blocks: 0.5 smooth stone, 3 louvred/wood shell, 0.5 andesite alloy, then the plate and stack.

- Shell models moved up 8 px (`y += 8`), with `up` and `down` cullfaces removed:
  - corner_post, end_sheet, end_sill, formed_drive, intake_base, intake_cap, intake_full, intake_sill
  - open_riser, open_shower, open_sump, process_bundle, spray_header, sump_floor, sump_riser
- These models are shared by the closed and open towers, so both towers change.
- `central_port` and `water_port` stay where they were, so pipes still meet them at the block centre. In `process_bundle`, the port stubs (elements 1021 and 1033) stay level with the ports, and their risers (1020 and 1032) were stretched to reach the raised header.
- New model `cooler_radiator/stone_base` (smooth stone slab, y 0–8) is added on every `section=bottom` cell of both blockstates.
- Shroud side and corner models:
  - New outer walls at y 8–15 textured `create:block/andesite_block`.
  - The plate and the 6 px stack moved up 15 px.
- Fan models moved so the fan sits inside the stack:
  - cooling_fan `block` (cage) +15.
  - `rotor` and `blade` +11, putting the blades at y 18–19.
- `RadiatorRenderer` moves the sump water and spray drops up 8 px.
- `CoolingFanShroudBlock` collision: lower half solid, band walls, top plate.
- The gametest rim probe was updated to match.
- Generators were not updated. They still emit the unshifted shell: `wet_tower_shell.py` and `generate_fin_fan_assets.py`.
- Checks:
  - Core gametests: 671 pass.
  - finFanClientCheck screenshots 0–7 were inspected.

## 0.49.1 — 冷却塔の見た目を 0.48.1 に戻す

- Owner request: every cooling tower visual change from 0.48.2 to 0.49.0 is reverted to the 0.48.1 state (313ff386). This covers:
  - models, blockstates and textures
  - `CoolingFanShroudBlock` shapes
  - `RadiatorRenderer`
  - `RadiatorTemperatureGameTests`
  - the generator sources
- The files added in that period were deleted (stone_base, corner_post, the fan_top_plate textures).
- `tools/create_style_cooler.py` and this report are kept for reference.
- Checks:
  - Core gametests: 671 pass.
  - finFanClientCheck side view matches the 0.48.1 look.

## 0.49.2 — 外面テクスチャをオーナー提供の絵に差し替え

- The owner supplied a contact sheet of the exterior textures. Each tile was resampled to its native size (median of each pixel cell), and the original alpha was kept.
- Replaced textures:
  - `fin_fan/`: wet_end_sheet(_connected), wet_louver, wet_zinc, wet_case_steel, exhaust_cowl
  - `chemical/`: fan_shroud_wall, fan_deck_side, fan_deck_corner, fan_blade
- `fan_shroud_wall` and `fan_blade` are also used by forced_draft_cooler, so it changes with them.
- `stainless` and `stainless_steel_block` are shared by many other blocks. The tower got its own copies instead:
  - `fin_fan/tower_stainless`
  - `fin_fan/tower_hem`
- The tower models were repointed to these copies:
  - cooler_radiator: end_sheet, end_sill, intake_*
  - cooling_fan: rotor, blade, block
  - cooling_fan_shroud: side, corner
- fan_hub, wet_frame, process_copper and water_band were unchanged in the sheet, so they were kept byte-identical.
- Generators (`create_style_cooler.py`, `generate_fin_fan_assets.py`, `wet_tower_shell.py`) would overwrite these textures and must not be rerun.
- Check: finFanClientCheck screenshots 0 and 1.

## 0.49.3 — 参考画像（明るい亜鉛メッキ調）に寄せる

- Target: the owner's reference render, a bright galvanised steel look with one riveted panel per block in the top band.
- Brightened with `v' = 1.7v − 12`, alpha kept:
  - `fin_fan/`: wet_end_sheet(_connected), wet_zinc, wet_case_steel
  - `chemical/`: fan_deck_side, fan_deck_corner
- `exhaust_cowl`: `1.3v + 7`.
- `fan_shroud_wall` was redrawn as one framed panel per block:
  - a highlight on the left and top edges
  - a seam shadow on the right and bottom
  - two rivets
- `wet_louver`: every row is now identical, with a diagonal sheen, so all slats read the same.
- Known issue: groups of louvre slat up-faces still render darker.
  - Recolouring the slat faces showed these are lit faces, not other geometry.
  - None of these changed the result, and all were reverted:
    - model-level `ambientocclusion: false`
    - per-element `neoforge_data.ambient_occlusion`
    - `getShadeBrightness = 1`
    - `getLightBlock = 0` with `propagatesSkylightDown`
  - Cause not yet found.
- Check: finFanClientCheck screenshots 0 and 1.
