# 0.63.51 鉛蓄電池の注液
実装 2e41f878。BatteryChemistry と BatteryTerminalBlockEntity で電解液を1台500 mBに固定。空の状態から端子へ希硫酸を入れ、構造成立かつ満液で充放電可能。旧版の超過量は排液するまで保持する。BatteryTerminalRenderer は端子内だけに min(液量/500,1) に比例する液面を描く。空なら描画しない。
ビルド、BatteryGameTests 5件（誤液、499/500、排液、NBT再読込と超過分回収を含む）、Ponder言語検査112件合格。次回は未確認のクライアント実画面で全方向の液面と配管接続を確認する。
