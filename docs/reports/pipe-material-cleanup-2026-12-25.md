# 0.66.0 配管と金属工程の整理

実装 a16f385e。導入前の6fca5870を基準にチタン工程、還元炉、鉱石、モデル、テクスチャ、レシピ、Ponder、専用報告を削除。CETransport、CEMetals、NarrowBE と生成ツールでニッケル系を復元。ガラス管の描画と1200tickの損傷を維持。ステンレスは鉄6＋フェロクロム2で6個。既存用途の溶融ナトリウムは維持。

compileJava processResources runGameTestServer --offline -x jar で配管、素材、レシピ、到達性等68件成功。入力・出力各1505 JSONを解析し、NBTも展開して削除IDを検索。削除確認テストや過去の資料には旧名が残る。外部MODのandesite_girder_strut読込エラー、旧テストワールドの欠損ブロック警告あり。実機描画と旧ワールド移行は未確認。削除IDへの互換変換なし。次回は新規ワールドで鉱石分布も確認する。
