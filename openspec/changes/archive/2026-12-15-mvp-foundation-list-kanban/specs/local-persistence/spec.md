# Spec Delta: local-persistence

## Purpose

DataScript のワークスペース状態をオフラインのローカル EDN スナップショットとして安全に読み書きし、破損や書き込み失敗時にもユーザーデータを破壊せず復旧できる最小限かつ確実な永続化契約を定義する。

## ADDED Requirements

### Requirement: Initial seed and valid restore via EDN snapshot
The system SHALL initialize DataScript with default seed data (`:schema-version 1`, columns `Todo`/`Doing`/`Done[is-done=true]`, empty tasks/labels, disabled `custom-axis`) ONLY when the data file is absent (`ENOENT`), and MUST restore all entities and references intact when valid.

#### Scenario: First launch without existing data file
- **WHEN** `eiskubrix-data.edn` が存在しない（`ENOENT`）状態でアプリを起動する
- **THEN** 既定の 3 列（`Todo`, `Doing`, `Done`）と空のタスク・ラベルで DataScript DB が初期化され、初回起動画面が表示される

#### Scenario: Atomic EDN save and restore across restart
- **WHEN** タスク・カンバン列・ラベルを作成または変更し、直列キュー経由で一意な一時ファイル書込→アトミック置換で保存した後に再起動する
- **THEN** 再起動後の DataScript DB に全エンティティ・列参照・ラベル参照・座標値が欠落なく復元され、一時ファイル残骸は残らない

### Requirement: Non-destructive corrupt or incompatible EDN recovery
The system SHALL detect malformed EDN, Malli schema violations, or unsupported `:schema-version` on load WITHOUT modifying the original file, and MUST present "Open Folder", "Reload", and "Backup and Reset" actions.

#### Scenario: Corrupt or incompatible EDN file recovery flow
- **WHEN** 破損した EDN または非互換 `:schema-version` のファイルが存在する状態で起動する
- **THEN** 元ファイルは移動・削除せず保持したまま原因・ファイルパスと「フォルダを開く」「再読込」「バックアップして初期状態で再開」を表示し、修復後の「再読込」で復元、または「バックアップして初期状態で再開」選択時のみ `.bak` 退避後に既定シードへ初期化する

### Requirement: Write and load I/O error surfacing with retry
The system MUST distinguish OS I/O errors from missing files on load and MUST surface save failures without discarding in-memory edits while offering manual retry and folder access.

#### Scenario: I/O error during save or load with manual retry recovery
- **WHEN** 読込時または保存時に OS I/O エラー（権限不足・容量不足等）が発生する
- **THEN** 読込時は初期シードへ誤遷移せずエラーと再読込導線を表示し、保存時はインメモリの編集内容を保持したままエラーバナー（「フォルダを開く」「再試行」）を表示し、原因解消後の「再試行」で最新状態が保存される
