# 押込通風式空冷式熱交換器の下部ファン改修

Minecraft 1.21.1、NeoForge 21.1.219、Create 6.0.10、Mod v0.9.1 で確認した。[組立ガイド](../forced-draft-cooler.md)・[実装コミット](https://github.com/Chemi-Create-Team/chemicreate-sub/commit/09733c17130d5597f622592083f426778ba6bae8)

## 実機の写真

![長さ12の熱交換器を下から見たところ。銅色のハブが4つ並ぶ](images/forced-draft-cooler/forced-draft-cooler-12-under.jpg)

![長さ3の熱交換器。管束の下にファンが1基ある](images/forced-draft-cooler/forced-draft-cooler-3-side.jpg)

[64 RPMで回る下部ファンの動画（GIF）](images/forced-draft-cooler/forced-draft-cooler-fan-running.gif)

## 組み立てと変更点

| 長さ | 管束の下に見える3×3ファン | 同じ回転数での処理枠 |
| ---: | ---: | ---: |
| 3 | 1基 | 1倍 |
| 6 | 2基 | 2倍 |
| 9 | 3基 | 3倍 |
| 12 | 4基 | 4倍 |

- 寸法は幅3、高さ4。3断面でファンの区画が1つそろう。5枚の羽根は区画のほぼ全幅を掃き、各区画の中心に銅色のハブを持つ。駆動軸は羽根の上に通した。動力が止まっても、成立した設備には羽根が見える。
- 3断面の倍数以外や長さ13以上は全体が未成立となり、配管の入出力と冷却を停止する。各断面の中身は保持する。以前の長さ7の設備では、2断面追加して長さ9にすると再開できる。増設したら排出管を新しい後端につなぐ。
- 処理枠は5 tickごとに `max(1, floor(100 × |RPM| / 64 × ファン数 × 季節冷却係数))` mB。季節係数1のもとで64 RPMなら長さ3で20 mB/t、長さ12で80 mB/t。実流量は投入量、相変化の単位、出口側の空きに従う。
- 構造判定と同期は `ForcedDraftCoolerBlock` および `ForcedDraftCoolerBlockEntity`、選択範囲と当たり判定はルートと `ForcedDraftCoolerPartBlock`、描画は `ForcedDraftCoolerRenderer` が担当する。モデルの正本は `tools/generate_forced_draft_cooler.py`。Ponderは長さ3で成立、4で停止、6で再成立し、上側を持ち上げてファンを示す。

## 検証

- NeoForge専用GameTestサーバーで、長さ1〜13の形成・全長12の冷却量・在庫を残しての増設・不成立時の配管無効化・T字配管・Createモーターとポンプを使った1,000 mBの通液を確認した。再読込試験では12個のブロックエンティティを保存データから復元し、チャンク初期同期データがファン4基の位置を伝えること、下部架台の通り抜けられる箇所と支柱の当たり判定を確認した。
- 実クライアントで長さ12の設備にCreateのモーターから64 RPMを供給した。モデルと同期した回転をゲーム画面で確認。初回のNVIDIA描画ではシーン確認後の終了時に `libEGL_nvidia.so.0` で異常終了した。ソフトウェア描画と専用テストサーバーを並行実行した際は、検証環境のメモリ上限でクライアントが終了した。最終確認はクライアント単独で実施した。
- 対象のGameTest 11件とGradleビルド、教材検査・アドオン分離検査が成功した。外部シェーダーパックと大量同時設置時の負荷は今回の対象外。
