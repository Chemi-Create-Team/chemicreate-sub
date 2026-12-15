# 旧遠心ターボ機械の膨張側を膨張タービンへ引き継ぐ（0.52.67）

## 実装内容
- 0.52.63より前のワールドの `centrifugal_turbomachine` は別名で圧縮機になり、膨張側（BEの `Expand=1`）も圧縮機になっていた。`CentrifugalTurbomachineBlockEntity` が読込時に `Expand=1` を見て、最初のtickで `expansion_turbine` に置き換え、3x3x1の外殻を作り直す（旧3x3x3の部品は従来どおり撤去）。判定は `isLegacyExpander`。
- `docs/playtests/liquid-nitrogen-world.zip` を生成器（`-Dcreateplant.liquidNitrogenPlaytest=true`）で作り直し、膨張タービン11台・圧縮機14台を確認。案内の座標を3x3x1の外殻の中心に更新、画像2枚を撮り直し。
- `gunpowder.md`：同じ工程を最後まで通すammonia-gunpowderのワールドを案内。gunpowder-world.zipは旧ワールドとして残す（上の引継ぎで膨張側も膨張タービンになる）。

## テスト結果と未検証事項
- `LegacyExpanderTest`（3件）を `check` に追加。`build test` 成功。元のgunpowder-world.zipを読込み、膨張側11台が膨張タービンになることを確認。
- 置き換え時、旧タンクの中身は失われる。
- 液体窒素ワールドは再生成前と同じく9000 tickで停止する（熱交換器の供給タンクが約3920 mBで頭打ちし、4000 mBの合格条件に届かず精留塔へ空気が行かない、という推測。未検証）。

## 次回の注意
- 液体窒素ワールドの停止の原因（熱交換器側か生成器の条件か）を調べる。
