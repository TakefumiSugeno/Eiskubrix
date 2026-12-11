# Spec Delta: kanban-board

## Purpose

カンバンボード上でのタスクの列間移動・列内並替、ラベル・キーワードによる絞り込み、およびカンバン列の追加・編集・並替・安全ガード付き削除の振る舞いを定義する。

## ADDED Requirements

### Requirement: Kanban task movement and filtering
The system SHALL display Kanban columns ordered by `:column/order` with tasks ordered by `:task/position`, support keyword/label filtering without corrupting hidden tasks' relative ordering, and allow moving tasks across or within columns via drag-and-drop and directional controls.

#### Scenario: Move task across columns and reorder within a column
- **WHEN** ユーザーが D&D または移動ボタンでタスクを別列へ移動、または同列内で並び替える
- **THEN** タスクの列参照と関係列の全タスク `:task/position` が欠番なく `0..k-1` に再採番され、不在タスク/列指定は安全に拒否される

#### Scenario: Filter Kanban board while preserving hidden task positions
- **WHEN** ラベルまたはキーワードでカンバンを絞り込んだ状態で可視タスクを移動する
- **THEN** 一致タスクのみ表示され、非表示タスクの所属列と相対順を壊さずに移動対象のみが再配置される

#### Scenario: Empty Kanban column drop guidance
- **WHEN** タスクが 0 件の列が表示される
- **THEN** ドロップ可能領域と「+ 追加」導線が明示される

### Requirement: Kanban column creation, editing, and reordering
The system SHALL allow adding a column (trimmed unique name 1..50 chars, case-insensitive), renaming or toggling `:column/is-done` (excluding self from duplicate checks), and reordering columns with contiguous `0..n-1` order.

#### Scenario: Add, edit, reorder columns and reject invalid names
- **WHEN** 列の追加・改名・`is-done` 切替・順序並替を実行し、空文字・51 文字超・他列と重複する名称を入力する
- **THEN** 有効操作は連続 `order` とタスク所属を保ったまま即時反映され、不正名称はエラー拒否される

### Requirement: Kanban column deletion with safety guards
The system MUST prevent deleting the final remaining column and MUST migrate all tasks in a non-empty column to a user-selected remaining target column atomically upon deletion.

#### Scenario: Delete empty or non-empty column and protect last column
- **WHEN** 空列を削除する、タスク残存列を別列指定で削除する、移動先未指定/自列/不在列で削除を試みる、または残り 1 列の削除を試みる
- **THEN** 空列は即時削除、残存列は DataScript 同一トランザクションでタスク移送後に削除され、無効な移動先または残り 1 列の削除はエラー拒否される
