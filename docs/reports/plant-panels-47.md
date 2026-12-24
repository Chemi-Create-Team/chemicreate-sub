# 4設備の外装（5d5278ac）
tools/plant_steel.py と tools/absorption_tower_shell.py で反射の開始位置と長さを列別に指定。反応塔の連結面は外側に支柱を置き、八角形の各面には縦枠と締結部を配置。再生成は python3 tools/plant_steel.py を最後に実行。
9枚の寸法・形式、再生成の一致、連結シート各枠の色数と単体部分の一致を確認。runClient -x jar で日本語92シーンの翻訳検査と4設備のPonder目視確認。撹拌槽は135tickの単段のみ。全向き・全段数は未検証。依存先ElectroEnergeticsのモデル読み込み警告あり。
