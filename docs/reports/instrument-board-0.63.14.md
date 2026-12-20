# 計装ボードの縮小表示と配管 0.63.14

InstrumentBoardBlockEntity は機器数と蒸留塔の有無から描画用の格子を決める。壁の分割で機器の位置を変えず、InstrumentBoardRenderer は幅比、高さ比、1 の最小値で画面内の二軸だけを縮小する。余白を左右上下に等分し、nodeAt はこの変換を逆に適用する。古い保存データは初回読込時に配置を更新する。

GraphicRoutes は蒸留塔の段を保って左右の出口を許可する。熱交換器は回路別のノズルを維持する。GraphicLayout は独立した配管が同じ区間を通るコストを240加算し、交差や札の通過にもコストを加える。経路が限られた場合は重複を完全には排除できない。今後は密集した循環系や特殊な縦横比での可読性も確認する。

石油蒸留ワールドで増設前後を撮影。左右の面で機器の並びが一致し、出口5本が別々のタンクに直進した。縮小時は札の文字も小さくなる。全工場の配置は未検証。

実装コミットは `git log -1 --diff-filter=A --format=%H -- docs/reports/instrument-board-0.63.14.md` で確認できる。

ビルド成功。GraphicPanelGameTests、GraphicRoutesGameTests、DcsGameTests、DistillationGameTests の必須69件が合格。分割後のクリック判定と独立配管の出口分離を含む。
