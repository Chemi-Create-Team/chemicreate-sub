# 計装ボードの蒸留塔表示 0.63.13

PlantTopologyScanner が蒸留塔の実際の高さを取得し、InstrumentBoardBlockEntity が保存・同期する。旧ワールドでは再走査で高さが反映される。稼働状態や留分の種類から段を推測しない。

ColumnDiagram は塔の基部と配管端の高さの差を段番号に変換する。上下の表示半径は段数を5で割って切り上げ、空き行数で制限する。GraphicLayout が関連タンクを段順に配置し、GraphicRoutes が塔を避けて配線する。InstrumentBoardRenderer は配管の行に接続段の中心を合わせ、間の仕切り位置を補間する。

GraphicRoutesGameTests で25段と30段、16×14と10×8の配置、端点と仕切りの整合を検査。実機確認には docs/playtests/oil-distillation-world.zip の25段の塔を使用。ボードの下に1枚追加して分割時の再配置も確認した。狭い面では近い段の配管が同じ行に丸められ、札が重なる場合がある。

実装コミットの確認は `git log -1 --diff-filter=A --format=%H -- docs/reports/instrument-board-0.63.13.md`。
