# 0.63.96 冷却塔の段積み

実装 47cc5e68

CoolingTowerItem と CoolerRadiatorBlock で中心±1の水平9マスを一括設置・撤去。上下の段番号と向きを合わせ、RadiatorBlockEntity で3段揃ったときに形成。ファンは別設置。従来の材料で3段生成。Ponderと翻訳も変更。
generate_wet_tower_items.py は底段の16pxだけを中心に配置して46/48の縮尺を維持。
開放型と密閉型でクライアントの段積みとHUD、関連GameTest 20件、アイコン高さと再生成チェック、build 合格。旧ワールド移行、再読み込みとインベントリでの目視は未検証。旧版の手持ち1個は更新後1段扱いになる点に注意。
