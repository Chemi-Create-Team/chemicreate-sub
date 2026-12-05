# 反応速度と化学平衡（温度・圧力依存）

固定バッチのレシピ（`ProcessRecipe`）の一部は、反応塔・反応槽の実際の温度Tと圧力Pで速度と到達量が変わる。値は `chemistry/ReactionThermochemistry.java` の1つの表にあり、レシピIDで引く。表にないレシピは従来どおり固定時間・固定収率。

## 仕組み

- 速度：バッチ時間を `exp(Ea/R·(1/T − 1/T_ref))` 倍の速さにする（Arrhenius。係数Aは相殺）。T_refでレシピ本来の時間、最大16倍。T_refの±1%内（係数が1±0.01）は1扱いで、設計点では従来と同じ時間になる。`ContinuousReaction.arrheniusFactor` を共用。
- 平衡：`K(T) = exp(−ΔG/RT)`、`ΔG = ΔH + ΔCp(T−298.15) − T(ΔS + ΔCp ln(T/298.15))`（`ContinuousReaction.equilibriumConstant`）。気体の分圧 `p_i = P·n_i/n_total` から `Kp = Π(p_i/1 bar)^ν_i` を満たす反応進行度ξを二分法で解く（化学量論比の原料、理想気体）。反応するバッチの割合は `min(1, ξ_eq / ξ_設計)`。ξ_設計は1バッチが表す進行度（アンモニアは1回通過で原料の20%＝1000/10000 mBの減少、完全反応型は98%）。
- 質量保存：反応しなかった原料は原料槽に残り、消費量と生成量は同じ比率で縮む（`ReactionFlow`の整数配分はそのまま）。反応熱も実際に反応した量だけ出る。
- 不可逆反応（燃焼、CO酸化、アンモニア酸化、FT合成など）は速度だけが温度に従う。
- 反応塔：T＝反応棚段の層ごとの目標温度の平均（バーナー温度＋反応熱による上昇。上昇は反応した割合に比例するので、発熱反応は自分で平衡を下げる）、P＝合成ループ圧計（満載で25 MPa）に大気圧を足したもの。反応槽（触媒なし）：T・Pは原料流体自身の値。
- ゴーグル：反応塔の「反応条件」行に層温度、圧力、平衡転化率（バッチ比）、速度倍率を表示する。

## 表（1 mol の主反応物あたり。ΔH・ΔS は298 K）

出典：NIST Chemistry WebBook／CRC Handbook の気体の標準生成エンタルピー・標準エントロピー。Eaは触媒反応の代表的な文献値。ΔCpは298〜700 K前後の平均。「可逆」は平衡で制限する反応。

| レシピ | 反応（主反応物） | ΔH kJ/mol | ΔS J/(mol·K) | Δn気体 | ΔCp | Ea kJ/mol | T_ref K | 種別 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| `synthesize_ammonia` | N₂+3H₂→2NH₃（N₂） | −91.8 | −198.1 | −2 | −40 | 70 | 702.7 | 可逆（設計進行度0.2） |
| `synthesize_methanol` | CO+2H₂→CH₃OH(g)（CO） | −90.5 | −219.2 | −2 | −36.5 | 100 | 673 | 可逆 |
| `water_gas_shift` | CO+H₂O→CO₂+H₂（CO） | −41.2 | −42.0 | 0 | +5 | 100 | 688 | 可逆（圧力に依存しない） |
| `oxidize_sulfur_dioxide` | SO₂+½O₂→SO₃（SO₂） | −98.9 | −94.0 | −0.5 | 0 | 90 | 434.7 | 可逆 |
| `oxidize_nitric_oxide` | NO+½O₂→NO₂（NO） | −57.1 | −73.3 | −0.5 | −5 | 0 | 293.15 | 可逆（反応槽） |
| `oxidize_carbon_monoxide` | CO+½O₂→CO₂（CO） | −283.0 | −86.5 | −0.5 | – | 80 | 565.6 | 不可逆 |
| `oxidize_ammonia` | NH₃+5/4O₂→NO+3/2H₂O（NH₃） | −226.3 | +44.7 | +0.25 | – | 60 | 508.8 | 不可逆 |
| `oxidize_ethylene` | C₂H₄+½O₂→C₂H₄O（C₂H₄） | −105.0 | −79.5 | −0.5 | – | 65 | 755.8 | 不可逆 |
| `iron_ft_synthesis` | CO+2H₂→(CH₂)+H₂O（CO） | −165 | −170（概算） | – | – | 85 | 749.5 | 不可逆 |
| `cobalt_ft_synthesis` | 同上（Co） | −165 | −170（概算） | – | – | 100 | 741.7 | 不可逆 |

T_refは、バーナーの熱を受けた新品の3段塔で、設計の圧力・転化率のときの棚段平均温度。NOは槽の原料温度（常温）。

## 例（アンモニア、化学量論比のN₂+3H₂）

| 条件 | 平衡進行度ξ（N₂あたり） | NH₃モル分率 | 1回通過の転化（ξ/0.2、上限1） |
| --- | --- | --- | --- |
| 400 °C・20 bar | 0.137 | 7.4% | 0.69 |
| 500 °C・20 bar | 0.045 | 2.3% | 0.22 |
| 400 °C・200 bar | 0.524 | 36% | 1 |
| 450 °C・200 bar | 0.398 | 25% | 1 |
| 500 °C・200 bar | 0.288 | 17% | 1 |

450 °C・20 barは0.078（転化0.39）。実機の平衡（200 atm・450 °Cで約36%）より低いのは理想気体で近似しているため。

## レシピの分類（棚卸し）

- `ProcessRecipe`（反応塔・反応槽）：上の表が反応。残りの反応でも表に入れていないものは固定時間：`hydrotreat_diesel`、`hydrocrack_*`、`crack_naphtha`（吸熱・可逆）、`polymerize_*`、`make_styrene`（吸熱・可逆）、`make_ethylbenzene`/`make_cumene`/`hydrochlorinate_ethylene`（可逆）、`oxidize_cumene`、`oxidize_methanol`、`methanol_to_gasoline`、`reform_*`、`ethanol_to_ethyl_chloride`。分離（蒸留・フラッシュ・洗浄・吸収・遠心）は反応ではない。
- `pressure_reaction`（撹拌槽・反応塔の棚段）：浸出・中和・沈殿・蒸発・溶解・混合は反応速度だけの対象（不可逆または平衡が極端）。気体が関わる可逆反応で未対応のもの：`urea`（発熱・可逆）、`calcine_calcite`・`calcine_bicarbonate`（分解平衡、P(CO₂)）、`vinyl_chloride`（EDC分解、吸熱）、`sulfur_from_hydrogen_sulfide`（クラウス）、`butanol_hydrogenation`、`ethylene_glycol`、`hydrogen_chloride`。

## 未対応

- 上記の固定時間レシピと`pressure_reaction`レシピ（Create加工レシピ形式にフィールドが要る）。
- 原料の過剰比と実在気体のフガシティ。ポート別の原料組成を使う平衡。
- `synthesize_ammonia`のレシピ熱は従来の2500 mB基準のまま（実際の転化量の5倍）。反応塔の昇温量の基準（`REFERENCE_JOULES_PER_MB`）が依存している。
