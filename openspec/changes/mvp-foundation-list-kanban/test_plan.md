# テスト計画書 (Test Plan): mvp-foundation-list-kanban

- **変更名**: `mvp-foundation-list-kanban`
- **適用規模レベル**: `L3`（MVP 薄めテスト構成：純粋ドメイン単体＋永続化コア 4 件＋コア E2E 2 本）
- **変更種別**: `feat`（機能追加）

---

## 1. カバレッジ目標と完了基準

| 指標                        | 目標値（全体 / 新規・変更差分） | 適用対象・備考                                                                 |
| :-------------------------- | :------------------------------ | :----------------------------------------------------------------------------- |
| **C0（命令網羅 / Line）**   | **80%以上** / **90%以上**       | `src/shared/`（DataScript ドメイン）・`src/main/`・`src/preload/`・`src/renderer/` |
| **C1（分岐網羅 / Branch）** | **80%以上** / **85%以上**       | ガード節・バリデーション・エラー Result 分岐の真偽双方                         |
| **C2（複合条件網羅）**      | **100%**（対象ロジック）        | 下記「3. 複合条件デシジョンテーブル」記載の 3 判定ロジック（`DT-01`〜`DT-18`） |
| **Scenario 網羅率**         | **100%**（全 17 Scenario）      | `specs/*/spec.md` の全 `#### Scenario:` を薄めかつ漏れなくカバー               |

- **MVP テスト戦略（薄め・高速重視）**:
  - **単体テスト（`UT-01`〜`UT-10`）**: DataScript トランザクション・Datalog クエリ・バリデーション・EDN コーデック・Replicant 状態/描画の純粋関数を `cljs.test` で高速検証。
  - **結合テスト（`IT-01`〜`IT-04`）**: 実一時ディレクトリ上の EDN 永続化コア 4 パターン（シード・保存復元・破損非破壊/退避・I/O エラー再試行＋IPC 検証）に集約。
  - **E2E テスト（`E2E-01`〜`E2E-02`）**: Playwright `_electron.launch` を 2 本の主要ジャーニー（① 初回起動→ラベル/タスク/フィルタ/カンバン D&D・列編集→再起動復元、② 破損 EDN 回復＆保存エラー再試行）へ集約。
- **カバレッジ除外対象**: `shadow-cljs` 自動生成コード・Google Closure 標準ライブラリ（`cljs.*`/`goog.*`）、Electron ウィンドウ起動配線（`main/core.cljs`）、およびブラウザ DOM マウント結線のみの薄いエントリ（`renderer/core.cljs` — Playwright E2E で実機検証）。`renderer/{state,actions,views/*}.cljs` は `:node-test` + `c8` で C0 90%+ / C1 85%+ を計測する。
- **モック境界方針**:
  - **モック化する外部境界**: 現在時刻プロバイダ（`now-fn`）、ID 生成器（`id-fn`）、保存エラー再現時の最小 I/O 障害注入フック（`IT-04` では失敗時に一意 `.tmp` が `unlink` されキューロックが解放されて次回の手動再試行が成功することまで実一時ディレクトリ上で確認する）、Renderer 単体テスト時の `window.eiskubrixApi`（実 Preload と同一のプレーン JS オブジェクト＋EDN 文字列形式）。
  - **実物を使用する範囲**: DataScript DB（実 `d/empty-db`・`d/db-with`・`d/q`）、Malli スキーマ・参照整合検証、EDN パース（`cljs.tools.reader.edn/read-string`）、結合テストの実 OS 一時ディレクトリ、E2E の実 Electron・実 `contextBridge`・実ビルド済み Tailwind CSS。

---

## 2. シナリオ・トレーサビリティマトリクス

> [!NOTE]
> 個別の同値・境界値入力は二重記述せず、Apply の Red フェーズでケース ID（`UT-xx` / `IT-xx` / `E2E-xx`）付きでテストコードへ直接実装する。

| Spec Capability / Requirement                           | Scenario 名                                                            | 対応機能グループ               | テストレベル | ケースID・検証観点の要約（1行）                                                     |
| :------------------------------------------------------ | :--------------------------------------------------------------------- | :----------------------------- | :----------- | :---------------------------------------------------------------------------------- |
| `local-persistence` / Initial seed and valid restore    | First launch without existing data file                                | Group 3: 永続化・IPC / Group 4 | Int / E2E    | `IT-01`: `ENOENT` 時シード（`DT-07`）、`E2E-01`: 初回起動3列とゼロステート          |
| `local-persistence` / Initial seed and valid restore    | Atomic EDN save and restore across restart                             | Group 3: 永続化・IPC / Group 4 | Int / E2E    | `IT-02`: 直列一意 `.tmp`→`rename`・再読込復元（`DT-08`）、`E2E-01`: 再起動復元      |
| `local-persistence` / Non-destructive corrupt recovery  | Corrupt or incompatible EDN file recovery flow                         | Group 3: 永続化・IPC / Group 4 | Int / E2E    | `IT-03`: 非破壊検疫・修復後再読込・`.bak` リセット（`DT-10`/`DT-11`）、`E2E-02`     |
| `local-persistence` / Write and load I/O error retry    | I/O error during save or load with manual retry recovery               | Group 3: 永続化・IPC / Group 4 | Int / E2E    | `IT-04`: 読込 `io-error`（`DT-09`）・書込エラー後 `.tmp` 掃除/ロック解放/再試行・IPC Malli/参照整合検証、`E2E-02`|
| `task-management` / Task creation and editing           | Create valid task with defaults and reject invalid inputs              | Group 2: DataScript / Group 4  | Unit / E2E   | `UT-01`: 座標既定 `50/50/50` とタイトル/日付/座標/列境界値拒否、`E2E-01`            |
| `task-management` / Task creation and editing           | Edit attributes and delete task cleanly                                | Group 2: DataScript / Group 4  | Unit / E2E   | `UT-02`: 全属性更新・削除後 `position` 整合・不在 ID 拒否、`E2E-01`                 |
| `task-management` / Quick completion toggle             | Toggle task completion or disable when no opposite column exists       | Group 2: DataScript / Group 4  | Unit / E2E   | `UT-03`: 完了⇔未完了列移動と反対列不在時の無効化判定、`E2E-01`                      |
| `task-management` / Filtering, sorting, empty states    | Filter and sort tasks with zero-match reset and hidden-creation notice | Group 2: DataScript / Group 4  | Unit / E2E   | `UT-04` / `UT-09`: Datalog 複合フィルタ（`DT-12`〜`DT-18`）・タイトル含む全ソート・0件/非表示通知、`E2E-01`|
| `task-management` / Filtering, sorting, empty states    | Initial empty task list onboarding                                     | Group 4: Replicant UI          | Unit / E2E   | `UT-09`: 0 件時 Zero-State CTA 描画、`E2E-01`: 初回起動確認                         |
| `kanban-board` / Kanban task movement and filtering     | Move task across columns and reorder within a column                   | Group 2: DataScript / Group 4  | Unit / E2E   | `UT-05`: 異列/同列移動の `position 0..k-1` 再採番・不在拒否、`E2E-01`: 実 HTML5 D&D＋方向ボタン双方検証 |
| `kanban-board` / Kanban task movement and filtering     | Filter Kanban board while preserving hidden task positions             | Group 2: DataScript            | Unit         | `UT-05`: フィルタ非表示タスクの相対順保持検証                                       |
| `kanban-board` / Kanban task movement and filtering     | Empty Kanban column drop guidance                                      | Group 4: Replicant UI          | Unit / E2E   | `UT-10`: 空列ドロップ枠・追加 CTA 描画、`E2E-01`                                    |
| `kanban-board` / Column creation, editing, reordering   | Add, edit, reorder columns and reject invalid names                    | Group 2: DataScript / Group 4  | Unit / E2E   | `UT-06`: 追加・自己除外改名・`is-done` 切替・並替・重複/空拒否、`E2E-01`            |
| `kanban-board` / Column deletion with safety guards     | Delete empty or non-empty column and protect last column               | Group 2: DataScript / Group 4  | Unit / E2E   | `UT-07`: 空列削除・タスク移送削除・無効移送先/最後 1 列拒否（`DT-01`〜`DT-06`）、`E2E-01`|
| `label-management` / Label creation and editing         | Create and edit valid labels and reject invalid inputs                 | Group 2: DataScript / Group 4  | Unit / E2E   | `UT-08`: 名称・`#RRGGBB` 作成/自己除外編集・重複/不正色拒否、`E2E-01`               |
| `label-management` / Task label assignment              | Assign multiple labels without duplicates and unassign                 | Group 2: DataScript / Group 4  | Unit / E2E   | `UT-08`: 複数付与の重複排除・解除・不在 ID 拒否、`E2E-01`                           |
| `label-management` / Label deletion and zero-state      | Delete assigned label cleanly and show zero-state when empty           | Group 2: DataScript / Group 4  | Unit / E2E   | `UT-08` / `UT-10`: `:db.fn/retractEntity` 参照除去・フィルタ解除・0件表示、`E2E-01` |

---

## 3. 複合条件デシジョンテーブル（C2 / MC/DC 網羅）

### テーブル A: カンバン列削除可否・移送判定 (`eiskubrix.shared.domain/delete-column`)

| ケースID | 条件1: 削除列 ID 存在 | 条件2: `columns >= 2` | 条件3: 削除列にタスクあり | 条件4: `target-column-id` が別存列として有効 | 期待される判定結果・アクション |
| :------- | :-------------------: | :-------------------: | :-----------------------: | :------------------------------------------: | :----------------------------- |
| `DT-01`  |           T           |           T           |             F             |                      -                       | 空列削除・残存列 `order` 再採番 |
| `DT-02`  |           T           |           T           |             T             |                      T                       | タスクを移送先末尾へ移動後に削除 |
| `DT-03`  |           T           |           T           |             T             |              F（未指定・不在）               | 拒否（`E_INVALID_TARGET_COLUMN`） |
| `DT-04`  |           T           |           T           |             T             |                 F（自列指定）                | 拒否（`E_INVALID_TARGET_COLUMN`） |
| `DT-05`  |           T           |           F           |             -             |                      -                       | 拒否（`E_LAST_COLUMN_PROTECTED`） |
| `DT-06`  |           F           |           -           |             -             |                      -                       | 拒否（`E_COLUMN_NOT_FOUND`）   |

### テーブル B: ローカル EDN 読込・非破壊検疫判定 (`eiskubrix.main.storage/load-workspace`)

| ケースID | 条件1: 読込結果（存在 / `ENOENT` / I/O エラー） | 条件2: EDN 構文有効 | 条件3: `:schema-version == 1` & Malli 有効 | 期待される判定結果（元ファイル非改変） |
| :------- | :---------------------------------------------: | :-----------------: | :----------------------------------------: | :------------------------------------- |
| `DT-07`  |                    `ENOENT`                     |          -          |                     -                      | `ok: true, status: :seeded`            |
| `DT-08`  |                    読込成功                     |          T          |                     T                      | `ok: true, status: :loaded`            |
| `DT-09`  |                  OS I/O エラー                  |          -          |                     -                      | `ok: false, status: :io-error`         |
| `DT-10`  |                    読込成功                     |          F          |                     -                      | `ok: false, status: :corrupt`          |
| `DT-11`  |                    読込成功                     |          T          |                     F                      | `ok: false, status: :incompatible`     |

### テーブル C: タスクリスト絞り込み判定 (`eiskubrix.shared.db/matches-task-filter?`)

複合条件 `keyword-ok && column-ok && labels-ok && (show-done? || !col-is-done?)` の MC/DC 網羅：

| ケースID | 条件1: キーワード一致（大小無視・または空） | 条件2: 列フィルタ一致（または全列） | 条件3: 選択ラベル全包含（AND） | 条件4: `show-done?` | 条件5: `col.is-done` | 期待される判定結果 |
| :------- | :-----------------------------------------: | :---------------------------------: | :----------------------------: | :-----------------: | :------------------: | :----------------- |
| `DT-12`  |                      T                      |                  T                  |               T                |          T          |          T           | 表示対象（`true`） |
| `DT-13`  |                      T                      |                  T                  |               T                |          F          |          F           | 表示対象（`true`） |
| `DT-14`  |                      T                      |                  T                  |               T                |          F          |          T           | 除外（`false`）    |
| `DT-15`  |                      F                      |                  T                  |               T                |          F          |          F           | 除外（`false`）    |
| `DT-16`  |                      T                      |                  F                  |               T                |          F          |          F           | 除外（`false`）    |
| `DT-17`  |                      T                      |                  T                  |               F                |          F          |          F           | 除外（`false`）    |
| `DT-18`  |                      T                      |                  T                  |               T                |          T          |          F           | 表示対象（`true`） |
