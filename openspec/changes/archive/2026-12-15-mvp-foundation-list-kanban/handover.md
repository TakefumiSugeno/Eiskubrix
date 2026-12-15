# 申し送り事項 (Handover): mvp-foundation-list-kanban

- **変更名**: `mvp-foundation-list-kanban`
- **日付**: 2026-12-15
- **UAT承認**: 承認済み (2026-12-15)
- **ブランチ**: `feature/mvp-foundation-list-kanban`
- **関連 Issue / PR**: 作成予定（Archive 完了後に `develop` 向け PR を自動作成）

---

## 1. 変更サマリ

Eiskubrix MVP Stage 1 として、React を採用せず **Electron + ClojureScript (`shadow-cljs`) + Replicant + DataScript + Malli + Tailwind CSS v4** によるオフライン完結デスクトップタスク管理アプリの基盤および 4 機能（ローカル EDN 永続化・タスクリスト・カンバンボード・ラベル管理）を構築した。将来の Stage 2（2D アイゼンハウアーマトリックス）・Stage 3（3D アイゼンハウアーマトリックス）に直結するよう、DataScript 正規化スキーマと座標属性（`urgency` / `importance` / `custom-metric`、`custom-axis` 設定）、および Linear × Raycast 風の Obsidian Spatial Minimal デザインシステム（`#09090b` ベース＋3 軸アクセント＋セグメント切替 UI）を整備した。

### 原因と対応（実機 UAT 指摘修正分）

- **原因**: (1) 期限入力が `<input type="text">` でカレンダー選択不可、(2) Replicant の `<select>` `:value` 適用順序と子 `<option>` マウント順序によりカンバン各列からのタスク作成時に見た目上の所属列が先頭列（`Todo`）へズレる、(3) ラベル作成色が固定 `#38bdf8` で重複しやすい、(4) タスク一覧・編集モーダルに作成日時（`created-at`）が表示されておらず作成日ソート結果が確認しづらい。
- **対応**:
  1. 期限入力を `<input type="date">` 化し、`core.cljs` の `:ui/show-picker` 安全呼出および `app.css` のダークテーマ date インジケータ設定を追加。
  2. `modals.cljs`・`list_view.cljs` の全 `<select>` 内 `<option>` へ `:selected` boolean を明示設定。
  3. `state.cljs` に 12 色パレット `label-color-palette` と `suggest-label-color`（既存色・直前色回避、型ガード付）を追加し、新規作成・連続作成時にランダム提案を適用。
  4. `state/format-timestamp`（`YYYY-MM-DD HH:mm`）を追加し、タスクリスト行（`task-created-at-<id>`）とタスク編集モーダル（`task-modal-created-at` / `task-modal-updated-at`）に表示。

---

## 2. 品質・テストエビデンス

- **単体/結合/E2Eテスト**:
  - `pnpm run format:check` / `pnpm run build` / `pnpm run lint`: **Pass**（警告 0 件 / エラー 0 件）
  - `pnpm test`: CLJS 単体・結合 **38 tests（1,380 assertions）Pass** ＋ Node Preload **6 tests Pass**（失敗 0 / エラー 0 / スキップ 0）
  - `pnpm run test:e2e`: 実 Electron Playwright E2E **3 tests Pass（18.5s）**（`E2E-01`, `E2E-02`, `smoke`、失敗 0 / スキップ 0）
- **カバレッジ**:
  - **全体 (`All files`)**: C0 **97.87%** / C1 **89.94%**（目標: 80%+ / 80%+）
  - **`src/shared/`**: C0 **98.50%** / C1 **87.97%**（`codec` 100/100, `db` 99.58/85.39, `domain` 96.41/85.41, `schema` 100/94.36, `smoke` 100/100）
  - **`src/main/`**: C0 **96.79%** / C1 **86.66%**（`ipc` 98.86/86.95, `storage` 96.27/86.61）
  - **`src/preload/`**: C0 **100.00%** / C1 **100.00%**
  - **`src/renderer/`**: `state`/`actions` C0 **96.88%** / C1 **92.21%**（`state` 100/92.59, `actions` 96.03/92.17）、`views/*` C0 **98.30%** / C1 **93.00%**（`ui` 100/100, `kanban_view` 100/100, `labels_view` 100/100, `list_view` 100/95.83, `modals` 91.34/93.33, `root` 100/85.71）
  - **C2（複合条件デシジョンテーブル）**: `DT-01`〜`DT-18` **100%** / **Scenario 網羅率**: 全 17 Scenario **100%**
- **エビデンス出力先**: `test/TestResults/`（`cljs-junit.xml`, `node-junit.xml`, `e2e-junit.xml`, `coverage/lcov.info`, `coverage/cobertura-coverage.xml` — Git 管理外）

---

## 3. 保留指摘・技術的負債

| 保留タグ | 指摘元（フェーズ/タスク/役割） | 内容 | 保留理由 | 推奨対応時期 |
| --- | --- | --- | --- | --- |
| `[HOLD-01]` | propose / Cycle 3 / se | Post-MVP 運用硬化項目（`userData/logs/` ファイルログローテーション、二重起動排他ロック、ウィンドウ終了時ネイティブ確認ダイアログ、5.5s 遅延ゾンビ I/O テスト） | MVP Stage 1 の軽量・高速イテレーションを優先するユーザー合意に基づき `Non-Goals` へ移管したため | Post-MVP / 運用硬化フェーズ |
| `[HOLD-02]` | apply / Group 1 / se | `main` ビルドの `.shadow-cljs` ランタイム依存および `src/preload/index.cjs` の相対参照（`../../src/preload/index.cjs`）の配布パッケージ化対応 | MVP Stage 1 はリポジトリルートからのローカル開発・Electron 実行・E2E 検証が対象であり、インストーラ/asar 配布パッケージ生成はスコープ外のため | 将来の配布パッケージ化（electron-builder / forge 導入）フェーズ |

---

## 4. 将来の改善・リファクタ候補

- **Stage 2 (`mvp-2d-eisenhower-matrix`)**: 既存の `urgency`（X 軸）× `importance`（Y 軸）データおよびセグメント切替 UI の `2D` タブを接続し、ドラッグ配置による自動座標計算ビューを実装する。
- **Stage 3 (`mvp-3d-eisenhower-matrix`)**: 既存の `custom-metric`（Z 軸）および `settings.custom-axis` を活用し、3D アイゼンハウアーマトリックスのインタラクティブ可視化を実装する。
- **任意リファクタ**: `src/main/eiskubrix/main/storage.cljs` の `enqueue-save!` / `enqueue-reset!` 骨格の共通化（Group 3 PG レビュー参考案）。

---

## 5. 運用上の注意事項

- **ローカルデータ保存先**: 既定では Electron `app.getPath("userData")/eiskubrix-data.edn` に保存される。環境変数 `EISKUBRIX_DATA_DIR` を指定すると保存先ディレクトリを切り替えられる（テスト・検証分離用）。
- **破損・非互換データ保護**: 破損/非互換 EDN 検出時は元ファイルを一切改変せず保持し、ユーザーが明示的に「バックアップして初期状態で再開」を選択した際のみ `.bak` 退避＋シード初期化を実行する。
- **セキュリティ・オフライン実行**: `BrowserWindow` は `sandbox: true, contextIsolation: true, nodeIntegration: false` を維持し、ClojureScript 依存は `.m2/repository` キャッシュによりオフラインビルド可能。
- **ロールバック手順**: トピックブランチ上のグリーンフィールド追加のため、問題発生時は該当マージコミットを `git revert -m 1 <merge-commit>` することでデータ・既存仕様を破壊せず安全に `develop` へロールバックできる。
