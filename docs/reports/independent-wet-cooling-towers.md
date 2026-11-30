# 独立した水冷式冷却塔（0.10.0）

1基は幅3×奥行3×高さ4。密閉式の既存ブロックに加えて、作業台で開放式の筐体も作れる。両形式とも筐体27個、屋上のファン1基とシュラウド8個を使う。底面中央に置く筐体の設置向きが正面を決める。正面3段目から被冷却流体を入れ、同じ面の最下段から散水用の水を補給する。出口は反対面の最下段。底面中央から縦軸で駆動する。[設置と配管の手引き](../radiator-and-pipe-temperature.md)

## 複数台の配管と既存ワールド

加熱された流体をT字管で分ければ複数台で同時に処理できる。出口を次の塔の入口に配管すると、常温に達するまで通過ごとに熱が取り除かれる。動力、工程流体、32,000 mBの散水槽、蒸発熱の端数は1台単位で管理する。取り除いた熱2,257 Jにつき、散水用の水を1 mB消費する。詳細は[塔の構造判定・熱計算](../../src/main/java/net/createplant/block/entity/RadiatorBlockEntity.java)を参照。

旧バージョンで複数のファンをつないだ設備は、読み込み後に3×3単位で再形成する。共有されていた在庫は旧コントローラーのセルで引き継ぐ。既設ラインでは各セルの新しい口へ配管をつなぎ直す必要がある。

## 実機の外観と内部

両形式の側面に黒いルーバーと鋼板を使い、のぞき窓と点検ハッチを撤去した。ファンは45度間隔の8枚羽根で、固定した十字の4本の支柱が中央の軸受を支える。[2台の外観](images/independent-wet-towers/exterior.jpg)・[真上から見たファンと支柱](images/independent-wet-towers/fans.jpg)・[背面の出口](images/independent-wet-towers/outlets.jpg)

断面の左が開放式、右が密閉式。開放式は散水管から下の水槽まで空いた散水室を持つ。密閉式では上部のヘッダーが24列の独立した蛇行銅管に分岐し、各列の21本の直管部・20か所の折り返しを経て背面下部の集合管に合流する。ゲーム内の工程流体・補給水の口と冷却計算は両形式で共通。撮影時に限り、手前の1列をクライアント側で隠した。[銅管の拡大図](images/independent-wet-towers/coils.jpg)

![開放式と密閉式の稼働中の断面](images/independent-wet-towers/cutaway.jpg)

## 0.10.1 のファン羽根

0.9.12の羽根を元に、長さ13 px・幅7 px・厚さ1 pxの一枚板を8枚配置した。1枚の羽根に元の22.5度の傾きと表裏のUVを持たせ、軸の中心から45度ずつ回したモデルを設置時とアイテム表示で使う。元の羽根は単一要素として管理する。[羽根モデル](../../src/main/resources/assets/create_refinery_n_reactors/models/block/cooling_fan/blade.json)・[配置の生成処理](../../tools/generate_fin_fan_assets.py)・[実装コミット](https://github.com/Chemi-Create-Team/chemicreate-sub/commit/9207f00a30db49bc7e478ec4ed88c8fb1fdf4827)

密閉式・開放式の実機を64 RPMで駆動し、8枚の一枚板が固定支柱の下で回ることを上から確認した。Minecraft 1.21.1とNeoForge 21.1.219で、読み込み後の羽根48面すべての頂点座標とUVが、設置時とアイテム表示で一致することも確認した。配布JARのビルドに成功した。

![一枚板の羽根に修正した水冷式冷却塔2基を真上から撮影](images/independent-wet-towers/single-piece-fan.jpg)

## 0.10.3 の十字支柱

屋上ファンの十字支柱を羽根の下へ移し、中央の軸受から外周4か所の内壁に固定した。支柱の上端は屋根ブロックの底から2 px、外周の取付部は2.5 px。傾いた羽根の最下点は約5.70 pxで、羽根がどの角度に回っても取付部との間に3.19 px以上の上下の隙間がある。[モデルの生成処理](../../tools/generate_fin_fan_assets.py)・[実装コミット](https://github.com/Chemi-Create-Team/chemicreate-sub/commit/6ff244ef130fcf17a7f49931197728e8f5137778)

密閉式・開放式を64 RPMで駆動し、真上から支柱が羽根の奥に見えることをMinecraft 1.21.1の標準描画で確認した。当たり判定は中央ブロックと外周シュラウドの両方で支柱の高さに合わせた。冷却塔のGameTestは11件すべて成功し、支柱の旧位置が空いていることも確認した。[当たり判定のテスト](../../src/main/java/net/createplant/gametest/RadiatorTemperatureGameTests.java)

![十字支柱が羽根の下に見える水冷式冷却塔](images/independent-wet-towers/underslung-support.jpg)

## Ponderと検証

- 単独編は1基を組み、180度回して裏の搬出口を示す。並列編はT字の分岐・合流、直列編は最初の塔の下段出口から次の塔の3段目へ立ち上げる配管を示す。密閉式と開放式の両方から3ページを開ける。[教材の配管図生成](../../tools/generate_cooling_ponder.py)
- 実際のCreateポンプ・配管による試験では、直列2基を通した500 mBの蒸気が温水を経て常温水になった。並列2基では投入した1,000 mBがT字から両基に分かれ、合計1,000 mBを回収した。隣接時の処理量、動力の独立、逆流防止、再読込、重なった構造の排他、旧設備の在庫移行も確認した。[流体試験](../../src/main/java/net/createplant/gametest/RadiatorTemperatureGameTests.java)・[ポートと移行の試験](../../src/main/java/net/createplant/gametest/EquipmentPortsGameTests.java)
- Ponder全102シーンの構造、545組の字幕と240件の部品リンクを検査。対象の構造8ファイルの配管25系統を検査し、冷却塔の字幕を日英中で照合した。翻訳の全体検査には以前からPVC教材のパーセント記号によるエラーが残る。

日本語クライアント（NeoForge 21.1.219、Minecraft 1.21.1、Create 6.0.10、RTX 4060）で両形式を隣に設置して駆動し、Ponderの3ページを実際に開いて確認した。

[1ページ目・背面に回った単独塔](images/independent-wet-towers/ponder-single.jpg) ／ [2ページ目・T字の並列配管](images/independent-wet-towers/ponder-parallel.jpg) ／ [3ページ目・二段冷却の直列配管](images/independent-wet-towers/ponder-series.jpg)

0.9.13の変更を取り込んだ配布用JARで、コアと両アドオンのビルドが成功した。統合後の開発環境で、両アドオンを有効にした冷却塔・設備ポート・冷凍機・タービン等の関連GameTestは35件すべて成功。コアのみの実行では18件すべて成功した。コアとアドオン間のリソース分離検査は違反0件。

追加で実行したAtomicsの四生産ライン総合試験は失敗した。変更前の0.9.12でも同じ試験を6,000 tick実行し、同じ流体量と粉末数で失敗することを確認した。外部シェーダーを使った表示と大規模設置時の性能は未検証。

[実装コミット](https://github.com/Chemi-Create-Team/chemicreate-sub/commit/43ba403)・[0.9.13との統合コミット](https://github.com/Chemi-Create-Team/chemicreate-sub/commit/4cbfcff)
