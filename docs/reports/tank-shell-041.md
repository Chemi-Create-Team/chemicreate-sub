# タンク外装 0.63.41

実装は 87ce8b29。tank_casing.png を f5f4aa1e から復元した。TankCasingBlockEntity と WetProcessBlockEntity が形成時に shell 状態を設定し、TankCasingBlock が通常モデルと遮蔽を切り替える。TankShell は直径の半分を外接する各辺までの距離とし、内壁は0.875ブロック内側に置く。TankCasingRenderer と WetProcessRenderer から共通描画し、ClarifierSurface も内壁と同じ輪郭を使う。容量、当たり判定は既存の格子のまま。

TankGameTests と WetProcessingGameTests の27件に合格。地面の遮蔽修正後に実クライアントで直径7と8を撮影し、8の解体・再形成と水量保持を確認。直径11のシックナーも撮影。ソフトウェア環境のGLSL 4.60非対応ログがあるが描画検証は完走。ビルド、jar破損検査と初版画像のSHA256一致を確認した。

全寸法の目視、最大高さの遠距離描画、チャンクをまたいだ再読み込みの実機検証は未実施。次回は大型タンクで所有者のチャンクだけが未ロードになる場合に注意。
