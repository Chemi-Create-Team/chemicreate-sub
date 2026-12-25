# 安全弁 0.69.0

実装 69ee421e。BoilerSafetyValveBlock と HorizontalTankBlockEntity に上面排出処理を追加。boiler_safety_valve.json は既存ボイラー外装と真鍮の独自モデル。制御器とは独立。
10 tick ごとに上が空気で蒸気生成が満杯停止中の列を探し、1 mB も入らない場合に最大1000 mB排出。圧力設定機能なし。
初回テストの公称容量を実際の6 MPaでの充填量に修正。SmartBoilerControllerGameTests 2件合格。JSONとテクスチャ参照も確認。次回はゲーム内でモデルと噴出音を目視・試聴する。
