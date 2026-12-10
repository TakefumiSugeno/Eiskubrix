# AGENTS

## プロジェクト概要

<!-- TODO: プロジェクトの目的・構成を記入する -->

## プロジェクト固有ルール

### 自動フォーマット

<!-- TODO: プロジェクトに合わせて編集する -->

| ファイル種別               | 対象                   | ツール   | コマンド                                      |
| -------------------------- | ---------------------- | -------- | --------------------------------------------- |
| Markdown / OpenSpec 成果物 | `**/*.md`              | Prettier | `npx prettier --write "**/*.md"`              |
| JSON / YAML                | `**/*.{json,yaml,yml}` | Prettier | `npx prettier --write "**/*.{json,yaml,yml}"` |
| ソースコード               | TODO                   | TODO     | TODO                                          |

### 実装ガイドライン

<!-- TODO: 言語・フレームワーク固有の規約、エラーハンドリング方式、コメント形式、環境変数の扱い等 -->

---

<!-- openspec-kit:begin (install.ps1 により管理。手動編集は再同期で上書きされます) -->

## OpenSpec 運用ルール（openspec-kit）

本プロジェクトは **OpenSpec** による仕様駆動開発 (SDD) × テスト駆動開発 (TDD) を採用しています。

- **Single Source of Truth**: 仕様の正本は `openspec/specs/`。OpenSpec 管理外に仕様書・タスクを二重作成しない。
- **フェーズゲート駆動**: **Explore → [Gate 0] → Propose (`sdd-propose`) → [Gate 1] → Apply (`sdd-apply` → DoD & Verify) → [Gate 2] → UAT → Archive (`sdd-archive` / [Gate 3])** の順に進める。
- **詳細手順**: 各フェーズの詳細は `.agents/skills/sdd-{propose,apply,archive}/SKILL.md`（または `.claude/skills/`・`.github/skills/`・`.opencode/skills/`・`.hermes/skills/` 配下の同スキル、および `references/sdd-reference.md`・`references/antigravity-orchestration.md`）を参照すること。

### 主要パス構成

| パス                               | 用途                                                                                         |
| ---------------------------------- | -------------------------------------------------------------------------------------------- |
| `openspec/config.yaml`             | OpenSpec 設定（規模レベル・6ロール定義・TDD/カバレッジ基準・運用ルール）                     |
| `openspec/specs/`                  | メイン仕様（恒久仕様の SSoT）                                                                |
| `openspec/changes/<name>/`         | 変更単位成果物（`proposal`, `specs`, `design`, `test_plan`, `tasks`, `reviews`, `handover`） |
| `openspec/agents/`                 | サブエージェント6ロール定義（`qa-tester`, `pg-implementer`, `user/se/pg/qa-reviewer`）       |
| `openspec/templates/`              | `test_plan.md`, `review_record.md`, `checklist_*.md`, `handover.md`, `pr_body.md`            |
| `openspec/scripts/verify-gate.ps1` | フェーズゲート機械検証（Bash 版: `verify-gate.sh`）                                          |
| `.agents/skills/sdd-*/SKILL.md`    | SDD 実行スキル（`sdd-propose`, `sdd-apply`, `sdd-archive`）                                  |
| `test/TestResults/`                 | テストエビデンス・カバレッジ出力先（Git 管理外）                                             |

### 適用規模レベル（L1 / L2 / L3）

変更開始時に `.openspec.yaml`（`level: L2` 等）と `proposal.md` へ明記する。

| レベル | 対象・規模                 | 必須成果物                                                                  | Propose / Apply 分業                                                                 |
| ------ | -------------------------- | --------------------------------------------------------------------------- | ------------------------------------------------------------------------------------ |
| **L1** | typo・設定・局所修正       | `proposal`, `tasks`（`skip_specs: true` 可）                                | Propose は `se-reviewer` のみ可 / Apply はメイン兼任可＋PG/QA・Verify                |
| **L2** | 機能追加・仕様変更・バグ   | `proposal`, `specs`, `design`, `test_plan`, `tasks`（UI時は `mockup.html`） | Propose: `user` + `se` / Apply: `qa-tester` → `pg-implementer` → PG/QA → `se` Verify |
| **L3** | アーキテクチャ・破壊的・DB | L2 全成果物 ＋ 移行計画・ロールバック手順                                   | L2 ＋ 設計変更時は `se-reviewer` 必須                                                |

### サブエージェント6ロール分業（TDD 3権分立・単一ライター原則）

| ロール             | `model_tier` / `thinking` / `write_tools` | 担当・ガードレール                                                         |
| ------------------ | ----------------------------------------- | -------------------------------------------------------------------------- |
| **qa-tester**      | `flash` / `high` / `true`                 | `specs/` と `test_plan.md` から先行 Red テスト実装（本実装編集禁止）       |
| **pg-implementer** | `flash` / `medium` / `true`               | Red テスト非改ざんで Green 実装＆Refactor（skip化・TODO残し・空catch禁止） |
| **user-reviewer**  | `pro` / `high` / `false`                  | ブラインド仕様比較・Zero-State/Error-State・UI検証（Read-only）            |
| **se-reviewer**    | `pro` / `high` / `false`                  | 故障シミュレーション・状態不整合・Apply 完了時 Verify（Read-only）         |
| **pg-reviewer**    | `pro` / `high` / `false`                  | 暗黙の仮定・例外握りつぶし告発・30%コード削減提案（Read-only）             |
| **qa-reviewer**    | `pro` / `high` / `true`                   | 破壊テスト実行（Adversarial QA）・トートロジーと甘いアサーション告発       |

- **単一ライター原則**: `reviews.md` と `tasks.md` への書き込みは親エージェント（司令塔）のみが行い、サブエージェントは `review_record.md` 形式テキストまたは作業サマリを親へ返却する。
- **差分再レビューと最大3サイクル**: Cycle 2+ は直前 `LGTM: false` ロール（および仕様変更波及ロール）のみ再実行する。3 サイクルで未解消ならユーザーへエスカレーションする。保留指摘は `[HOLD-01]` タグを付与し Archive 時に `handover.md` へ転記する。

### テスト網羅性基準（C0 / C1 / C2・結合・E2E）

- **単体**: **C0（命令）** 全体 80%+ / 差分 90%+、**C1（分岐）** 全体 80%+ / 差分 85%+、**C2（複合条件デシジョンテーブル）** 100%。境界値（`min-1`/`min`/`max`/`max+1`, 空/0件/1件, 日時）必須。外部 I/O 以外のモックとトートロジー禁止。
- **結合 / E2E**: 外部/DB 境界・Fault Injection（4xx/5xx/Timeout/切断/制約違反）・状態遷移（0-switch/1-switch）100%。`specs/` 全 Scenario 100%（Happy / Zero-State / Negative・Recovery）。`fix/*` は Root Cause 特定 → Red 再現テスト先行 → 最小修正。

### 機械的フェーズゲート（`verify-gate.ps1` / `verify-gate.sh`）

| ゲート     | 実行タイミング              | コマンド（`-Gate`）                             | 主な通過条件                                                                           |
| ---------- | --------------------------- | ----------------------------------------------- | -------------------------------------------------------------------------------------- |
| **Gate 0** | `openspec new change` 直前  | `verify-gate.ps1 -Gate pre-propose`             | 未コミット変更退避済み、最新 `develop` から切ったトピックブランチ上            |
| **Gate 1** | Propose 合意・commit 前     | `verify-gate.ps1 -Gate propose -ChangeName <n>` | 必須成果物完備、ロール別最新 `LGTM: true`、保留タグ `[HOLD-01]` 整合                   |
| **Gate 2** | Apply グループ `[x]` 更新前 | `verify-gate.ps1 -Gate apply -ChangeName <n>`   | フォーマット/解析エラー 0、全テスト Pass、C0/C1/C2 達成、skip 0、最新 `LGTM: true`     |
| **Gate 3** | `openspec archive` 実行前   | `verify-gate.ps1 -Gate archive -ChangeName <n>` | 全タスク `[x]`、`apply-verify` `LGTM: true`、`handover.md` UAT 承認・保留転記、鮮度 OK |

### Git 操作ルールと禁止事項

- **Gate 0**: 変更退避後、`git checkout develop && git pull origin develop && git fetch --prune` で最新化し、`feature/<name>`（または `fix/`・`refactor/`・`chore/`）を作成する。
- **Commit / PR**: Gate 1・Gate 2（グループ単位）・Gate 3（Archive 後）通過後に Conventional Commits で commit。Archive 後は `git push` と `gh pr create --base develop` を実行し、人間承認後に `gh pr merge --merge --delete-branch` で統合する。
- **禁止事項**: `develop` / `main` 直作業、ゲート未通過のフェーズ移行・Archive、既存テスト改ざん・skip 化、**ユーザー承認なしの PR マージ**、`test/TestResults/` や秘密情報の commit。

<!-- openspec-kit:end -->
