# 0.63.22 合成塔の出口温度

生成アンモニアは573.15 Kだが、GasPassThrough に入る未反応分が入口温度のまま残り、反応と吸い出しの周期差で混合比と温度が変動していた。ReactionTowerBlockEntity.conditionPassThrough で鉄触媒かつ加熱中の塔を通る余剰ガスのコピーに FluidForm.HOT_AMMONIA の温度を設定する。圧力と量は変更しない。触媒層の温度計算は従来どおり。熱収支を解く方式ではなく既存の出口温度等級に合わせる。既に保存されたガスは入れ替わるまで旧温度が残り得る。

AmmoniaGunpowderPlaytestWorld の生成を前後各2400 tick実行し、401〜2400 tickで ProcessGoggles.pipeFluid の非空試料を一時記録。出口直後と熱交換器手前で292.37〜565.13 Kから各1787回とも573.15 Kになり、火薬14個を確認。一時計測コードは除去。ReactionTowerGameTests で非加熱時、余剰ガス単独、混合後と元スタックの維持を検証。build と関連9クラス61件合格。既存セーブの再開直後と長期運転は未検証。

実装コミットIDは git log -1 --diff-filter=A --format=%H -- docs/reports/ammonia-outlet-0.63.22.md で取得。
