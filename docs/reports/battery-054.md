# 鉛蓄電池の単体化 0.63.54
ec62daf6362883b68370169e4d65a633b060ce47

BatteryStructure とケーシングの登録・資産を削除。従来の最小構成を基準とし、1台あたり100 kJ × 8 = 800 kJ、40 Ω ÷ 8 = 5 Ω。満充電時200 V、希硫酸500 mB。旧データは蓄電量の絶対値を上限まで保持する。更新前にワールドをバックアップすること。
空の電池を直接クラフトし、単体設置から注液、直列配線、表示までをPonderで案内。電池だけCEE形式で各台の状態を表示。

GameTestServer 27件合格（BatteryGameTests、ManufacturingPonderGameTests、GoggleMachinesGameTests、GoggleSpecGameTests）。単体と2台のCEE回路で充放電を検証。オフラインの名前解決警告あり。Ponder言語検査112シーン、Gradle build、jar内の旧資産除去と翻訳検査に合格。実クライアントの目視と既存ワールド移行は未検証。

## 変更ファイル

- docs/batteries.md
- gradle.properties
- src/main/java/net/createkombinat/block/BatteryChemistry.java
- src/main/java/net/createkombinat/block/BatteryStructure.java
- src/main/java/net/createkombinat/block/BatteryTerminalBlock.java
- src/main/java/net/createkombinat/block/entity/BatteryTerminalBlockEntity.java
- src/main/java/net/createkombinat/client/BatteryPlaytestWorld.java
- src/main/java/net/createkombinat/compat/electro/BatteryDevice.java
- src/main/java/net/createkombinat/gametest/BatteryGameTests.java
- src/main/java/net/createkombinat/mixin/GoggleOverlayMixin.java
- src/main/java/net/createkombinat/ponder/PlantPonderScenes.java
- src/main/java/net/createkombinat/registry/CEBattery.java
- src/main/java/net/createkombinat/registry/CECreativeModeTabs.java
- src/main/resources/assets/create_kombinat/blockstates/lead_acid_battery_casing.json
- src/main/resources/assets/create_kombinat/lang/en_us.json
- src/main/resources/assets/create_kombinat/lang/ja_jp.json
- src/main/resources/assets/create_kombinat/lang/zh_cn.json
- src/main/resources/assets/create_kombinat/models/block/lead_acid_battery_casing.json
- src/main/resources/assets/create_kombinat/models/item/lead_acid_battery_casing.json
- src/main/resources/assets/create_kombinat/ponder/plant/battery_bank.nbt
- src/main/resources/assets/create_kombinat/ponder/tutorials.json
- src/main/resources/assets/create_kombinat/textures/block/lead_acid_battery_casing.png
- src/main/resources/data/create_kombinat/advancement/guide/batteries.json
- src/main/resources/data/create_kombinat/loot_table/blocks/lead_acid_battery_casing.json
- src/main/resources/data/create_kombinat/recipe/lead_acid_battery_casing.json
- src/main/resources/data/create_kombinat/recipe/lead_acid_battery_terminal.json
- src/main/resources/data/minecraft/tags/block/mineable/pickaxe.json
- tools/data/ponder_lessons.json
- tools/generate_battery_assets.py
- tools/generate_battery_ponder.py
- tools/generate_lithium_lead.py
- tools/generate_manual.py
