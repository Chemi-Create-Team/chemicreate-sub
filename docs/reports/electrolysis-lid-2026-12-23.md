# 電解槽 0.63.97

実装 6fd84937。electrolysis_hardware.pyで鉛蓄電池の端子を9px下げ、2pxの蓋に配置。旧crosshead.jsonを削除。ElectrodeHeadBlockとRendererで端の蓋に電線接点を配置。座標は(4,3,8)と(12,3,8)を軸に合わせ回転。計器は鉢端面。
ElectrolysisCellBlockEntityの陰極は流体指定時のみ液体製品を排出可能。従来の端面を維持。食塩水の生成物は3種のまま。
GameTest 18件とbuild合格。実クライアント8連で形状・CEE通電・水素120mBと酸素60mB・停止確認。食塩水の分離は流体APIで検証。実配管でのフィルター分岐、旧ワールドは未検証。無指定の陰極排液に液体を混ぜないこと。
