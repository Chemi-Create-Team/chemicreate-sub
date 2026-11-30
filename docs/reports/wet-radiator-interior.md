# 水冷式冷却塔の外装と内部

Create: Refinery 'n' Reactors 0.9.5。蒸発冷却式ラジエーターの外壁・内張り・天井のファンまわりを修正した。[実装コミット 7f88cfe](https://github.com/Chemi-Create-Team/chemicreate-sub/commit/7f88cfe6e9da2fd3c21300697a62c3d4ec8d6268)

## 外側から見た設備

0.9.3 では区画の壁全体が透けていた。従来のフィン・鋼板・リベットを使い、3×3区画の長辺中央、中段の左右1か所ずつにのぞき窓を設けた。透明部分は4×4 px、周囲の金属枠は1 px。48×48 pxの外装1面につき透明なのは16画素で、端面は全面が金属。中段の工程流体口と、その1段下の給水口を引き続き使用する。[ラジエーターの設置・給水](../radiator-and-pipe-temperature.md)

![4区画の金属外装と小窓](images/wet-radiator-interior/wet-radiator-metal-casing.jpg)

## 内側から見た設備

頭上に各区画のファン、両側に金網状の充てん層・伝熱管・散水管、中央の集水槽の上に幅8 pxの点検通路を配置した。隣り合うファンの境界は上部の細い梁を残し、通路、水面、天井が奥まで続いて見える。ファンの羽根は実際の回転動力で回り、水滴と水位には運転中の設備の状態を使う。内部の写真はスペクテイターモードで撮影した。通常のプレイでは側面の小窓に近づいて中をのぞける。

![ファン列と水槽を内側から撮影](images/wet-radiator-interior/wet-radiator-inside.jpg)

![側面の小窓越しに見える運転中の散水](images/wet-radiator-interior/wet-radiator-sight-glass.jpg)

[内部の稼働アニメーション](images/wet-radiator-interior/wet-radiator-fans-and-spray.gif)

## 実装と検証

- [モデル生成元](../../tools/generate_fin_fan_assets.py)、[連結テクスチャ](../../src/main/java/net/createplant/client/FinFanModels.java)、[水面と散水の描画](../../src/main/java/net/createplant/client/RadiatorRenderer.java)、[ファン外枠の接続判定](../../src/main/java/net/createplant/block/CoolingFanShroudBlock.java)。
- 0.9.2 の元画像と比較し、外装は窓と枠の6×6 pxの外側で全画素が一致した。ブロック状態128通りと、のぞき窓の内外の位置合わせを検証した。
- Minecraft 1.21.1、NeoForge 21.1.219、Create 6.0.10、RTX 4060。東西4区画と南北2区画を実際に形成し、窓・水面・ファンを確認した。4区画には各64 RPMを入力し、下部に給水した。日本語Ponderの設置・増設・配管の3シーンも表示した。配管シーンの外壁1個をふさいでいたポンプ用モーターを外側へ移した。
- コアビルドと関連GameTest 15件が成功。屋根枠の4方向の連結、露出した角、取り外し時の復元を描画判定と当たり判定で検証した。補給水、散水の蒸発熱、凝縮、搬出詰まり、空冷式のファンも回帰テストに含めた。
- Ponderの構造検査は102シーン、541組の字幕、239件の部品リンクを検証した。関連する8構造の全10区画は計20個の小窓と屋根のファン一式を備える。コアとアドオンの分離検査は違反0件。
- リポジトリ全体の翻訳検査は既存のPVC製造字幕の書式、全アイテムの外観検査は既存のステンレスバケツの型判定で停止する。どちらも今回の変更前から同じ箇所で起きる。外部シェーダーパックは未検証。
