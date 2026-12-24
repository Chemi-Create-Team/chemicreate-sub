# Ponder の視点と字幕
実装 1f74d6de。FractionationPonderScenes と ManufacturingPonderScenes で北側の出口と東側の入口が手前になるよう yaw を45度から−135度に変更。PlantPonderScenes では台座幅×倍率を6.5以下に制限。吸収塔、湿式工程、冷却器などは操作面に応じて視点を指定。製造の出力名から個数と容量を外し、言語3種と生成ツールで見出しの連番を削除。
runClient -x jar の日本語検査93シーンを撮影し、調整後にCreateの流体タンクとノズルを含む6対象を再撮影。validate_ponder_language.py 成功。1280×720の代表フレームで確認し、全編・別解像度・他言語の描画は未確認。次回はシーク後の描画待ちを36 tick以上にし、字幕と配管の重なりを確認。
