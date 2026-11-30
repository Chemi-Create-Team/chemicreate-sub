# 電解採取データマップ

電解槽で金属を電解採取できる液体は、NeoForgeのデータマップ `create_refinery_n_reactors:electrowinning`（液体レジストリ）で追加・変更できます。ファイルは `data/<名前空間>/data_maps/fluid/electrowinning.json` です。キーは液体ID、または `#タグ` です。クライアントにも同期されるため、JEIやツールチップにも反映されます。

| 項目 | 型 | 既定値 | 内容 |
|---|---|---|---|
| `feed_amount` | int (mB) | 1000 | 1サイクルで消費する液体量 |
| `result` | アイテム（`id`と`count`） | 必須 | 1サイクルで得る金属 |
| `recovered` | 液体（`id`と`amount`） | 希硫酸250 mB | 1サイクルで戻る酸。塩化物は塩酸にする |
| `work` | double (J) | 20000 | 1サイクルの電力量 |

```json
{
  "values": {
    "create_refinery_n_reactors:copper_electrolyte": {
      "feed_amount": 250,
      "result": {"id": "minecraft:copper_ingot", "count": 4}
    },
    "create_refinery_n_reactors:lead_chloride_solution": {
      "result": {"id": "create_refinery_n_reactors:lead_ingot", "count": 3},
      "recovered": {"id": "create_refinery_n_reactors:hydrochloric_acid", "amount": 250}
    }
  }
}
```

水・重水・食塩水・フッ化水素・亜硫酸の電解は組み込みで、このデータマップの対象外です。標準の6件は同梱の `electrowinning.json` にあります。
