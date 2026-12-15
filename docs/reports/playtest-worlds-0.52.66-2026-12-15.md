# プレイテストワールドの0.52.63以降への更新（0.52.66）

## 実装内容
- `docs/playtests/` の17ワールドを0.52.63の開発サーバーで読み込み、改造ブロックのあるチャンクを強制読込して約30秒動かし、保存した。全ワールドでチャンクの読込エラー・不明IDなし。
- 内容が変わった7ワールドを再梱包：aluminum-production-line、uranium-fuel-line、zirconium-stirred-tank-test（`lidded_vessel`→`stirred_tank`）、rbmk-refuelling-practice（`steel_block`→`stainless_steel_block`）、gas-liquid-separation-plant（`tube_piped_tank`→`fluid_heat_exchanger`）。
- 不具合修正：`CELegacyIds` に `tube_piped_tank`→`fluid_heat_exchanger` の別名がなく、熱交換器の外殻が空気になっていた。別名を追加。
- 各案内に「検証版: 0.52.63」を追記。

## テスト結果と未検証事項
- `./gradlew --offline build test` 成功。
- 原子炉ワールドは読込だけ確認。RESET・AUTO・出力までの運転は未確認（コンソールからは操作できない）。各プラントの通し運転も未確認。
- 古いワールドの `centrifugal_turbomachine` は、膨張側（BEの `Expand=1`）も圧縮機になる。ブロック状態の別名では区別できず未対応。

## 次回の注意
- gunpowder・liquid-nitrogenのワールドは旧 `centrifugal_turbomachine` を含む。0.52.64で圧縮機・タービンが3x3x1の外殻に変わったため、0.52.63向けの書き換えは取り込まず、元のZIPのまま。生成器（LiquidNitrogenPlaytestWorldなど）での再生成が必要。
- ZIP内のREADME（aluminum・compact・mirror・uranium・zirconium）には0.52.63の記載がまだない。
