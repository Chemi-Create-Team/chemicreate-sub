# fluid_properties データマップ

流体の物理特性を datapack / アドオンから上書き・追加するためのデータマップです。
ID: `create_refinery_n_reactors:fluid_properties`(流体レジストリ、クライアントへ同期)。
配置: `data/<namespace>/data_maps/fluid/fluid_properties.json`(`{"values": {"<流体ID>": {...}}}`)。

## グループ(すべて省略可能)
| グループ | フィールド | 単位 |
|---|---|---|
| `thermal` | `density`(0〜100)、`heat_capacity`(0〜100000)、`nominal_kelvin`(省略時は FluidType の温度) | kg/L、J/(kg·K)、K |
| `material` | `molar_mass`、`boiling_kelvin` | g/mol、K |
| `hazard` | `kelvin`、`bar`、`corrosion`(`none`/`acid`/`hot_acid`/`fluoride`/`halogen`/`base`、既定 none)、`gas`(既定 false) | K、bar |

値はすべて有限の正数でなければなりません(不正なエントリは読み込み時に拒否されます)。

## 参照順
1. 流体(流動形は source 流体)のデータマップエントリに該当グループがあればそれを使う。
2. なければ従来のコード内テーブル(`FluidThermal` / `FluidMaterials` / `FluidHazards`)、さらに FluidType 由来の既定値。

`FluidForm` 名(液体窒素など状態の名前)による参照は従来どおり Java 側のままです。

## 例(他 Mod の流体)
```json
{
  "values": {
    "examplemod:molten_wax": {
      "thermal":  {"density": 0.9, "heat_capacity": 2500, "nominal_kelvin": 340},
      "material": {"molar_mass": 450, "boiling_kelvin": 700},
      "hazard":   {"kelvin": 340, "bar": 1, "corrosion": "none", "gas": false}
    }
  }
}
```

## 制限
- このMod自身の流体の登録時の温度・密度(FluidType)と `FluidForm` の状態は Java に残ります(`hazard` / `thermal` は実行時の参照のみを上書きします)。
- 同梱の `fluid_properties.json` は Create の honey / chocolate の熱特性のみを定義します。
- データマップの再読み込み時に、派生キャッシュ(沸騰ガス化の値など)は破棄されます。
