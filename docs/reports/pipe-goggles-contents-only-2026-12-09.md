# 配管のゴーグル表示を流れている流体の状態だけにする（0.40.1）

## 実装
- `PipeMaterial.describe(lines, contents, sneaking)`（配管のゴーグル専用）を次のように変えた：
  - 定格の行（`Rating.describe`）を出さない。
  - 流れている流体があれば、その名前（`getHoverName`、純物質も）の行を出す。
  - 続いて温度・圧力・相（`FluidState.describe`。定格内なら緑、外なら赤）の行を出す。
  - 混合気体なら、成分ごとの分圧（`MixtureGoggleHelper.appendPartials`）を出す。
  - 流れがなければ行なし。
- 対応して次も変えた：
  - `describe(lines)` と `tooltip()` は `rating.describe(lines)` を直接呼ぶ。アイテム説明の定格表示は従来どおり。
  - `FluidPipeGogglesMixin`、`MaterialPipeBlockEntity` は、行がないとき `false` を返す（空のゴーグル枠を出さない）。
  - Create標準配管のオーバーレイ（`PipeQualityOverlay.goggles`）も同じ `describe` を使う。

## テスト
- 変更したテスト：`TransportQualityGameTests.itemsListOnlyTheResistedCorrosionAndGogglesShowOnlyTheScale`
  - 配管は「名前＋状態」の2行で、定格の行を含まないこと。
  - 空の配管は0行であること。
  - タンクの定格の行は1つであること。
- 全ゲームテスト 676/676 合格。
- 実機での見た目は未確認。

## 次の人へ
- 液体の混合物の組成は、配管のゴーグルには出ていない（分圧は気体だけ）。
- 表示はポンプの流れがある間だけ。Createの配管は中身を持たないため。

コミット：このレポートと同じコミット。
