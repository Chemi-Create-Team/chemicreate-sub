# 0.63.32 直線パイプとスマート制御パイプ

StainlessStraightPipeBlock.onWrenched は右クリック時に隣接6面の読み込み済みブロックを Create の FluidPipeBlock.canConnectTo で調べる。向かい合う接続口は1軸にまとめ、2軸以上あるときだけ次の候補に進む。流量やポンプの稼働には依存しない。直線形状を維持するので曲がりや分岐は作らない。Ponderの実演と日英中の説明も更新した。

StainlessPipeModels が通常管と直線管に同じ画像を適用している。スマート制御パイプは管と端部が共通画像で、中央の弁本体とフランジに別画像 valve_atlas.png が使われていた。tools/generate_instrument_assets.py で該当部分を通常管の9色から選び、配色を乱すランダムな明度変更をこの部分だけ無効化。再生成時も他の部品の乱数列を維持すること。

StainlessStraightPipeGameTests の4件が専用テストサーバーで成功。無接続、単一軸、平行管、複数軸とタンク、流体輸送を確認。変更した1356画素はすべて通常管の色に一致。全機器との組み合わせ、全方向の実画面とPonder再生は未確認。

Gradle build と runClient 成功。StainlessPipeClientCheck の4枚目で通常管・直線管・制御弁の横並びを確認し、jar内の通常管画像と0.63.28も照合した。

実装コミットIDは次で確認できる。

    git log -1 --diff-filter=A --format=%H -- docs/reports/straight-pipe-0.63.32.md
