# 0.71.30 設置判定と設置音 9ece70be
0.71.26 のログで PlacementClearance 経由の空形状 bounds 例外を確認。ProtrudingShapePlacement.intersects は切り取り後の空形状を非干渉とする。
BlockItemPlacementMixin は自MODの設置音にCreateの鉄道用ケーシングを参照。耐食タンクとステンレス鉢は各対応元、鉱石と計装リンクは変更なし。独自設置経路も調整。
ProtrudingShapePlacementGameTests と NarrowGameTests 全38件合格。リンクの各面、設置音イベント、細管を確認。スマート制御パイプは配管側面から設置。床直接の設置試行は失敗。ユーザー環境での実機再現・試聴は未確認。
