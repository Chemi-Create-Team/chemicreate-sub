# Create: Kombinat

Minecraft 1.21.1 / NeoForge 向けの Create 6.0.10 アドオンです（mod ID `create_kombinat`、現行版 0.62.0）。Createのシャフト・ポンプ・配管・バルブ・タンクで、石油精製・蒸留・反応・電解・ガス取り扱い・計装（DCS）・プロセス安全までを備えた化学プラントを組めます。原油・ガソリン・軽油などはCreate Diesel Generators（CDG）と共有します。

> 旧名は「Create: Refinery 'n' Reactors」（mod ID `create_refinery_n_reactors`）、その前は「Create-Plant」（`createplant`）です。旧mod IDで保存したワールドのブロック・アイテム・流体は、新IDへ対応付ける互換処理により読み込めます。

## 動作環境

| 項目 | バージョン | 備考 |
| --- | --- | --- |
| Minecraft | 1.21.1 | 必須 |
| NeoForge | 21.1.219以上 | 必須 |
| Java | 21 | |
| Create | 6.0.10（`[6.0.10,6.0.11)`） | 必須 |
| Create: Electro Energetics | 1.21.1-1.1.4以上 | 必須。電力基盤 |
| Create Diesel Generators | 1.21.1-1.3.15 | 必須。JARには同梱しません |
| Create: Deep Seas | 3.4.7以上 | 任意。[連携](docs/deepseas-compat.md) |
| Serene Seasons | 10.1系（`[10.1,11)`） | 任意 |
| JEI | | 任意。レシピ表示 |

## 機能の概要

- **石油精製・蒸留**：[分留塔](docs/distillation-plant.md)（原油・二成分・空気）、[水蒸気ガス化炉](docs/entrained-gasifier.md)、[フレアスタック](docs/flare-stack.md)。概説は[PETROCHEMISTRY.md](PETROCHEMISTRY.md)、[INDUSTRIAL_SYSTEMS.md](INDUSTRIAL_SYSTEMS.md)。
- **反応・化学工業**：[ふた付き槽・撹拌槽・反応塔・管型反応器](docs/reaction-plant.md)、[反応速度](docs/reaction-kinetics.md)、[混合液・混合気体](docs/chemical-mixtures.md)、[ソーダ工業](docs/chlor-alkali.md)、[炭素酸化物](docs/carbon-oxides.md)、[蛍石](docs/fluorite.md)。概説は[DEVELOPMENT_CHEMISTRY.md](DEVELOPMENT_CHEMISTRY.md)。
- **金属・湿式製錬・電解**：[金属と精錬](docs/metals.md)、[湿式処理](docs/wet-processing.md)（浸出・円形沈殿池・溶媒抽出・電解採取）、[フィルタープレス型電解槽](docs/filter-press-electrolysis.md)、溶融塩電解炉、[水処理](docs/water-treatment.md)。
- **ガス取り扱い**：[気体圧縮機](docs/gas-compressor.md)、[水封式ガスホルダー](docs/gas-bell.md)、[圧力](docs/pressure.md)・安全弁・減圧弁、[有毒ガスとガスマスク](docs/toxic-gas.md)、[消火器](docs/fire-extinguisher.md)。
- **熱・冷却・配管**：[流体の状態](docs/fluid-states.md)、[熱交換器](docs/thermal-equipment.md)、[押込通風式空冷式熱交換器](docs/forced-draft-cooler.md)、[冷却・液化](docs/refrigeration.md)、[ステンレスボイラー](docs/horizontal-tank-boiler.md)、[配管とタンク](docs/pipes-and-tanks.md)、[気液二相流](docs/two-phase-flow.md)、[材質ポンプ](docs/material-pumps.md)。
- **計装・制御（DCS）**：計器盤・計器リンク・DCS端末・スマート制御弁、[機械の状態表示](docs/machine-displays.md)、[エンジニアゴーグル](docs/goggle-tooltip.md)。
- **電力**：[電力（CEE接続）](docs/electric-power.md)、[電池](docs/batteries.md)、[燃料電池](docs/fuel-cell.md)、[送電鉄塔](docs/transmission-tower.md)、[発電所補機](docs/power-plant-expansion.md)、[CDG統合](docs/diesel-generators-integration.md)。
- **建設・保管**：[施設建設機](docs/facility-constructor.md)、[保管庫ハッチ](docs/vault-hatch.md)、[クァーリー](docs/quarry.md)、[閃緑岩ケーシング](docs/diorite-casing.md)、[セメントと工業建材](docs/industrial-building-materials.md)。

すべての設備には、Create標準のPonderで組み立て・接続・運転を確認できる案内があります（[PONDER_GUIDE.md](PONDER_GUIDE.md)）。ゲーム内の説明書と進行の実績は[docs/manual.md](docs/manual.md)、他のMODから使うAPIは[docs/api.md](docs/api.md)にあります。

## インストール

1. NeoForge 21.1.219以上をMinecraft 1.21.1に導入します。
2. 上の必須MOD（Create、Create: Electro Energetics、Create Diesel Generators）と本MODのJARを `mods` フォルダーへ入れます。
3. 配布JARは[Releases](https://github.com/Chemi-Create-Team/chemicreate-sub/releases)にあります。`create_kombinat-api-*.jar` は他のMODがコンパイルに使うAPIで、プレイには不要です。

## ビルドとテスト

```sh
./gradlew build                                # build/libs/ にMOD JARとAPI JARを生成（Windowsは gradlew.bat）
./gradlew check                                # 単体テスト
./gradlew runGameTestServer                    # GameTest
./gradlew -PwithJei=false runGameTestServer    # JEIなし
python3 tools/validate_plant_tutorials.py      # Ponder・資源の検証（ほかの検証は.github/workflows/build.ymlを参照）
```

任意連携の動作確認：`-PwithDeepSeas=true -Pneo_version=21.1.228`、`-PwithColorwheel=true`。設計方針は[DESIGN.md](DESIGN.md)、開発規約は[AGENTS.md](AGENTS.md)、リリース手順は[RELEASING.md](RELEASING.md)（`v`タグのpushでGitHub Releaseを作成）。

## ライセンス

コードと本MOD独自のアセットは[MIT License](LICENSE)です。Createからコピー・派生したアセットは例外で、Createの著作者のAll Rights Reservedです（一覧は[LICENSE](LICENSE)末尾の注記）。
