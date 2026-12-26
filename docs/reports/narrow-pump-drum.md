# 0.71.36 細管ポンプの外装

変更コミット `50b01e73`

tools/narrow_models.py で方向表示を耐食ポンプ用に変更。NarrowRenderer と NarrowBeltRenderer で管側に対辺6.45pxの八角形滑車を使用し、ベルトの内外径を調整。アイテムも同形状。

NarrowGameTests 29件合格。三角部分の7色が耐食配管に含まれること、左右計30配置でベルト内周が滑車に干渉しないことを確認。クライアント実機表示は未確認。JAR生成なし。
