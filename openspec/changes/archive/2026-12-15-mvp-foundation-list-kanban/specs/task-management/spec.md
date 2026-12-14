# Spec Delta: task-management

## Purpose

DataScript 上のタスク作成・編集・削除、将来の 2D/3D マトリックス用座標属性の保持、完了トグル、およびタスクリストビューにおける検索・絞り込み・ソートと空状態の振る舞いを定義する。

## ADDED Requirements

### Requirement: Task creation and editing with validation and default coordinates
The system SHALL allow creating and editing tasks with a trimmed title (1..200 chars), optional description (0..2000 chars), optional valid calendar due date (`YYYY-MM-DD`), valid column reference, and numeric coordinates (`urgency`, `importance`, `custom-metric` within `0..100`, defaulting to `50`), rejecting invalid inputs without modifying existing state.

#### Scenario: Create valid task with defaults and reject invalid inputs
- **WHEN** 有効なタイトルでタスクを作成する場合、および空タイトル・201 文字超過・不正日付（`2026-02-30`）・範囲外座標（`-1`/`101`）・不在列 ID で作成または編集を試みる場合
- **THEN** 有効作成時は既定列（最初の `is-done=false` 列、全列が `is-done=true` の場合は先頭列）の末尾へ座標 `50/50/50` で登録され、不正入力時はバリデーションエラーを返して既存データを変更しない

#### Scenario: Edit attributes and delete task cleanly
- **WHEN** 既存タスクの属性（タイトル・説明・期限・列・ラベル・座標）を更新する、または確認後にタスクを削除する
- **THEN** 変更は DataScript DB に即時反映されてリストとカンバン双方へ同期され、削除時は所属列の残存タスク順序が整合し、不在 ID 操作は安全に拒否される

### Requirement: Quick completion toggle in task list
The system SHALL provide a completion toggle in the task list that moves an incomplete task to the first `is-done=true` column and a completed task to the first `is-done=false` column, disabling the toggle when no opposite column exists.

#### Scenario: Toggle task completion or disable when no opposite column exists
- **WHEN** 完了列・未完了列が両方ある状態で完了トグルを切り替える、または全列が同一完了属性の状態で表示する
- **THEN** 反対属性の先頭列末尾へ移動して同期され、反対属性の列が存在しない場合はトグルが無効化されて案内が表示される

### Requirement: Task list filtering, sorting, and empty states
The system SHALL default to showing completed tasks (`show-done=true`), support case-insensitive keyword search, column/multi-label (AND) filters, deterministic sorting (created date, due date with unset last, urgency, importance, title), hidden-creation notice, filter-reset CTA, and zero-state onboarding.

#### Scenario: Filter and sort tasks with zero-match reset and hidden-creation notice
- **WHEN** 大小文字無視の検索語・列・複数ラベル（AND 結合）・完了非表示およびソート（作成日・期限・緊急度・重要度・タイトル）を組み合わせ、0 件一致やフィルタ条件外の新規作成が発生する
- **THEN** Datalog クエリで条件一致タスクのみが決定順（期限未設定は末尾、同値は `created-at`→`id` 昇順）に並び、0 件一致時は「フィルタをリセット」、条件外作成時は「フィルタを解除して表示」通知が提示される

#### Scenario: Initial empty task list onboarding
- **WHEN** タスクが 0 件の状態でタスクリストビューを開く
- **THEN** 空白画面ではなく、初回タスク作成 CTA ボタンを含む空状態画面が表示される
