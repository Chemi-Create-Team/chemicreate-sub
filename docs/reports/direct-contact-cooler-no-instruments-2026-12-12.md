# 水洗冷却塔の計器を削除 (0.52.10)

ユーザー指示により、水洗冷却塔のモデルから温度計と圧力計を削除した。

- tools/generate_direct_contact_cooler.py: thermometer()/gauge() とその呼び出し、TEX の dial/thermo、thermometer.png の生成を削除。モデル4種を再生成（textures は無効化して実行し、ユーザー提供テクスチャを保持）。
- textures/block/direct_contact_cooler/thermometer.png を削除（他に参照なし）。dial.png は分子ふるい吸着器が使うため残した。
- 実機でポンダー構造を設置し、計器が消えたことを確認。
