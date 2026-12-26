# 0.71.43 19ec78e5
ElectrodeHeadRendererでCEEの銅線のたるみ計算・描画を使用。蓋の補間位置から端点を毎フレーム求める。回収対象外。ElectrodeHeadBlockの端子判定は4×4px、厚み2px。electrolysis_hardware.pyでプレス木目、蓄電池の格子面と端面を参照。旧lead.json、rails.json、plate.pngを撤去。
モデル参照と端子寸法確認、GameTest 39件合格。次回は実機で昇降時の配線と描画を確認。
