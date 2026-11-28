# 往復式コンプレッサーの弁室軸

対象バージョンは 0.7.6。実装コミットは df366ca527e7eabb9871410af874e36c3e8f979c。

- 4つの弁室をシリンダー軸に直交する同一平面に置いた。シリンダーの中心から四隅の45度方向に延ばし、弁室の根元から先端まで共通の直線上で断面を並べている。カバーとボルトはこの軸に直交する面に配置した。
- [モデル生成スクリプト](../../tools/generate_reciprocating_compressor.py)でOBJを生成し、[既存の書き出しツール](../../tools/export_reciprocating_head_bbmodel.py)で[編集用Blockbenchモデル](../models/reciprocating-compressor-head.bbmodel)を更新した。弁室の位置や寸法を調整する際は、各頂点が1ブロック内に収まることと上下の配管口との間隔を確認する。

## 検証

- OBJの断面中心を採寸し、4本の軸がシリンダー軸と90度になること、弁室とカバーが同軸であること、全頂点が16 pxの範囲内にあることを確認した。Blockbenchのメッシュ座標もOBJと照合した。
- RTX 4060の開発クライアントで、回転動力につないだ3列6気筒を正面と斜め上から確認した。Blockbench 5.2.2で更新したモデルを開き、17個のメッシュとテクスチャを確認した。
- 関連GameTest 10件とJARビルドが通過した。既存プレイヤーワールド全体は未確認。

[斜め上](images/reciprocating-radial-head/reciprocating-radial-head-oblique.jpg) · [正面](images/reciprocating-radial-head/reciprocating-radial-head-front.jpg)
