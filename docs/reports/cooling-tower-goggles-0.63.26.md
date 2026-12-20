# 0.63.26 冷却塔の設置直後のクラッシュ

添付された0.63.24の両ログでCreate 6.0.10のGoggleOverlayRenderer.java:121が空のリストから末尾を削除していた。RadiatorBlockEntityは組立前に表示行を追加せずtrueを返し、所有者のない状態ではProcessGogglesも何も追加しなかった。

RadiatorBlockEntityでは未形成の表示を追加し、形成後は従来の所有者経由の表示を使う。GoggleOverlayMixinの戻り値は最終行数が正の場合のみtrueとし、区切りの有無と一致させた。冷却計算、保存データに変更なし。

build runClient に -Dkombinat.coolingTowerGogglePlaytest=true を指定。CoolingTowerGogglePlaytestで密閉式・開放式をBlockItemで設置し、ゴーグル装着と照準を確認して各30フレームのHUD描画に成功。ユーザー環境の追加MOD全組合せと完成後の運転は未検証。再確認時にはサーバーのみのテストでは描画経路を通らない点に注意。

実装コミットIDは `git log -1 --diff-filter=A --format=%H -- docs/reports/cooling-tower-goggles-0.63.26.md` で取得できる。
