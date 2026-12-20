# 0.63.27 火薬工場の再配置

AmmoniaGunpowderPlaytestWorldで窒素設備を南北に置き、東端から北列へ折り返して撹拌槽を蒸発器の近くに移設。配管と計装リンクの検索範囲、点検範囲、看板を変更。GunpowderArchitectureでは旧架台を撤去し区画を縮小。既存セーブは変更しない。

旧版と同じ供給設定、ポンプ256 RPM。build runClient のワールド生成試験で1200 tick時点の火薬は両方4個。配管経路上の占有マス数（linesChecked）は328から294、ポンプは38から35、弁は32で同数。道路込みの床範囲は113×51から77×57（23.8％減）。旧版のfootprintは制御室の一部が範囲外なので比較に使用しない。中間案は293マスだったが床幅が89だったため、1マスの増加と引き換えに最終案を採用。

計装ボード31ノード、30本中28本が流動表示、重なり0。誤接続と摩耗の検査成功。長期の生産速度・消費動力は未測定。再実行はdocs/playtests/ammonia-gunpowder.md参照。
実装コミットIDは `git log -1 --diff-filter=A --format=%H -- docs/reports/compact-plant-0.63.27.md` で取得できる。
