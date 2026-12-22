# 往復式圧縮機の一体配置（リソース）

中央の駆動部から左右1マスにガイド、左右2マスにシリンダーを自動配置する5×1×1の機械に合わせ、次のリソースを更新した。回転入力は中央の背面で長手方向と直交し、左右のガス在庫は独立している。直列は一方の吐出口から他方の吸入口へ外部配管でつなぎ、必要に応じて中間冷却器を挟む。並列は外部配管で分岐・合流させる。

- `data/create_kombinat/recipe/reciprocating_compressor.json` と `tools/generate_crafting_recipes.py` の機械クラフトは、旧駆動部1個と旧シリンダー2個の材料を合計する。旧独立シリンダーレシピは削除した。
- `data/create_kombinat/loot_table/blocks/reciprocating_cylinder.json` は、旧形式の独立シリンダー（to_center=up、rod=false）だけが圧縮機アイテムを落とす。新形式の構成部品からの重複ドロップを防ぐ。
- `ponder/ReciprocatingPonderScenes.java`、Ponder登録、構造NBT、`tools/generate_reciprocating_ponder.py`、日英中の字幕とその生成元を更新した。
- 現行仕様は [気体圧縮機](../gas-compressor.md) に記載した。

## 実装と検証

0.63.79、実装コミット 204fd66a。ReciprocatingCompressorBlockが中央と左右の空間を確認し、ReciprocatingCylinderBlockの向きで中心を特定する。旧アイテムは本体へ対応付けた。単体シリンダーのアイテムモデルとレシピを削除し、ブロックは内部用に残した。圧縮室ごとの上限は0.125×RPM mB/t。両室が稼働できる場合は交互に吐出し、合計の上限を2倍にした。

水洗冷却塔は3段のモデル、管型反応器は縦向きのGUI変換、保冷タンクの表示倍率は順に70%、86%、100%。ゲームクライアントで拡大表示と32 RPMの回転軸、左右の接続を確認した。

専用サーバーでゲームテスト36件合格。斜めの視点を含む全設置方向の手動確認は未実施。直列は両室の外部ポート間で水素32 mBを移して二段圧縮を確認した。実配管による長時間の連続運転、旧セーブ読込、JEI・Ponder実画面は未確認。Ponderの言語検証、Gradle build、JAR内の旧レシピと旧アイテムモデルの不在、CRC検査に合格。
