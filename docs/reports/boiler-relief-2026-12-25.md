# ボイラー安全弁の排気動作

0.71.0 / bcb1588d

BoilerSafetyValveBlockEntity と CEPressure から弁の配管接続を取り除いた。蒸気管はボイラー本体に接続する。Ponder と日英中の説明を更新した。

HorizontalTankBlockEntity は設定圧と温度から蒸気の保持容量を計算する。設定圧に達しただけでは作動せず、加熱で容量を超える蒸気や設定を下げたときの超過分を放出する。噴出口の前には空気が必要。SafetyValveRenderer が汽笛の可動部を動かし、蒸気粒子と噴出音を同期する。

compileJava、processResources、runGameTestServer（-x jar）で安全弁、ボイラー流量、サイズ、蒸気ポンプの14件に合格。tools/validate_plant_tutorials.py も成功。クライアントでの弁の動きと噴出音の確認は未実施。
