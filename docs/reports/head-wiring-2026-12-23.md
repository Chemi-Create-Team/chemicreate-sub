# 0.64.22 電極ヘッドの配線

実装 1fc27914。ElectrodeHeadBlock で各CEEノード中心から水平±2px、垂直±1pxの端子を判定。端子上と未処理の手持ちアイテムでは素手の昇降への移行を防ぐ。端子位置の変更時は判定寸法も確認する。
BatteryGameTests に両極を逆順で配線する試験を追加。ElectrolysisCellGameTests と合わせて35件合格、build 成功。実クライアントの照準操作は未確認。
