# 0.63.29 ステンレス配管

tools/generate_stainless_pipe_assets.py で現行の銀色を基準に、管の幅8画素に対称の明暗を割り当てた。曲がり角は外側の二辺までの距離の小さい方で陰影を選ぶ。分岐の蓋は縁と四隅のボルトを分けた。

吸収塔と減圧弁は共通の管を参照。generate_pressure_assets.py でも同じUVを使用する。流体熱交換器と管型反応器は各生成スクリプトで配管色を更新。管を再生成するときは --textures-only を使い、ポンプと機器の専用画像も再生成すること。

Gradle build と runClient が成功。StainlessPipeClientCheck の画像で直管、分岐、曲がり、ガラス管、ポンプとの接続を確認した。

変更した7枚の寸法と透過値、ガラスの青色、触媒色の維持、モデル6件の参照とjar内のファイル一致を確認した。全機器の全方向の外観は未確認。

実装コミットIDは次のコマンドで取得できる。

    git log -1 --diff-filter=A --format=%H -- docs/reports/stainless-pipe-0.63.29.md
