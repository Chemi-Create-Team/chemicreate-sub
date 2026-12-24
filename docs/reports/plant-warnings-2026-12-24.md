# 設備音と異常音 0.64.34
実装 f91f178d。MachineSoundSource と sounds.json で局所音の距離・流量・回転数を調整。MachineSounds と PlantWarningSounds で設備16、配管4、警告等4枠。近くの警告時は通常音を20%下げ20 tickで復帰。ContainmentWear で損傷度1/3と3/4を境に間隔を短縮。PlantWarnings が放出位置ごとに連打を抑制。詳細は docs/machine-sounds.md。

runClient -x jar に kombinat.clientQualityCheck、kombinat.machineSoundClientCheck、kombinat.clientQualitySkipScreenshots、kombinat.machineSoundOnly を指定して PASS。33イベントのリソースと字幕、警告5件の同時受付、音量復帰、距離、再読込、圧縮機の負荷と停止、ポンプ無音を確認。既存音源24件の検査も通過。
OpenAL null での確認。実機での聴感と破裂・放出の現場再現、密集設備での最大負荷は未確認。配管は近接位置で集約。遠心式の異常は高回転低流量からの推定。次は実スピーカーで音量差を確認。
