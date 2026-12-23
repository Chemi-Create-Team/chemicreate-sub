# 電極ヘッドの陰影 0.64.16
実装 a8d897f0
tools/electrolysis_hardware.py で head_lid.png は x + floor(y/2) で反射を区切り、head_band.png は中央を最大2段明るくした。鉢・端子とモデルは維持。4連結の実機表示と build 成功。単体と通電時は未確認。次回もランダムな色の散らしを避ける。
