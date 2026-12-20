# 0.63.20 瓶の一覧

CEFluidBottles.display で各登録流体の源を250 mBずつ既存ハンドラーに渡し、充填結果とそのスプラッシュ版を CECreativeModeTabs の基本タブに追加。蜂蜜と紅茶は専用品を用い、水を含む登録ポーションは通常とスプラッシュを各1本表示。CreateKombinatJeiPlugin は中身による区別を維持し、JEI がタブを読むため個別の後付け登録を削除。

build と BottleCatalogGameTests・CreativeCatalogGameTests の5件合格。129×2＋46×2＋2＝352件。実クライアントで JEI の登録一覧・表示対象・基本タブの独自瓶は各形式129種ずつ、空と重複は0。検証用一時コードは配布物に含めない。JEIで個々のポーションの描画までは未確認。追加MODにより件数は変動する。任意の混合比、温度や圧力の全組合せは列挙しない。
実装コミットIDは git log -1 --diff-filter=A --format=%H -- docs/reports/bottles-0.63.20.md で取得。
