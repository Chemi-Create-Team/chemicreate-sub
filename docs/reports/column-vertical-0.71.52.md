# 蒸留塔の縦模様 0.71.52 80a73bcb

tools/generate_column_textures.py で16×32の鋼板を4種類生成し上下に分割。generate_distillation_assets.py の column_assets で偶数段のbandと点検口のserviceに上半分を割り当てた。隣接する模様がランダムに選ばれても縦の反射がつながるよう境界行を共通にした。横帯と銀色のパレットは維持。

境界64通りと15段の簡易描画、git diff --cached --check を確認。ゲーム内の照明は未確認。
