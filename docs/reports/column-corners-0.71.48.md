# 蒸留塔の縦縁 0.71.48 fca785f6

generate_distillation_assets.py の column_corners で八角形の角から両側1pxずつを覆う縁を生成。半径20.875pxで横帯より0.125px内側。fractionating_column の multipart から corners と corners_top を選択し、天板側は高さ14pxで止める。横帯の寸法変更時は縦縁の高さも見直す。

15段のモデル選択、面の向き、UV範囲を検査し、簡易照明で全景と上部を描画。git diff --cached --check 合格。装飾のみで当たり判定は変更なし。ゲーム内表示は未確認。
