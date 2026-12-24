# 0.64.53 鏡板の取付位置と色
実装 6bb6e41d。tools/tower_decks.py で縁の1pxの落ち込みを削除。頂点位置は固定。tools/generate_cryogenic_tank.py で保冷タンクと3施設の頂部の明度を斜面平均／頂部平均（220.5/245.65）で補正。直立専用3施設は鏡板全体に0.90を乗算した。
6モデル再生成一致、面と高さの検査、diffチェック成功。初回は撮影シーン名に誤り。cryogenic_tank_3x3 で plant_cryogenic_tank を表示して再実行し runClient -x jar の日本語チェック成功、4設備を目視確認。上向き照明の差は残る。外部シェーダーは未確認。
