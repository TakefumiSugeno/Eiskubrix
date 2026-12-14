# Tasks: mvp-foundation-list-kanban

## 1. Electron + ClojureScript + DataScript 基盤とテスト検証

- [x] 1.1 `package.json`（`electron`, `shadow-cljs`, `replicant`, `datascript`, `malli`, `tailwindcss`, `@tailwindcss/cli`, `playwright`, `c8`）・`shadow-cljs.edn`・`src/preload/index.cjs`（`sandbox: true` 互換）・最小 Electron ブート・フォーマット/静的解析スクリプトを整備し `AGENTS.md` を更新、`pnpm run build`・`pnpm run lint` がエラーゼロで通ることを検証する
- [x] 1.2 サンプル CLJS + `src/preload/index.cjs` に対し、`cljs.test`（カスタム JUnit XML レポータ付）+ `c8` による C0/C1 カバレッジ算出と `verify-gate.ps1` 互換 JUnit XML（`tests >= 1, failures = 0`）の `test/TestResults/` 出力、および Playwright `_electron.launch` スモーク（実 `contextBridge` 疎通＋ビルド済み Tailwind CSS 適用）が通ることを検証する
- [x] 1.3 Group 1 の `pg-reviewer` / `qa-reviewer`（および L3 `se-reviewer` 設計確認）と Gate 2 を通過しコミットする

## 2. DataScript 軽量 DB・Malli スキーマ・純粋ドメイン層

- [x] 2.1 [qa-tester Red] `test_plan.md` の `UT-01`〜`UT-08` および `DT-01`〜`DT-06`・`DT-12`〜`DT-18` に対応する先行 Red 単体テスト（DataScript スキーマ/シード、`cljs.tools.reader.edn/read-string` コーデック、投入前参照整合/ID 一意性検証、タスク CRUD・座標境界・完了トグル・Datalog フィルタ/全ソート、カンバン移動・列編集/削除ガード、ラベル CRUD・`:db.fn/retractEntity` 整合性）を作成し、意図通り失敗することを確認する
- [x] 2.2 [pg-implementer Green/Refactor] `src/shared/eiskubrix/shared/{db,schema,codec,domain}.cljs` を実装し、`UT-01`〜`UT-08`・`DT-01`〜`DT-06`・`DT-12`〜`DT-18` 全件 Pass かつ `src/shared/` 差分 C0 90%+ / C1 85%+ / C2 100% を達成する
- [x] 2.3 Group 2 の `pg-reviewer` / `qa-reviewer`（および設計変更時は `se-reviewer`）レビューと Gate 2 を通過しコミットする

## 3. アトミック EDN 永続化・Electron IPC 境界

- [x] 3.1 [qa-tester Red] `test_plan.md` の `IT-01`〜`IT-04` および `DT-07`〜`DT-11` に対応する先行 Red 結合テスト（`ENOENT` 初回シード、直列一意 `.tmp`→`rename` 保存復元、非破壊 `corrupt`/`incompatible` 検疫・修復後再読込・`.bak` リセット、読込/書込 I/O エラー時の `.tmp` `unlink`・ロック解放・手動再試行、`stderr` エラー診断、`cljs.tools.reader.edn`＋IPC Malli/参照整合検証、Preload 境界）を作成し、失敗することを確認する
- [x] 3.2 [pg-implementer Green/Refactor] `src/main/eiskubrix/main/{storage,ipc,core}.cljs` および `src/preload/index.cjs` を実装し、`IT-01`〜`IT-04`・`DT-07`〜`DT-11` 全件 Pass かつ `src/main/`・`src/preload/` 差分 C0 90%+ / C1 85%+ を達成する
- [x] 3.3 Group 3 の `pg-reviewer` / `qa-reviewer`（および L3 `se-reviewer` 確認）と Gate 2 を通過しコミットする

## 4. Replicant UI（Obsidian Spatial Minimal・4 機能ビュー）

- [x] 4.1 [qa-tester Red] `test_plan.md` の `UT-09`〜`UT-10`（Replicant 状態/描画のゼロステート・フィルタ 0 件・作成非表示通知・空列・ラベル削除フィルタ整合）およびコア E2E 2 本（`E2E-01`: 初回起動→ラベル/タスク/フィルタ/カンバン実 HTML5 D&D＋方向ボタン移動・列編集→再起動復元、`E2E-02`: 破損 EDN 回復＆保存エラー再試行）を先行 Red 実装し、失敗することを確認する
- [x] 4.2 [pg-implementer Green/Refactor] `src/renderer/eiskubrix/renderer/{state,actions,core}.cljs`・各 Replicant ビュー（Obsidian Spatial Minimal デザイン、タスクリスト、カンバン実 HTML5 D&D＋方向ボタン移動・列編集/削除移送モーダル、ラベル管理、破損回復画面、保存失敗再試行バナー）・Tailwind CSS v4 スタイルを実装し、`UT-09`〜`UT-10`・`E2E-01`〜`E2E-02` 全件 Pass かつ `renderer/{state,actions,views/*}.cljs` 差分 C0 90%+ / C1 85%+ を達成する（`renderer/core.cljs` の DOM マウント配線は E2E で検証）
- [x] 4.3 Group 4 の `pg-reviewer` / `qa-reviewer`（および設計変更時は `se-reviewer`）レビューと Gate 2 を通過しコミットする

## 5. DoD 一括検証と Apply 完了時 Verify

- [ ] 5.1 全単体・結合・E2E テストとカバレッジ・JUnit XML 出力（`test/TestResults/`）、フォーマット/静的解析エラー 0 件を一括確認する
- [ ] 5.2 `se-reviewer` による Apply 完了時 Verify（`- **フェーズ**: apply-verify`）で `LGTM: true` を取得し、Gate 2 通過後に UAT サマリをユーザーへ提示する

## Workflow follow-up

- ユーザー UAT 承認後、`sdd-archive` スキルで `handover.md` 作成・Gate 3 検証・`openspec archive`・PR 作成を実行する。
