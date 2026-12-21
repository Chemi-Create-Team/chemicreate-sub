# 0.63.48 鉛蓄電池端子
実装 96bf154d。CEE 1.1.4のblock_single.jsonをtools/data/cee_accumulator_single.jsonに保存。generate_battery_assets.pyで外面のUVを元の1/2単位で切り出し、胴にガラスと極板を追加。BatteryTerminalBlockで接続高さを13に変更。構造用ケーシングは変更なし。
ビルド、BatteryGameTests 5件、比較描画、jar内端子2個・上面UV・外寸の原本照合に成功。ゲーム画面と既存配線は未検証。BatteryPlaytestWorldの同番号端子間の充電極性も次回実機で確認する。
