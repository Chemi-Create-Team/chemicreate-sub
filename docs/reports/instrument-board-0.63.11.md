# 計装ボードの供給系配置 0.63.11

`dcs/GraphicLayout.java` で主工程に合流する枝を下流からたどり、各機器を置ける最後の列を後続機器の列の最小値から1を引いて求めます。分岐先も上流より後になるよう順方向に調整し、主工程の上下に補助機器を振り分けます。配管探索や制御、保存形式の変更はありません。

配布済みの火薬ワールドを開き、ゲーム内の全景と拡大画像、保存データを確認。TK112 (30,7)、T102 (33,7)、R104 (35,4)、R105 (35,9) が右側に集まり、機器26台、25接続、記号の重なり0件でした。空きが少ない盤面や複数の遠い供給先がある場合は全機器の隣接を保証しません。

`gametest/GraphicPanelGameTests.java` に複数の供給先と接続の列挙順を変えたテストを追加。次回は主工程の順序と熱交換器の補助タンクの上下も維持してください。

Gradle build 成功。GraphicPanelGameTests、GraphicRoutesGameTests、DcsGameTests の54件が成功。

実装コミットIDは `git log -1 --diff-filter=A --format=%H -- docs/reports/instrument-board-0.63.11.md` で取得できます。
