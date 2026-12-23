# 0.63.91 バケツとステンレス製造の整理

実装コミット 00d33630

- ProcessBucketItem、ProcessBucketWrapper、登録処理と液体入りアイコン20点を更新。腐食性液体はステンレスバケツで扱い、塩水は鉄とステンレスの元の容器を返す。
- 耐食合金バケツ、純クロムインゴット、専用製造工程と純クロム版ステンレスレシピを削除。鉄6、フェロクロム2、ニッケル1からステンレス6を製造。関連する翻訳、Ponder、生成ツールも更新。
- CELegacyIdsで旧バケツをステンレスバケツへ、純クロムをフェロクロムへ各1対1で移行。

## 検証
GameTest 66件合格。旧スタックのNBT変換、液体移送、製造経路を含む。Gradle build成功。配布JAR内のJSONと廃止ファイルの不在を確認。

## 残件
旧ワールド実データとJEI画面は未確認。次回クライアントで確認する。validate_visual_identity.pyは既存の素材分類の不一致で停止。empty_lead_acid_batteryとlead_nuggetが未分類で、dcs_terminal、pipe_configurator、soapの分類が残っている。
