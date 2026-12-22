# 0.63.68 試薬瓶

実装コミット `8f288a7f`。CEFluidBottles と FluidBottleHandler で空容器を reagent_bottle に変更。ガラス瓶1本から1本をクラフトし、Kombinat流体を1本250 mB単位で移す。通常瓶を排液すると空の試薬瓶が戻る。既存の通常・投擲用の登録IDと内容物コンポーネントは維持。既設の注液ラインでは空容器の供給とフィルターを変更する。

モデルの第0層に流体色を適用し、投擲用には赤帯を重ねる。Create の upright_on_belt タグに3種を登録。Ponder と3言語の表示も更新。

ビルド成功。BottleCatalog、WorldLiquid、Battery、SurvivalReachability、IndustrialProducts のGameTest計30件に合格。102流体・204種のカタログ、注排液、縦置きタグを確認し、JAR内のモデル参照も照合。既存ワールドの読み込み、JEIと搬送時の実画面は未確認。

## 0.63.69（15773ad4）

通常瓶は fluid_bottle.json で reagent_liquid の明度と流体色を乗算し、ガラスと無着色の reagent_reflection を重ねる。投擲瓶はバニラの potion_overlay と splash_potion に復帰し、赤帯を削除。ビルド成功。JAR内のモデルと画像参照を照合。5色の比較は合成画像で実画面は未確認。

## 0.63.70（48374746）

reagent_bottle、reagent_liquid、reagent_reflection の3画像を更新。胴幅10pxのうち左右各1pxをガラス、8pxを液体に使い、液面の両端を1px上げた。ビルド成功、JAR内の画像一致と投擲瓶モデルの維持を確認。空瓶と3色の乗算プレビューで比較。ゲーム内は未確認。

## 0.63.71（cd78468d）

fluid_bottle.json の layer0 で minecraft:item/potion_overlay を直接参照し、従来の流体色を乗算する。layer1 の reagent_bottle に反射を統合。独自の液体・反射画像を削除。ビルド成功、JAR内のモデルと画像を確認。赤・青と空瓶を合成して比較。実画面と外部リソースパックは未検証。

## 0.63.72（004e1448）

reagent_bottle.png の蓋とガラスを左上光に修正。縁は #D4E5F7、#B3CFEC、#8BADD0、#5D8FC2。液体32画素の非遮蔽と隙間6画素の反射、ビルドとJAR収録を確認。ゲーム画面は未検証。

## 0.63.73（7595e345）

CEFluidBottles、FluidBottleHandler の空容器をバニラのガラス瓶に統一。1本250 mB。空試薬瓶のモデル・レシピ・登録を削除し、CELegacyIdsで旧3名前空間からガラス瓶に移行。中身入りの画像とIDを維持。Ponderと翻訳も更新。ビルド成功、関連GameTest 31件合格。旧IDの3本の読み込み、注排液、水入り瓶、縦置きタグと102流体204種を検証。旧ワールド全体と実画面は未確認。
