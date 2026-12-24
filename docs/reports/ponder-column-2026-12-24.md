# 分留塔の構図
実装 d20ce4d2。FractionationPonderScenes と ManufacturingPonderScenes、tutorials.json、対応する構造8件を変更。
generate_vessel_consolidation_ponder.py と generate_manufacturing_ponder.py で構造を再生成する。7×7 の中央 (3,3) に塔を置き、北へ3マスで各出口タンク、東に3段目の供給口。製造工程では高さから余白2を引いて段数を求め、15段は倍率0.34、8段は0.43で表示。
専用3構造の再生成と製造工程7箇所の配置検査、3言語の字幕検査、日本語クライアント93シーンの自動検査を通過。runClient -x jar で1280×720の代表場面を確認。全編の目視、他の画面比と他言語の重なりは未確認。次回は長い見出しと塔頂の位置に注意。
