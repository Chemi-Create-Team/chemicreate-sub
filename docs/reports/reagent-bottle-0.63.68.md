# 0.63.68 試薬瓶

実装コミット `8f288a7f`。CEFluidBottles と FluidBottleHandler で空容器を reagent_bottle に変更。ガラス瓶1本から1本をクラフトし、Kombinat流体を1本250 mB単位で移す。通常瓶を排液すると空の試薬瓶が戻る。既存の通常・投擲用の登録IDと内容物コンポーネントは維持。既設の注液ラインでは空容器の供給とフィルターを変更する。

モデルの第0層に流体色を適用し、投擲用には赤帯を重ねる。Create の upright_on_belt タグに3種を登録。Ponder と3言語の表示も更新。

ビルド成功。BottleCatalog、WorldLiquid、Battery、SurvivalReachability、IndustrialProducts のGameTest計30件に合格。102流体・204種のカタログ、注排液、縦置きタグを確認し、JAR内のモデル参照も照合。既存ワールドの読み込み、JEIと搬送時の実画面は未確認。
