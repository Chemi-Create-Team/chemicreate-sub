# 往復式コンプレッサーの中央フランジと後端

対象バージョンは 0.7.8。実装コミットは 1e16dd091a409f5fa04821d741a17b8495322bf4。

- フライホイールとモーターを覆っていた装飾モデル、描画呼び出し、専用テクスチャを撤去した。後端には実際に接続したCreateのシャフトと動力源が表示される。描画範囲もシリンダーと駆動部の範囲に縮め、Ponderは後端のシャフトから駆動する手順を示す。
- 実物写真を参考に、中央フランジを外輪と突き出した内輪に分け、各輪を8本の立体ボルトで留めた。接続筒の補強リブを90度間隔で4枚配置した。八角形の根元、白灰色の先端、灰色の継ぎ輪と深さのある開口で段差を表した。
- [モデル生成元](../../tools/generate_reciprocating_compressor.py)からOBJを再生成し、[編集用Blockbenchモデル](../models/reciprocating-compressor-head.bbmodel)を更新した。モデルを調整する際は、ボルトとリブの根元がフランジに食い込むことと、全頂点が16 pxの範囲内に入ることを確認する。

## 確認

- モデルデータで内外各8本のボルト、4枚の補強リブ、16 pxの外寸を確認した。Ponderのシャフト説明は3言語で生成元と一致し、Ponder構造検査も通過した。翻訳全体の検査は既存のPVC製造シーンの書式で停止した。
- RTX 4060の開発クライアントで3列6気筒の前面を確認し、後端のシャフトとCreateモーターが見えることを確認した。更新したヘッドはBlockbench 5.2.2で開いて確認した。
- 関連GameTest 10件とJARビルドが通過した。既存プレイヤーワールド全体は未確認。

[中央フランジと接続筒](images/reciprocating-flange-detail/reciprocating-flange-detail-close.jpg) · [後端のシャフトとモーター](images/reciprocating-flange-detail/reciprocating-flange-detail-rear.jpg)
