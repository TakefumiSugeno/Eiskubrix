# Design: mvp-foundation-list-kanban

## Context

Eiskubrix MVP Stage 1 として、React を採用せず **Electron + ClojureScript (`shadow-cljs`) + Replicant + DataScript + Malli + Tailwind CSS v4** により、オフライン完結のデスクトップタスク管理アプリ（Obsidian Spatial Minimal デザイン）を構築する。動機と MVP スコープの正本は [proposal.md](proposal.md)、振る舞い契約の正本は `specs/*/spec.md` を参照。

## Goals / Non-Goals

**Goals:**
- オンメモリ状態管理に **DataScript**（軽量不変 Datalog DB）を採用し、タスク・列・ラベルの正規化参照整合と Datalog クエリ（Stage 2/3 の 2D/3D 空間クエリにも直結）をネイティブビルドゼロで実現する。
- 永続化は Main プロセス経由の **アトミック EDN スナップショット**（`eiskubrix-data.edn`）とし、ClojureScript とのインピーダンスミスマッチを排除する。
- Preload は Electron `sandbox: true` 完全互換の極小 CommonJS（`src/preload/index.cjs`）とする。
- UI は **Replicant（純粋 hiccup）＋ Tailwind CSS v4** で Linear × Raycast 風の Obsidian Spatial Minimal デザインを実現し、テストは MVP に適した軽量・高速構成に保つ。

**Non-Goals:**
- Three.js レンダリングおよび 2D/3D マトリックス UI（Stage 2・3）。
- Post-MVP の運用硬化（ファイルログローテーション、二重起動ロック、ウィンドウ終了時ネイティブ確認ダイアログ、5 秒遅延ゾンビ I/O テスト等）。

## Architecture & Responsibility Separation

```text
  +-------------------------------------------------------------------+
  |                 Renderer Process (CLJS / Browser)                 |
  |  DataScript DB + UI atom --> Replicant views (Tailwind CSS v4)    |
  |        ^                           |  action vectors              |
  |        +--- action dispatcher (pure DataScript tx + IPC save)     |
  +------------------------------------+------------------------------+
                                       | window.eiskubrixApi
                                       | src/preload/index.cjs
                                       | (sandbox: true, contextIsolation: true)
                                       v
  +-------------------------------------------------------------------+
  |                  Shared Pure Domain (CLJS / Pure)                 |
  |  - shared.db     : DataScript schema, seed, Datalog queries       |
  |  - shared.schema : Malli snapshot schema & domain validation      |
  |  - shared.domain : Pure tx functions (Task / Column / Label)      |
  |  - shared.codec  : DataScript DB <-> EDN snapshot conversion      |
  +------------------------------------+------------------------------+
                                       | IPC (workspace:load/save/reset,
                                       |      app:open-data-folder)
                                       v
  +-------------------------------------------------------------------+
  |                  Main Process (CLJS / Node)                       |
  |  - main.storage : Serialized atomic EDN write (unique .tmp->rename)|
  |                   + non-destructive corrupt check + .bak reset    |
  |  - main.ipc     : Malli validation + structured Result response   |
  |  - main.core    : BrowserWindow lifecycle (Obsidian window frame) |
  +-------------------------------------------------------------------+
```

### Module Layout

| パス | 形式 | 責務 |
| :--- | :--- | :--- |
| `src/shared/eiskubrix/shared/db.cljs` | 純粋 CLJS | DataScript スキーマ定義、初期 DB 生成、Datalog クエリ（検索・フィルタ・ソート・カンバン列取得） |
| `src/shared/eiskubrix/shared/schema.cljs` | 純粋 CLJS | Malli スナップショット検証、DataScript 投入前の不変条件検証（ID 一意性・`column-id`/`label-ids` 参照整合・列別 `position 0..k-1`・`order 0..n-1`・有限座標 `js/Number.isFinite`）、入力バリデーション |
| `src/shared/eiskubrix/shared/domain.cljs` | 純粋 CLJS | `d/db-with` による純粋トランザクション（タスク/列/ラベル CRUD、完了トグル、カンバン移動、列削除移送、ラベル参照除去） |
| `src/shared/eiskubrix/shared/codec.cljs` | 純粋 CLJS | DataScript DB ↔ EDN スナップショットマップ（`:schema-version 1`）変換・`cljs.tools.reader.edn/read-string`（`{:readers {} :default nil}`）パース |
| `src/main/eiskubrix/main/storage.cljs` | `:node-script` | 直列合流書込キュー（エラー時 `try/finally` で一意 `.tmp` `unlink`＆ロック解放）、アトミック置換、非破壊 EDN 読込、明示 `.bak` 退避＋リセット、`stderr` 構造化エラー出力 |
| `src/main/eiskubrix/main/ipc.cljs` | `:node-script` | IPC ハンドラ登録、`cljs.tools.reader.edn/read-string`＋Malli/参照整合再検証、構造化 Result 返却（Malli 失敗要約付き）、`stderr` 構造化エラー出力、`shell.showItemInFolder` |
| `src/main/eiskubrix/main/core.cljs` | `:node-script` | Electron 起動（`sandbox: true, contextIsolation: true, nodeIntegration: false`） |
| `src/preload/index.cjs` | CommonJS（純 `electron`） | `contextBridge.exposeInMainWorld("eiskubrixApi", ...)` |
| `src/renderer/eiskubrix/renderer/` | `:browser` | DB/UI `atom`、アクションディスパッチャ、Replicant ビュー群（Obsidian Spatial Minimal） |
| `src/renderer/styles/app.css` | Tailwind CSS v4 CLI | `@import "tailwindcss";`＋3軸カラー変数（`#09090b` ベース、`#f43f5e`/`#22d3ee`/`#a78bfa`） |

## DataScript Schema & EDN Snapshot

### DataScript Schema (`shared.db/schema`)

```clojure
{:column/id         {:db/unique :db.unique/identity}
 :label/id          {:db/unique :db.unique/identity}
 :task/id           {:db/unique :db.unique/identity}
 :task/column       {:db/valueType :db.type/ref}
 :task/labels       {:db/valueType :db.type/ref
                     :db/cardinality :db.cardinality/many}
 :settings/key      {:db/unique :db.unique/identity}}
```

- **参照整合性の強み**:
  - ラベル削除は `[[:db.fn/retractEntity [:label/id label-id]]]` の単一 DataScript トランザクションで全タスクの `:task/labels` 参照を原子的に自動除去する。
  - 列削除時のタスク移送は、対象列の全タスク `:task/column` 付け替え＋`:task/position` 再採番＋`[:db.fn/retractEntity [:column/id col-id]]` を単一トランザクションで実行する。

### Persisted EDN Snapshot (`userData/eiskubrix-data.edn`)

```clojure
{:schema-version 1
 :columns [{:id "col-todo"  :name "Todo"  :order 0 :is-done false}
           {:id "col-doing" :name "Doing" :order 1 :is-done false}
           {:id "col-done"  :name "Done"  :order 2 :is-done true}]
 :labels  [{:id "lbl-1" :name "Frontend" :color "#38bdf8"}]
 :tasks   [{:id "tsk-1" :title "設計レビュー" :description ""
            :column-id "col-todo" :position 0 :due-date "2026-12-20"
            :label-ids ["lbl-1"]
            :urgency 50 :importance 50 :custom-metric 50
            :created-at "2026-12-11T00:00:00.000Z"
            :updated-at "2026-12-11T00:00:00.000Z"}]
 :settings {:custom-axis {:enabled false :name "" :min-label "Low" :max-label "High"}}}
```

### IPC Contract (`window.eiskubrixApi`)

| チャネル | 入力 | 戻り値（プレーン JS オブジェクト、EDN 文字列または変換済みデータ） |
| :--- | :--- | :--- |
| `workspace:load` | `{}` | `{ ok: true, status: "loaded" \| "seeded", edn, dataPath }` / `{ ok: false, status: "corrupt" \| "incompatible" \| "io-error", code, message, dataPath }` |
| `workspace:save` | `{ revision, edn }` | `{ ok: true, revision }` / `{ ok: false, revision, code: "E_VALIDATION_FAILED" \| "E_STORAGE_IO", message, validationErrors?, dataPath }` |
| `workspace:reset` | `{ reason }` | `{ ok: true, edn, backupPath, dataPath }` / `{ ok: false, code, message, dataPath }` |
| `app:open-data-folder` | `{}` | `{ ok: true }` / `{ ok: false, message }` |

※ EDN 文字列をそのまま IPC 経由で往復させることで、`contextBridge` でのキーワード/Set/CLJS 型変換ロスを構造的にゼロにできる。Main 側でも必ず **`cljs.tools.reader.edn/read-string`**（`{:readers {} :default nil}` でカスタムリーダー無効）＋ Malli および参照整合（ID 一意性・`column-id`/`label-ids` 存在・列別 `position`/`order` 連続性）を検証してから DataScript 投入／ファイル永続化を行う（孤立参照による DataScript lookup-ref 例外を構造的に防止する）。

### Diagnostics & Error Resilience (MVP)

- **書込失敗時のクリーンアップとデッドロック防止**: `main.storage` の書込処理は `try/finally` で確実に一意一時ファイル（`eiskubrix-data.<pid>.<rev>.tmp`）を失敗時 `unlink` し、進行中キューロックを解放して待機スロットまたは手動「再試行」を常に受け付けられるようにする。Renderer は `revision >= lastSavedRevision` で応答を照合し、古い失敗応答が新しい保存済み表示を上書きしないようにする。
- **最小限の構造化エラー出力（`stderr`）**: `main.storage` および `main.ipc` で `:corrupt` / `:incompatible` / `:io-error` / `E_VALIDATION_FAILED` が発生した際は、原因調査用の構造化 JSON 行（`ts`, `event`, `code`, `revision`, `dataPath`, `validationErrors`, `osErrorCode`, `osErrorMessage`）を `console.error`（`stderr`）へ出力する。

## Decisions

1. **データ管理に DataScript + アトミック EDN スナップショットを採用**
   - **理由**: Windows Electron でのネイティブビルド（`better-sqlite3`）リスクを避けつつ、正規化参照整合・原子的トランザクション・宣言的 Datalog クエリ（将来の 3D 多軸フィルタにも直結）を得られる。EDN 文字列は ClojureScript ネイティブ形式で可読バックアップも容易。
   - **代替案**: 素の JSON マップ（関連削除・多軸クエリの手動実装が増える）、SQLite WASM / native（CLJS との SQL 変換層または C++ ABI ビルド負荷が増える）。
2. **デザインシステムに Obsidian Spatial Minimal（Tailwind CSS v4）を採用**
   - **理由**: Linear × Raycast 風の `#09090b` ベース＋ヘアライン透過枠＋3 軸アクセント（Rose/Cyan/Violet）により、Stage 3 の 3D マトリックスへシームレスにつながるクールなデスクトップ体験を軽量 CSS で統一できる。動的クラス結合は禁止し静的クラスリテラル＋インライン `style`（ラベル色）で Tailwind v4 パージ漏れを防ぐ。
3. **非破壊破損読込と直列合流アトミック書込**
   - **理由**: 起動時破損・非互換時は元ファイルを触らず保持するため修復後の「再読込」が確実に動作し、明示リセット時のみ `.bak` 退避を行う。保存は直列合流キュー（進行中 1 本＋最新待機 1 本）＋一意 `.tmp` → `rename` で競合と中途半端な書込を防ぐ。
4. **薄め MVP テスト構成（`cljs.test` + `c8` + `Playwright`）**
   - **理由**: 純粋ドメイン層（DataScript トランザクション・クエリ・バリデーション）を高速な `cljs.test`（カスタム JUnit XML レポータにより `verify-gate.ps1` 互換 XML を `test/TestResults/` へ出力）で網羅し、ストレージ結合はコア 4 ケース、Electron E2E はコア 2 本に絞ることで、高い信頼性と MVP の開発スピードを両立する。`src/renderer/eiskubrix/renderer/core.cljs` はブラウザ DOM マウント結線のみの薄いエントリとして Node カバレッジから除外し、Playwright E2E で実機検証する。

## Risks / Trade-offs

- **[Risk] EDN パース時の任意タグ実行（セキュリティ）** → **Mitigation**: `cljs.reader/read-string` ではなく ClojureScript 1.11 同梱の純粋 EDN パーサ **`cljs.tools.reader.edn/read-string`**（`{:readers {} :default nil}` により `#js`・`#=`・未知タグを全面拒否）＋ Malli・参照整合厳密検証を使用する。
- **[Risk] `shadow-cljs` 出力 JS に対する `c8` ソースマップ計測** → **Mitigation**: Group 1 で `:optimizations :none`＋`:source-map true` 下の `c8` 計測と JUnit XML 生成を最初に検証し、計測対象を `src/shared`・`src/main`・`src/renderer`・`src/preload` に限定する。

## Migration Plan

- 初回起動（`ENOENT`）時は `:schema-version 1` の初期 EDN を自動シードする。将来のバージョン拡張時は `shared.codec/migrate-snapshot` で純粋変換し、未知の高バージョンは非破壊で `status: "incompatible"` を返す。
- ロールバックはトピックブランチの `git revert` で完全に巻き戻せる。
