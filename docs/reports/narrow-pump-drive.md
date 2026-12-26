# 0.71.35 0822d364
NarrowBeltRenderer で両軸にCreateの滑車を使い、中心8px・幅6pxで巻く。対角2系統のみ5.5/10.5pxに幅4px。NarrowRenderer と NarrowFlow の出口判定を共通化。回転停止中は正転時の向き。両端の三角はCreateのポンプテクスチャ参照。NarrowBlock はレンチ反転時に playRotateSound 使用。
GameTest 55件成功、経路30通りの計算を検証。耐食管は既存CEBlocksでFLUID_PIPEと同一SoundTypeを確認。実機での表示と聴き比べは未確認。
