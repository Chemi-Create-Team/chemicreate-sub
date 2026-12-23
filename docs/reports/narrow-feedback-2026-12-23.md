# 0.64.21 細管の流れの表示

実装 ebd6ac33。NarrowBE は実際に充填した流体を8 tick、NarrowFlow は吐出経路の開放端を16 tick 記録し、既存の同期に含める。保存対象外。NarrowRenderer は各セル中心から管の長さだけ進んだ端と半径3pxの周囲に Create FluidFX の粒子を出す。滴下は演出のみ。照準先だけ PipeMaterial.STAINLESS.describe で表示する。

build 成功、NarrowGameTests 24件合格。実画面未確認。次回は複数系統の色、開放端の滴下頻度、停止時の残像を確認する。
