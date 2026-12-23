# 0.63.90 樹脂・肥料・進行検証

実装 c91a32bf

- recipe/smart_control_pipe.json の中央をレッドストーンに変更。PP 1個から糸2個、PP 1個＋合成生ゴム＋糸から革2枚。既存のPE経路も維持。
- CEItems、CELegacyIds、Ponder、進捗、各種データを更新。硫酸アンモニウムは尿素、リン酸塩配合材はリン酸肥料に旧IDを対応付けた。
- pressure_reaction/liquid_fertilizer.json は旧3回分で原料比を維持。リン酸肥料とホウ砂各1、尿素とカリ肥料各3、液体アンモニア300 mB、水250＋400×3＝1450 mBで1500 mB。反応時間360 tick、旧配合工程は廃止。
- StirredTankBlock は流水が角を置換し全体を壊す現象を再現し、forceSolidOn で修正。形状は維持。Survival*Workshop と SurvivalWaterElectrolysis の電極材料、応力不足、配管・水車位置、混合気体計測を現行仕様に合わせた。
- 新規ワールドの SurvivalProgressionGameTests 1件合格。水車から板122枚、密閉槽6段、翼32 rpm、電解酸素、希硫酸3000 mB、鉄浸出3回でスラリー12000 mB、希硫酸残750 mB。原料と一部の初期設備を供給。途中切り分け用の部材支給は最終試験前に除去。
- 別途サーバーGameTest 79件合格。SurvivalReachability、製造Ponder、クラフト、液体肥料の生成と回収、両型の流水耐性を含む。Gradle build と配布JAR内レシピ・削除ファイル確認済み。
- 旧セーブの移行、JEI画面、全製品の手動プレイは未確認。既存試験ワールドでは進行が遅いため再試験時は新規ゲームディレクトリを推奨。
