# 0.63.89 攪拌槽と瓶の表示
実装コミット 806348bc

- StirredTankInterior とアイテムモデルで八角形の斜辺のUVを45度回転。generate_stirred_tank_vessel.py で側面の色から上面・支持材を、Create fan_blades.png の色から翼を生成。停止時は支持材の間に翼を表示。
- CECreativeModeTabs と SectionedCreativeTab で試薬瓶と投げられる瓶を別見出しにし、流体順を統一。
- runClient で開放型・密閉型の上面、停止中の翼、瓶の区切りを確認。撮影用コードは配布前に除去。
- runGameTestServer で StirredTankGameTests、StirredTankPlacementGameTests、BottleCatalogGameTests、CreativeCatalogGameTests、AuditGameTests の必須31件が合格。Gradle build 成功。
- 回転中の目視確認と全言語での見出しの表示確認は未実施。
