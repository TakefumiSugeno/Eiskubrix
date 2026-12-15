# Spec Delta: label-management

## Purpose

色付きタグ/ラベルの CRUD、タスクへの複数付与・解除、および DataScript トランザクションによるラベル削除時の孤立参照除去とゼロステート案内を定義する。

## ADDED Requirements

### Requirement: Label creation and editing with validation
The system SHALL allow creating and editing labels with a trimmed unique name (1..30 chars, case-insensitive, excluding self on edit) and a valid 6-digit hex color code (`#RRGGBB`), updating all assigned task badges immediately.

#### Scenario: Create and edit valid labels and reject invalid inputs
- **WHEN** 有効な名称・`#RRGGBB` 色コードでラベルを作成または編集し、空文字・31 文字超・重複名・不正色コード（`blue`, `#123`）を入力する
- **THEN** 有効時は全ビューのバッジへ即時反映され、不正時はエラー拒否される

### Requirement: Task label assignment and unassignment
The system SHALL allow assigning multiple existing labels to a task without duplicates and unassigning labels cleanly, rejecting unknown label IDs.

#### Scenario: Assign multiple labels without duplicates and unassign
- **WHEN** タスクへ複数ラベルを付与（重複付与含む）・解除し、不在ラベル ID の付与を試みる
- **THEN** 重複なく保持・解除され、不在ラベル ID はエラー拒否される

### Requirement: Label deletion with referential integrity and zero-state
The system MUST retract a deleted label from all tasks and active UI filters atomically after confirmation, and SHALL display a clear onboarding empty state when zero labels exist.

#### Scenario: Delete assigned label cleanly and show zero-state when empty
- **WHEN** 複数タスクおよびアクティブフィルタで使用中のラベルを確認後に削除する、またはラベル 0 件状態でラベル管理を開く
- **THEN** 削除時は全タスク参照とアクティブフィルタから孤立なく除去され、0 件時は作成フォーム付きの空状態案内とサイドバー 0 件表示が整合する
