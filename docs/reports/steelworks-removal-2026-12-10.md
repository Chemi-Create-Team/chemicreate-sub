# 製鋼・溶融金属系の削除 (0.47.0)

化学プラントmodのテーマに合わない溶融金属製鋼ラインを削除した。

## 削除
- 流体: molten_pig_iron, desulfurized_hot_metal, molten_steel, molten_stainless_steel, converter_gas（バケツ・ブロック・アセット・言語・進捗・タグ・FluidHazards/FluidMaterials・fluids.json を含む）
- 本体レシピ: mixing/melt_pig_iron, mixing/desulfurize_hot_metal, compacting/stainless_steel_ingot, 転炉ガスからのCO回収
- atomics: 転炉（シェル・トラニオン軸受・構造・レシピ型・JEI・Ponder・音）、トピードタンク（コントラプションmixin含む）、ステンレス鋳造Ponder
- 対応するジェネレータスクリプト・ゲームテスト・Ponder手順

## 代替ルート
- ステンレス: mixing/stainless_steel_ingot と stainless_steel_from_ferrochrome が stainless_steel_ingot ×6 を直接出力（材料・超高温条件は据え置き）
- 鋼スラブ/ステンレススラブ: インゴット8個から圧縮（スラブ→インゴット8個の既存レシピと釣り合う）
- pig_iron は鍛造製鋼ルートで使うため残す

## 残置
- MachineReadings の converter_* 表示項目: リスト順がインデックスとして使われる可能性があるため残置（未使用）
- docs/ の過去レポート内の記述

## 確認
- runGameTestServer: 678 required tests passed
- compileAtomicsJava / compileLogisticsJava / compileArmoryJava 成功
