# 反応塔ハッチ 0.71.2

実装 75f3e28c。ReactionTowerBlock は中央と縁の操作を区別する。ReactionTowerBlockEntity は半回転数を0～8で保存し、解錠完了時だけ開閉可能。閉じてShift操作で逆転する。最初の半回転から大気圧に戻し、未施錠中は5 tickごとにガスと通過分を放出し反応を止める。漏れ速度の物理計算は行わない。

ReactionTowerRenderer は Create の valve_handle を参照し、半回転数×180度を補間する。砥石と鉄扉の音を低く再生。Ponder と3言語の説明も更新。

compileJava、processResources、ReactionTowerGameTests 17件と教材検証に合格。JAR生成なし。実機で長押し、音量、開閉時の見え方を次回確認する。
