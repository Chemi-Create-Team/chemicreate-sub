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
