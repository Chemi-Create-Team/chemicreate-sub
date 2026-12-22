# 鉛蓄電池の表示 0.63.74（b6f6826f）

BatteryTerminalBlockEntity と GoggleOverlayMixin で照準に近い端子対の中心からセルを選び、蓄電量と容量に対する百分率を表示。クライアントの2 tickでの未接続判定を除去。サーバーのタイムアウトと満充電時の20 tick休止は維持。Ponderも更新。

ビルドとBatteryGameTests 17件合格。専用サーバー上で値と対象セルを検証。実画面の描画やちらつきは未確認。
