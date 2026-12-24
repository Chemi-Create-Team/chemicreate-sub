# ニッケル合金管と細管（0.64.69）

実装コミット 85c4013f

- StainlessPipeModels と blocks.json でステンレス管の9色を置換。通常管の旧モデル8点を削除し、generate_plant_tank_assets.py で再生成されないよう変更。ポンプ用の旧画像は維持。
- NarrowRegistry、NarrowItem、NarrowBE、NarrowRenderer で8区画ごとに Nickel を保存・同期し、表示と回収に使用。未指定時は従来のステンレス扱い。6px径で半ブロック長のため、並行4系統で最大8本。通常管2本から同材の細管8本を作る。
- 3言語、クリエイティブタブ、NarrowPonderScenes を更新。通常管同士の同居、細管の耐食破損処理の変更は対象外。
- 開発クライアントの一時検証で NarrowGameTests.verifyMixedCells を実行し、交互に8本設置、NBT再読込、材質別回収、区画再利用とアトラス2種を確認。検証フックは除去。runClient --offline -x jar で日本語の narrow_lanes と plant_pipe_materials が合格。全GameTest、手動設置、混在時の実流量は未検証。次回はステンレス側の色変更時に steel_key の対応を再確認する。
