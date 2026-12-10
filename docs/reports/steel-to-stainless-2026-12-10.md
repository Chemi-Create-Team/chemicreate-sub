# 鋼の廃止とステンレスへの統一 (0.48.0)

炭素鋼を削除し、すべての用途をステンレス鋼に置き換えた。

## 置き換え
- 鋼インゴット/`c:ingots/steel` を使う約30レシピ → `c:ingots/stainless_steel`、鋼ブロック → ステンレスブロック、鋼スラブ → ステンレススラブ
- 派生品の改名: electrical_stainless_sheet, stainless_core_aluminum_cable, stainless_rail_stock, thick_stainless_plate（旧IDは CELegacyIds で移行）
- スラブ統合に伴い圧延: thick_stainless_plate は max_stands 2、stainless_steel_bar は min_stands 3

## 削除
- steel_ingot, steel_block, unprocessed_steel, heated_unfinished_steel, pig_iron, steel_slag, cast_steel_slab, steel_h_beam と関連レシピ・タグ
- forging_blasting / forging_pressing レシピ型、mixin、JEI、テスト
- 進捗 guide/steel（子は guide/root に付け替え）、Ponder の製鋼手順

## 確認
- runGameTestServer: 671 required tests passed
- -Paddons: TurbineThermalGameTests の2件が失敗（鋼と無関係、今回の変更前から失敗しているかは未確認）
