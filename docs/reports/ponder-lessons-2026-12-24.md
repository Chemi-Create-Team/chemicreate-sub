# Ponder 0.64.36

実装 ef04905a。PonderText で文字量に応じた表示時間と6分割の矢印を共通化。ManufacturingPonderScenes は23系列の工程を台座、機械、材料、動作、製品の順で表示する。小型工程は5×5、分留塔は出口数×2＋3の幅。MaterialPumpPonderScenes は500 mB×12回の移動を往復。ElectrolysisCellPonderScenes と MetalRecoveryPonderScenes は独立した1槽を共有し、上段の気体と下段の液体を分けた。実演は表示用の状態操作。

通常の受け槽は現行登録の iron_tank。専用のステンレスタンク登録なし。ガスホルダーは材質比較と専用説明のみ。高圧系等の専用配管は維持。全演目の台本を個別に書き換えたわけではない。

runClient -x jar 日本語93シーン検証、全対象の指定時点キャプチャ後、字幕更新後に電解・ポンプ、配管更新後に分留塔3例を再描画。全編目視と英中実機は未実施。validate_ponder_language.py 日英中116件、製造工程の座標範囲、109 NBT読込、直線106個の開口数、git diff --check 合格。次回は各教材の表示時間とワイヤーの視認性を実機で再確認。旧生成スクリプトは塔の段数等が現行と違うため一括再生成に注意。
