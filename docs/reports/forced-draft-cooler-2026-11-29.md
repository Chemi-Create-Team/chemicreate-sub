# 押込通風式空冷式熱交換器の実装・動作確認

本稿の写真と寸法は v0.9.0 の記録。v0.9.1 以降の成立寸法と下部ファンは[改修後の実機検証](forced-draft-cooler-fan-bays.md)を参照。

Minecraft 1.21.1、Create 6.0.10、Mod 0.9.0 で確認した。[実装コミット df6a867](https://github.com/Chemi-Create-Team/chemicreate-sub/commit/df6a8677497f974c27bb79fcb4d2bc8be920a2d8)・[材料、組み方、接続位置](../forced-draft-cooler.md)

## 実機の外観

長さ7の装置を64 RPMで回した。側面の伝熱管とフィンは隣の断面につながる。レッドストーン信号を最上段に入力すると、離れた列までルーバーが一緒に閉じる。開閉の2枚は同じ位置から撮影した。

| 無信号・開 | 信号あり・閉 |
| --- | --- |
| ![開いたルーバー](images/forced-draft-cooler/forced-draft-cooler-open.jpg) | ![閉じたルーバー](images/forced-draft-cooler/forced-draft-cooler-closed.jpg) |

![架台内の押込ファンを下側から見たところ](images/forced-draft-cooler/forced-draft-cooler-fans.jpg)

## 処理と構成

- 高さ4・幅3の断面を同じ向きに並べる。長さ3〜9で成立する。前端下部から駆動し、前端の下から3段目に高温側、後端の同じ高さに冷却後の流体を接続する。ゴーグルとディスプレイリンクで状態・流量を確認できる。
- 成立した装置の前端が5 tickに1回、既存ラジエーターの冷却処理と共通の相変化処理を呼ぶ。開放・回転中の処理枠は5 tick当たり `max(1, floor(100 × |RPM| / 64 × 長さ / 3 × 季節冷却係数))` mB。季節係数1、64 RPMなら長さ3で20 mB/t、長さ9で60 mB/t。実流量は搬入量、相変化の変換単位、搬出先の空きにも左右される。
- 屋根を閉じると内部の流体を保持したまま冷却を停止する。形成・増設・解体で端のポートを更新し、取り外した断面の内容物は回収アイテムに保持する。
- 形状と設置は `ForcedDraftCoolerBlock` と `ForcedDraftCoolerPartBlock`、冷却・在庫とポートは `ForcedDraftCoolerBlockEntity` と `ForcedDraftCoolerPortBlockEntity` が担当する。連結模様は `FinFanModels`、ファン描画は `ForcedDraftCoolerRenderer`、ゲーム内解説は `ForcedDraftCoolerPonderScenes` にある。形状を再生成する際は `tools/generate_forced_draft_cooler.py` も更新する。

## 検証結果と範囲

- 関連GameTestは新規7件と既存のラジエーター3件がすべて成功し、Gradleビルドも成功。全長3〜9、成立範囲外、設置を妨げるブロック、長さ別の冷却量、閉鎖・再開、在庫の保存・回収、T字の分岐接続を確認した。Createのモーター・ポンプ・パイプ・タンクをつないだ試験では温水1,000 mBを冷却し、出口側に全量を回収した。
- クライアントでルーバー両状態・ファン・日本語Ponderを確認。初回はシーン確認後の終了時に NVIDIA の `libEGL_nvidia.so.0` で異常終了した。ソフトウェア描画で再試験して画面を撮影し、同じシーンの再生からワールド保存、終了まで成功した。
- チュートリアルの構造検証とアドオン分離検査は成功。全教材対象の翻訳検査には、変更前からPVC製造の `manufacturing_pvc.step_4.lesson_pages.0` に書式エラーが残る。全設備のGameTestと多数の装置を並べた際の負荷測定は今回の検証範囲外。
