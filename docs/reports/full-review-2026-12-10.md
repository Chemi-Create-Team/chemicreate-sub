# 全コードレビュー: 不足点とプレイ上の問題 (2026-12-10, 0.45.0)

対象は本体 mod (`src/main`) の Java 約5.6万行 (gametest を除く) とデータ。アドオン (atomics / logistics / armory) と gametest は未読。
コードを読んだだけで、ゲーム内での再現はしていない。「確認済」は該当コードを直接読んで確かめたもの、それ以外はヘルパーの報告のまま。

## A. バグ (直すべきもの)

1. **圧力ネットワークの逆流** (確認済) `thermal/PressureNetwork.java:131-137`
   `drop=Math.abs(drop)` のあとで `drop>0 ? mol : -mol` としているので常に A→B。B 側が高圧だと低圧側から高圧側へガスが動く。
2. **連続反応のサブステップ上限なし** (確認済) `chemistry/ContinuousReactions.java:54,150`
   `MAX_SUBSTEPS=20` が未使用。速い反応 (高温、データパック反応) でサーバー tick が詰まりうる。
3. **実績「熱交換器」のアイコンが存在しないアイテム** (確認済) `advancement/facilities/heat_exchanger.json`
   `heat_exchanger_controller` にはアイテムがない。実績が読み込まれない可能性が高い。`fluid_heat_exchanger` にする。
4. **切った配管継手の記録が消えない** (確認済: 消す処理は toggle のみ) `transport/PipeConnections.java`
   配管を壊しても「閉」の記録が残り、同じ場所に置き直した配管が黙ってつながらない。保存データも増え続ける。
5. **運転中の撹拌槽・反応器を壊すとバッチ分が消える** `block/entity/ReactorMachineBlockEntity.java:1062`
6. **清澄槽が 0 RPM でも動く** `block/entity/WetProcessBlockEntity.java:181-197` (意図かどうか要確認)
7. **制御パネルの付け替えで旧リンクが残る** `control/ControlLinking.java:24-25` (`old` が未使用)
8. **液相の連続反応で丸め誤差** `chemistry/ContinuousReactions.java:198` / `thermal/VesselNode.java:113-144`
   反応物 0 mB 消費で生成物 1 mB、またはその逆が起こりうる (未検証)。
9. **4096 本を超える配管網は流量ゼロ** `thermal/FluidRoutes.java:44,61` (通知なし)
10. **ポート表示のクラッシュ条件** (確認済、条件付き) `client/ProcessPortOverlay.java:96-123`
    lines バッファを取ったままアイテムを描く。固定バッファでない描画タイプのアイテム (独自描画) がハッチに入っているとレンチ所持時に落ちうる。
11. **バスバーを壊すと電解炉の中身をクライアント側でも落とす** `compat/electro/FurnaceBusbarBlock.java:38-42` (幽霊アイテム)
12. **フレア炎が画面外判定で消える** `client/FlareTipRenderer.java` (描画範囲の指定なし)
13. **回転・反転に未対応** `ReciprocatingCompressorBlock`, `ReliefScrubberBlock` (設計図や構造物の回転で向きが壊れる)
14. **塔リング設置に権限・範囲チェックなし** `block/ColumnSectionBlock.java:17-28` (保護領域やエンティティの中に置ける)

## B. 中身が黙って消える・取り出せなくなる

- 高圧セパレーターを連結すると旧コントローラーの液・ガスが残って取り出せない (`HighPressureSeparatorBlockEntity`)
- 横置きタンク (ボイラー) を延長すると内側になった端の蒸気が取り残される。壊すと蒸気が無言で消える
- 反応塔、タンクケーシング、冷却塔、直接接触冷却器、プレートフィン熱交換器を壊すと液が無言で消える
- Create タンクを分割するとガスの一部が消える (`mixin/GradeConnectivityMixin`)
- 1チャンクにガス雲が8個あると追加の放出が消える (`cloud/GasClouds.java:51-61`)
- 遠心ターボ機械の圧縮モードで吸入側のガスが抜けない
- ポートのパージは前が塞がっていると無反応、液体は何でも消える (`event/ProcessPortInteraction.java:46-58`)
- ホルダーの袖エンティティが読み込み後 100 tick 見つからないと中身を全部ガス雲として放出 (`GasHolderBlockEntity.java:185-196`)
- 状態付き (高温・低温・加圧) の液体バケツはどこにも空けられず、理由も出ない

## C. 危険要素に設定も警告もない

設定は `flammableGasExplosions` の1つだけ (確認済)。
- 容器の破裂で多ブロックタンク全体がドロップなしで消える。Create 自身のタンク・配管・ポンプにも付く (確認済 `transport/ContainmentWear.java`)。損耗を切る設定なし
- 可燃ガスの爆発は半径最大 12、mobGriefing を無視
- 毒ガス 33 種のうち 22 種が無色。音もメッセージもない。ペットや村人も死ぬ
- 開いた酸・アルカリ槽に入ると無限の酸熱傷。牛乳で治らない (確認済、コメント上は意図どおり)
- 逆回転のフライホイールを隣接させると間のブロックが壊れる
- フレアは雨で種火が消えると毒ガスを放出。炎柱 (最大16ブロック) に入るとダメージ
- 硫酸源の隣の原木・板材が炭化する (自分の建築も)
- 反応塔のハッチを開けると中のガスを即放出
- 地表ガスは平地で約78ブロック広がり、再起動で広がりが失われる

## D. 重さ (大きな工場で効いてくるもの)

サーバー:
- 毎 tick の同期パケット: 高圧セパレーター、ガスタンクのサンプ、横置きタンクのボイラー、フライホイール (16 RPM 未満)、生産モニター (毎秒)
- フライホイール `findAssembly()` が全メンバーで毎 tick (O(n²))
- 撹拌槽: 配管の fill ごとに全レシピを取得・ソート。停止中も毎 tick レシピ選択をやり直す
- `FluidState.gas()` 系が呼ぶたびに正規表現と登録簿検索。飽和圧は 60 回の二分探索を温度が動くたびに再計算
- Create の全タンクに毎 tick の圧力更新、全配管・ポンプ・タンクに損耗チェック (10 tick ごと)
- ポンプ網: 排出のたびに全ターゲットの経路を再計算
- 全プレイヤー毎 tick のはしご判定、全生物の `onClimbable`

クライアント:
- 丸い容器 (撹拌槽など) が毎フレーム内張り・液面メッシュを作り直す
- 建設機のプレビュー: ブロックが変わるたびに計画全体を再構築
- ガス雲の霧: セルごとに毎フレーム割り当て、上限なし
- 構造ガイド: 未完成ケーシング × 周囲のブロックエンティティを 0.5 秒ごとに走査。消す設定なし

## E. プレイヤーに伝わらない

- 配管材質が合わないとき、ゴーグルは「定格外」としか言わない (腐食・過熱・脆化・圧力のどれかが出ない)
- 圧力弁タンクは不適合の流体を無言で拒否
- ガス化炉の熱源はコントローラー直下の1ブロックだけ。分子ふるいの再生は「下にバーナーがあれば 423 K 固定」。どちらも説明なし
- 燃料電池は H2 28 mB 未満だと残りを燃やさない
- プレートフィン熱交換器は冷流が流れ続けると凍結が解けない (理由の表示なし)
- 防護ブーツを履くと Create のベルト全部で運ばれなくなる
- 防護服一式で溶岩ダメージ無効、ブーツで落下 12 ブロック分軽減 (バランス要確認)
- Create のノズルに流体ポートが付き、配管に付けたまま残る (Create 本来の挙動を変えている)
- JEI のレシピ注記は2行で切れる (日本語の長文)。EMI 対応なし

## F. 不足しているもの (データ)

- 入手不能に見えるアイテム: `uranyl_nitrate_hydrate`, `plutonium_nitrate_crystals`, `glassy_slag` (旧仕様の残り)
- 作れない流体: `trimethyl_phosphite` (レシピで使うのに生成なし), `helium_recovery_feed`, `molten_steel`, `tritium_gas`
- 使い道のない流体 (最終製品かもしれない): `antifreeze`, `butanol`, `copper_electrolyte`, `dimethyl_methylphosphonate`, `fluorine`, `leaded_gasoline` ほか
- 採掘タグなし (素手扱いで遅い可能性): 大型フライホイール 16 色, `cooler_radiator`, `open_cooling_radiator`, `cryogenic_tank`, `nickel_alloy_pipe`, `zirconium_pipe`
- Ponder なし: `clarifier_feed_port`, `cryogenic_cold_box_drive`, `cryogenic_regenerator`, `facility_constructor`, `overflow_weir`, `underflow_drain`, `nickel_alloy_pump`, `zirconium_pump`, 方鉛鉱・ジルコン・リチア輝石の鉱石
- 原油の天然源はこの mod にない (Diesel Generators 頼み)。白金の入手元もない (任意材料)
- 翻訳は 3 言語とも 4962 キーで欠けなし。レシピの参照切れなし

## G. 互換性・配布

- Create のバージョン指定が `[6.0.10,6.0.11)` (確認済)。6.0.11 以降では起動できない
- mixin が `required: true` + `defaultRequire: 1` (確認済)。Create の内部ラムダ名 (`lambda$registerCapabilities$0`) や `ordinal=1` に依存する注入があり、他アドオンや Create 更新で起動時クラッシュになりやすい
- playtest / ClientCheck / gametest のクラス約40個がリリース jar に入る (JVM フラグがないと動かない)
- 未使用コード: `GasOnlyFluidHandler`, `NixieStrip`, `PlantStructureEvents`, ガス化炉のスラグ出力スロット
