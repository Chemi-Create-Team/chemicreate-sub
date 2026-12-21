# 0.63.44 鉛蓄電池への一本化
実装 c8a80f8e。CEBattery、CEMetals、BatteryChemistry、BatteryPlaytestWorld と関連データからリチウム電池端子・ケーシング、炭酸リチウム、リチア輝石と通常・深層鉱石を削除。鉱石生成、ドロップ、進捗、Ponder、生成ツールを更新。鉛蓄電池の容量計算（100 kJ × ケーシング数）に変更なし。

BatteryGameTests 5件、Ponder言語検査112シーン、build成功。配布jarで旧IDの残存なし、鉛電池レシピ2件あり。旧ワールド読み込みとクライアント画面は未確認。削除品の変換先はなく、更新前にワールドをバックアップすること。
