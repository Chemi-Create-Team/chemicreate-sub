# 0.67.0 配管整理

実装 b34de2a0。CETransport、NarrowRegistry、NarrowBE、PipeMaterial からニッケル配管・ポンプを削除。専用レシピ、モデル、テクスチャ、タグ、翻訳、生成ツールとPonder構造も整理。電極等向けの素材は維持。細管はガラス指定以外ステンレスとなる。旧IDの移行なし。耐性計算は維持。ステンレスの材料数は鉄6＋フェロクロム2で検証。

compileJava processResources runGameTestServer --offline -x jar で83件成功。validate_plant_tutorials.pyで71シーンと22系列を確認。入力と出力の各1488 JSONおよびNBTで旧配管参照なし。旧ワールドと実機表示は未確認。次回は混在細管の保存後表示を確認。既存のゴムシートの実演はデポ、レシピはcompactingで差異あり。
