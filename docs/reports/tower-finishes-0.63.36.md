# 0.63.36 外装の復元

最初の比較撮影時の be3853e0 を基準に、蒸留塔、吸収塔、気液分離器の画像10枚と生成スクリプト4本を復元した。tools/column_material_atlas.py と tools/data/column_material_atlas.png は不要になり削除した。再計算や再生成をせず、Gitの保存内容を使用した。

src と tools の基準との差分はゼロ。Gradle build が成功し、jar内の10枚すべてが基準とバイト単位で一致。新しいゲーム内撮影は行っていない。次回の外装調整では0.63.32を比較元とする。

実装コミットIDは git log -1 --diff-filter=A --format=%H -- docs/reports/tower-finishes-0.63.36.md で取得できる。
