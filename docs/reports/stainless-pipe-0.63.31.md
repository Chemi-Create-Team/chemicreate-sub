# 0.63.31 ステンレス配管の元色復元

tools/generate_stainless_pipe_assets.py の SILVER は 5972763a の実画像 stainless_steel_pipes.png と同じ位置の色を対応させた。通常管にない色にもこの9色から割り当てた。旧版の生成コードには別の色が残っているので今後も実画像を基準とする。

Gradle build と runClient が成功。直管、分岐、ガラス管、曲がり角の画面とjarの収録画像を確認した。
通常管は0.63.28とバイト単位で一致。接続部、ガラス管、被覆管、ポンプ、熱交換器、管型反応器を含む7画像の透明度と配色を照合。全機器の全方向の表示は未確認。

実装コミットIDの確認方法

    git log -1 --diff-filter=A --format=%H -- docs/reports/stainless-pipe-0.63.31.md
