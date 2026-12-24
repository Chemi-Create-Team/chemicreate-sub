# 4設備の反射と陰影（df279e9b）
tools/plant_steel.py と tools/absorption_tower_shell.py で外装10枚を生成。パイプの9段階の両端を固定し、中間色に設備別の色差を加算。縦の反射を揃え、稜線・締結部に強い反射を限定。
全画像8～9色、旧寸法・RGB形式、単体と連結用単体枠の一致、再生成ハッシュ一致、processResources -x jar を確認。側面の比較画像を目視確認。ゲーム内での照明と接続表示は未確認。各設備の生成後に plant_steel.py を再実行する。
