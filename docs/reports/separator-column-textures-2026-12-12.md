# 気液分離器・分留塔 テクスチャ差し替え (0.52.6)

ユーザー提供の色味修正版テクスチャシート（明るいシルバー系）を 16×16 に読み取り、次を差し替えた。

- textures/block/fractionating_column/: cut_1〜3, deck, edge, frame, plate, port, steel
- textures/block/ammonia_separator/: cap, frame, recess, shell, glass

各タイルは 16 等分した各セルの中央部の中央値で 1px を決めた。
glass はシート上で黒地に描かれていたが、液面を見せる透過が必要なため、旧テクスチャの透過マスクと点の配置を残し、点の色だけ新しい水色 (193,244,251) にした。

ゲーム内で分留塔 1×1/2×2/3×3 と気液分離器を表示して確認した。

注意: `tools/generate_ammonia_separator.py` の `textures()` を実行すると ammonia_separator のテクスチャが上書きされるので、再生成時は従来どおり textures を無効化して実行すること。
