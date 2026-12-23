# 細管の搬送と応力 0.64.19
実装 45033823
NarrowFlow は4tickごとに既存の最大64区画の探索を末端から処理し、各区画の250mBタンクで受け渡す。吐出は1回1区画。1面に複数経路が開く場合は従来どおり外部の単一ポートには渡さない。
NarrowDrive と NarrowShaftStressMixin は各シャフトの担当台数×4×絶対RPMを負荷とする。NarrowBlock、NarrowRenderer、tools/narrow_models.py で管径6px、開口フランジ7px。
NarrowGameTests 23件成功。実動力網256 RPMで1台1024 SU・2台2048 SU・撤去、後付けタンクへの搬送を確認。build成功、JARのモデルとMixin確認。クライアント外観、チャンク再読込後の応力は未確認。次回は左右独立と区画別保存を維持。
