# 撹拌槽の内装 0.64.65

実装 aa760adf

tools/generate_stirred_tank_vessel.py の internal_textures() と shaft_bearing() で支柱・内壁・軸受けを生成。軸受け上面は共通座標で真鍮色の内周を描く。StirredTankInterior.java では底の斜面のみ中心からの水平距離を直径で割った平面UVを使用。外装と流体の描画処理は維持。

再生成した画像3枚とモデルのハッシュ一致を確認。runClient -x jar で空の2段槽を2方向から確認。撮影コードは復元。液体入りの稼働中とアイテム表示は未確認。
