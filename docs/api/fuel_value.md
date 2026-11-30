# 燃料の発熱量 (fuel_value)

バーナーなどが使う燃料の発熱量は、NeoForgeのデータマップ `create_refinery_n_reactors:fuel_value`（Fluidレジストリ）で定義します。値は1mBあたりのジュールです。

`data/create_refinery_n_reactors/data_maps/fluid/fuel_value.json`

```json
{
  "values": {
    "#c:diesel": {"joules_per_mb": 34000},
    "mymod:my_fuel": {"joules_per_mb": 25000}
  }
}
```

- `joules_per_mb`: 0より大きい数値。クライアントにも同期されます。
- 流体IDまたは`#`付きタグで指定できます。データマップに無い流体の発熱量は0（燃料ではない）です。
- 例外: 転炉ガス（`converter_gas`）は、混合組成や圧力・温度で密度が変わるため、COの燃焼熱(283 kJ/mol)からJava側で計算します。
