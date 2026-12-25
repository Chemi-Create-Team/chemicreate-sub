# 0.65.1 ガラス管の流体表示と配管の損傷

実装コミット db767b1254cc214594702873635619acd119e176

- textures/palettes/glass.png の9色を淡い水色に調整。ElectrolysisClient と GlassPipeRenderer で glass_pipe の各面の流体・流入方向・進捗を Create の FluidRenderer に渡す。NarrowRenderer はガラス細管の貯留または直近の流体を接続面ごとに表示。半区画・延長区画は中心からの長さを8pxで割った倍率で描画。細管は実流速や流入方向を再現しない。
- ContainmentWear では銅以外の対象管の自然回復を停止。NarrowBE は各スロットの Wear を保存し、材質の温度・圧力・腐食条件を満たさない間だけ加算。通常管10 tick、細管5 tickごとにそのぶん加算し1200 tickで破損。細管は残液を放出し、最後の区画を失ったときだけブロックを削除。流量比例ではなく接触時間の近似で、細管の残留中も進む。
- Ponderの素材説明と生成スクリプトを更新。既存の耐性は変更なし。塩素にはガラスまたはチタン合金、アルカリにはステンレス等を使う。

## 確認

compileJava processResources runGameTestServer --offline -x jar、対象 NarrowGameTests, TransportQualityGameTests, TitaniumGameTests, GasJunctionGameTests。52件成功。通常管は破損直前の損傷を読み込んで待機後に塩素を流し、細管は損傷判定を加速し途中で保存・復元して混在区画の破損を確認。
一時的に StainlessPipeClientCheck の手前の列をガラス管に変更し runClient -x jar で水の通過・曲がり・分岐を撮影。撮影用変更を復元。細管の表示、全流体・シェーダーとの組み合わせは目視未確認。次回は細管の延長区画や分岐も実機で比較する。外部MOD createdieselgenerators の andesite_girder_strut ルートテーブル読込エラーは今回の対象外。
