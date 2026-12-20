# 0.63.21 火薬工場と反応塔

AmmoniaGunpowderPlaytestWorld の冷却器下流を2段の気液分離器に更新。ProcessRecipe の drum_nitric_oxide は既存のゲーム内混合物250 mBから下に水150 mB、上にNO 100 mBを出す。旧ワールドの蒸留レシピは互換用に維持。既存の建物は自動置換しない。

ReactionTowerBlockEntity.feeds は空の必須入力を拒否する。従来は酸素だけで候補先頭のCO酸化が選択され履歴に保存された。空入力で製品は作れない。旧履歴は次の正しいレシピ選択で更新される。

build と関連8クラス47件成功。ReactionTowerGameTests で酸素単独・NH3消費後・実際のCO供給、NitricPlantIntegrationGameTests で両出口の種類と量を確認。runClient の exportOnly で再生成し1200 tickで火薬4個、ポンプ36台、弁29台、計装ボードの重なり0。保存時の流動表示は24/25。長期運転と旧セーブの自動移行は未検証。配布ZIPのCRCを確認。
実装コミットIDは git log -1 --diff-filter=A --format=%H -- docs/reports/no-separator-0.63.21.md で取得。
