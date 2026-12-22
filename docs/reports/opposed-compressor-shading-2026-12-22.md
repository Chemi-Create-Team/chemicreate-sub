# 往復式圧縮機 0.63.82
実装 afee6c3f。tools/generate_opposed_compressor.py の textures() で部位ごとの明暗に1〜3px単位の濃淡を加え、鉄タンクの外装156色から近似色を選択。専用PNG8枚の合計126色。次回も生成元を修正する。
ゲーム内で全景確認、ビルドとJAR内PNG一致検査成功。形状・機能変更なし。実GPUでの表示は未検証。
