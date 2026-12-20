# 計装ボードの増設と原油蒸留ワールド 0.63.12

## クラッシュの再現

0.63.11 の通常の手持ち設置では空のボードを横3枚、縦2枚に拡張できました。一方、蒸留ワールドの8×7のボードの下段左から6枚目の下に1枚追加すると、元のコントローラーの幅が5枚になります。修正前のコードでは次回の定期更新まで古い横座標10が残り、幅10スロット（0〜9）の経路計算で `GraphicLayout.route` から `ArrayIndexOutOfBoundsException` が発生しました。再現用クライアントでは設置アイテムを使い、直後の再グループ化を同期実行しました。利用者側のログとは照合していません。

## 修正と配布物

- `InstrumentBoardBlockEntity.setGroup` が縮小時に既存の機器と配管から表示位置を再計算して同期します。読み込み時も範囲外のスロットがあれば再配置します。収まる場合は機器ごとの設定を維持し、容量不足時は従来の必要スロット数表示を使用します。
- `GraphicPanelGameTests` にプレイヤー操作での増設直後の再配置と経路計算を確認するテストを追加しました。
- `OilDistillationPlaytestWorld` に8×7の計装ボードを追加し、既存の `AmmoniaGunpowderPlaytestWorld.mount` にレベルを明示する呼び出しを追加しました。生成方法、画像、配布ZIPは `docs/playtests/oil-distillation.md` を参照してください。
- 0.63.11 で生成時に5留分それぞれ500 mB以上、8機器、7経路、記号重なり0件を確認。配布ZIPは増設実験の前に保存し、CRC検査と展開後の再読み込みを実施しました。

修正後は同じ操作で幅5枚の領域に8機器が並び、横座標は1・3・5・7、7経路の計算に成功し正常終了しました。Gradle build と GraphicPanelGameTests、GraphicRoutesGameTests、DcsGameTests、DistillationGameTests の計66件が成功しました。

実装コミットIDは `git log -1 --diff-filter=A --format=%H -- docs/reports/instrument-board-0.63.12.md` で取得できます。
