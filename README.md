# Create: Refinery 'n' Reactors

Minecraft 1.21.1 / NeoForge 向けの Create 6.0.10 アドオンです（リポジトリ名 Create-Plant、mod ID `create_refinery_n_reactors`、現行版 0.10.6）。圧縮・加熱・反応・冷却・分離の共通設備を、Createのシャフト・ポンプ・配管・バルブ・タンクでつないで化学プラントを組みます。原油・ガソリン・軽油などはCreate Diesel Generators（CDG）と共有します。

## 動作環境

| 項目 | バージョン |
| --- | --- |
| Minecraft | 1.21.1 |
| NeoForge | 21.1.219以上（開発・検証は21.1.219） |
| Java | 21 |
| Create | 6.0.10（`[6.0.10,6.0.11)`） |
| Create: Electro Energetics | 1.21.1-1.1.4以上（必須。電力基盤） |
| Create Diesel Generators | 1.21.1-1.3.15（必須。JARには同梱しません） |

任意：JEI（レシピ表示）、Create: Deep Seas 3.4.7以上（[連携](docs/deepseas-compat.md)）、Serene Seasons 10.1系（`mods.toml`で任意依存）。

## 機能の概要

- **石油精製・化学プラント**：[分留塔](docs/distillation-plant.md)、[ふた付き槽と反応プラント](docs/reaction-plant.md)、[水蒸気ガス化炉](docs/entrained-gasifier.md)、[ソーダ工業](docs/chlor-alkali.md)、[コンプレッサー](docs/gas-compressor.md)、[フレアスタック](docs/flare-stack.md)。概説は[INDUSTRIAL_SYSTEMS.md](INDUSTRIAL_SYSTEMS.md)、[DEVELOPMENT_CHEMISTRY.md](DEVELOPMENT_CHEMISTRY.md)、[PETROCHEMISTRY.md](PETROCHEMISTRY.md)。
- **金属・鉱石・湿式製錬**：鉱石は[金属と精錬](docs/metals.md)、浸出・円形沈殿池（クラリファイア）・溶媒抽出（二相、銅SX）・電解採取は[湿式処理](docs/wet-processing.md)、[水処理](docs/water-treatment.md)。
- **熱・冷却**：温度・圧力・相の扱いは[流体の状態](docs/fluid-states.md)。冷却塔（開放式湿式は入口・出口1つ、接する冷却塔はタンクを共有）・復水器は[発電所補機](docs/power-plant-expansion.md)、ファン付き空冷は[押込通風式空冷熱交換器](docs/forced-draft-cooler.md)、[流体熱交換器](docs/thermal-equipment.md#流体熱交換器)、[冷却・液化](docs/refrigeration.md)、[保冷と外気](docs/passive-heat-transfer.md)、ブレイズバーナーで蒸気を作る[ステンレスボイラー](docs/horizontal-tank-boiler.md)。シュラウド付き大型冷却ファンも追加済みです。
- **配管・タンク**：[配管とタンク](docs/pipes-and-tanks.md)、[気液二相流](docs/two-phase-flow.md)、[材質ポンプ](docs/material-pumps.md)、[圧力](docs/pressure.md)。
- **電力**：[電力（CEE接続・消費電力）](docs/electric-power.md)、[電池](docs/batteries.md)、[燃料電池](docs/fuel-cell.md)、[送電鉄塔](docs/transmission-tower.md)、[CDG統合](docs/diesel-generators-integration.md)。
- **物流・保管・作業**：[保管庫ハッチ](docs/vault-hatch.md)、[工業製品の出荷](docs/industrial-dispatch.md)、[産業用アーム](docs/industrial-arm.md)、[施設建設機](docs/facility-constructor.md)、[セメントと工業建材](docs/industrial-building-materials.md)。
- **農業・その他**：鉱物肥料（岩石の副産物から肥料へ）は[化学工業](DEVELOPMENT_CHEMISTRY.md)、[携帯噴霧器](docs/portable-sprayers.md)、[有毒ガス](docs/toxic-gas.md)、[放射線](docs/radiation.md)。

### アドオン（開発停止中）

原子炉・核融合・製鉄・蒸気タービンは`atomics/`（`create_rnr_atomics`）、採掘・物流（クァーリー、門型クレーンなど）は`logistics/`（`create_rnr_logistics`）、火炎放射器・液体噴射器・蒸気銃・蒸気ハンマーは`armory/`（`create_rnr_armory`）の別ソースセットです。0.6.2から開発を停止しており、既定では本体のみ起動します。ブロックIDは`create_refinery_n_reactors:`のままです。分離の経緯は[docs/split-plan.md](docs/split-plan.md)。関連資料：[RBMK](docs/rbmk-reactor.md)、[核融合炉](docs/FUSION_REACTOR.md)、[製鋼](docs/steelworks.md)、[クァーリー](docs/quarry.md)。本体だけでは重水・ヘリウム・溶鋼などは作れません。

## 始め方

ゲーム内の説明書と実績は[docs/manual.md](docs/manual.md)が最初の入口です。各設備の使い方はクリエイティブタブのPonder（思案画面）で確認できます（作り方は[PONDER_GUIDE.md](PONDER_GUIDE.md)）。

## 互換性

- 原油・ガソリン・軽油などは`c:`タグでCDGの流体と共有し、CDGの採掘機・エンジンと直接つなげます。
- mod ID `create_heavy_indusstry`（旧ID）からの自動移行はありません。旧IDのワールドや外部データパックはそのままでは使えません。

## 他MOD・データパック向けAPI

流体データマップで、流体の性質を追加・上書きできます（`data/<namespace>/data_maps/fluid/`）。

- [公開API（Java）](docs/api.md)：Capability・イベント・SI単位の規則
- [`fluid_properties`](docs/api/fluid_properties.md)：流体の物性
- [`fuel_value`](docs/api/fuel_value.md)：燃料としての価値
- [`electrowinning`](docs/api/electrowinning.md)：電解採取

アイテムデータマップ（`data/<namespace>/data_maps/item/`）：

- [`fertilizer_nutrients`](docs/api/fertilizer_nutrients.md)：肥料の養分（N・P・K・Mg）

## ビルドとテスト

```sh
./gradlew build                          # build/libs/ に本体と各アドオンのJARを生成（Windowsは gradlew.bat）
./gradlew runGameTestServer              # 本体のGameTest
./gradlew -PwithJei=false runGameTestServer   # JEIなし
./gradlew -Paddons runGameTestServer     # アドオンも読み込む
```

任意連携の動作確認：`-PwithDeepSeas=true -Pneo_version=21.1.228`、`-PwithColorwheel=true`。設計方針は[DESIGN.md](DESIGN.md)、開発規約は[AGENTS.md](AGENTS.md)、リリース手順は[RELEASING.md](RELEASING.md)（`v`タグのpushでGitHub Releaseを作成）。
