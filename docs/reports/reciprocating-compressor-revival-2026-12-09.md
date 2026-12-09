# 往復式圧縮機の復活（合成燃料のH2/CO圧縮）

## 背景

合成燃料プレイテストのFT反応塔は、CO 250 mBとH2 500 mBを0.8 MPa以上で必要とします（`iron_ft_synthesis`）。
しかし遠心式ターボ機械（256 RPM）の吐出は、COが0.76 MPa、H2が0.12 MPaに留まりました。
遠心式の圧縮比は周速²/(cp·T)で決まります。H2はcpが大きいため、1段約1.17倍しか上がりません。
そこで、0.32.0（d8fa9fcf）で撤去した容積式の往復式圧縮機を復活させました。
往復式は `Compression.change` の1段8倍をガスの種類によらず適用します。常圧のH2は1段で約0.81 MPaになります。

## 実装

- d8fa9fcf^ から、削除されたJava・ブロックステート・モデル・テクスチャ・ルートテーブル・レシピ・Ponder NBTをそのまま戻しました。
  - 対象は `ReciprocatingCompressor/Cylinder/Shaft` のBlock・BlockEntity、`ReciprocatingCompressorRenderer`、`ReciprocatingClientCheck`、`ReciprocatingPonderScenes`、`CEReciprocating`、`ReciprocatingCompressorGameTests` です。
  - いずれも現行APIのまま無修正でコンパイルできました。
- 登録は以下で戻しました。
  - `CreatePlant`（CETurbomachineの直後）
  - `ElectrolysisClient`（レンダラー、Flywheelの軸ビジュアル）
  - `ElectrolysisPonderPlugin`
  - `CECreativeModeTabs`
  - `non_movable`／`mineable/pickaxe`／`needs_iron_tool` タグ
- lang（en/ja/zh）：旧ファイルにあり現行にない `reciprocating` を含むキー（約40件）を戻しました。生成スクリプトは使っていません。
- レシピ：旧レシピは遠心式と同じ格子だったため、`everyCraftingGridGivesOnlyItsOwnRecipe` が失敗しました。そこで、コンプレッサーの下段中央を精密機構から大きな歯車に変えました（`tools/generate_crafting_recipes.py` にも追記）。
- `PlaytestPlant.reciprocating(cylinder)` を追加しました。旧 `compressor(cylinder)` と同じ配置で、モーターは既定RPMです。遠心式の `compressor(centre)` はそのまま残しています。
- `SyntheticFuelPlaytestWorld`：CO・H2とも、旧配置（シリンダー (-10/-2, Y+3, -16)、上から吸入、下から吐出）の往復式に戻しました。
- エンジンの判定を「エンジン起動から600 tick後も回転」から「プラントの軽油で累計600 tick回転」に変えました。ガス化炉がバッチ（約6000 tickごと）なので、軽油とエンジン運転も間欠になるためです。
- `docs/gas-compressor.md` を「気体圧縮機」として遠心式と往復式の両方を説明する形にしました。mod_versionは0.40.0です。

## テスト結果

- `ReciprocatingCompressorGameTests` 9件は合格しました。全体のゲームテストも676/676で合格しました。
- 合成燃料プレイテスト（流量1倍）は1回目の時刻が次のとおりで、初めてエンジンまで到達しました。
  - H2圧縮 10040、CO圧縮 10131
  - 粗油 10160、軽油がエンジンに到着 10226、エンジン回転 10228
  - 旧判定（600 tick連続回転）は不合格でした。原因はバッチ間で軽油が切れることです。
- 判定を変えた2回目では、tick 23400ごろに水冷の冷却器（SyngasTrainの熱交換器）が詰まりました。
  - 入口128000 mB・ガス化炉側164082 mBのまま、洗浄塔へ流れなくなりました。
  - 28400 tickでエンジン累計600 tickに届かず、打ち切りました。
  - 1～3バッチ目は通っていました。累計エンジン tick数はログに出していないため、未確認です。

## 未確認・制約

- 冷却器の詰まり（3バッチ目の途中から）の原因は未調査です。94fba145 の pass ループ修正とは別の状態とみられます。
  - 再現まで約20分かかるため、次回は冷却器の `status` を定期ログに足して原因を特定してください。
- H2シリンダーの吸入在庫に3 mBの水が見えます。洗浄塔の残り蒸気が分離塔を経てH2側へ少し出ています。
- 音（`MachineSoundSource`／`MachineSounds`）、JEI、`SoundClientCheck`、`ClientQualityCheck` の往復式対応は戻していません。音は鳴らず、クライアント外観チェックの対象外です。
- レンダラーの外観はクライアントで目視確認していません。

## 次の人へ

- 遠心式は空気・合成ガスなど重いガス向け、往復式は水素系向けという使い分けです。
- ゲームテストで往復式を使う場合は `ReciprocatingCompressorGameTests` の配置を参照してください。

コミット: (このレポートを含むコミット)
