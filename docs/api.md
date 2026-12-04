# 公開API

他のMODが、このMODの熱・圧力・制御・計測の機能へ依存するためのAPI。Javaのパッケージは`net.createplant.api`（ソースは`api/src/main/java/net/createplant/api`）。データパックから使う流体の物性などは[docs/api/](api/fluid_properties.md)の各データマップを参照。温度・圧力の持ち方は[流体の状態](fluid-states.md)。

## 構成とビルド

| パッケージ | 内容 |
| --- | --- |
| `net.createplant.api` | `ChemiCreateAPI`（`MOD_ID`と`id(path)`） |
| `...api.capability` | `ChemiCreateCapabilities`と、`IThermalNode`・`IPressureFluidNode`・`IControlElement`・`IProcessSensor` |
| `...api.event` | `NetworkOverpressureEvent`・`VesselBurstEvent`・`PhaseTransitionEvent` |
| `...api.fluid` | `FluidMixture`・`PhaseState`・`ThermodynamicConstants`・`FluidStates` |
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

## 流体の状態（`FluidStates`）

`FluidStack`の実温度（K）・実圧力（Pa）と、相・混合の規則を読み書きする静的ファサード。本体が読み込み中に実装（`thermal/FluidStatesProvider`）を一度だけ登録するので、他のMODは本体の読み込み後に呼ぶ（それ以前は`IllegalStateException("RnR not loaded")`）。状態の持ち方は[流体の状態](fluid-states.md)。

| メソッド | 内容 |
| --- | --- |
| `kelvin(stack)`・`pascal(stack)` | 実温度・実圧力。状態を持たないスタックは流体の標準値、空は293.15 K・101325 Pa |
| `gas(stack)`・`phase(stack)` | 自身の温度・圧力での相。`phase`は二相流が`TWO_PHASE`、それ以外は`GAS`か`LIQUID`（`SUPERCRITICAL`は返さない） |
| `boilingKelvin(stack, pascal)` | その圧力での沸点（K）。沸騰しない圧力では`Double.POSITIVE_INFINITY` |
| `nominalKelvin(fluid)`・`nominalPascal(fluid)` | 流体の標準状態 |
| `with(stack, kelvin, pascal)` | 状態を付けたコピー（4〜3000 K、1 kPa〜1 GPaに収める。空は空のまま） |
| `setKelvin(stack, k)`・`setPascal(stack, p)` | スタックを直接書き換える（標準状態と同じ値はデータを持たない） |
| `valid(stack)` | 状態データが有効か |
| `mixable(stored, incoming)` | 温度・圧力の違いを除いて同じスタックか（同じタンクに入れてよいか） |
| `mix(stored, incoming, amount)` | `stored`に`incoming`を`amount` mB足す（温度・圧力は量で加重平均。`stored`が空なら`incoming`のコピー） |
| `carryState(product, source)` | `product`に`source`の状態データを引き継ぐ（`product`が自分で持つ温度・圧力は優先） |
| `phaseRatio(liquid)` | 液1 mBが気体で何mBか。気化する液のプリセットでなければ0 |
| `describe(stack)` | 温度・圧力・相の表示テキスト |
| `registerThermal(fluid, initialKelvin, kgPerLitre, JPerKgK)` | 流体の初期温度・密度・比熱を登録（0.19.1）。その流体の初回使用前に1回だけ。二重登録は例外 |
| `registerTransport(fluid, corrosion, gas)` | 流体の輸送上の分類を、常温（293.15 K）・常圧（101325 Pa）で登録（0.19.1）。`FluidStates.Corrosion`は`NONE`・`ACID`・`HOT_ACID`・`FLUORIDE`・`HALOGEN`・`BASE` |
| `preset(name)`・`liquidOf(fluid)` | 名前（小文字。`warm_water`・`steam`・`liquid_helium`など）または液化できる気体の液のプリセット。なければ`null` |

`Preset`は`fluid()`・`kelvin()`・`pascal()`・`stack(amount)`・`matches(stack)`・`name()`を持つ。常温・常圧は`ThermodynamicConstants.STANDARD_TEMPERATURE_K`・`STANDARD_PRESSURE_PA`。

```java
var steam = FluidStates.preset("steam");
FluidStack out = steam.stack(1000);
if (FluidStates.gas(out) && FluidStates.kelvin(out) > 500) {
    FluidStack cooled = FluidStates.with(out, 350, FluidStates.pascal(out));
}
```

## イベント

NeoForgeのゲームバス（`NeoForge.EVENT_BUS`）で受け取る。いずれもレベルと座標を持つ。

| イベント | 発火の意図 | 備考 |
| --- | --- | --- |
| `NetworkOverpressureEvent` | 節点が設計圧力を超えている間、10 tickごと（圧力網の周期） | キャンセルできる。圧力を逃がしたうえでキャンセルすると破裂を防ぐ |
| `VesselBurstEvent` | 過圧が解消されず槽が破裂したとき | 放出される中身（`FluidMixture`）を持つ |
| `PhaseTransitionEvent` | 槽の中身の相（`PhaseState`）が変わり、1つの種が100 mol以上だったとき（`ContinuousReactions`が20 tickごとに前回と比べる） | 種のID、変化前後の`PhaseState`、mol（変化前後の少ない方） |

## 現在の対応状況

### 提供しているもの

`registerCapabilities`で`ChemiCreateCapabilities`に登録しているのは、スマート制御バルブ（`SmartControlPipeBlockEntity`）と、液体タンクの槽（`VesselNode`）。

| ブロック | Capability | 内容 |
| --- | --- | --- |
| スマート制御バルブ | `CONTROL_ELEMENT` | 開度とKvを公開する |
| スマート制御バルブ | `PROCESS_SENSOR` | `VOLUME_FLOW_M3S`だけを返す。ほかの量はNaN |
| Createの流体タンク、このMODのタンク類（`FluidTankBlockEntity`を継承するもの全部。ガスレシーバー、ガスタンクコンテナ、高圧セパレーター、ガスホルダー、極低温タンク、横型タンクなど）と蓋付き容器 | `THERMAL_NODE`・`PRESSURE_FLUID_NODE`・`PROCESS_SENSOR` | 面によらず同じ`VesselNode`を返す。複数ブロックのタンクはどのブロックからでも親（コントローラー）の槽を指す |

`VesselNode`（`thermal/VesselNode`）の値：温度は槽の実温度（空は293.15 K）、熱容量は`HeatContent.capacity`（J/K、ゲーム上の槽のスケール）、熱コンダクタンスは壁の定数25 W/(m²·K)、内容積は容量mB×1e-3 m³、設計圧力は階級（`TankGrade`）の定格（定格なしは`FluidState.MAX_PA`）。定格付きタンク（`GradeFluidTank`）の圧力は中身の圧力（`GradeFluidTank.pressure()`。ガスは`n·R·T/V`、液体は飽和蒸気圧で常圧以上、空は常圧。水蒸気は1 mB = 1 kgで数える）。それ以外の槽は、液体・空なら液の`pascal`、ガスなら`n·R·T/V`。`transferHeat`は沸騰・凝縮の潜熱を含み、4〜3000 Kに収める。`applyMassAndEnthalpyFlow`は種ごとのmolをmBに直して充填・排出し（0方向に丸め、実際のmolを返す）、`deltaEnthalpyJ`は槽の温度で出入りするmolの分を超えて渡す熱として`transferHeat`に渡す。`PROCESS_SENSOR`は`TEMPERATURE_K`・`PRESSURE_PA`・`MOLE_FRACTION`（種のID）を返し、ほかはNaN。

mBとmolの換算は`chemistry/Moles`に1か所だけある。液体は`mB×1e-3 m³×密度/モル質量`、ガス（大気圧相当のmB）は`mB×1e-3×101325/(R×293.15)`。

### 種のデータ（`chemical_species`）

`ChemicalSpeciesRegistry`が種のIDから`ChemicalSpecies`を返す。`data/<名前空間>/chemical_species/<パス>.json`があればそれを使い（リロードで読み直す）、無い液体は流体の既存の物性から導く（`linked_fluid`と`id`は流体のID、Cpは槽の熱容量÷mol、ΔHf 0、アントワン式はクラウジウス・クラペイロンで通常沸点に合わせ、臨界点は`1.6×沸点`と5 MPaのおおまかな値）。`linked_fluid`・`corrosive`・`toxic`は省略できる（省略時は流体なし・false）。モル質量・液密度・Cpが正でないものは読み込まず、ログに出す。

```json
{
  "id": "create_refinery_n_reactors:nitric_oxide",
  "linked_fluid": "create_refinery_n_reactors:nitric_oxide",
  "molar_mass_kg_per_mol": 0.030006,
  "liquid_density_kg_per_m3": 1280,
  "heat_capacity_cp_j_per_mol_k": 29.9,
  "standard_enthalpy_formation_j_per_mol": 90291,
  "antoine_a": 10.5,
  "antoine_b": 685.0,
  "antoine_c": 0,
  "critical_temp_k": 180.0,
  "critical_pressure_pa": 6480000,
  "corrosive": false,
  "toxic": true
}
```

### 圧力網（`thermal/PressureNetwork`）

サーバーのレベルごとに10 tickに1回、ガスの流れを解く。

- **グラフ**：節は`PRESSURE_FLUID_NODE`を持つ槽、辺はスマート制御バルブ。バルブの両側から、つながったパイプ（`FluidPipeTopology`の開口判定。ポンプも通る）を最大256本たどり、端にある槽を1つ見つける。ほかのバルブは探索を止め、別の辺として扱う。片側の槽が0または複数、両側が同じ槽、開度0 %、内容が液体・2相のときは辺を作らない。辺は`FluidRoutes.stamp`（パイプの変更）が変わったとき、または100周期ごとに探し直す。毎tickは探さない。
- **解き方**：全ての辺を同じ状態から計算してから適用する。節の配列（`p,t,v,n,maxP`）と辺の配列（`edgeA,edgeB,conductance`）で持つ。辺を通るmolは、`Q=Kv/3600·開度·√(ΔP/1e5)`（m³/s）に上流のモル密度`n/V`と周期0.5 sを掛けた量と、「2つの圧力が揃うまでの量の半分を、両端の辺の数の多い方で割った量」と、上流の量の最小値。高圧側から低圧側へ動く。
- **保存**：上流から出したmol（mB単位に丸めた実績）をそのまま下流に入れ、入りきらない分は上流に戻す。運ばれた気体は上流の温度のまま来るので、下流には`Σn·Cp·(T上流−T下流)`を`applyMassAndEnthalpyFlow`の熱として渡す。液体は動かさない（Createのポンプを使う）。膨張による冷却は扱わない。
- **過圧**：圧力が設計圧力を超えた槽について`NetworkOverpressureEvent`を10 tickごとに発火する。Createのタンクは`ContainmentWear`が発火し、リスナーがキャンセルするとその周期は摩耗しない。タンク以外の`PRESSURE_FLUID_NODE`で辺につながっているものは、圧力網が同じイベントを発火する。タンクの圧力の判定は、液の`pascal`と理想気体の圧力の大きい方。摩耗が寿命に達して破裂する直前に、中身の`FluidMixture`を付けた`VesselBurstEvent`を発火する。

### 連続反応（`chemistry/ContinuousReactions`、`continuous_reaction`）

`data/<名前空間>/continuous_reaction/<パス>.json`が反応を定義する（IDはファイルのパス。リロードで読み直す）。液体タンク・蓋付き容器の親（コントローラー）がtickしたときに登録され、サーバーのレベルtickで20 tickに1回、登録された槽ごとに動く。登録した種に当てはまる反応が無い槽は、種の索引を引くだけで何もしない。

| キー | 内容 |
| --- | --- |
| `reactants`・`products` | 種のID → 化学量論係数ν（正の数）。種のID（液体のID）は`chemical_species`と同じ。モル質量の収支が2 %以上ずれる反応、未知の種を含む反応は読み込まずログに出す |
| `rate_orders` | 種のID → 反応次数。省略時は`reactants`の係数 |
| `pre_exponential_factor`・`activation_energy_j_per_mol` | `k(T)=A·exp(−Ea/RT)`。単位はmol/(m³·s)で、`r=k·Π C_i^次数` |
| `reaction_enthalpy_j_per_mol` | 反応1回（式の係数どおり）あたりのΔH。負が発熱 |
| `reversible`・`equilibrium_pre_exponential` | 可逆なら`K(T)=K0·exp(−ΔH/RT)`（濃度基準。省略時K0=1）。不可逆はK=∞ |
| `min_operating_temp_k` | これ未満では速度0（省略時0） |
| `catalyst_tag` | 触媒のアイテムタグ（省略可）。指定した反応は触媒が要るので、触媒を持たない槽では動かない（反応塔との連携はしていない） |

- **濃度と反応進行度**：ガスは`n/槽の内容積`、液体は`n/液の体積`（mol/m³）。進行度は`ξ=r·V·dt`で、律速の反応物（`n/ν`の最小）を超えず、量が負にならない。1周期（1 s）を、1段で律速物の20 %までしか使わない小刻みの陽解法（最大20段）で進める。可逆反応は`r·clamp(1−Q/K, −1, 1)`で進み、平衡`Q=K`を越えそうなら進行度を半分にする。逆向きは生成物が律速になる。逆向きに進むのは、反応物が槽に残っている間だけ。
- **質量**：ガスは進行度をmBが整数になる単位に切り捨てるので、種のmolの合計は丸め誤差以上には増減しない。1周期に1 mB（約0.04 mol）分に満たない遅い反応は進まない。生成物を入れる余裕がないガス反応（molが増えて満杯）は、その周期は動かさない。
- **熱**：`−ξ·ΔH·HeatContent.HEAT_UNITS_PER_JOULE`を`transferHeat`で槽に渡す。内部の熱の単位はkJ（熱容量は実物どおり、水1000 mBで4180/K）なので、ΔHも1e-3を掛けてkJにする。槽が空になったときの温度のずれも戻す。発熱反応は槽を温めて速度を上げるので、暴走して過圧になりうる（`ContainmentWear`で摩耗・破裂）。
- **相**：ガスと液体の槽だけ（2相は動かさない）。`PhaseTransitionEvent`は、20 tickごとの前回の`FluidMixture`と相が変わり、その種が前後のどちらも100 mol以上のときに、少ない方のmolで発火する。

同梱の反応（触媒なし、常温では1日たっても動かない）：

| ファイル | 反応 | Ea | ΔH | 動き出す温度 |
| --- | --- | --- | --- | --- |
| `hydrogen_chloride_synthesis` | H₂ + Cl₂ → 2 HCl（`r=k[H₂][Cl₂]^0.5`、熱連鎖） | 145 kJ/mol | −184.6 kJ | 450 K（約600 Kで数十秒〜分） |
| `nitrogen_dioxide_decomposition` | 2 NO₂ ⇌ 2 NO + O₂（二次、可逆。K0は600 Kで約0.1 mol/m³になる値） | 111 kJ/mol | +114.1 kJ | 400 K |
| `carbon_monoxide_combustion` | 2 CO + O₂ → 2 CO₂（`r=k[CO][O₂]^0.25`） | 167 kJ/mol | −566 kJ | 700 K |

```json
{
  "reactants": {"create_refinery_n_reactors:hydrogen_gas": 1.0, "create_refinery_n_reactors:chlorine": 1.0},
  "products": {"create_refinery_n_reactors:hydrogen_chloride": 2.0},
  "rate_orders": {"create_refinery_n_reactors:hydrogen_gas": 1.0, "create_refinery_n_reactors:chlorine": 0.5},
  "pre_exponential_factor": 1.0e10,
  "activation_energy_j_per_mol": 145000.0,
  "reaction_enthalpy_j_per_mol": -184600.0,
  "min_operating_temp_k": 450.0
}
```

### 未実装

- 触媒つきの`ContinuousReaction`は、触媒を渡す口がないので、反応塔などでは動かない。
