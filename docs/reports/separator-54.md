# 0.64.54 気液分離器
実装 d8df240f。tools/generate_ammonia_separator.py で実際に表示する3～12列に合わせて胴体の光沢とボルトを配置し、縁・底面・液面計も更新。tools/tower_decks.py は表示部分の平均RGB (184,191,195) を使用。形状は維持。tools/data/create_style_metal.txt の一括加工対象から外し、撹拌槽テクスチャへの書き込みも除去。
textures() と top/single の再生成一致、4モデルの参照と16px画像、diffチェック、日本語 runClient -x jar 成功。Ponderで2方向から確認。追加シェーダーは未検証。generate() は別の旧タンク素材も削除するため今回は呼んでいない。
