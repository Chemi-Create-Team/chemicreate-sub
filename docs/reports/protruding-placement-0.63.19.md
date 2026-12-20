# 0.63.19 機器の張り出しへの重ね置き防止

BlockItemPlacementMixin で通常の canPlace が成功した後、消費前に ProtrudingShapePlacement で判定する。設置先セル内に切り取った選択形状と、周囲26セルの読み込み済みKombinatブロックの選択形状を同一座標に移し、体積の交差があれば拒否する。蒸留塔と水洗冷却塔の配管口は接続面と軸を確認して許可。モデルや移動時の衝突判定に変更なし。

build 成功。ProtrudingShapePlacementGameTests、DirectContactCoolerGameTests、StirredTankPlacementGameTests、DistillationGameTests の31件合格。スマート制御バルブ各軸、蒸留塔の斜めと側面、水洗冷却塔の正面、配管接続、拒否時の残数を確認した。

対象は既設機器への通常の手置き。逆順、コマンド、独自の設置経路、モデルだけの張り出し、クライアント実操作は未検証。新しい大型機器では配管口の例外とテストを確認すること。

実装コミットIDは git log -1 --diff-filter=A --format=%H -- docs/reports/protruding-placement-0.63.19.md で取得。
