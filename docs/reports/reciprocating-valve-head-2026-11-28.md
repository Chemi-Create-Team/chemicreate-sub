# 往復式コンプレッサーの4方向バルブヘッド

対象バージョンは `0.7.5`。実装コミットは `d8ece174a70b7cff432b5f24ec34f3ac167d2c48`。

- 白灰色の鋳物本体に短く太い弁室を4つ接合した。上側の軸はシリンダーの軸に対して61度、下側は64度開き、各軸を四隅へ向けた。各弁室に厚みのある丸いカバーと6本の立体ボルトを配置した。
- 正面中央に大型の正八角形フランジ、8本のボルト、内リング、2段の継ぎ輪を持つ長めの円筒を設けた。上下の配管口は丸い形状で、ブロックの境界面に収めた。
- [モデル生成元](../../tools/generate_reciprocating_compressor.py)でModのOBJを再生成し、[Blockbench書き出しツール](../../tools/export_reciprocating_head_bbmodel.py)でシリンダーヘッド1個を[編集用プロジェクト](../models/reciprocating-compressor-head.bbmodel)に変換する。プロジェクトには17個のメッシュと3枚のテクスチャが入っている。

## 検証

RTX 4060の開発クライアントで、3列6気筒を正面と斜め前から確認した。Blockbench 5.2.2でプロジェクトを直接開き、メッシュの分割と埋め込みテクスチャの表示を確認した。関連GameTest 10件とJARビルド、Ponderデータの静的検査が通過した。既存プレイヤーワールド全体は未確認。

[ゲーム内・斜め前](images/reciprocating-valve-head/reciprocating-valve-head-oblique.jpg) · [ゲーム内・正面](images/reciprocating-valve-head/reciprocating-valve-head-front.jpg) · [Blockbench](images/reciprocating-valve-head/reciprocating-valve-head-blockbench.jpg)
