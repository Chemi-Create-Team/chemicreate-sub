# 0.64.35 細管ベルトとPonder

実装 5932a55a

NarrowBeltRenderer はポンプ外周の角とシャフト側プーリーの凸包を使い、幅6pxのベルト経路をキャッシュ。左右計10経路の抽出計算で最小隙間は約0.25px。

PonderText と build.gradle で日中48文字・英108文字を目安に文を区切り、対象の強調と手順送りを整理。NarrowPonderScenes は設置と駆動を分割。開放タンクの径別実演は4・5・32に集約。小型は5×5を基本とし、大型には広い床を維持。全109構造の床を白色コンクリートと雪ブロックの市松模様に変更。ManufacturingPonderScenes は通常タンクの受入条件外なら配管表示。ガスホルダーは専用説明と材質比較に限定。

ClientQualityCheck の次シーン移行を修正。runClient -x jar で ja_jp 全92シーンを順次開いて撮影成功。構造の床検査、validate_ponder_language.py、git diff --check 合格。個別の演出は一部を再構成し共通表示を全体に適用。全編の目視と英中クライアント再生は未確認。終了165tick前の撮影では短い実演が冒頭になるため、次回は個別に時刻を指定する。
