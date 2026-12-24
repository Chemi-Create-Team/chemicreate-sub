# 撹拌槽の明暗 0.64.66

実装 0d1e37cf

tools/generate_stirred_tank_vessel.py の internal_textures() で支柱の鋼材色を使い内壁と底面の反射を別々に生成。StirredTankRenderer と StirredTankInterior で肩までの斜面に48pxの dish を割り当て、上部は16pxの lining を使用。外装、十字、流体は変更なし。

runClient -x jar で空の2段槽を前回と同じ2方向から確認。撮影コードは復元。液体入りの稼働中は未確認。
