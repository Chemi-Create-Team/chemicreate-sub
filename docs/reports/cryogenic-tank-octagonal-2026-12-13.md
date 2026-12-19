# Cryogenic tank becomes the octagonal tank (0.52.33)

Request: give the cryogenic tank the gas tank container's octagonal shape, delete the square cryogenic tank, delete the gas tank container.

- `cryogenic_tank` is now the octagonal horizontal/upright multiblock (former GasTankContainer classes renamed to CryogenicTank*).
  It takes any fluid (validator open) and is graded `TankGrade.CRYOGENIC`.
- The square Create-style cryogenic tank (PlantFluidTankBlock, CT textures `tank/cryogenic_tank*`, block models, FluidTankRenderer) is removed.
- `gas_tank_container` is removed; old worlds map it to `cryogenic_tank` through registry aliases (block, item, block entity).
  Gas storage is the gas holder and gas receiver; the high-pressure separator recipe takes a gas receiver instead.
- Textures: `textures/block/cryogenic_tank/` — white shell/heads with 1px variation, silver beads, flanges, bolts and saddles
  (andesite casing recoloured to steel). `gas_tank_container/shell.png` and `head.png` stay for the high-pressure separator.
- Generator renamed `tools/generate_cryogenic_tank.py`; the separator generator sets `TEXTURES='gas_tank_container'`.
  The separator's committed models were left untouched.
- Ponder: the former gas tank lesson is now the cryogenic tank lesson (nbt regenerated, lang keys renamed in en/ja/zh).
- Tests: gas-only assertion now checks a liquid is accepted; the Create-style cryogenic forming test is removed;
  pipe-network tests use the iron tank. 668/668 gametests pass. In-game check: lying 2×2×6, 1×1×3 and upright 1×1×2 render.

## 0.52.34: iron tank colours

Request: use the iron tank's outer colours and fix the odd pattern. The random 1px speckle is gone; every texture in
`textures/block/cryogenic_tank/` (except the gauge) is redrawn with the iron tank's neutral grey palette
(94/118/150/173/190/207/226): the shell has smooth stripes running along the tank like the iron tank's body, the heads are
lit plates with a shaded rim, beads/flanges/bolts are plain bevelled strips, and the saddles are a bevelled frame with stripes.
Checked in game next to an iron tank.

## 0.52.35: hand-painted feel

Request: too straight, missing Create's painted noise. Same iron palette, but each shell stripe is broken into short runs a
shade lighter or darker with a few highlight and scuff pixels (brushed metal as Create paints it); heads get short brush
strokes and broken rim highlights; strips and saddles get calmer broken runs. Checked in game.

## 0.52.36: corner beads in the shell colour

Request: the grey beads on the octagon's corners should be close to the body colour. `tank_band.png` is redrawn in the
shell's light greys (190/207 brushed runs, 173 edge); the nozzle and valve bodies share it. Checked in game.

## 0.52.37: no top fittings, whiter

Request: drop the gauge and the top protrusions, and make the whole tank whiter. The nozzle, safety valve and gauge are
removed from the generator (the drain under the shell stays) and `tank_gauge.png` is deleted; models regenerated. Every
cryogenic tank texture is lifted one step brighter per palette shade (94→140 … 226→248), keeping its painted runs. Checked in game.

## 0.52.38: no cross on the heads

Request: remove the cross pattern on the dished heads. Each block's piece of a head repeated the plate texture's bevelled
edges, which drew a cross where the blocks met. `tank_head`, `tank_head_crown` and `tank_head_rim` are now seamless painted
fills with no edge rim. Checked in game (2×2 head seen end-on).

## 0.52.39: no rivets or bolts

Request: remove the little voxel bumps. The rivets beside the edge beads and the bolts on the flanges are removed from the
generator, `tank_frame.png` (used only by them) is deleted, and the models are regenerated. Checked in game.

## 0.52.40: Create-style light and shade instead of noise

Request: too flat; shade it like Create rather than random noise. All random jitter is gone. The shell is lit as one rounded
panel per block (175 at the edges to 250 in the middle, like Create's tanks) with a few placed highlight/shadow strokes; the
heads step from a shaded rim (196) to the head (226) and a bright crown (248); beads have a lit face beside a shaded one;
the flange is bevelled (light above, shaded below); the saddles are a plain bevelled frame. Checked in game.

## 0.52.41: shading plus Create's painted strokes

Request: 0.52.40 became flatter; keep Create-style noise. The 0.52.40 light and shade stays as the base, and Create-style
painted strokes (runs of 2–5 px along the grain, one shade lighter or darker than the base beneath) are laid over every
texture; no per-pixel jitter. Heads stay seamless. Checked in game.

## 0.52.42 — 1×1 / 2×2 / 3×3 sized tanks

- The multi-width cryogenic tank is replaced by three blocks: `cryogenic_tank` (1×1), `cryogenic_tank_2x2`, `cryogenic_tank_3x3`. Each is one block row along its axis; the block draws the whole octagonal section centred on itself.
- 2×2 / 3×3 place invisible `cryogenic_tank_shell` blocks in the 8 surrounding cells (collision, pipe ports). Breaking a shell breaks the core; removing the core clears its shells.
- Only the 4 edge shells take pipes, on their outward face. Corners and the dished heads take none.
- 2×2: a pipe stub is drawn from the body to a pipe touching an edge shell (`pipe=true` state).
- Capacity per block is span² × the 1×1 block; a run joins up to 3×span blocks.
- Placement: a sized tank rests against the clicked face (its core goes one cell out); clicking a tank's end continues the run.
- Recipes: 4 × 1×1 → 2×2, 9 × 1×1 → 3×3.
- Ponder `cryogenic_tank` rewritten for the three sizes.
- Gametests: CryogenicTankGameTests rewritten (shells, capacity, side-shell capability, pipe stub); the water audit skips the shell (a lone shell removes itself). 665/665 pass.
- Visual check in client: lying 1×1/2×2/3×3, upright 2×2, pipes on side and top of 2×2.

## 0.52.43 — stainless pipe stub

- The 2×2 pipe stub uses `block/transport/stainless_steel_pipes` instead of Create's copper `pipes` texture.
- The Ponder scene's pipes are `stainless_steel_pipe` instead of `create:fluid_pipe`.
- Checked in client with stainless pipes on the side and top of a 2×2 tank.

## 0.52.44 — upright legs and longer runs

- Upright tanks get four legs on the slanted plates of their bottom block (casing texture, foot plate at the ground), scaled with the section.
- Maximum run: 1×1 = 5, 2×2 = 12, 3×3 = 15 blocks (`SizedCryogenicTankBlockEntity.getMaxLength`). Ponder texts (en/ja/zh) updated.
- Gametest: the 1×1 run test now expects 5 from a row of 6. 665/665 pass.
- Checked in client: upright 1×1×5, 2×2×12 and 3×3×15 each form one tank with legs.

## 0.52.45 — upright legs carry the bottom head

- Standing, the bottom head is lifted off the ground (`lift_of`: 4 px for 1×1, 6 px for 2×2/3×3; 4 px for a single upright block, whose heads are then 2 px deep).
- The four legs stand under the head's rim on the diagonals, from the ground up to the flange, instead of on the shell's sides.
- Only resource models changed (upright first/single models and head OBJs). Checked in client: upright 1×1×5, 2×2×12, 3×3×15 and single blocks.

## 0.52.46 — stirred tank placed by its middle, column in recoloured tank textures

- Stirred tank (`StirredTankItem`): placed on its own (not onto a vessel's top or bottom), the block becomes the middle of a 3×3 layer, which is laid in one click and rests against the clicked face. It uses one item per block and fails, spending nothing, if the layer is blocked or the stack is short. Sneaking still places one block; placing onto an existing vessel still fills its layer.
- Gametests: `aSingleVesselAndSidePlacementStaySingleBlockOperations` now expects a side click with two items to fail (it starts a 3×3 layer); new `aVesselPlacedOnItsOwnLaysAThreeByThreeLayerRoundItsMiddle`. 666/666 pass.
- Ponder text `stirred_tank_vessel.place` (en/ja/zh) describes the 3×3 placement.
- Fractionating column: `plate`, `edge`, `frame`, `steel` are now the cryogenic tank's `tank_shell`, `tank_band`, `tank_saddle`, `tank_head`, recoloured by `tools/generate_column_textures.py` with the palette of the stainless steel tank texture used from the first commit to 0.48.1 (122/146/168/222/236 tones). `port`, `deck`, `cut_*` are unchanged.
- Checked in client: a six-block column.

## 0.52.47 — column palette from the covered stirred tank

- The palette source meant was the covered stirred tank's old shell (`lidded_vessel/shell_connected.png`, first commit to 0.48.1), not the stainless steel tank. `tools/generate_column_textures.py` now ramps 80 / 98 / 121 / 142 / 160 / 224 neutral greys from it; the column's `plate`, `edge`, `frame`, `steel` were regenerated. Checked in client.

## 0.52.48 — column ladder climbable again; high-pressure separator removed

- Column ladder: since 0.52.8 the column is drawn as a 40 px octagon on one block, so its ladder stands 13 px out into the block west of it and a player against it is two blocks west of the column; `ColumnLadder.isLadderAt` only looked one block east. It now looks one and two blocks east and takes the climber's x (`isLadderAt(level, pos, x)`, used by `LivingEntityMixin` and the climbing sound), climbing when the player is within 1.25 blocks west of the column block. New gametest `theLadderOutOnTheWideOctagonIsClimbedFromTwoBlocksWest`.
- High-pressure separator removed: block, block entity, item, models, block state, Ponder lesson and scene, recipe, loot, advancement, lang keys, gametests, its generator and its `gas_tank_container` textures; the now unused `CryogenicTankItem` too. Old blocks and items map to `ammonia_separator` by alias.
- The gas-liquid separator (`ammonia_separator`) no longer refuses streams above 20 bar, so it splits the RBMK's wet steam into water and steam. Its Ponder text `reactor_split` (en/ja/zh) says so; `TwoPhaseGameTests` now checks that it takes and splits that stream.
- Gametests: 665/665 pass.

## 0.52.49 — loose cooling tower blocks in white

- A loose (unformed) closed or open water cooling tower block used the old brown fin panels and dark end panels. Its model (`models/block/cooler_radiator.json`, which `open_cooling_radiator` inherits) now wears the formed tower's white panels: `wet_end_sheet` on the ends, `wet_louver` on the sides, `wet_zinc` underneath; the top grille is unchanged. `tools/generate_fin_fan_assets.py` was updated to match (not run). Checked in client.

## 0.52.50 ガスの貯蔵量を理想気体の計算に統一

- `ThermalFluidTank` の固定倍率（`storageRatio`：耐圧 ÷ 1.25 bar、1〜64倍、空気は圧縮倍率で上限）を廃止。全タンクで `容積 × p/(R·T) ÷ 1 mB あたりのモル数` を使う（温度は中身の温度、常温未満は常温）。各タンクは `ratingPascal()` で圧力だけを決める（既定 20 bar）。
- `GradeFluidTank` の重複した計算を削除し、等級の圧力を返すだけにした。`Rating.gasRatio`/`TankGrade.gasRatio` を削除。
- ガスホルダーは実物と同じくベルの重さで決まる 1.02 bar（`GasHolderBlockEntity.PRESSURE`）で計算。等級の耐圧 2 bar はそのまま。
- 気液分離機 200 bar、電解槽・ガス化炉 1 気圧、横置きタンクの蒸気 60 bar。フレアの表示と JEI の空気圧縮の注記も同じ式。
- 常温の目安：20 bar 16倍→約19.7倍、200 bar 64倍→約197倍、ガスホルダー 1倍→約1.01倍。熱いガスほど少なく入る。
- ゲームテストの期待値を新しい式から計算するよう更新（665件成功）。

## 0.52.51 脈動抑制管を削除

- 脈動抑制管（gas_receiver、200 bar のガス貯蔵管）を削除。ゲームに 64 bar を超える工程がなく、入ってくるガスの圧力に関係なく 200 bar 分を無償で押し込めていたため。`TankGrade.GAS` も削除。
- ブロック・アイテム・BE タイプの gas_receiver は gas_holder へエイリアス。
- ポンダーの nbt・プレイテスト世界・テストの置き場所はガスホルダーまたは鉄タンクに置き換え。蒸気銃・蒸気ハンマーのレシピ材料は Create の液体タンクに変更。
- ガス保管の説明文を実態に合わせた（ガスホルダーは約 1.02 bar、液体タンクにも気体は入るが傷む）。ゲームテスト 660 件成功。

## 0.52.52 蒸留塔（旧・分留塔）を最大25段に

- 表示名を分留塔→蒸留塔（en: Distillation Column、zh: 蒸馏塔）。登録IDは fractionating_column のまま。
- 最大高さ 14→25。25段の塔では CDG の原油（予熱）を4段目から入れ、塔頂25段目ナフサ100・21段目ガソリン250・15段目灯油150・9段目軽油250・塔底重油250（原油1000 mBあたり）。潤滑油は原油蒸留から外した。
- 新しい液体「灯油」（kerosene）を追加。ナフサの沸点の並びを 340 K に直し、軽い順に正しく並ぶようにした。
- 空気分離は14段以上で動き、段の位置は塔の高さに合わせて伸びる。短い塔では各留分の出口が重ならないよう上から順に詰める。
- ゲームテスト 661 件成功（25段原油塔の段位置テストを追加）。

## 0.52.53 合成原油も5留分に

- distill_synthetic_crude（合成原油500 mB）を 軽質ガス75・合成ナフサ125・灯油75・低硫黄軽油150・溶融パラフィン75 に変更。25段の塔では原油と同じく 25・21・15・9・1 段目から出る。最低5段。
- 説明文（ガイド・ポンダー）を更新。ゲームテスト 661 件成功。

## 0.52.54 ステンレス直線パイプ・石油蒸留プラントのワールド

- ステンレス直線パイプ（stainless_steel_straight_pipe）を追加。軸方向にだけつながり、横の配管とはつながらない不透明のパイプ。置くとクリックした面の軸になり、レンチで X→Y→Z と回る。通常のパイプには変わらない。ステンレスパイプと1対1で相互にクラフト。ポンダーとゲームテスト4件を追加。
- 石油蒸留プラントのプレイテストワールド（docs/playtests/oil-distillation-world.zip、-Dcreateplant.oilDistillationPlaytest=true で再生成）。CDG原油→ブレイズバーナー上のタンクで573 Kまで予熱→25段蒸留塔→5留分のタンク。配管は塔に沿わせて地面へ下ろし、高い位置のポンプは地面からのシャフトで駆動。占有9×8、高さ25、浮いたブロック0。
- BoilerSteamPumpGameTests の不安定なテストを修正（ボイラーが蒸気を作る前にポンプが給水を吸っていた競合。蒸気が出てからポンプを回す）。ゲームテスト 665 件成功。

## 0.52.55 ガスホルダー経由のアンモニア→火薬プラントのワールド

- docs/playtests/ammonia-gunpowder-world.zip（-Dcreateplant.ammoniaGunpowderPlaytest=true で再生成）。保冷タンクの液体窒素を流体熱交換器で温めて窒素ガスに、電解槽の水素と別々の伸縮式ガスホルダーにためる→遠心ターボ機械で圧縮→アンモニア合成塔→硝酸→硝酸アンモニウム→ミキサーで火薬。
- 工程順に一列、設備の間は3マス。占有 95×21、浮いたブロック0、ポンプは全て地面のモーターで駆動。最初の火薬は約100秒。
- PlaytestPlant の分離塔の幅を現行の1に修正（旧 GunpowderPlant もコンパイルは通る。実行は未確認）。ゲームテスト 665 件成功。

## 0.52.56 アンモニア合成ガスの組成を修正

- synthesis_gas（水素3：窒素1から作る、ハーバー・ボッシュ法の原料）の組成表示が「CO + H₂」になっていたのを「N₂ + H₂」に修正。名前も精製合成ガス（CO + H₂）と区別するため「アンモニア合成ガス」（en: Ammonia Synthesis Gas、zh: 氨合成气）に変更。
- ブチルアルデヒドのオキソ合成が N₂/H₂ の synthesis_gas を使っていたので、CO + H₂ の精製合成ガス（purified_syngas）に変更。関連テストも同様に変更。ゲームテスト 665 件成功。

## 0.52.57 アンモニア合成ガスの組成を N₂ + 3H₂ に

- 組成表示を「N₂ + 3H₂」に。化学式の検査（ChemicalUiGameTests）は数字を一切禁止していたのを、原子の個数（元素記号や括弧の直後の数字）だけ下付きを求めるように変更し、分子の前の係数は使えるようにした。ゲームテスト 665 件成功。

## 0.52.58 合成ガスを本物の気体混合物に

- 水性ガス・精製合成ガス・アンモニア合成ガス・冷却合成混合物は固定流体として扱わず、成分（CO・H₂・CO₂・H₂S・N₂・NH₃・水蒸気）の `gas_mixture` で扱う。旧流体は非表示にし、既存在庫は成分の混合物として読む。
- ガス化炉: 蒸気/炭素のモル比は実際の比 1.5 とし、1 バッチで炭素 250 に蒸気 375 mB を使う。シフト平衡は炉温で解き、硫黄分は H₂S として出す。1073 K の出口は CO 205 / H₂ 295 / CO₂ 45 / H₂O 80 で、CO が残る。
- 吸収塔: 最下段の苛性ソーダで H₂S を、続いて CO₂ を汎用的に洗う。
- 反応塔のアンモニア合成: 混合ガスから N₂ 250 + H₂ 750（8 bar 以上）を取り込み、余った成分は製品と一緒に素通しで出す。`pressure_reaction/synthesis_gas` は削除。
- 分離ドラム: 各成分の分圧での沸点を見て凝縮する（例: NH₃）。凝縮しない成分は気相として出る。8 bar の水冷では NH₃ は凝縮しないため、冷凍が要る。
- 蒸留塔: 任意の気体混合物を成分ごとの留分に分ける（`DistillationProfile.mixture`）。
- 量論: メタノールは CO 250 + H₂ 500、コバルト FT は CO 250 + H₂ 500、オキソは C₃H₆・CO・H₂ を各 1000。
- Ponder: ガス化シフト、酸性ガス洗浄、分圧凝縮、混合物蒸留のシーンとキャプションを追加。プレイテストワールドは窒素と水素の混合タンクと液体窒素冷却器を使う形に変更。
- ゲームテスト 675 件が通過。

## 0.52.59 小麦から合成燃料へのプレイテストワールド

- 干草の俵を焼くと木炭 1 個になる（`smelting/charcoal_from_hay_block`）。Create の扇風機による一括溶鉱でも同じ結果になる。
- `-Dcreateplant.wheatFuelPlaytest` を追加した。流れは次のとおり。
  - 3×4 チャンク（48×64）の小麦畑を、収穫機 48 台を載せた粘着ピストン（64 ブロック）のからくりで往復して刈る。
  - 刈った小麦は PSI で降ろし、圧縮して干草の俵にし、扇風機で炭化して木炭にする。
  - 木炭をガス化炉に入れ、洗浄塔と蒸留塔を通してから圧縮し、鉄 FT で合成原油にする。
  - 合成原油を蒸留してディーゼルを取り出し、エンジンを回す。説明は docs/playtests/wheat-fuel.md にある。
- 吸収塔の修正: 冷えた混合ガスでは水成分が液体として読まれ、洗浄されずに受け取りを拒否されていた。水成分を蒸気と同じように扱うよう直した。

## 0.52.60 プラントの不要工程を削除

- 合成燃料ライン（小麦・旧合成燃料ワールド）では、洗浄後に CO と H₂ を分離していた蒸留塔と 2 台の圧縮機をやめた。混合ガスを圧縮機 1 台で鉄 FT 反応塔へ入れる。余った CO などのテールガスは減圧弁を通し、ガス化炉の燃焼器で燃料にする。FT 反応塔の下のバーナーは 1 基にした。
- アンモニア → 火薬ワールド:
  - N₂ と H₂ を、液体用の鉄タンクではなくガスホルダーで混ぜる。
  - NO 酸化塔の不要な触媒、昼夜タイマーでポンプを交互に動かす仕組み、H₂ の捨て先を外した。
- 肥料ワールドでは、水素のためだけにあったガス化炉の系列を外し、水素は電解から取る。
- MOD の修正:
  - 減圧弁が混合ガスで例外を起こしていた。
  - 反応塔の下の出口から、反応しなかった通過ガスが出ていた。
  - ガスホルダーが別の気体を混合物として貯められなかった。酸素などとの爆発性の組み合わせは今までどおり拒否する。
  - 通過ガスに液体成分が混じると例外を起こしていた。
- ゲームテストは 678 件すべて通過した。

## 0.52.61 液体タンクで気体を2 barまで貯められるように

- Create の流体タンク、鉄タンク、横置きタンク（区分 LIQUID）は、気体を入れても損耗しなくなった。気体の定格は 2 bar。
- 気体を入れたときの容量は 2 bar 分（pV=nRT）。2 bar を超えると "pressure"、温度が範囲外なら "hot"/"cold" として損耗する。
- 容器の設計圧力（VesselNode）も、気体を入れているときは 2 bar になる。
- ツールチップの表示は「液体、気体は2 barまで」。
- 20 bar の気体容器として液体タンクを使っていたゲームテストは、2 bar に合わせて書き直した。テストは 678 件すべて通過した。

## 0.52.62 N₂とH₂は圧縮機の吸込みで合流させる

- 遠心圧縮機の吸込みを、気体を混ぜられる槽にした。西側の列の上に吸込ノズルを追加し、吸込口（目）とノズルから入った別々の気体は、吸込みで1つの混合気体になる（吸込ヘッダーと同じ働き）。軸側のノズルは閉じたまま。Ponder に吸込ノズルの手順を追加し、ゲームテストで比 1:3 と圧力比を確かめる。
- アンモニア→火薬ワールドでは、混合用の3つ目のガスホルダーを撤去した。N₂ホルダーとH₂ホルダーから配管で直接圧縮機へ送る。最初の火薬は 1,462 tick 目（以前は 1,892 tick）。分離器へ送るポンプは 256 rpm にした。
- ゲームテストは 679 件すべて通過した。

## 0.52.63 遠心式ガス圧縮機と膨張タービンを別の機械に分離、直線パイプの描画修正

- 圧縮と膨張を兼ねていた「遠心式ターボ機械」（ケーシング2つの背中合わせのモデル）を、2つの機械に分けた。どちらも渦巻きケーシング1つの単体で、大きさは 3×3×3 のまま。
  - 遠心式ガス圧縮機（`centrifugal_compressor`）: 吸込口（目）と吸込ノズルから気体を吸い、吐出口から出す。吐出口から気体を入れても膨張はしない。
  - 膨張タービン（`expansion_turbine`）: 入口から高圧の気体を受け、膨張して冷えた気体を排気口（目）から出す。軸動力は Create のネットワークへ戻る。排気口から気体を入れても圧縮はしない。
  - 旧 ID の `centrifugal_turbomachine` は圧縮機として読み込む（旧ワールドで膨張機として使っていたものも圧縮機になる）。
  - レシピ、ルートテーブル、言語（en/ja/zh）、JEI（ガス膨張のカテゴリを追加）、Ponder（機械ごとに1シーン）、ゲームテストを更新した。
  - 液体窒素ワールドの膨張機11基は膨張タービンに置き換えた。アンモニア→火薬ワールドは最初の火薬が 1,462 tick 目で、変わらない。
- ステンレス直線パイプ: 管の腕の部分（`connection/<dir>`）が描かれておらず、中心だけが表示されて透けて見えていた。ブロックステートに腕のモデルを追加して直した。
- ゲームテストは 680 件すべて通過した。

## 0.52.64 圧縮機・タービンの軸受部を撤去

- 遠心式ガス圧縮機と膨張タービンから、軸受箱・軸端・カップリング・台座を取り除いた。機械は渦巻きケーシングだけで、大きさは 3×3×1。Create のシャフトはケーシング背面の回転中心に直接つなぐ。
- 0.52.63 の 3×3×3 の機械は、読み込み時に前後の層を取り除く。中身は残る。シャフトは 1 ブロック前に付け直す必要がある。
- Ponder、ゲームテスト、各ワールドの配置を更新した。アンモニア→火薬ワールドは最初の火薬が 1,462 tick 目。ゲームテストは 680 件すべて通過した。

## 0.52.65 配管の合流点で気体を混合、圧縮機の第2吸込ノズルを撤去

- 遠心式ガス圧縮機の2つ目の吸込ノズルを撤去した。気体の入口は正面の吸込口（目）だけ。
- 配管の合流点（T字・十字）に別々の気体が流れ込むと、1つの混合気体（gas_mixture）になって下流へ流れる。比率は各ポンプが実際に送った量で決まり、mB は保存される。液体どうし、気体と液体は今までどおり合流点では混ぜない。配管の等級は、混合気体の中で最も厳しい成分で判定する。
- 制約: Create のポンプ圧は分岐の先まで届くため、合流点から遠いポンプの気体は押し戻される。供給ポンプは合流点の近くに置く。
- アンモニア→火薬ワールドでは、N₂とH₂をT字で合流させてから圧縮機に入れる。最初の火薬は 1,347 tick 目。Ponder に合流の手順を追加した。ゲームテストは 684 件すべて通過した。

## 0.52.69 ガスホルダーは0℃以上、ゴーグル表示の統一（第1段）

- ガスホルダー（水封式）は 273.15 K 未満のガスを入口で受け付けない。アンモニア→火薬ワールドの窒素は液体のまま保冷タンクに置き、水加熱の熱交換器3台で約 281 K まで温めてから T 字へ送る。窒素ガスホルダーは撤去した。最初の火薬は 1,222 tick 目。
- ゴーグル表示の共通形式（GoggleSpec.Readout）を作った。状態、工程、タンクごとの貯蔵量、条件（温度、絶対圧）、設備、処理量、改善箇所を、状態にかかわらず同じ順で出す。反応塔、反応器、撹拌槽、ガス化炉、蒸留塔、気液分離器をこの形式に移した。
- 反応塔の圧力は、自身の充填だけから計算したゲージ圧だった。供給ガスの絶対圧を表示し、平衡計算にも使うようにした。温度は加熱器の固定値ではなく実測の触媒床温度を出す。容量の単位がずれていた表示と、最大処理量の計算も直した。
- 気液分離器に状態表示を加えた（凝縮中、供給待ち、温度が高い、蒸気が希薄、出口満杯）。
- ゲームテストは 688 件すべて通過した。

## 0.52.70 ゴーグル表示の統一（全機種）、気液分離器の連続凝縮

- 本体の 37 機種とアトミクスの 17 機種を、共通形式（GoggleSpec.Readout）に移した。どの機械も同じ見出しと並び（状態、工程、貯蔵、条件、設備、処理量、対処）で表示し、マルチブロックではどのブロックを見ても制御ブロックの表示が出る。貯蔵量の単位は容量で決め（10,000 mB 以上なら B、未満なら mB）、空でも満杯でも変わらない。配管とポンプは今までどおりの配管ゲージ表示。
- 気液分離器は、凝縮して 1 mB に満たない分を保持して次の分と合わせるようにした。そのため、NH₃の少ない小分けのガスも断らずに受け取る。凝縮しない成分はすぐ気体出口へ出す。保持量は保存される。
- ゲームテストは 694 件すべて通過した。

## 0.52.71 気液分離器の状態表示

- 状態（稼働中・待機中・停止中と、その理由）は、最後の凝縮や二相分離から 100 tick のあいだ保持する。流れが一瞬で通り抜けても「NH₃ を凝縮中」と読める。
- 二相の流れを入口で分けたときも「分離中」と表示する。処理量の行に実際の凝縮速度を出す。
- 温度が高すぎて止まったときは、見出しに必要な温度を出す（例: 停止中: 温度が高い（-36 °C以下が必要））。
- 古い個別の表示行（合計量）は撤去した。
- ゲームテストは 696 件すべて通過した。

## 0.52.72 中央計装システム（DCS）第1段階: 計装トランスミッタとプラントネットワーク

- オーナー承認により、DESIGN.md に P&ID 中央制御画面の GUI 例外を追記した（画面は第3段階で実装）。
- 計装トランスミッタ（field_transmitter）を追加した。レバーと同じく床・壁・天井に付き、付けた設備のマスター（マルチブロックはどの構成ブロックからでも）、スマート制御パイプ、配管を計測対象として解決する。対象があれば LED が緑で点滅、なければ赤。
- ワールド単位の保存データ（PlantNetworkSavedData）に、ネットワーク（所有者・名前）とノード（トランスミッタ位置、設備位置、種類、タグ番号、画面上の座標）を保存する。タグ番号は P&ID の記号で種類ごとに自動採番する（R-101、TK-101、CV-101 など）。
- 設置済みのトランスミッタをトランスミッタを持ってスニーク右クリックすると、そのネットワーク ID が手持ちにコピーされ、続けて設置したものは同じネットワークに入る。
- ゴーグルにタグ番号・種類・接続先・ネットワーク名を表示する。Ponder とゲームテスト 6 件を追加した。

## 0.52.73 DCS 第2段階: 配管の接続探索

- 同じネットワークの設備どうしを結ぶ配管を探索し、P&ID の線（エッジ）として保存する。設備は全構成ブロックの面から、調節弁・配管計器はそのパイプから辿る。
- 途中の直管・エルボ・ポンプは省略する。別の登録設備に当たったところで止まる。1 本あたり 512 ブロックまで。未ロードのチャンクに当たった線は「未確認」とする。
- 流体名は経路上のパイプの流れから、向きは経路上のポンプの向きから決める。分からなければ向きなし。
- トランスミッタの設置・撤去、接続先の変化で再探索する。配管を組み替えただけでは更新しない。
- ゲームテストは 706 件すべて通過した。

## 0.52.74 DCS 第3段階: DCS 端末と P&ID 中央制御画面（監視）

- DCS 端末（dcs_terminal）を追加した。床・壁・天井に付く薄い盤で、1 面に 2×2 で 4 枚まで差せる（既存の端末の空いた区画に端末を使う）。各区画はネットワーク ID を持ち、選んだノードのタグとバー（液位または開度）、警報の点滅を表示する。
- 区画を右クリックすると P&ID 中央制御画面を開く。DESIGN.md の例外に基づく唯一の独自画面。設備は 2D の P&ID 記号（タンク、塔・反応器、熱交換器、分離ドラム、ポンプ、圧縮機、タービン、調節弁、計器バブル）で描き、単体ブロックの機器だけアイテムの立体アイコンを添える。温度、絶対圧、液位、開度と制御モード、警報、未ロードを表示する。
- 配管の線は直交線で流体の色に塗り、ポンプの向きがあれば流れの矢印を流す。未確認の線は破線。ドラッグでノード移動、ホイールで拡大縮小、右ドラッグでパン。タグ名の変更、配管再スキャン、端末への表示ノードの指定ができる。
- mod 初の独自パケットを追加した。サーバー側で、端末から 8 ブロック以内か、区画とネットワークが実在するか、編集は所有者・同じチーム・OP か、数値が有限か、タグ形式と重複を検証する。
- トランスミッタを Create のポンプに付けるとポンプ（P）として扱うようにした（配管計器ではなく）。
- ゲームテストは 712 件すべて通過した。

## 0.52.75 DCS 第4段階: 調節弁の遠隔操作、プリセット

- P&ID 画面で調節弁を選ぶと、スライダーと数値入力で設定を変えられる。DCS は現場の Value Settings と同じ設定値を書き込むだけで、新しい制御経路は作らない。手動の弁は開度、現地ループの弁は設定値（SV）、計装パネルにつないだ弁はパネルの設定（AUTO なら SV、MANUAL なら開度）を書き換える。
- 弁やパネルが未ロードのとき、トリップ中のときは操作を断り、理由を表示する。値はサーバー側で範囲内に収める。操作は編集権限（所有者・同じチーム・OP）が必要。
- プリセットを 4 つまで保存できる（ネットワーク内のロード済みの弁の設定を一括保存）。実行は誤操作防止のため 2 回押し。未ロード・トリップ中・見つからない弁は飛ばし、件数とタグを表示する。
- ゲームテストは 718 件すべて通過した。

## 0.52.76 DCS 第5段階: インターロック（ラッチ式トリップ）

- P&ID 画面でインターロックを設定できる。監視元の設備（温度・絶対圧・液位・成分濃度）が、しきい値を超えるか下回ると、対象の調節弁をトリップ時開度へ即座に動かす。ネットワークあたり 32 件まで。
- 優先順位は実プラントの安全計装と同じで、トリップ ＞ 計装パネルや現地ループの AUTO ＞ 手動。トリップ中の弁は他のすべての指令を無視する。同じ弁に複数のトリップがあれば、最も閉じる側の開度を取る。
- トリップはラッチされ、条件が戻っても自動では解除しない。条件が戻ってから画面の「リセット」で解除する。ルールの削除・無効化、トランスミッタの撤去でも解除する。トリップ状態は弁とネットワークの両方に保存する。
- 画面には信号線（シアンの破線とインターロック記号）、作動中の赤い帯、ルール編集欄を表示する。弁のゴーグルにもトリップを表示する。
- ゲームテストは 724 件すべて通過した。

## 0.52.77 DCS 第6段階: アンモニア→火薬ワールドの計器室、配管探索の通過処理

- アンモニア→火薬ワールドに計器室（ガラス窓付き）を作り、4 区画の DCS 端末を置いた。トランスミッタは液体窒素タンク TK-101、水素ホルダー TK-102、圧縮機吐出の FT-101、反応塔 R-101、気液分離器 V-101、NH₃ 送液ラインに新設した調節弁 CV-101（手動 100 %）、蒸発器 TK-103。インターロックは「TK-103 液位 > 90 % で CV-101 全閉」。最初の火薬は 1,222 tick 目で変わらない。
- 配管探索で、トランスミッタのない機器（熱交換器、冷却器、圧縮機など）は終点にせず中継として通過する。出口は入ってきた向きの反対側の面の口を優先し、無ければ入口と同じ流体（混合気体はその成分とも一致）が流れる口を使う。冷却水など別の流体の口へは進まない。遠心式機械のボリュート各セルも機器の一部として扱う。出口のパイプ自体がノードなら、そこを終点にする。
- T 字で合流する 2 本の供給どうしは結ばない（合流点で両側から流れ込んでいる経路の線は描かない）。
- インターロックの信号線は機器の上を通る直交の破線にし、インターロック記号を横線の中央に置いた。
- 試運転ワールドの検査で、摩耗しない調節弁が配管にあるとエラー文の組み立てで落ちていた不具合を直した。
- ゲームテストは 725 件すべて通過した。

## 0.52.78 グラフィックパネル（第1段）: 連結パネル、全プラント探索、空間射影レイアウト

- グラフィックパネル（process_graphic_panel）を追加した。壁に貼る薄型パネルで、同じ向きで隣り合うものは最大 8×6 ブロックの 1 枚の画面に結合する。1 ブロックあたり 2×2 の升目を持つ。
- 計装リンクツールで起点の設備を右クリックし、続けてパネルを右クリックすると、そこから配管網全体を探索して系統図を作る（スニーク右クリックで再探索）。トランスミッタは不要で、到達した全設備（タンク、塔、熱交換器、圧縮機、ポンプ、調節弁など）がノードになる。上限は 64 基・パイプ 4096 ブロック。
- 各設備のワールド座標を、パネルから見た左右と高さに射影して升目に配置する。重なりは上流から順に最寄りの空き升目へずらす。升目が足りなければ必要数を表示する。
- パネルには設備アイコン、充填率・開度の外周リング、状態 LED、タグを表示する。結線は直交線で流体の色に塗り、実際に流れている線だけ上流から下流へ光点が流れる。
- ゲームテストは 729 件すべて通過した。

## 0.52.79 グラフィックパネル（第2段）: ゴーグル表示、設定画面、プル型制御、緊急停止

- パネル上の設備アイコンにゴーグルで照準を合わせると、その設備の統一表示（状態・工程・貯蔵量・条件・設備・処理量・対処）を出す。設備がクライアントにロードされていなければ、パネルが同期した要約を同じ並びで出す。
- アイコンを右クリックすると軽量設定画面が開く（DESIGN.md に例外を追記）。タンク類は目標レベル・再開しきい値・プルモード、全設備で緊急停止を設定できる。サーバー側で距離（8 ブロック）、建築権限、範囲、再開しきい値 < 目標を検証する。
- プルモードのタンクは、液位が再開しきい値以下で「補充要求」（LED 青点滅）、目標以上で「充足」になり、その間は状態を保つ（ヒステリシス）。補充要求中は上流（別のタンクの手前まで）の手動の調節弁を全開、充足で全閉にする。ループやパネル制御中の弁は触らない。機械の運転許可フラグは mod に無いので、操作するのは調節弁だけ。
- 緊急停止は、弁なら全閉で保持、タンクなら直上流の弁を全閉で保持し、プル制御も再開させない。LED は赤。インターロックのトリップとは別。
- タグ文字を大きくし、アイコンを正面向きで描くようにした。Ponder を追加した。
- ゲームテストは 732 件すべて通過した（10 % で開、90 % で閉、50 % で閉のまま、20 % で再開、緊急停止の保持、設定の検証）。

## 0.52.80 グラフィックパネル（第3段）: ハーバー・ボッシュ試験プラントでの検証

- アンモニア→火薬ワールドの計器室を広げ、北の内壁に 8×6 ブロックのグラフィックパネルを付けた。プラント運転中（1000 tick 目）に製品タンクを起点に連結し、製品タンクにプルモード（目標 80 %、再開 30 %）を設定した。最初の火薬は 1,222〜1,227 tick 目で変わらない。
- 実プラントで、数ブロックごとの昇圧ポンプがすべて設備ノードになり、64 基の上限を使い切って系統図が埋まっていた。ポンプは配管の一部として扱い、流れの向きだけに使うようにした（約 37 基に減少）。
- 平坦なプラントが最下段に詰まっていたため、配置の縦位置を「高さ＋奥行きの半分」（計器室から見下ろした斜投影）にした。
- ゲームテストは 732 件すべて通過した。

## 0.52.81 計装ボードと計装リンク（グラフィックパネルの作り直し）

- オーナー指定により、グラフィックパネル・計装リンクツール・DCS フィールド発信器を廃止した。
- 計装リンク（`instrument_link`）を追加した。形はレッドストーンリンクと同じで、色だけ青緑に変えた。機器・タンク・弁・配管の面に付け、2 つの周波数スロットにアイテムを入れる。同じ周波数のリンクは 1 つのプラントネットワークになる（P&ID 端末もこれを使う）。
- 計装ボード（`instrument_board`）を追加した。モデルは Create のディスプレイボードで、最大 8×6 ブロックまで結合する。周波数スロットは左下ブロックの左端面にある。
- ボードには、同じ周波数の計装リンクが付いた機器だけを表示する。各機器はファクトリーゲージの枠に機器のブロックアイコンを入れて、位置から自動で並べる。数値は出さない。
- 機器同士は、ゲージと同じ直角の線と、流れの向きの矢印でつなぐ（Create の部品モデルを使用）。経路は既存の P&ID 配管探索で求め、リンクのない配管・ポンプ・弁・機械は線が通り抜ける。Create の灰色 0x888898 は暗い盤面でほぼ黒に見えたため、明るめの灰色にした。
- ゲージにゴーグルを向けると、その機器本体を見たときと同じゴーグル表示を出す。右クリックの設定画面は、ファクトリーゲージの画面を流用した（目標・再開・プル・非常停止）。
- アンモニア→火薬ワールドで確認した。ボードには 7 機器と 6 本の線（窒素・水素 → FT-101 → R-101 → V-101 → CV-101 → TK-103）が出る。ゴーグル表示とゲージの設定画面も確認した。最初の火薬は 1,222 tick。
- Ponder（計装リンク・計装ボード・DCS 端末の説明）を新しい手順に書き直した。ゲームテストは 731 件すべて通過した（不安定な既知テスト 1 件は再実行で通過）。

## 0.52.82 アンモニア→火薬ワールドの計装ボードに全設備を表示

- 指摘: 計装ボードに設備が足りない。原因はワールド側で計装リンクを DCS の7機器にしか付けていなかったこと。
- `AmmoniaGunpowderPlaytestWorld.plantLinks()`: プラント範囲の計測できる機器すべてに計装リンクを付ける（ポンプ、塔の下のブレイズバーナー、圧縮機の吸込口は除外、吸収塔は空きのある最上段のリングポート1つ）。31機器がボードに出る。`mount()` は上面にも置けるようにした。
- `PlantTopologyScanner`: ブロックにアイテムがない機器（熱交換器のコントローラー）は、ピックブロックで得るアイテムをアイコンにする。空の枠が出ていたのを修正。
- 確認: クライアントでワールドを生成し、ボードに31機器とアイコンが出ること、最初の火薬が 1,222 tick のままであることを確認。ゲームテスト 731 件すべて成功。

## 0.52.83 計装ボード: 流れ順の配置と重ならない線

- 指摘: ボードの線が重なっていてわかりにくい。原因は、配置がワールド座標をそのまま縮めたもので、線もゲージ間を直角1回で結ぶだけだったこと。
- `GraphicLayout.layout`: 線でつながった機器を流れの順に左→右の段に並べる（最長経路で段を決め、原料は最初に送る段の直前へ）。段内は前後の段の位置の平均で並べ替えて交差を減らし、送り元と同じ高さにそろえる。ゲージの間には線用の空きスロットを置く（盤面に応じて最大3）。どこにもつながらない機器は右端の1列。収まらないとき・線が1本もないときは従来の座標投影。
- `GraphicLayout.route` と `InstrumentBoardRenderer`: 線をスロット格子の経路探索で引く。他のゲージの上は通らず、別の線と同じ向きに重なるのと別の線の上で曲がるのは大きな負担、交差は小さな負担。同じ機器から出る線どうし・同じ機器へ入る線どうしは合流してよい（T字）。経路はゲージと線が変わったときだけ計算し直す。
- 計装ボードの最大サイズを 8×6 から 16×12 ブロックに拡大（ポンダーの文も更新）。
- アンモニア→火薬ワールド: 制御室を x 24〜44、z 8〜20 に広げ、ボードを 16×6 に。DCS 端末は南の壁へ移した。
- ゲームテスト `flowRunsLeftToRightWithRoomForLinesAndLinesNeitherOverlapNorCrossGauges` を追加。732 件すべて成功。クライアントでワールドを作り直して確認（最初の火薬 1,222 tick）。

## 0.52.85 ガスホルダーの撤去を取り消し

- 指定: ガスホルダーは必要なので元に戻す。0.52.84 のコミット（ガスホルダー・スリーブ・汚染ガスの撤去と、アンモニア→火薬ワールドの水素の電解槽直送）を `git revert` で取り消し、ソース・アセット・文書・ワールドとも 0.52.83 と同じ内容に戻した（ビルド番号とこの記録だけが異なる）。
- 確認: 0.52.83 との差分がバージョンと報告書以外にないことを確認し、全体ビルド成功。

## 0.52.86 計装ボードをミニ・ニキシー管表示に

- 指定: ボードのゲージを 1/2 ブロックのミニ・ニキシー管にし、小さくても読める高解像度の書体を使う。普段は DCS のタグ、ゴーグル着用時だけ実測値。線は流体ごとの色で光らせ、流れのパルス・交差の跨ぎ・状態ごとの点灯/点滅を付ける。土台は今の計装ボードのまま（任意の壁への自動展開はしない）。
- 書体: `font/nixie.json`（ビットマップ、1文字 24×45 px を 9 フォントピクセルで描画＝通常の約5倍の解像度）。Liberation Sans Bold（SIL OFL）を 64% に細めて作成。生成スクリプト `tools/generate_nixie_gauge.py`（管の面 `textures/block/dcs/nixie_gauge.png` も生成）。
- 管: 真鍮の縁の付いた管が盤面から 1.5 px 出て、暗いガラスに最大6文字。運転中=橙、プル要求中=明るい橙＋青ランプ、待機=暗く明滅、警報=赤く点滅して LOW（供給不足）/HIGH（出口満杯・閉塞）/ERR（トリップ等）とタグを交互表示、未ロード=消灯に近い。隅のランプも同じ色。文字の決定は共通側 `dcs/NixieText`。
- ゴーグル: 液面 %、温度 ℃（無ければ圧力）、弁の開度 %、ポンプ・圧縮機は RUN/OFF、流量計は流量。
- 線: 自前の発光四角形で描画。液体はその流体の色（白なら水色）、気体は淡い黄色、止まった線は灰色。流れている線は送り側から受け側へ点が流れ（速さは流量に比例）、受け側の管の縁に矢印。縦の線が別の線の横切る所を通るときは半円で跨ぐ（`GraphicLayout.crossings`）。
- 不具合修正: ボードの線の「流れている」判定が常に偽だった（ネットワークの辺には配管リストが無く、空のリストを調べていた）。配管リストが無いときは、5秒ごとの再走査で見つかった流体の有無で判定する。
- ポンダー: 計装ボードの layout・goggles の文を日英中で更新（場面は同じボードがニキシー管で描かれる）。
- ゲームテスト: `nixieTubesSpellTagsCodesAndGoggleValuesAndCrossingLinesHop` を追加（跨ぐ位置、タグ/LOW の交互、ゴーグル値、6文字以内）。全 733 件合格。
- ワールド: アンモニア→火薬ワールドで VERIFIED、最初の火薬は 1,222 tick で変わらず。線 29/29 本が流れ判定。撮影にタグ表示（ゴーグル無し）のボード画像 `ammonia-gunpowder-graphic-panel-tags.png` を追加し、`ammonia-gunpowder-graphic-panel.png` はゴーグル着用の実測値表示に。報告に `graphicPanelFlowingLines` を追加。

## 0.52.87 計装ボードのゲージを Create のニキシー管に

- 指定: 単色で Create らしくない、ニキシー管が管に見えない、書体が違う → Create っぽくする。
- ゲージ: 0.52.86 の自作の茶色い面と書体をやめ、Create のニキシー管（Create の nixie_tube テクスチャのソケットとガラス、Create と同じ2色重ねのバニラ書体の数字）を真鍮ケーシングの台の上に並べる。半ブロックに収めるため、タグは「TK / 101」のように2段、4文字以下や数字の無い語（HIGH、RUN）は1段（`NixieText.rows`）。描画は既存の `NixieStrip` を使い、ガラスを Create の元の色に戻した。
- 状態の色: Create のニキシー管の染色色で表す。運転=橙、プル要求=水色、待機=黄色でゆっくり点滅、警報=赤で速く点滅（LOW/HIGH/ERR と交互）、未ロード=灰。角のランプは廃止。
- 削除: `font/nixie.json`、`textures/font/nixie.png`、`textures/block/dcs/nixie_gauge.png`、`tools/generate_nixie_gauge.py`。
- 線（流体色・パルス・跨ぎ）は 0.52.86 のまま。台が線の端を覆うので、線はゲージの下に潜らない。
- ポンダー: layout の文を日英中で更新。ゲームテストに段分けの確認を追加し、全 733 件合格。
- ワールド: VERIFIED、最初の火薬は 1,227 tick（0.52.86 は 1,222。描画だけの変更で、実行ごとの揺れ）。線 29/29 本が流れ判定。ボードの画像2枚とワールドを更新。

## 0.52.88 ニキシー管を機器の種類ごとの色に、台からのはみ出しを修正

- 指定: はみ出している、一色すぎる → いろんな色で光らせる。
- 色: 管は機器の種類ごとの Create のニキシー管の色（タンク=水色、反応器=橙、熱交換器=黄緑、分離器=赤紫、塔・吸収塔=紫、ポンプ・圧縮機・タービン=黄、調節弁=桃、流量計=青緑、その他=緑）。状態は点滅で表す：待機=灰色との間でゆっくり、プル要求=白との間でゆっくり、警報=赤で速く（LOW/HIGH/ERR と交互）、未ロード=灰。
- はみ出し: 管の列を 7.2×6.8 px から 6.2×6 px に縮め、台（7.8 px）からの突き出しを 2.5 px から 1.2 px に減らした。斜めから見ても管が真鍮の台の内側に収まる。
- ポンダーの layout の文（日英中）とプレイテスト文書を更新。ワールドは VERIFIED、最初の火薬 1,227 tick、線 29/29 本が流れ判定。ボードの画像とワールドを更新。

## 0.52.89 ニキシー管は橙に統一、線を流体ごとの色に

- 指定: ニキシー管の色は変えない。複数の色を使うのはつながっている所（線）の話。
- 管: 0.52.88 の機器の種類ごとの色をやめ、常に Create のニキシー管の橙。状態は点滅だけで表す（待機・プル要求=ゆっくり点滅、警報=速く点滅して LOW/HIGH/ERR と交互、未ロード=消灯）。
- 線: これまでは液体=流体の色合い、気体=淡い黄色で、このワールドでは大半が同じ黄色だった。ボード上の流体ごとに10色のパレットから別々の色を割り当てる（流体 ID の順、赤は警報用・灰は停止用に外した）。止まっている線は灰色のまま。
- ポンダーの layout の文（日英中）とプレイテスト文書を更新。ワールドは VERIFIED、最初の火薬 1,222 tick、線 29/29 本が流れ判定。ボードの画像とワールドを更新。

## 0.52.90 計装ボードの線の光にむらを付ける

- 指定: 線は一色ではなく、むらを持たせて光らせる。
- 線: 1/32 ブロックごとの小片に分けて描き、各小片の色を流体の基本色から色相 ±約25°、明るさ 0.42〜1.0 倍の範囲で揺らす（長さの違う2つの波の和なので不規則に見える）。流れている線ではこの模様が受け側へ流れる。止まっている線は灰色で、模様は止まる。ニキシー管は橙のまま。
- ポンダーの layout の文（日英中）とプレイテスト文書を更新。ワールドは VERIFIED、最初の火薬 1,222 tick、線 29/29 本が流れ判定。ボードの画像とワールドを更新。

## 0.52.91 計装ボードの線を Create のファクトリーゲージの線に寄せる

- 指定: 元のファクトリーゲージに寄せる。
- 線: 0.52.86〜0.52.90 の自前の単色四角形（流体ごとの色・むら・パルス・跨ぎ）をやめ、Create のファクトリーゲージの線と矢印のモデル（明るい芯と暗い縁の濃淡があるテクスチャ）で経路を描く。流れている線は Create と同じ動く模様（`AllSpriteShifts.FACTORY_PANEL_CONNECTIONS`）に切り替え、色は Create のゲージ線と同じく状態で決める：受け側の機器が運転中=緑 #9EFF7F、待機中=青緑 #22AFAF、プル要求中=青 #3D6EBD から白へ明滅、警報中=暗赤 #5B3B3B から橙赤 #E5654B へ明滅、止まっている線=灰 #888898。暗いボードで読めるよう線は発光（全光量）。
- 交差の跨ぎは Create の線にないのでやめた（Create と同じく交差は高さを交互にずらす）。`GraphicLayout.crossings` とそのテストの部分を削除。
- ゲージの真鍮の台を 7.8 px から 6.6 px に、管を 5.6×5.4 px に縮め、受け側の矢印が台に隠れないようにした。
- ポンダーの layout の文（日英中）とプレイテスト文書を更新。ゲームテスト 733 件合格。ワールドは VERIFIED、最初の火薬 1,222 tick、線 29/29 本が流れ判定。ボードの画像とワールドを更新。

## 0.52.92 計装ボードを実際の配置どおりに、ポンプ・弁をアイコンで表示

- 指定: バルブやポンプの表示がない。配置は実際に置いてあるのと同じにする（流れ順の並べ替えはわかりづらい）。
- 配置: `GraphicLayout.layout` の流れ順レイアウト（layered）を削除。ボードの前に立った向きでプラントを上から見た平面図にする（視点の右＝ボードの右、奥＝上）。座標が 1.5 ブロック以内の機器は同じ列（行）にまとめ、行は2マスおき、列は前の列と同じ行を使うときだけ2マス（線を通す空き）、そうでなければ1マス進める。入りきらないときは位置に比例して詰める。重なった機器は最寄りの空きマスへ。
- ポンプ・弁: 配管走査（`PipeTopology`）が見つけた経路の配管列を辺に持たせ（保存・同期はしない、5秒ごとの再走査で更新）、そこにある Create のメカニカルポンプ・流体バルブ・スマート調節配管・圧力弁を `Fitting`（ブロックのアイテム ID と経路上の位置 0〜1）としてボードの辺に記録。ボードでは線の経路上の対応するマスにそのブロックのアイコンを発光で描く（同じマスに重なる分は1つ）。辺に配管列が入ったので、線の「流れている」判定も本来の配管ごとの判定になる。
- ボードの最大サイズを 16×12 から 24×12 に。アンモニア→火薬ワールドの制御室を西へ x=12 まで広げ、ボードを 22×6 にした（平面図で 43 列が必要）。
- ポンダー: 弁のアイコンを線に表示し、layout・passthrough・place の文（日英中）を更新。
- ゲームテスト: レイアウトのテストを「ワールドの並びを保ち、行内の隣は空きを空け、奥の機器は上」に書き換え、ポンプの付いた配管でボードの辺にポンプが載ることを追加。全 733 件合格。
- ワールド: VERIFIED、最初の火薬 1,222 tick、線 29/29 本が流れ判定。ボードの画像とワールドを更新。

## 0.52.93 計装ボードのニキシー管を 16×8 px に

- 指定: ニキシー管の部分が小さすぎる。横16px・縦8pxにする。
- `InstrumentBoardRenderer` のニキシー管の並び（`TW`×`TH`）を 5.6×5.4 px から 16×8 px にし、下の真鍮の板も同じ 16×8 px にした（以前は 6.6 px 角）。
- 1マスは 8 px なので、同じ行で空きを1マス挟んで隣り合う計器は板の端が接し、その間の短い線は板の下に隠れる。
- ワールド: VERIFIED（最初の火薬 1,013 tick）。ボードの画像とワールドを更新。

## 0.52.94 航空写真で計装ボードの並びを確認

- 指定: 航空写真を撮って、ボードが本当に実際と同じ位置関係か調べる。
- アンモニア→火薬ワールドに、北を上にして真上から撮る `ammonia-gunpowder-aerial.png`（高さ 26、x=48 の上空）を追加。
- ワールドのレポートに `graphicPanelPairsOutOfPlace` を追加: ボードの全31機器のどの2つについて、東西の順とボードの左右、南北の順とボードの上下が逆になっている組の数。結果は 0（465 組すべて一致）。
- 写真と比べた違い: 間隔は実寸に比例しない（行は等間隔、同じ行の隣は線用に1マス空け、1.5 ブロック以内の差は同じ行・列）。位置は各機器の基準ブロック（角）で取っている。
- ワールド: VERIFIED（最初の火薬 1,222 tick、線 29/29）。

## 0.52.95 計装ボードの線を実際の配管の通り道に合わせる

- 指定: パイプの配置と位置関係を（ボードの線で）同じにする。
- `GraphicLayout.guide`: 辺の配管列の各ブロックを、機器を置いたのと同じ写し方でボードのマスに写す（各軸で、隣り合う機器の座標とマスの間を直線補間。外側は1ブロック半マス）。隣の配管は1軸しか違わないので、写したマスの間はまっすぐ埋める。
- `GraphicLayout.route` に道筋（guide）付きの版を追加。道筋から外れるマスは1歩ごとに +6 の費用で、ゲージ（+80）や他の線（+40）に重なる所だけ外れて迂回する。道筋のない辺（配管列が空）は従来どおり。
- 配管列をクライアントへも同期する（以前はサーバーの「流れている」判定だけに使用）。クライアントは配管か機器かマスが変わったときだけ経路を引き直す。
- ポンダー（passthrough の文、日英中）と遊び方の説明を更新。
- ゲームテスト: 北へ大回りする配管の線が、間の機器より上の行まで回り込むことを追加。全 733 件合格。
- ワールド: VERIFIED（線 29/29、並びの逆転 0）。航空写真と並べ、北側の2つの大回りと分離器→合成塔の戻りが同じ形に出ることを確認。

## 0.52.96 配管で合流した気体の割合を流れる速さで決める

- 指定: 2つの気体が合流すると必ず50％ずつの混合気体になる。流れる速度に応じて比率が変わるようにする。
- 原因: T字の先の配管の流れ（ゴーグルに出る中身）は、合流した2つの流れの包みを `MixtureHelper.merge` でそのまま足していたので、包みの量が同じなら常に半々だった。運ばれる実物（ポンプごとの純ガス）は以前から速さどおりの比で届いていた。
- `PipeGasFlow`: 配管を実際に通った気体の量を成分ごとに記録（1 tick に 0.9 倍で減衰する平均、サーバーのみ、保存しない）。`FluidRoutes.observe` がポンプの送り出しのたびに経路上の配管へ記録する。
- `GasJunction.join(carried, incoming, pipe)`: T字でできた混合気体の割合を、そのT字を最近通った各気体の量の比で作り直す（1000 mB 以上の整数 mB、温度・圧力はそのまま）。まだ通っていない気体があるうちは従来どおり。
- `MixturePipeConnectionMixin`: 同じ気体の組の混合気体のまま割合が1％より大きく変わったときは、流れの中身を新しい割合に置き換えて下流へ渡し、クライアントへ同期する（流れは切らない）。
- ポンダー（混合物の運び方、日英中）に「割合は流れ込む速さで決まる」を追加。
- ゲームテスト: 4 rpm の窒素と 12 rpm の水素が合流するテストに、T字の先の配管の中身が届いた比（約1:3）と同じ割合であることを追加。全 733 件合格。アンモニア→火薬ワールド VERIFIED（最初の火薬 1,222 tick）。

## 0.52.97 計装ボードの機器を P&ID 記号に

- 指定: 参考画像のようなグラフィックパネルにする。選ばれた項目: 機器を P&ID 記号で描く、タグを橙色の札で出す、タンクの液面を記号の中に実際の値で出す、配管途中のポンプ・弁も記号にする（線は Create のファクトリーゲージ風のまま）。
- 記号の絵 `textures/gui/instrument_board_symbols.png`（32 px の升を4×4）: 反応器（触媒の段）、蒸留塔（互い違いの段）、吸収塔（充填層の×）、熱交換器（丸にジグザグ）、分離器（ミストパッド付きのドラム）、タンク（ドーム屋根、中は液面用に空ける）、ポンプ（丸と吐出口と脚）、圧縮機（出口へ狭まる台形）、タービン（広がる台形）、調節弁（蝶形＋ダイヤフラム）、計器（丸）、その他（箱）、手動弁（蝶形＋ハンドル）、安全弁（アングル弁＋ばね）、白（色付きの四角用）。中身は暗色で塗り、太い茶橙の縁に明るい芯線で光る真鍮管風にした。
- `InstrumentBoardRenderer`: ニキシー管と真鍮の台をやめ、機器ごとに記号（11 px 角、発光）と、その下の札（高さ 4.4 px、橙の縁・こげ茶の地・橙の文字）を描く。札の文字は従来のニキシー管と同じ（タグ、ゴーグルで実測値、待機・プル要求でゆっくり、警報で速く点滅し LOW/HIGH/ERR と交互）。タンクは記号の内側に液面を水色で実際の割合の高さまで塗る。配管途中のポンプ（ステンレスポンプ含む）・流体バルブ・スマート調節配管・圧力弁は 6 px の記号で線の上に出す（他のブロックは従来どおりアイコン）。
- ポンダーの layout の文（日英中）と遊び方の説明を更新。
- ワールド: VERIFIED（最初の火薬 1,227 tick、線 29/29、並びの逆転 0）。ボードの画像とワールドを更新。描画のみの変更のためゲームテストは今回は回していない。

## 0.52.98 計装ボードの反応塔を大きく、内部の升目付きに

- 指定: 反応塔を大きくする。目（内部の升目）が付いていない。
- 記号の絵の反応器の升を描き直し: 16×32 px の縦長カプセルの中に、2列の升目（縦の仕切りと横の段で「目」の形）を入れた。
- `InstrumentBoardRenderer`: 反応器（DeviceType.REACTOR）だけ幅 9 px・高さ 24 px で描く（他の記号は 11 px 角）。下端は他の記号と揃え、上の行へ伸びる。同じ列のすぐ上の行に機器があると重なる（ponytail コメント、行を空けるレイアウトが改善策）。アンモニア→火薬ワールドでは反応器の上に機器はない。
- ワールド: VERIFIED（最初の火薬 1,227 tick）。ボードの画像とワールドを更新。描画のみの変更のためゲームテストは回していない。

## 0.52.99 — 合成ゴム（乾燥昆布代替）と工業ポーション

- 合成ゴム: ブタジエン＋スチレン（またはエチレン＋プロピレン）＋水を攪拌槽で加熱→合成ラテックス。ラテックス＋塩水で凝固・脱水→合成生ゴム。生ゴム2＋硫黄粉をCreateプレス（加熱コンパクティング）で加硫→合成ゴムシート8。
- シートは `#create_refinery_n_reactors:kelp_alternatives` タグ付き。乾燥昆布を使うCreateレシピ（ベルト、スパウト、ファンネル、トンネル、ホースプーリー、エレベータープーリー）に代替レシピを追加。
- 工業ポーション: ネザーウォート＋主原料＋エタノール250mB＋水750mBを攪拌槽で抽出→粗抽出液（回復・俊敏・耐火・暗視・再生・力・水中呼吸の7種）。蒸留塔でエタノール回収＋標準ポーション＋濃縮（II）ポーションに分離。レッドストーンで安定化→延長版。瓶詰めはCreateのスパウト（250mB/本）。
- 蒸留塔の出力がDataComponent（ポーション種別）を保持するよう修正。プロセス表の出力に `components` を指定可能に。
- Ponder: manufacturing_rubber に4工程追加、manufacturing_potions を新設。
- GameTest: `syntheticLatexBecomesRubberSheetAndReplacesKelp`、`swiftnessExtractSplitsIntoPotionsAndBottles` を追加。全735件合格。

## 0.53.0 — 統合コンビナートのテストワールド

- 新しいプレイテスト `KombinatPlaytestWorld`（`-Dcreateplant.kombinatPlaytest=true`）。アンモニア・火薬ラインを中央に置き、北に石油化学・合成ゴム（`KombinatPetrochem`）、南に工業ポーション（`KombinatPotions`）、制御室に2枚目のグラフィックパネル（`KombinatControlRoom`）を加えて、全区画を同時に運転する。
- 原油の軽油でディーゼルエンジン5台を回し、電解槽の交流発電機を駆動する（`GunpowderPlant.dieselDriven`）。
- `AmmoniaGunpowderPlaytestWorld` の計器リンク取り付けとパネル配置を、周波数と向きを引数で渡せる形にした（2枚目のパネルで再利用）。
- ティックレート1000で全区画が合格：ポーション瓶6種は226 tick、火薬は8,332 tick、合成ゴムシートは26,661 tick。2枚目のパネルには、配置が逆になった組が5組残っている。
- ワールド：`docs/playtests/kombinat-world.zip`、説明：`docs/playtests/kombinat.md`。

## 0.53.1 — 計装ボードの重なりとポンダーのクラッシュ

- 計装ボードのポンダーで、まだ表示していない区画を隠そうとしてNPEで落ちていた（`GraphicPanelPonderScenes`）。その手順を削除した。
- ボードの自動配置（`GraphicLayout.layout`）：記号と名札は1マスより大きいので、場所があるときは2×2マスの格子に並べ、反応塔は上に3マス分を確保する。重ならない空きがなければ、従来どおり1マスずつ詰める。`GraphicLayout.clash` で重なりを判定する。
- GameTest：広いボードでは重なる組が0になることを確認。全736件合格。
- 統合コンビナート：両パネルとも重なり0組。正面からの写真 `kombinat-board-south.png` と `kombinat-board-north.png` を追加し、ワールドZIPを作り直した。

## 0.53.2 — 統合コンビナートを開き直すとアンモニア分離器で落ちる

- 開き直したワールドで、アンモニア分離器（`AmmoniaSeparatorBlockEntity.condense`）が `A mixture cannot hold both gases and liquids` でサーバーごと落ちていた。
- 原因：凝縮しきれずに残った1 mB未満の蒸気（`Held`）は、別の蒸気が凝縮し始めると、ガス出口へ送るために残りのガスへ混ぜる。このとき保存された残りは低温で、液体と判定されていた。
- 対処：残りがガスと判定されないときは、ガスに混ぜずに捨てる（1 mB未満）。
- 確認：`-Dcreateplant.kombinatReload=<セーブ名>` を付けると、保存済みのワールドを開いて2400 tick回す。配布したワールドZIPで、修正前は落ち、修正後は2400 tick回ることを確かめた。

## 0.53.3 — プラントを組み直したときの計装ボードの描き直し

- ボードは1秒ごとに、前回の配置の元（`signature`）と比べて描き直す。この元に入っていた配管は本数だけで、継手（ポンプ・弁）は入っていなかった。そのため、同じ本数で引き直した配管や、途中に足したポンプ・弁はボードに出なかった。
- `signature` に、配管の位置とその上の継手をすべて入れた（`InstrumentBoardBlockEntity.update`）。
- GameTest `theBoardRedrawsItselfWhenThePlantIsRebuilt`：手で `update()` を呼ばずに、ボードが自分で次の変化に追いつくことを確認する。
  - 配管を切ると線が消える。
  - タンクとリンクを足すと機器が増える。
  - 配管をつなぎ直すと線が戻る。
  - 配管を1本ポンプに替えると、線の上にポンプが出る。
  - ポンプの確認は、修正前は失敗し、修正後は合格した。全737件合格。

## 0.53.4 — 押込通風式空冷式熱交換器の計測リンク / 計装ボードのポンプ非表示

- 押込通風式空冷式熱交換器は流体をスライス内のタンクに持ち、上部ヘッダーからしか流体を出さないため、`ProcessMeasurement.of` が「タンクなし」と判定し、どのブロックに計測リンクを付けても反応しなかった（長さに関係なく）。前端スライスで全スライスの高温側・低温側タンクをまとめて読む（`ForcedDraftCoolerBlockEntity.bankTanks`）ようにし、ブロックエンティティを持たない外装パーツは `ProcessMeasurement.master` でスライス基部へ解決するようにした。
- 計装ボードの線上にポンプのアイコンを描かない（弁は従来通り）。ポンダー文言も更新。
- ゲームテスト追加: 長さ12の空冷式熱交換器の全ブロックが1つの機器として計測される／長さ3・12の流体熱交換器の全ケーシングが制御部に解決される／手置きの長さ12の流体熱交換器にリンクが繋がる。740件すべて合格。

## 0.53.5 — 手で伸ばした流体熱交換器の計測リンク

- 2個置いた所で制御部が出来た後、その最初の端より手前側へケーシングを置き足すと、制御部が列の途中に残る。途中の制御部は自分の位置に流体の口を持たないため `ProcessMeasurement.of` が「タンクなし」と判定し、どのケーシングに計測リンクを付けても反応しなかった。端から順に置いた場合だけ動いていた。
- 流体の口が見つからない流体熱交換器・管型反応器の制御部は、管側の口（`rowPort(0,0)`）で読むようにした。
- ゲームテスト追加: 真ん中から両側へ置き足した長さ12の流体熱交換器にリンクが繋がる（修正前は全ケーシングで master=null）。741件すべて合格。

## 0.53.6 — 計装ボードの撹拌槽・吸収塔・反応塔の固有アイコン

- 吸収塔（`large_absorption_tower`）は `DeviceType.classify` の名前判定 "absorb" に "absorption" が当たらず、反応器（REACTOR）として表示されていた。"absorption" を加えて ABSORBER に分類。
- 撹拌槽（通常・蓋付き）は名前の "tank" でタンク扱いだった。`STIRRED_TANK`、反応塔は `REACTION_TOWER` を新設（タグの文字は従来どおり R）。リンクに保存された種別は次の確認で自動的に更新される。
- 記号シートを 128×256（4×8 セル）に広げ、撹拌槽（モーター付き容器、液面の上に撹拌翼を重ねる）、反応塔（触媒層2つの縦長、従来どおり2段分）を追加し、吸収塔をスプレー＋×印の充填層の太い塔に描き直した。ガス化炉・電解炉・管型反応器は従来の REACTOR 記号のまま。
- DCS画面・ゲージ値・プル対象（vessel）・レイアウトの縦長判定を新種別に対応。ポンダー文言に3種の記号を追記。
- ゲームテスト追加: 撹拌槽・吸収塔・反応塔がそれぞれ STIRRED_TANK / ABSORBER / REACTION_TOWER になる（修正前は吸収塔が REACTOR）。742件すべて合格。統合コンビナート（ammonia, potions）のボードで3種が描き分けられることを目視確認。

## 0.53.7 — 長い熱交換器の向流上限 / 火薬ワールドの窒素熱交換器を12ブロック1台に

- 向流の熱交換は長さに関係なく「移せる熱の90 %」で頭打ちだった（`COUNTERFLOW_EFFICIENCY`）。そのため3ブロック×3台直列なら 1−0.1³ まで温まるのに、9や12ブロック1台は面積が増えても約244 Kで止まり、火薬ワールドは3台直列にしていた。
- 上限を `ThermalEquipment.counterflowCap(area)` に変え、3ブロック以下は従来通り90 %、それより長いと3ブロックずつの直列と同じ 1−0.1^(長さ/3)（9ブロック 99.9 %）にした。短い熱交換器の挙動は変わらない。
- 火薬（アンモニア）ワールドの窒素熱交換器を12ブロック1台に置き換え。窒素は約291 Kで出て、統合コンビナート全区画が合格（potions 226、ammonia 8392、petro 26651）。kombinat-world.zip とスクリーンショットを更新。
- ゲームテスト742件すべて合格（向流の教科書値テストは12ブロックの上限を使うよう更新）。

## 0.53.8 — 計装ボード: 誤った配管エッジ、交差のまたぎ表示、熱交換器の接続方向

- 統合コンビナートのワールドを開き直すと、ボードで水素ホルダー TK-102 と冷却水のクリエイティブタンク TK-104 がつながって見えていた。原因は配管走査（`PipeTopology.walk`）が、圧縮機手前のT字で合流する水素と窒素の2本の供給を、TK-102→E-101 のエッジとして拾っていたこと。合流の判定は流れの向きだけで行っていたため、窒素ポンプが絞られて流れが止まっている間は合流と見抜けなかった。経路上のポンプが互いに逆向き（T字に向かって押し合う／T字から押し出し合う）なら、流れがなくても合流として捨てるようにした。そのエッジと、TK-104 の冷却水の線が同じ列を通って一本に見えていた。
- 交差: 縦の線が横の線と交差する所では、縦の線が交差点の両側で途切れ、横の線がその上をまたぐ（分岐・合流はそのまま）。
- 流体熱交換器: 管側（端面、プロセス）の線は記号の左右から、胴側（上のノズル、冷却水やスチーム）の線は上下から接続するよう経路を制約（`GraphicLayout.route` の axes、守れない時は自由経路）。記号のジグザグ（伝熱管）を縦向きに描き直した。
- E-101 の「出力満杯」は、窒素が圧縮機のT字へ直接送られており（ガスタンクはない）、DCS が窒素ポンプを絞っている間は出口が満たされたままになるためで、不具合ではない。
- ゲームテスト追加: 止まったポンプ2台がT字へ押し込む2本の供給は互いのエッジにならない。743件すべて合格。開き直したワールドのボードで TK-102 が FT-101 にだけつながることを目視確認。

## 0.53.9 — board lines to the large absorption tower

- The north board stopped short at the right end: the absorber T-101 had only its top-outlet line, and the lines R-104→T-101, TK-111→T-101 and T-101→R-105 were missing.
- Cause: the link sits on a ring port of the tower, and a ring has no owner. PipeTopology.footprint therefore took that one ring cell as the whole tower, so pipes on the other storeys never met it.
- Fix: the footprint flood follows every storey and ring of the same tower (`PipeTopology.column`).
- Separate runs between the same two machines, such as the feed and the return between R-104 and T-101, are now kept apart. Before, PipeTopology and PlantTopologyScanner kept one edge per pair. Two walks are now treated as one run only when they share pipes.
- Gametest `aLinkOnAnAbsorberRingFindsPipesOnTheTowersOtherStoreys`: 744/744 pass. The ammonia playtest now shows all four absorber lines.

## 0.53.10 — board lines kept clear of tag plates and tall symbols

- On the north board the return R-104→T-101 ran along the slot row under the two gauges' tag plates, so it was hidden and the right end looked unconnected.
- `GraphicLayout.route` takes each gauge's `tall` flag. These cells are now costly:
  - running across the slot under a gauge (where its plate hangs);
  - entering another gauge's plate slot;
  - entering the two slots a tall symbol reaches up into.
- A line still leaves or reaches its own gauge straight up or down through its plate.
- The north board now routes the return below the plates (row 3). Every other route is unchanged.
- The layout order stays geographic (R-104 is west of T-101 in the world, and left of it on the board).
- GraphicPanelGameTests gains a feed/return check. 744/744 gametests pass.

## 0.53.11 — separate nozzles get separate board lines

- On the north board, the nitric acid line T-101→R-105 and the ammonia line R-102→R-105 shared the last slots into the stirred tank. They read as one line, as if the acid line joined the ammonia line.
- Cause: GraphicLayout.route let any two lines that leave or reach the same gauge share slots. In the plant, the two lines enter R-105 through separate nozzles (north and south).
- Fix: `route(..., joined)` lets lines share slots only where their pipe paths share a pipe, i.e. at a real tee. InstrumentBoardRenderer builds `joined` from the edges' pipes, and its crossing gaps use the same rule.
- On the north board, the acid line now comes down into R-105 from above and the ammonia line enters from its right.
- 744/744 gametests pass.

## 0.54.0 — instrument board laid out by flow (unit templates)

The user's request: the board should always read as a textbook P&ID, however the plant is built. The layout changes from a map to the flow.
- **Main line** (`GraphicLayout.flow`):
  - Lines against the order closing a loop (from Kahn's order) are set aside.
  - Each device stands in the column of its longest-path step, columns two slots apart, left to right.
  - The longest run is the main line on the middle row. The other devices of a column stack above or below it, toward their neighbours (barycentre).
  - A feed tank is pulled to the column just before what it feeds.
  - Devices on no line stand apart in the last column, from the top.
- **Pattern A:** a tank whose only line is to an exchanger stands right under the exchanger, so the supply lands on the left and the return on the right.
- **Pattern B:** a line running right to left (a recycle or a loop's return) gets a guide frame from `GraphicLayout.loops`. It goes up from the sender to a row of its own above every gauge it spans, back along that row and down into the receiver. Inner loops sit below outer ones.
- **Pattern C:** units in series stand at the fixed two-slot pitch of the columns, and parallel ones stack in a column.
- **Fallback:** the board falls back to the old map projection when there are no lines or the flow does not fit.
- **Lines** no longer follow the pipes' world course (`guide` is not used by the board); they take the shortest way.
- `pairsOutOfPlace` is removed: it measured the map order.
- Ponder layout and passthrough text updated (en/ja/zh).
- GraphicPanelGameTests now checks:
  - the flow order;
  - the feed tank pulled to the column before what it feeds;
  - that no gauges clash.
- 744/744 gametests pass. Ammonia playtest board checked by screenshot.

## 0.54.1 — exchanger drawn as a horizontal shell and tube, utility in counterflow

- **Symbol:** sheet cell 3 is redrawn as a horizontal shell and tube: two end heads, a tube bundle and two shell nozzles.
  - The upper-left nozzle is fed by a stub from the top centre, and the lower-right nozzle by a stub from the bottom centre, where the board lines arrive.
  - An exchanger heating with steam draws the cell mirrored, putting its nozzles at the upper right and lower left.
- **Line ends:** `GraphicLayout.rule` sets an end rule; `meets` reads it. 10+d is an exact step direction.
  - Process lines pass across the heads.
  - Cooling water meets the shell from below and leaves upward (rule 13).
  - Steam comes from above and its condensate leaves downward (rule 12).
  - `side` and `heating` move from the renderer into GraphicLayout.
- **Layout:** a tank whose only line is to an exchanger's shell stands in counterflow to the left-to-right process.
  - Cooling water: supply at the right below, return at the left above.
  - Steam: supply at the right above, condensate at the left below.
- Ponder layout text updated (en/ja/zh).
- GraphicPanelGameTests checks the cooled exchanger's tank places and the end rules. 744/744 pass; ammonia board checked by screenshot.
- The world block's own port layout is unchanged.

## 0.54.2 — big exchanger symbol

The user found the 11 px exchanger too small and asked for one sized like the reaction tower.
- The exchanger is drawn 24×12 px from sheet cells 20+21 (64×32): dished heads, shell, tube bundle, and flanged nozzles at the upper left and lower right. It is centred on its line, and its plate hangs 6 px below.
- The nozzles sit one slot off the centre. A shell line ends there (`route(..., wide, ends)`): the supply at x+1, the return at x−1. The line draws from its route's first cell, and the slots beside the exchanger count as its own.
- `DeviceType.wide()` marks the exchanger.
  - `clash` keeps one more slot clear on each side.
  - The flow layout adds a slot on each side of a column holding an exchanger.
- 744/744 gametests pass; ammonia board checked by screenshot.

## 0.54.3 — the control valve loop is a real PID without windup

The smart control pipe filled at 100 % until the level reached the target and then closed slowly, overshooting (a 72 000 mB tank went to 61.8 % for a 50 % target) and recovering slowly when the draw changed.
- `ControlLoop.target(..., capacity)`: a LEVEL loop on a vessel of known capacity (`ProcessMeasurable.capacity()`, set by `ProcessMeasurement.over`) is tuned to it: kp = fill ticks / 24, integral time 4 × 24 ticks (SIMC for an integrating process).
- The integral runs only inside the proportional band and never further into a pinned end (anti-windup).
- A derivative on the measurement (Td 4 ticks).
- `DAMPING` 0.05 → 0.25 per step.
- Both callers (the valve alone and the instrument panel) pass the capacity.
- Gametest `aLevelLoopFillsWithoutOvershootAndHoldsWhenTheDrawChanges`: 8 000 and 72 000 mB tanks fill to under 52 % and are within 1 % of target 500 ticks after the draw goes from 20 to 60 mB/t (now 50.5 % / 50.1 % peak). 745/745 gametests pass.

## 0.54.4 — valve slew 5 % per tick

`ControlLoop.DAMPING` 0.25 → 0.1 per two-tick step, so the opening moves at most 5 % a tick. Simulated with the same tanks: peak 50.45 % (8 000 mB) / 50.05 % (72 000 mB), dip after the draw triples 41.4 % / 49.0 %, back within 0.5 % in 263 / 130 ticks — identical to 25 %, since the PID never asks for a faster move in these cases. 745/745 gametests pass.

## 0.54.5 — ratio-following control valves; the gunpowder plant's flows set by valves

- A smart control pipe placed after right-clicking another smart control pipe (instead of a machine) follows it in ratio: it passes its setting's percentage of the leading valve's measured flow (`ControlLoop.follow`: feed-forward plus an integral trim for what the line's pressure takes off, with anti-windup). `leader()`; a lost leader fails it safe. Goggles show `valve.follow`. `ControlPairing` selects a valve as the leader; `ControlLinking.linkLocal` accepts it (not itself).
- `PlantTopologyScanner.Fitting` carries the fitting's block and, for a follower, its leader; the board joins the two valve symbols by a dashed signal line, routed square (`signalPath`: at most three legs, fewest symbols, then fewest lines run along, then fewest turns). Valve symbols no longer land under a symbol (an exchanger's ends, a tank's dome).
- Ammonia gunpowder playtest: every pump at 256 RPM. Control valves: the liquid nitrogen trickle (1 %), the hydrogen to the tee (shut, then 6 % when compression starts), the nitrogen to the tee following the hydrogen at 40 %. Measured: H2 8, N2 3 mB/t; the run made gunpowder (ammonia done at tick 8490). Board retaken and reviewed.
- Ponder: `smart_control_pipe.follow`. Gametest `aRatioFollowerPassesItsShareOfTheLeadersFlow`. 746/746 gametests pass.

## 0.54.6 — board shot without goggles

The board already shows the DCS tags on its plates and the readings only with goggles (`NixieText.text`); the playtest wore goggles for every shot. `KombinatPlaytestWorld` now also takes `kombinat-board-north-tags.png` without goggles (a shot whose name ends in "tags").

## 0.54.7 — board plates always show the tag

The board's plates show the DCS tag (or the blinking alarm code) whether or not the player wears goggles; `NixieText.text` lost its goggles branch and the renderer its goggles check. A device's readings stay in its own goggle readout. The 0.54.6 no-goggles playtest shot is removed again (the same as the normal one now). Ponder text `instrument_board.goggles` updated. 746/746 gametests pass; the board retaken with goggles shows the tags.

## 0.55.0 — addons removed, the quarry moved into the core

The atomics, armory and logistics addons are deleted (restore from git history, last at 02f4e6d0). The quarry drive (block, block entity, conveyor, chunk loader, renderer, visual, sound, ponder, advancement, recipe, loot, lang, gametests) now lives in the core under the same ids. The quarry guide advancement's parent `guide/mining` was logistics-only, so it now hangs from `guide/fertilizer`; the quarry's uranium ore test went with atomics. build.gradle builds only the core and the api jar. 767/767 gametests pass.

## 0.56.0 — mod id create_kombinat

- Mod id `create_refinery_n_reactors` → `create_kombinat` everywhere: Java, assets/data folders, lang keys, recipes, tags, mixin configs, tools, and the strings inside every structure and Ponder .nbt (123 files, 3452 strings, via nbtlib). The display name and the jar's file name are unchanged.
- TEMPORARY `registry/LegacyIdMigration.java` (delete at the public release, with its calls in CreatePlant, PlantNetworkSavedData, MixtureContents, MixtureData, GasifierBlockEntity): aliases every registry entry's old id to the new one; reads old fluid ids in saved mixtures as the new ones; moves the plant-network saved data file to its new name; holds its gametest and a world check (`-Dcreateplant.legacyCheck=<file>`).
- Checked on the last ammonia playtest world saved under the old id, opened on a dedicated server: 718 of the mod's block entities (the same as counted in the region files), 1 597 blocks and no old-id blocks in the plant area, the 25 network nodes and the 25-node instrument board all loaded.
- The rename changed the recipe load order, which showed that galena roasting and direct smelting (same inputs, 1 500 vs 1 000 mB oxygen) were picked by load order; vessels now try the larger fluid feed first.
- 768/768 gametests pass (on a fresh test world; a reused one keeps old networks of the board tests' frequency).

## 0.56.1 スライム冷却液の削除

- スライム冷却液とスライム冷却原液を削除した（流体・バケツ・調合レシピ・蒸留工程・熱交換器の冷却材登録・JEI 表示・進捗・Ponder「スライム冷却液を作る」・3 言語の翻訳）。
- 熱交換器の液体冷却材は水だけになった。

## 0.57.0 どの流体も瓶に詰められる

- ガラス瓶に流体ハンドラを付け、どの流体も 250 mB ずつ「流体入りの瓶」（`fluid_bottle`、中身は `fluid_bottle_contents` 成分）に詰められるようにした。Create の注液口・タンクの右クリックで詰め、アイテム排液口で出してガラス瓶に戻る。
- 水・ポーション・ティーは従来どおり Create とバニラの瓶、ハチミツはハチミツ入りの瓶になる。
- 瓶の中身の色は流体の色（テクスチャだけで描く溶岩などはブロックの地図色）。モデルはバニラのポーションの絵を使う。
- Ponder「バケツと設置できる液体」にガラス瓶で汲む手順を追加。ゲームテスト `aGlassBottleTakesAnyFluidFromASpoutAndAnItemDrainEmptiesIt`。

## 0.58.0 投げられる流体入りの瓶

- 醸造台で流体入りの瓶に火薬を加えると「投げられる流体入りの瓶」（`splash_fluid_bottle`）になる。中身はそのまま引き継ぐ。
- 投げて割れると、気体はバケツの放出と同じくその場でガス雲になる（毒性・可燃性の判定も同じ）。液体は半径 4 ブロックの生き物に降りかかり、腐食性ならダメージ、100℃超ならやけど、500℃超なら着火、鉛なら鉛中毒。割れるときの粒子は流体の色。
- Ponder「バケツと設置できる液体」に説明を追加。ゲームテスト `gunpowderBrewsASplashFluidBottleThatSplashesAcidOnThoseNearby`。

## 0.58.1 重水素・三重水素の削除

- 重水素と三重水素を削除した（流体・ガスバケツ・進捗・分子構造・危険性と熱物性の登録・3 言語の翻訳）。
- 重水の電解（重水 → 重水素 + 酸素）と、その JEI 表示・Ponder「水から重水素燃料を作る」を削除した。
- 重水と重水素を除いた水は残した。重水はガス遠心分離で作れるが、電解がなくなったので使い道はない。

## 0.58.2 重水・ガス遠心分離の削除

- 重水と重水素を除いた水を削除した（流体・バケツ・進捗・分子構造・物性の登録・3 言語の翻訳、重水素を除いた水を工場用水へ戻すレシピ）。
- ガス遠心分離の工程（`ProcessModule.GAS_CENTRIFUGE`）と、その 2 つの工程（重水の濃縮・ヘリウム回収）を削除した。遠心分離機のブロックは 0.55.0 で Atomics と一緒に消えていた。
- ヘリウムとヘリウム回収原料ガスは残したが、作る手段はない。

## 0.58.3 コールドボックス・ヘリウムの削除

- 極低温コールドボックス（cryogenic_cold_box_drive）・蓄冷器（cryogenic_regenerator）・その BE/JEI カテゴリ/効果音/Ponder/進捗を削除しました。
- ヘリウムガス・ヘリウム回収供給液・液体ヘリウム（FluidForm.LIQUID_HELIUM）とバケツ、CEIsotopeGases クラスを削除しました。
- 窒素・酸素の液化は空気分離塔の液体出力に一本化し、Ponder 空気チャプターの冷箱ステップとゲームテストの閾値を更新しました。

## 0.58.4 不要な流体の削除

- 不凍液（antifreeze）・n-ブタノール（butanol）・フッ素（fluorine）・未処理プロセスガス（raw_process_gas）の流体・バケツ・ブロックステート・モデル・テクスチャ・進捗・化学データ・熱/危険性/毒ガスの表を削除しました。
- レシピ mixing/antifreeze、mixing/methanol_antifreeze、pressure_reaction/butanol_hydrogenation、HF 電解（フッ素側）、wash_raw_process_gas とその JEI 表示を削除しました。
- Ponder の「不凍液の作り方」チュートリアルを削除し、フッ素チュートリアルは蛍石→フッ化水素までの2ステップに縮めました（タイトルも更新）。
- メタノールの説明文から不凍液の記述を除き、ゲームテストの混合物例は不凍液からエチレングリコールへ差し替え、閾値（Ponder チュートリアル数 28→27、有害ガス数 26→25）を更新しました。
- 灯油を Create Diesel Generators のエンジン燃料にした（`createdieselgenerators/fuel_type/kerosene.json`）。ガソリンより低速・高トルク（通常 64 RPM・6144、モジュラー 64 RPM・9216、大型 160 RPM・18432、燃焼率 0.03）。Ponder の蒸留塔の説明に一文追加。

## 0.59.0 蒸留塔の高さ

- 塔の最大高さを 25 → 30 に変更（`DistillationProfile.MAX_HEIGHT`。構造の上限・高さのクランプ・NBT 読み込み・`fractionLayer` の拒否に使用）。30 は上限のみで、必須ではありません。
- 必要高さを製品数で決める方式に変更: 製品2つ以下の留分は 8 段以上（`PAIR_HEIGHT`）、3つ以上（原油蒸留・酸の精留など）は 15 段以上（`MULTI_HEIGHT`）。
- 空気分離塔は 14 → 15 段（`AIR_HEIGHT`）。空気の出口は液体酸素=1段目・アルゴン=11段目・窒素=15段目（基準層 {0,10,14}）、入口は 3段目のまま。
- 原油の留分位置を割り付ける基準長は 25 のまま（`REFERENCE_HEIGHT`）。塔が高いほど留分位置は引き伸ばされます。
- 言語ファイル（en_us / ja_jp / zh_cn）の段数表記と `lesson_pages` を新ルールに更新しました。
- ゲームテストは新しい高さで塔を組み、必要高さ（2製品=8、3製品以上=15、空気=15）と上限（31段はクランプ・拒否）を検証します。
- Ponder の .nbt は未変更のため、旧い高さの塔が残っています（再生成は別作業）。
- 製品が 5 つより少ない塔は、25 段基準の抜き出し位置（25・21・15・9・1 段）から均等に選ぶようにした。2 製品なら最上段と最下段から出る。

## 0.59.1 Ponder の蒸留塔を新しい高さに

- 蒸留塔の Ponder を 0.59.0 の高さ規則に合わせた: 原油・合成原油・製造チュートリアルの 3 製品以上は 15 段、2 製品（NO/水、CO/H2、オレフィン分離）は 8 段、空気分離は 15 段。
- `FractionationPonderScenes` は高さを `DistillationProfile.requiredHeight` / `AIR_HEIGHT` から取り、出口は `fractionLayer` / `outlet` の層、入口は `feedLayer` に置く。表示倍率とオフセットも高さで決める（10 段超は縮小）。
- `plant/fractionating_column*.nbt` と `manufacturing_{air,nitric_fertilizer,petrochemical_feedstocks,fuel_refining,potions}.nbt` の塔を作り直し、出口の配管・ポンプ・タンクと入口を新しい層へ移した。`tutorials.json` の `height` と各 `process` も更新。
- `manufacturing_carbon_oxides.nbt` の 2 段の塔は、どのステップからも使われていない残り（触媒ステップは offset 32）なので変更していない。
- ゲームテスト `fractionationLessonsUseMinimumHeightAndRealPorts` を厳格に戻した（描画高さ == 必要高さ、出口は実際の層、余分な出口配管なし）。`ColumnConsolidationGameTests` の絵コンテ試験は、15 段になった nbt をそのまま読む形に簡略化した。
- `mod_version` を 0.59.1 に更新。

## 0.59.2 蒸留塔 Ponder のカメラと縮尺

- 蒸留塔を描く場面（コード製 5 場面と製造チュートリアルの塔の手順）はカメラを北東から見る向き（yaw 55）にし、北面の出口列と東面の原料ラインが重ならないようにした。
- 縮尺を引き気味に: コード製は高い塔 .33・低い塔 .42、製造チュートリアルの塔手順は高い塔 .34・8 段 .40（オフセット -4）。
- manufacturing_carbon_oxides から、どの手順にも属さない 2 段の塔と付属の配管・タンク・モーターを削除。

## 0.60.0 Ponder のカメラ

- 計装系（スマート制御配管・計装パネル・計装リンク・DCS 端末・計装ボード）の場面は、ブロック正面（南向き）が見える向き（yaw -35）から始めるようにした。計装ボードは縮尺 .65 にして上端が切れないようにした。
- PonderText.lookAround / startYaw を追加し、全 Ponder 場面の終わり（既にカメラを回す場面を除く）にカメラを 90° 回して戻す動きを入れた。データ駆動のチュートリアル（PlantPonderScenes / ManufacturingPonderScenes）も同様。

## 0.60.1 Ponder のクラッシュ修正とクリエイティブタブ

- スマート制御配管の Ponder で、隣の配管が空気の状態を渡すと SmartControlPipeBlockEntity.canHaveFlowToward が落ちていた。ブロックが違う場合は false を返す。
- フレアスタックの Ponder で、Create のバルブと隣の配管が別セクションに分かれていてバルブが落ちていた。同じセクションで表示する。
- 反応塔の棚段（固体）の Ponder は、削除済みのイエローケーキを使っていて落ちていた。棚段で動く固体レシピが今は 1 つもないため、この場面と文言を削除。
- クリエイティブタブで同じ区分内の種類ごとに改行していた空白をなくし、詰めて並べる（区分の見出し行は残す）。

## 0.61.0 アルミニウムを削除

- アルミインゴット・アルミ板・アルミナ・ボーキサイト（鉱石・深層岩鉱石・ワールド生成）・アルミン酸ナトリウム液・硫酸アルミニウム液とその結晶、関連レシピ・進捗・製造チュートリアル manufacturing_aluminum を削除。電解炉のアルミナ還元を削除（酸化チタン・ジルコニアは残す）。
- 置き換え: 分解触媒（再生含む）は粘土、水素化精製触媒はニッケル、重合触媒はチタン、高圧導体は銅、冷却ファンはステンレス、ラジエーター・低温タンク・プレートフィン熱交換器はステンレス板、クロムは石炭による炭素還元、凝集剤はアルミナを除く。

## 0.61.1 監査で見つかった小さな不具合

- 進捗 facilities/heat_exchanger のアイコンがアイテムのないブロック（heat_exchanger_controller）で読み込めなかったため fluid_heat_exchanger に変更。
- 存在しないブロックの言語キー（nitric_oxide / nitrogen_dioxide のブロック名）を削除。クリエイティブタブの並び順から存在しない instrument_link_tool を削除。
- 全 Ponder（138 場面）をクライアントで最後まで再生して例外なし、クリエイティブタブは区分内に空白なしを確認。

## 0.61.2 硝酸ウラニル・硝酸プルトニウム結晶を削除

- 本体のレシピで使われていなかった uranyl_nitrate_hydrate と plutonium_nitrate_crystals の登録・モデル・テクスチャ・言語・クリエイティブタブの並びと、サバイバル到達性テストの Atomics 例外を削除。

## 0.62.0 整理と名称変更

- 表示名を Create: Kombinat、jar 名を create-kombinat-<版>.jar に変更（説明書・タブ・キー設定・進捗ルートの表記も）。
- 未使用の有機物（エチレングリコール・ブチルアルデヒド・酸化エチレンと oxidize_ethylene）を削除。
- 反応塔の固体棚段機能（TrayLoad/TrayMade、JEI tray_reactor）を削除。触媒の棚段は残す。
- 原子力アドオン（atomics/）と本体側の連携を削除。施設建設機の RBMK/FUSION、表示リーディングの reactor_/fusion_ 系、毒性・腐食・温度表のウラン系、関連文書。施設種別と表示リーディングは名前/新インデックスで保存し、古いセーブは対応表で読み込む。
- スプラッシュ流体瓶をディスペンサーで投げられるようにし（Ponder world_liquids の splash に一文、gametest 追加）、JEI に流体瓶・スプラッシュ流体瓶を流体ごとに表示。
- 計装リンクの Ponder で Create の「unprepared network space」警告が出ていたのを解消。

## 0.63.0 公開準備

- 使い道のないアイテム（ジルカロイ被覆管・各種結晶 6 種・エナメル銅線）とヨウ素を削除。
- Java パッケージを net.createkombinat、主クラスを CreateKombinat に変更し、旧名（Create-Plant / Refinery 'n' Reactors / createplant）の痕跡を削除。旧 mod ID のワールド互換（LegacyIdMigration）は維持し、旧データファイル名も移行する。
- mod 説明文、LICENSE（コードは MIT、Create 由来の素材の扱いを明記）、README、文書を更新。docs/quality（古い検証出力）を削除。
- リリース処理の名前を create-kombinat に統一し、CI の検証 4 本と test_ci_validators を通るように修正。計装ボードのテストの周波数をテストごとに分けて不安定さを解消。

## 0.63.1 Create 素材のコピーをなくす

- 大型フライホイールの色違い 15 種を削除（旧ワールドでは通常の大型フライホイールになる）。染色の Ponder 手順も削除。
- 大型フライホイール・計装リンク・反応塔の計器・施設建設機のモデル/テクスチャ/GUI は Create の素材を参照する形にし、コピーや改変したファイルを同梱しない。LICENSE と create-assets.md を更新。

## 0.63.2 説明書の本を削除（2026-12-19）

- 初回参加で実績「Create: Kombinat」の報酬として配っていた説明書（記入済みの本）を削除した。報酬のルートテーブル、本と鉄インゴットのレシピ、`book.create_kombinat.manual.*` の翻訳（各言語21キー）も削除。実績ツリーは残す。
- ゲームテスト `theGuideTreeLoadsWithoutAManualBook` で、レシピと参加報酬がないことを確認する。
- 反応棚段（`reactor_separator_core`、旧称 触媒バスケット）をアイテムとして削除し、反応塔の各段に常に内蔵した（モデルだけ残す）。棚段なしで高圧気液分離タンクとして動くモードは廃止（気液分離は気液分離器で行う）。触媒なしの塔は無触媒の反応だけ行う。ハッチとレンチは触媒の出し入れだけ。分離モードのPonder（reaction_tower_separator）と棚段を入れる手順も削除。ゲームテスト `aFreshTowerHasATrayInEveryLayerAndNeverSeparatesGasFromLiquid` を追加。
- JEIのカテゴリ名「アンモニア分離器」を、ブロック名と同じ「気液分離器」に統一。
- 電解炉の陽極とブスバーのアイテムアイコンがクリエイティブタブのスロットからはみ出していたため、GUI表示の縮尺を設定。
- Ponder `smart_control_pressure` の題（`.header`）が翻訳になく、キーのまま表示されていたのを修正。

## 0.63.3 建材の削除（2026-12-19）

- クリエイティブタブの「建材」セクションを削除し、タンク構成ブロック以外の建材ブロック（工場用コンクリートとそのハーフブロック・階段、樹脂張り防食床とそのハーフブロック、成形プラスチックブロック、工業用ガラス、ステンレス鋼ブロック、チタンブロック、閃緑岩ケーシング）を削除した。タンク構成ブロックは設備セクションのタンクの先頭へ移した。
- 材料に使っていたレシピは置き換えた：ステンレス鋼ブロック→ステンレス鋼板（膨張タービン、遠心圧縮機、大型フライホイール、直接接触冷却器、往復圧縮機）、工業用ガラス→ガラス（排ガススクラバー）。
- 閃緑岩ケーシングと潜水艦の船体（ステンレス鋼・チタンブロックを使う）のPonder、該当するチュートリアルの手順、テストを削除。旧ワールドのこれらのブロックは消える。

## 0.63.4 フッ化水素・蛍石とフッ化物の腐食区分を削除（2026-12-19）

- 使い道のないフッ化水素（流体・バケツ）と蛍石を削除。製造レシピ（硫酸＋蛍石、方解石の粉砕、骨粉の混合、Createの方解石の製粉の上書き）、蛍石とフッ素製造のPonder、関連テストも削除。
- 腐食区分「フッ化物」を廃止（APIの `FluidStates.Corrosion` を含む）。ニッケル合金管はハロゲンなどのために残す。
