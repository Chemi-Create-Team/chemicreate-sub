# 往復式コンプレッサーの八角形モデル

対象バージョンは 0.7.7。実装コミットは 3b78555e94767d2eaf93f6ab4c0cd44c56541d8b。

- 現行の水平対向式コンプレッサーの鋳物胴、4つの弁室とカバー、段付き接続筒、上下の配管口、後部のフライホイールカバーと軸受カバーを正八角形の断面に統一した。弁室カバーの固定ボルトを8頂点に沿って配置した。
- モデルの軸と配管位置を基準に断面の向きをそろえた。鋳物胴とフライホイール外周は平行面間の寸法を維持するよう、八角形の中心から頂点までの距離を平行面間の半幅 ÷ cos(π/8) で求めた。中央のフレーム、組立位置、流体搬送と回転処理は既存の仕組みを使う。
- [モデル生成スクリプト](../../tools/generate_reciprocating_compressor.py)でゲーム用モデルを再生成し、[既存の書き出しツール](../../tools/export_reciprocating_head_bbmodel.py)で[ヘッドの編集用ファイル](../models/reciprocating-compressor-head.bbmodel)を更新した。寸法調整時は上下面の配管口と隣接する気筒との間隔を確認する。

## 確認

- 主要部品の断面が正八角形であることと、生成物がスクリプトと一致することを検査した。変更対象OBJの面数は合計1,442面から1,128面に減った。
- RTX 4060の開発クライアントで、回転動力につないだ3列6気筒を正面、側面、上面、斜め上から確認した。
- ヘッドの編集用ファイルをBlockbench 5.2.2で開き、形状とテクスチャを確認した。
- 関連GameTest 10件、JARビルド、Ponderデータの静的検査が通過した。既存プレイヤーワールドは未確認。

## ゲーム内画像

[斜め上](images/reciprocating-octagonal/reciprocating-octagonal-oblique.jpg) · [正面](images/reciprocating-octagonal/reciprocating-octagonal-front.jpg) · [側面](images/reciprocating-octagonal/reciprocating-octagonal-side.jpg) · [上面](images/reciprocating-octagonal/reciprocating-octagonal-top.jpg)
