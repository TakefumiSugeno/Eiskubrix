# Proposal: mvp-foundation-list-kanban

- **規模レベル**: `L3`（アーキテクチャ新設・DataScript + EDN ローカル永続化基盤・複数 UI コンポーネント横断）
- **変更種別**: `feat`（機能追加）
- **対象ロードマップ**: Eiskubrix MVP Stage 1 / 3（基盤・タスクリスト・編集可能カンバン・ラベル管理）

## Why

Eiskubrix は、従来の 2D アイゼンハウアーマトリックスにユーザー設定可能な第 3 の指標を加えた「3D アイゼンハウアーマトリックス」を核とする Electron デスクトップ向けタスク管理アプリである。本変更では、後続の 2D / 3D マトリックスビュー（Stage 2・Stage 3）を破壊的変更なしで載せられる **DataScript（軽量不変 Datalog DB）＋ アトミック EDN 永続化** 基盤と、React 非依存のモダンなデスクトップ UI（タスクリスト・編集可能カンバン・色付きラベル）を、MVP に適した軽量・高イテレーションな構成で構築する。

## What Changes

- **Electron + ClojureScript + DataScript 基盤の構築**:
  - `Electron` + `ClojureScript` (`shadow-cljs`) + `Replicant`（React 非依存の純粋 hiccup UI）+ `DataScript`（ネイティブビルド不要の軽量不変 Datalog DB）+ `Malli`（スキーマ検証）+ `Tailwind CSS v4`（Linear × Raycast 風 Obsidian Spatial Minimal デザイン）でアプリ基盤を新設する。
  - Preload は Electron `sandbox: true` 完全互換の極小 CommonJS（`src/preload/index.cjs`）とし、テストは純粋ドメイン単体＋永続化コア結合＋コア E2E の薄め MVP 構成とする。
- **軽量 DB ＆ オフライン EDN 永続化 (`local-persistence`)**:
  - オンメモリは DataScript の正規化スキーマ（`:task/*`, `:column/*`, `:label/*`, `:settings/*`）で管理し、Electron Main プロセス経由で `userData/eiskubrix-data.edn` へ直列アトミック保存（一意 `.tmp` → `rename`）する。
  - 初回起動時（`ENOENT`）の既定 3 列シード、破損/非互換 EDN 検出時の非破壊回復導線（「フォルダを開く」「再読込」「バックアップして初期状態で再開」）、保存エラー時の手動再試行を提供する。
- **タスク管理とタスクリストビュー (`task-management`)**:
  - タスクの CRUD、完了トグル、検索・列/ラベル絞り込み・ソート（期限未設定は末尾）、および Stage 2/3 用の座標属性（`urgency` / `importance` / `custom-metric`: 各 `0..100`、既定 `50`）を実装する。
- **編集可能カンバンビュー (`kanban-board`)**:
  - D&D および方向ボタンによるタスクの列間移動・列内順序変更、ラベル/キーワード絞り込み、およびカンバン列の追加・改名・並び替え・削除（タスク移送＆最後 1 列保護）・完了列（`is-done`）設定を実装する。
- **タグ/ラベル管理 (`label-management`)**:
  - 名称＋カラー（`#RRGGBB`）を持つ色付きラベルの作成・編集・削除（DataScript トランザクションによる孤立参照の自動除去）、タスクへの複数付与・解除を実装する。

## Non-goals

- 2D / 3D アイゼンハウアーマトリックスビューおよび Three.js レンダリング（Stage 2・Stage 3 で実装）
- クラウド同期・マルチデバイス共有・認証・サブタスク・OS 通知
- Post-MVP の高度な運用硬化（ファイルログローテーション、二重起動排他ロック、終了時ネイティブ確認ダイアログ、5 秒ハング時の遅延ゾンビ I/O テスト等）は MVP スコープ外とし、必要時に後続変更で追加する

## Capabilities

### New Capabilities

- `local-persistence`: DataScript DB のオフライン EDN スナップショット読込・直列アトミック保存・初回シード・非破壊破損リカバリ・保存失敗リトライ
- `task-management`: タスク CRUD、座標属性保持、リスト完了トグル、検索・絞り込み・ソート、ゼロステート案内
- `kanban-board`: カンバン表示、D&D/ボタンによるタスク移動、絞り込み、列の追加・編集・並替・削除ガード
- `label-management`: 色付きラベルの CRUD、複数付与・解除、削除時の参照整合性維持とゼロステート案内

### Modified Capabilities

<!-- 既存仕様なし（グリーンフィールド） -->

## Acceptance Criteria

- **AC-1（初回起動とゼロステート）**:
  - **Given**: ローカル EDN ファイルが存在しない初回起動状態
  - **When**: Eiskubrix を起動する
  - **Then**: 既定 3 列（`Todo`, `Doing`, `Done[is-done=true]`）が DataScript DB へ初期化され、タスクリストに初回タスク作成 CTA が表示される
- **AC-2（タスク CRUD・ラベル・カンバン移動と永続化）**:
  - **Given**: アプリ起動済みの状態
  - **When**: ラベルを作成し、タスクを作成・ラベル付与し、カンバンで別列へ移動し、アプリを再起動する
  - **Then**: 再起動後も DataScript DB が EDN から完全復元され、タスク内容・所属列・順序・ラベル・座標既定値（`50/50/50`）が一致する
- **AC-3（カンバン列編集と安全ガード）**:
  - **Given**: 複数の列とタスクが存在するカンバンボード
  - **When**: 新規列の追加・改名・並替、およびタスク残存列の削除（移動先列指定）と最後の 1 列削除試行を行う
  - **Then**: 列編集とタスク移送が原子的に反映され、最後の 1 列は削除ガードにより保護される
- **AC-4（破損 EDN・保存失敗時の非破壊回復）**:
  - **Given**: `eiskubrix-data.edn` が破損している、または保存時に I/O エラーが発生した状態
  - **When**: アプリを起動または保存操作を実行する
  - **Then**: 起動時破損ファイルは未改変のまま「フォルダを開く」「再読込」「バックアップして初期状態で再開」が提示され、保存失敗時は画面上の編集を保持したまま「再試行」できる

## Impact

- **新規導入依存**: `electron`, `shadow-cljs`, `replicant`, `datascript`, `malli`, `tailwindcss`, `@tailwindcss/cli`, `playwright`, `c8`
- **新規作成ディレクトリ**: `src/shared/`, `src/main/`, `src/preload/`, `src/renderer/`, `test/unit/`, `test/integration/`, `test/e2e/`, `package.json`, `shadow-cljs.edn`
- **既存システムへの影響**: グリーンフィールドのため既存機能への影響なし

## Migration and Rollback (L3)

- **移行計画**: EDN スナップショットに `:schema-version 1` を付与し、将来のスキーマ拡張時は純粋な変換関数でバージョンアップできる構造とする。Stage 2/3 の座標属性と `:settings/custom-axis` を初期スキーマに含めることで後続の移行コストを最小化する。
- **ロールバック計画**: トピックブランチ上のグリーンフィールド構築のため `git revert` で完全に `develop` へ戻せる。ユーザーデータは非破壊読込＋明示操作時の `.bak` 退避により不可逆な上書きを防ぐ。
