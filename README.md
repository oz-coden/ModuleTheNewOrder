# ModuleTheNewOrder (MTNO)

Build a production line, compress identical machines, then turn the line into a reusable factory module.

**Headless prototype · First target: Minecraft Java Edition 1.20.1 / Forge · Mod ID: `mtno`**

The standalone Java simulation runs without Minecraft. There is no playable build yet.

## どんな工業Modか

最初の工場は、レバーで動く小さな発電機と粉砕機から始められる。材料が増えたら、同じ機械を圧縮して一度に処理できる量を増やす。粉砕から精錬までの工程が完成したら、入出力を決めて一つのモジュールにまとめる。

やがて、採掘拠点の資源を無線で工場に送り、別の次元から端末で製品を取り出せるようになる。大規模な拠点でも、発電、加工、倉庫などの設備を自分で組み合わせる楽しさを残す。

## Coreの検証

JDK 17以上とPOSIXシェルを用意し、リポジトリのルートで `sh verify.sh` を実行する。外部ライブラリは不要。6つの受け入れ試験、固定シードの比較試験、同じ状態の100万台をまとめる試験を実行する。

試作版は1入力・1出力の確定レシピ、資源ごとの有限容量、単一電力系統を扱う。モジュールは階層を検査して論理順に展開し、全体で倉庫を共有する。保存対象は展開後の実行状態で、元の配置や設計図は含まない。チェックポイントは信頼できるローカル試験用。参照方式と一括方式は加工規則を共有し、台数の集約と時間の進め方を比較する。

## 設計資料

- [ゲーム仕様案 v0.1](docs/gameplay.md) — 技術進行、資源、圧縮、モジュールの制約
- [シミュレーション仕様案 v0.1](docs/simulation.md) — Java Core、時間と電力の扱い、比較試験

最初の開発目標は、Minecraftを起動せずに同じ生産ラインの通常運転、圧縮運転、モジュール運転を比較できること。NeoForge 1.21.1 と Fabric は将来の移植候補。
