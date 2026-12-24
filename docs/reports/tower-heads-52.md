# 0.64.52 反応塔と鏡板
実装 57b95d94。反応塔の単体・連結外装を fe741f86 に復元。tools/plant_steel.py で再上書きしない。tools/tower_decks.py で吸収塔、分留塔、気液分離器の各外装平均RGBを保冷タンク鏡板の平均220で割り、MTLのKdに指定。外装変更時は係数を再確認する。
旧モデル一致、6モデル再生成、撹拌槽再生成一致、diffチェック、runClient --offline -x jar 成功。日本語Ponderで4施設を目視確認。追加シェーダーは未確認。
