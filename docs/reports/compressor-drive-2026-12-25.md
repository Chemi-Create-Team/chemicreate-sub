# 往復式コンプレッサーの動力接続と顔料整理

2026-12-25 / 0.68.0 / 実装 1ec86ab1

- ReciprocatingCompressorBlockEntity の対向式で同じ向きの列を両端まで探索する。背面が回転中なら背面を優先し、停止時は前面を使用する。各列の負荷は仕事量 × 20 ÷ 回転数の絶対値を合算する。最低16 RPM、シリンダーへのガス供給が必要。
- generate_opposed_compressor.py のアイテム専用モデルは19部品。GUIで左右の張り出しを短縮した。
- 四酸化三鉄の山の登録、モデル、テクスチャ、ドロップ、製造と黒染料のレシピを削除。iron_oxide_red は加熱した鉄インゴット1個と酸素250 mBから1個。顔料と駆動のPonderも更新。既存ワールドの削除ブロックは移行しない。
- compileJava processResources runGameTestServer --offline --max-workers=2 -x jar にて対象GameTest 28件合格。前面2列と背面3列を64 RPMで検証。既存テストワールドの不明ブロックと他Modのルートテーブルのログあり。validate_plant_tutorials.py、JSON、NBTの削除ID検索、アイコンの投影範囲と参照先確認済み。
- クライアントでのアイコン目視は未実施。次回インベントリで確認する。ボイラーの制御器は外観提案のみ。
