# ModuleTheNewOrder (MTNO)

Build a production line, compress identical machines, then turn the line into a reusable factory module.

**Design stage · First target: Minecraft Java Edition 1.20.1 / Forge · Mod ID: `mtno`**

This repository currently contains the design specification. There is no playable build yet.

## どんな工業Modか

最初の工場は、レバーで動く小さな発電機と粉砕機から始められる。材料が増えたら、同じ機械を圧縮して一度に処理できる量を増やす。粉砕から精錬までの工程が完成したら、入出力を決めて一つのモジュールにまとめる。

やがて、採掘拠点の資源を無線で工場に送り、別の次元から端末で製品を取り出せるようになる。大規模な拠点でも、発電、加工、倉庫などの設備を自分で組み合わせる楽しさを残す。

## 設計資料

- [ゲーム仕様案 v0.1](docs/gameplay.md) — 技術進行、資源、圧縮、モジュールの制約
- [シミュレーション仕様案 v0.1](docs/simulation.md) — Java Core、時間と電力の扱い、比較試験

最初の開発目標は、Minecraftを起動せずに同じ生産ラインの通常運転、圧縮運転、モジュール運転を比較できること。NeoForge 1.21.1 と Fabric は将来の移植候補。
