# 0.71.27 ガス描画 d9b9110e
GasCloudRenderer で発生処理中のブロック遮蔽判定を座標別に再利用し、同色時は混色計算を省略。GroundGasField.Section はセルの増減時に一覧を無効化し、従来の開始位置と間隔で直接参照。粒子数、寿命、描画方式は維持。
GroundGasGameTests ほか22件合格。GasMixtureGameTests の吸収塔窒素出口は変更前後とも失敗。別途調査が必要。影MOD実画面の一致、FPSは未検証。
