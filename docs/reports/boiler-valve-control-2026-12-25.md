# 安全弁への統合 0.70.0

実装 5c9219a3。boiler_safety_valve.json が Create の steam_whistle/item を親にして根元の素材を上書き。BoilerSafetyValveBlock と BoilerSafetyValveBlockEntity で6面対応、設定値×0.1 MPa（2～60）、外向きに全列集約。開放時のみ10 tickごとに満杯停止した列から最大1000 mBを放出する。旧コントローラーは削除したため再設置が必要。
BoilerSafetyValveGameTests と HorizontalTankBoilerFlowGameTests の計5件、Ponder検証、モデル親とテクスチャ参照の検査に合格。次回はクライアントで配管との接合部と設定欄を目視確認する。
