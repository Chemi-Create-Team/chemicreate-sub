# 水洗冷却塔・プレートフィン熱交換器 テクスチャ差し替え (0.52.9)

ユーザー提供のテクスチャシート2枚を 16×16 に読み取り、差し替えた。

- textures/block/direct_contact_cooler/: dial, flange, roof_{l,m,r}{b,m,t}, side_{l,m,r}{b,m,t}, thermometer（21枚）
- textures/block/plate_fin_heat_exchanger/: core_b, core_m, core_t, dome, flange, header（6枚）

各タイルを 16 等分し、セル中央部の中央値で 1px を決めた。元テクスチャはすべて不透明なので透過は扱っていない。
実機でポンダー構造を設置し、両ブロックの見た目を確認した。
