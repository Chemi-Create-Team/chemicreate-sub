# 往復式圧縮機 0.63.84
実装 46a93bc7。tools/generate_opposed_compressor.py で上下ガイドを長さ6pxの中空八角筒に変更。opposed_guide.json とアイテムを再生成。ReciprocatingCompressorRenderer で負側を180度回転。次回も生成元と描画方向を合わせる。
左右計7202位置の計算でクロスヘッドとの最小隙間0.5px。ゲーム内全景、ビルドとJAR内モデル一致を確認。実GPU未検証。圧縮処理変更なし。
