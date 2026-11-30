# 空冷熱交換器の直結ファンと蒸発冷却式ラジエーター

0.9.3 で既存の冷却設備2種を更新した。[実装コミット 5a76eda](https://github.com/Chemi-Create-Team/chemicreate-sub/commit/5a76eda0cd1aee2718ebede1c853ed1d4de881f0)

以下の画像は0.9.3当時のものです。0.9.5で金属外装と4×4 pxののぞき窓へ変更しました。[現在の外観・内部の稼働動画](wet-radiator-interior.md)

## 配置と運転

- **押込通風式空冷式熱交換器**は側面の黄色い手すりとその当たり判定を撤去した。幅3、高さ4、長さ3・6・9・12。3×3ごとにファンが1基あり、それぞれの真下に縦向きのCreateシャフトを接続する。以前の前端駆動は先頭から奥へ1マス移す。羽根は各軸の回転方向と速度に従う。運転中のファンの絶対回転数の合計が処理能力を決める。ルーバーを閉じると冷却は止まる。[設置図の説明](../forced-draft-cooler.md)
- **蒸発冷却式ラジエーター**は既存の3×3×4区画をそのまま使う。端面中段の銅色の口に工程流体を接続し、そこから1ブロック下の青色の口に別の配管で液体の水を送る。両端の補給口は共通の32,000 mB水槽につながる。最初に工程流体を入れた側が入口になり、反対の中段から回収できる。旧設備も最初に補給水を入れてから運転する。[水冷式の配管と使い方](../radiator-and-pipe-temperature.md)
- ファンを駆動すると水が上部の散水管へ送られ、9個のノズルから銅製の伝熱管へ落ちる。タンク型の窓には水面が表示され、実際の残量に応じて上下する。ゴーグルでは数値と補給水切れを確認できる。

## ゲーム内の様子

![蒸発冷却式ラジエーターの全景](images/evaporative-radiator/evaporative-radiator-running.jpg)

![のぞき窓越しに見る散水と下部水槽](images/evaporative-radiator/evaporative-radiator-spray.gif)

[のぞき窓の静止画](images/evaporative-radiator/evaporative-radiator-window.jpg)

![長さ6の空冷式熱交換器。各ファンの中心からモーターへ縦シャフトを接続](images/evaporative-radiator/forced-draft-direct-shafts.jpg)

## 計算と主要ファイル

工程流体から実際に取り除いた熱を散水の蒸発熱に充てる。温度低下と凝縮の双方を含み、2,257 J ごとに水を1 mB消費する。1 mB未満の端数を保存し、再起動後も引き継ぐ。水が足りない場合は賄える処理量までに制限する。ファンが停止している時、または搬出先が満杯の時は水を消費しない。水槽の温度・湿度は個別にシミュレートしていない。

- [水冷式の形成・補給口・蒸発計算](../../src/main/java/net/createplant/block/entity/RadiatorBlockEntity.java) と [熱移動の計算](../../src/main/java/net/createplant/thermal/HeatContent.java)
- [水位と散水の描画](../../src/main/java/net/createplant/client/RadiatorRenderer.java) と [のぞき窓の接続テクスチャ](../../src/main/java/net/createplant/client/FinFanModels.java)
- [空冷式の軸判定](../../src/main/java/net/createplant/block/ForcedDraftCoolerBlock.java) と [ファンごとの駆動・流量の集計](../../src/main/java/net/createplant/block/entity/ForcedDraftCoolerBlockEntity.java)

## 検証

- Minecraft 1.21.1、NeoForge 21.1.219、Create 6.0.10。コアのビルドと関連GameTest 21件が成功。実ポンプからの後接続T字管給水、蒸発熱と凝縮熱の収支、端数の保存、補給水不足、搬出詰まり、各ファンの正逆転、軸の取り外し、長さとルーバーを含む。
- Ponderの静的検査は102シーン・541組の字幕・239件の部品リンクを検証。コアとアドオンの分離検査は違反0件。
- 日本語クライアントで、両設備と製造ラインを含むPonder 9シーン、JEIの工程冷却カテゴリを開いて確認した。
- 実機確認にはRTX 4060を使用。長さ6の空冷式の2軸に +64 / −32 RPM を供給し、別々の向きで回転することを確認した。水冷式は64 RPMで散水し、温水を5 tickにつき100 mB処理した。連続運転中ののぞき窓を撮影した。
- 追加アドオン込みのテストは18件中17件成功。4製造ラインの同時試験は変更前の bb1defe でも同じ生産量で失敗した。
- 別シェーダーパックでの外観は未検証。長い水冷式設備の制御部がクライアントの読み込み範囲から完全に外れた場合は、読み込み直すまで遠端に共用水位と散水が表示されない。
