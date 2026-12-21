# 0.63.37 湿式設備と長時間検証

実装コミットは 19ce52ea。2026年12月21日、日本時間。Minecraft 1.21.1、NeoForge 21.1.219、Create 6.0.10。配布した最終jarの SHA-256 は `e23b0e63578990d64b7ac2848031bf3429b4f23e067bab6a6ed4dbc14dee8423`。

## 湿式設備

- WetProcessRenderer と ClarifierSurface は内壁の境界線を幅別に保存し、中心から半径比 0、0.25、0.65、1 で濁りの不透明度を 1、0.85、0.35、0 に補間する。原液が全量の5%に満たない場合は比例して薄める。堆積層は重液量と汚泥個数から算出した表示上の近似で、レーキを覆わないよう最大0.14ブロックに制限する。
- WetLiquidSurface は上澄みの不透明度を0.4とし、濁りの不透明度 a と合成した値 a + 0.4(1−a) で同一面に描く。水面用の既存スプライトと頂点色を使い、透明面同士のソート問題を避ける。液位変化は4 tickで補間し、空なら消す。
- StirredTankRenderer、StirredTankInterior は稼働中の末尾が _leaching の工程で最上層の液面のみ変更する。進捗 p と半径比 r に対し 0.95(1−p)(1−0.4rp) で濁りを薄める。中心のくぼみは層の厚さの30%と絶対回転数/2048の小さい方。既存の進捗同期を利用する。
- WetSurfaceClientCheck は描画比較のために固定した進捗5%と90%の槽、実際に材料と動力を供給する別の槽を使用する。最終クライアントで進捗更新と画面3枚の取得に成功。直径7～29の奇数12サイズの面積・頂点順・形状再利用、合成色の両端を検査した。他のシェーダーパックでの表示は未確認。

## 設定とJEI

TransportConfig のサーバー設定 [clarifier] で maxCleanRpm（4）、turbulenceOffsetRpm（13）、flocculantSpeedMultiplier（2）を変更できる。最初の2値の和が分離停止回転数。JEIとゴーグルも設定を参照する。初期値以外での全組合せは未確認。全機械の定数を設定化したわけではない。

CreateKombinatJeiPlugin で実際の醸造処理が受理する瓶をJEIの醸造カテゴリーに登録した。通常瓶129種とスプラッシュ瓶129種すべてに一覧表示と出力レシピがある。空の内部スタックだけで調べる旧検査には2件残る。独自19カテゴリー計178件を確認。噴霧器が未登録の環境では fertilizer_filling は0件。削除済みのステンレス保管ブロックを参照していた c のアイテム・ブロック両方の storage_blocks.json を削除した。RecipeVisibilityGameTests は存在しない採掘爆薬Ponderへの参照を現行のアンモニアPonderに修正し、火薬のレシピ判定は維持した。

## 検証範囲と結果

- PlantSoakGameTests は原油蒸留、空気分離、アンモニア分離回収、蒸気生成を同時に駆動。9時31分から14時31分まで18,002秒、5,815,200 tick完走。1,200 tickごとに各入出力の進行、原油の各留分、アンモニア液と回収ガス、水と蒸気の収支を検査した。空気分離は生成物の種類と生産継続を検査。通常の20 TPSを超える加速サーバー。火薬工場全体や電力系を5時間連続で動かした結果ではない。最終のクライアント描画の調整は連続試験中に行い、その後に実機確認と再ビルドを実施。
- 分割した初回798件のうち797件合格。別途、湿式処理、浸出、計装、レシピなど57件の再検証が合格。件数に重複がある。全ブロックをプレイヤーが個別操作した試験ではない。
- 石油蒸留は5留分を回収、計装8ノード7接続。火薬工場は火薬4個を生産し、撮影時の流動表示は27/30本。両パネルの自動判定で重なり0件。あらゆる配管の誤接続がないことまでは保証しない。
- LiquidNitrogenPlaytestWorld の入口手前で途切れた管を修正。54秒で冷却完了、300秒で液体窒素21 mB、液体酸素4 mB。SteamLoopPlaytestWorld は配管距離と起動順を修正。6台に冷却水各8,000 mBを先に供給し、180秒の測定で未凝縮蒸気のピークが全台0 mB。変更は検証ワールド生成用で既存セーブの配管は自動修復されない。
- 負荷試験では空ワールド10.070 ms/tick、120本のガス管を16列で11.711 ms/tick、温水タンク256台と豚200頭で13.697 ms/tick。短時間の比較でありメモリリークの不存在は証明していない。
- 起動ログにはホスト名解決、Mojang公開鍵取得、Create Diesel Generatorsのandesite_girder_strutドロップ設定に関する外部エラーが残る。

## 未解決のサバイバル試験

SurvivalProgressionGameTests の合金工程は現行の収量に合わせ、ステンレス板122枚とインゴット22個まで到達。続く旧硫黄工場の試験では槽3基の外殻54個だけで現行レシピ上インゴット378個が必要で、材料が不足。旧クラフト手順、酸素供給、電極材料の再設計が必要。診断表示の追加後の全工程は未合格。ゲームのレシピを緩和していない。

## 再実行

開発用JDKとGradleを設定し、次のJVMプロパティをゲーム側にも渡す。クライアントとサーバーは順番に実行する。

```sh
JAVA_TOOL_OPTIONS="-Dkombinat.gameTestClasses=PlantSoakGameTests -Dkombinat.plantSoakSeconds=18000" bash gradlew runGameTestServer
JAVA_TOOL_OPTIONS="-Dkombinat.clientQualityCheck=true -Dkombinat.wetSurfaceCheck=true -Dkombinat.recipeTraceCheck=true -Dkombinat.recipeAvailabilityCheck=true" bash gradlew runClient
bash gradlew build
```
