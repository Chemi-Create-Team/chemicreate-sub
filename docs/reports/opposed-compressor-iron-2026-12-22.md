# 往復式圧縮機 0.63.81
実装 8eb55a97。tools/generate_opposed_compressor.py で iron_tank.png と iron_tank_top.png の不透明色から8色を選び、専用テクスチャ8枚とブロック・アイテムモデルを生成。外部フライホイールを除去し、Createの回転軸と内部クランクを保持。次回は生成元を変更して再生成する。
パレット一致、再生成一致、ゲーム内の設置・アイコン描画、Gradle build、JAR整合性を確認。機能変更なし。長時間運転・実GPU未検証。
