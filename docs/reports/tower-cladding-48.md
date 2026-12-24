# 3塔の白銀色外装（20b92846）
tools/plant_steel.py で #BFC2C4 を基準に分留塔はRGBを+5/+3/0、反応塔は-6/-5/-3調整。tools/absorption_tower_shell.py で吸収塔の縁を正面と斜面に分割し、UVを実寸の最寄りの整数画素へ合わせた。モデル再生成後に plant_steel.py を実行する。
8枚の形式・寸法、モデル3件の変更が縁のUVのみ、撹拌槽2枚の完全一致、再生成の一致を検証。runClient -x jar で3塔の日本語Ponderを目視確認。全方向と全段数は未確認。
