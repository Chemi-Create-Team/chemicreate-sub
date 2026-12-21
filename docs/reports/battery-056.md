# 0.63.56 鉛蓄電池の台座からの追加設置
54fd517b5fb87ff63d7f18273894c0d49c036bc2

BatteryTerminalBlock は CEE 1.1.4 の desirableState と AccumulatorStack を使用。BatteryBlockItem はクリック面の隣接位置を調べ、clickedOnFirst の両軸判定で挿入側と反転を決める。先頭挿入時は配線0/1を2/3に移し、蓄電量と電解液を移す。BatteryTerminalRenderer と generate_battery_assets.py で6面に対応。PlantPonderScenes の操作例は台座上面を指す。

BatteryGameTests と ManufacturingPonderGameTests の計20件に合格。CEE実装と6面×4辺×4隅で単体・2台の端子座標を比較。配線と内容の移動を別途確認。Ponder翻訳112シーン、Gradle build、jarの192状態のモデル参照・端子数・面回転を検証。実クライアントでの目視と旧ワールドの読み込みは未確認。CEE更新時は比較テストを再実行する。
