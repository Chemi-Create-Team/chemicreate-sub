# 電極ヘッドと鉢 0.64.14
実装 19f364c4

tools/electrolysis_hardware.py で head.json、crosshead.json の各面の幅・高さから UV を1px単位で算出。蓄電池の端子形状を維持し、head_band、head_lid、stainless_basin の銀灰色と縁を統一。

鉢4種とヘッド・支持板の面寸法照合、4連結のクライアント表示、build 成功。単独設置と通電中の動きは未確認。次回生成時は対象外の plate.png の差分に注意。
