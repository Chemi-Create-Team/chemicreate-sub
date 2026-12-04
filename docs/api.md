# 公開API

他のMODが、このMODの熱・圧力・制御・計測の機能へ依存するためのAPI。Javaのパッケージは`net.createplant.api`（ソースは`api/src/main/java/net/createplant/api`）。データパックから使う流体の物性などは[docs/api/](api/fluid_properties.md)の各データマップを参照。温度・圧力の持ち方は[流体の状態](fluid-states.md)。

## 構成とビルド

| パッケージ | 内容 |
| --- | --- |
| `net.createplant.api` | `ChemiCreateAPI`（`MOD_ID`と`id(path)`） |
| `...api.capability` | `ChemiCreateCapabilities`と、`IThermalNode`・`IPressureFluidNode`・`IControlElement`・`IProcessSensor` |
| `...api.event` | `NetworkOverpressureEvent`・`VesselBurstEvent`・`PhaseTransitionEvent` |
| `...api.fluid` | `FluidMixture`・`PhaseState`・`ThermodynamicConstants` |
| `...api.chemistry` | `ChemicalSpecies`・`ContinuousReaction` |

- `api`は独立したソースセットで、本体のJARにも含まれる。`./gradlew build`で`build/libs/create_refinery_n_reactors-api-<version>.jar`（クラスと`sources/`のソース）を生成する。
- 他のMODは、このAPI JARを`compileOnly`で依存に加え、実行時は本体のMODが必要（`mods.toml`で依存宣言する）。APIのクラスは、本体のクラスに依存しない。

## 単位の規則

- すべてSI：温度K、圧力Pa、物質量mol、熱量J、仕事率W、体積m³、体積流量m³/s、質量流量kg/s。
- 1 mB = 1e-3 m³（バケット1杯 = 1ブロック、1000 mB = 1 m³）。`ThermodynamicConstants.cubicMetres(mB)`で変換する。
- 定数（`ThermodynamicConstants`）：気体定数8.314462618 J/(mol·K)、常温293.15 K、0 ℃ = 273.15 K、常圧101325 Pa、Cv = Kv×1.156。Kvは1 bar差・水・全開のm³/h、Cvは1 psi差・水・全開のUS gal/min。
- ゲーム内の表示だけ℃とbarを使う。APIには出さない。

## Capability

どれも`BlockCapability<T,@Nullable Direction>`（面ごと）。IDの名前空間は`create_refinery_n_reactors`。

| 定数 | ID | インターフェース | 内容 |
| --- | --- | --- | --- |
| `THERMAL_NODE` | `create_refinery_n_reactors:thermal_node` | `IThermalNode` | 熱を授受する。`getTemperatureKelvin`、熱容量`getHeatCapacity`（J/K）、熱コンダクタンス`getThermalConductance`（W/(m²·K)）、`transferHeat(J,simulate)`（負で冷却、実際に移した量を返す） |
| `PRESSURE_FLUID_NODE` | `create_refinery_n_reactors:pressure_fluid_node` | `IPressureFluidNode` | 圧力網の槽・配管。圧力、温度、内容積（m³）、設計圧力、`getMixture()`（`FluidMixture`）、`applyMassAndEnthalpyFlow(種ごとのmol増減,J,simulate)`（実際に適用したmolを返す） |
| `CONTROL_ELEMENT` | `create_refinery_n_reactors:control_element` | `IControlElement` | 制御弁・可変速ポンプなど。開度0～1の`getActualOpening`/`getTargetOpening`/`setTargetOpening`（アクチュエーターは遅れて追従）、`getFlowCoefficientKv`、`getFlowCoefficientCv` |
| `PROCESS_SENSOR` | `create_refinery_n_reactors:process_sensor` | `IProcessSensor` | 計測点。`measure(Quantity,speciesId)`は値、測れない量はNaN。`Quantity`は`TEMPERATURE_K`・`PRESSURE_PA`・`DIFF_PRESSURE_PA`・`VOLUME_FLOW_M3S`・`MASS_FLOW_KGS`・`MOLE_FRACTION`（種のIDが必要） |

## データ型

- `FluidMixture(molesBySpecies,temperatureK,pressurePa,totalEnthalpyJ,phaseState)`：槽の中身の不変のスナップショット。`totalMoles`、`moleFraction(id)`、`partialPressurePa(id)`（ドルトンの法則）。
- `PhaseState`：`GAS`、`LIQUID`、`TWO_PHASE`、`SUPERCRITICAL`。
- `ChemicalSpecies`：種の物性（モル質量、液密度、Cp、標準生成エンタルピー、アントワン定数A・B・C、臨界温度・圧力、腐食性、毒性）。`vapourPressurePa(K)`と`boilingPointK(Pa)`はアントワン式。
- `ContinuousReaction`：アレニウス式の反応（`rateConstant(K)`、濃度から速度`rate`、`equilibriumConstant(K)`はファントホッフ式。不可逆はInfinity、`minOperatingTempK`未満は速度0）。

## イベント

NeoForgeのゲームバス（`NeoForge.EVENT_BUS`）で受け取る。いずれもレベルと座標を持つ。

| イベント | 発火の意図 | 備考 |
| --- | --- | --- |
| `NetworkOverpressureEvent` | 節点が設計圧力を超えている間、毎tick | キャンセルできる。圧力を逃がしたうえでキャンセルすると破裂を防ぐ |
| `VesselBurstEvent` | 過圧が解消されず槽が破裂したとき | 放出される中身（`FluidMixture`）を持つ |
| `PhaseTransitionEvent` | 1 tickで閾値より多い量が急な蒸発（フラッシュ）・凝縮をしたとき | 種のID、変化前後の`PhaseState`、mol |

## 現在の対応状況

### 提供しているもの

`registerCapabilities`で`ChemiCreateCapabilities`に登録しているのはスマート制御バルブ（`SmartControlPipeBlockEntity`）だけ。

| ブロック | Capability | 内容 |
| --- | --- | --- |
| スマート制御バルブ | `CONTROL_ELEMENT` | 開度とKvを公開する |
| スマート制御バルブ | `PROCESS_SENSOR` | `VOLUME_FLOW_M3S`だけを返す。ほかの量はNaN |

### 未実装

- `IThermalNode`と`IPressureFluidNode`を提供するブロックはない（`THERMAL_NODE`・`PRESSURE_FLUID_NODE`は定義だけ）。
- 圧力網のソルバーはない。
- `NetworkOverpressureEvent`・`VesselBurstEvent`・`PhaseTransitionEvent`はクラスだけで、本体のどこからも発火しない。
- `ContinuousReaction`で動くレシピはない。型だけを公開している。
