# 遠心ターボ圧縮機2台で空気から液体窒素をつくる

> **0.38.0 で作り直し中**: 空気分離を実機どおり（直接接触冷却塔→分子ふるい吸着器→主熱交換器→膨張→精留塔）にしたため、圧縮空気を直接塔へ入れる下記の旧構成は動きません。`LiquidNitrogenPlaytestWorld` は新構成へ移行中で、自立運転での液体窒素生産はまだ確認できていません。

[テストワールド ZIP](liquid-nitrogen-world.zip)

![全体](liquid-nitrogen-overview.png)

![ターボ圧縮機の近景](liquid-nitrogen-closeup.png)

## 構成

- **空気取入口×2**: 上向きのノズルから管へ（`x=4`、`x=12`）。
- **遠心ターボ圧縮機×2**（3x3x3、北向き。`8 -57 0`、`16 -57 0`）: 北側の目から吸気し、南側の目をシャフトとクリエイティブモーター（128 RPM）で回します。圧力比は8.02。吐出（上面）から出た圧縮空気は、1台目の管が空気分離塔の入口へ運び、2台目の管がその途中（`y=-49`）で下から合流します。
- **空気分離塔**（分留塔・空気モード、2x2x14、`26 -60 -12`）: 入口は東面 `28 -58 -12`。内蔵の冷却ボックスが窒素を液化します。
- **製品**（北面の出口）: 底の出口から液体酸素 → 極低温タンク、`y=-51` の出口から粗アルゴン → ガスタンク、最上段の出口 `26 -47 -13` から液体窒素。液体窒素の出口は液体窒素の缶を入れたスマート流体パイプでガスと区別し、ポンプで極低温タンク（看板「液体窒素」）へ入れます。
- 管・ポンプはすべてステンレス製で、ポンプはコグ＋クリエイティブモーター（128 RPM）で回しています。

## 検証した値

ワールドを作って60秒ならしてから180秒測った結果です（ログ `LIQUID NITROGEN PLAYTEST VERIFIED`）。

| 項目 | 値 |
| --- | --- |
| 圧縮機 | 2台とも `running`、圧力比 8.02、各 6 mB/t（合計 12 mB/t = 240 mB/s） |
| 圧縮機の動力 | 各 約73,700 SU（合計 約147,400 SU） |
| 空気分離塔 | `running`。圧縮空気は入った分だけ処理（塔の中の空気は約12 mB） |
| 液体窒素 | 0.27 mB/s（測定の終わりにタンクに64 mB）。気体の窒素693 mBが液体1 mBです |
| 液体酸素 | 0.07 mB/s |
| 粗アルゴン | 2.4 mB/s |

## 遊び方

1. ZIPを解凍し、`Liquid-Nitrogen` フォルダーを Minecraft の `saves` に入れて開きます（クリエイティブ）。
2. 開いた直後から動いています。操作は要りません。

## 作り直す

```
JAVA_TOOL_OPTIONS="-Dcreateplant.liquidNitrogenPlaytest=true" ./gradlew -Paddons runClient
```

`client/LiquidNitrogenPlaytestWorld.java` が世界を作り、測定して保存します。`-Dcreateplant.liquidNitrogenPlaytestClose=true` で保存後に終了、`-Dcreateplant.liquidNitrogenShots="x,y,z,yaw,pitch;..."` で撮影（`run/screenshots/liquid-nitrogen-N.png`）、`-Dcreateplant.liquidNitrogenSeconds`・`-Dcreateplant.liquidNitrogenWarmup` で測定時間（秒・tick）を変えられます（どれも `JAVA_TOOL_OPTIONS` で渡します）。
