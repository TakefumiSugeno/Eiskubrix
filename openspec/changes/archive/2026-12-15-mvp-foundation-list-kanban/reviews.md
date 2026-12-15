# レビュー記録: mvp-foundation-list-kanban / propose / cycle-1 (user)

- **日時**: 2026-12-11
- **フェーズ**: propose
- **タスク**: Propose レビュー Cycle 1（§1 仕様書ブラインド比較・§4 UIモック検証）
- **レビュアー**: user
- **使用プロトコル**: openspec/templates/checklist_propose.md (§1, §4)
- **対象成果物**: `openspec/changes/mvp-foundation-list-kanban/proposal.md`, `openspec/changes/mvp-foundation-list-kanban/specs/*/spec.md`, `openspec/changes/mvp-foundation-list-kanban/mockup.html`

---

## 1. 挑戦的設問への回答（担当セクションのみ）

### 設問1（§1-1）: 異常系・境界条件の先出し突合（ブラインド比較）

- **確認内容・回答**:
  `specs/` を開く前に `proposal.md` のみから 5 点（入力バリデーション・編集時拒否、フィルタ/完了非表示中の新規作成と画面間整合性、保存失敗・破損検疫後「再読込」矛盾と権限エラー・未来バージョン、ウィンドウ即時終了と二重起動、誤削除防止と `is-done` 完了導線・列内アクセシブル操作）を予測し `specs/` と突合した。結果、破損退避後の「再読込」矛盾、カンバンでのラベル絞り込み欠落、編集時バリデーション・削除確認・リスト完了トグル・終了時フラッシュ/二重起動・同一列内アクセシブル移動の仕様欠落を検出した。
- **確認根拠**:
  - `openspec/changes/mvp-foundation-list-kanban/proposal.md` L26, L50-69, L79-80
  - `openspec/changes/mvp-foundation-list-kanban/specs/local-persistence/spec.md` L20-55
  - `openspec/changes/mvp-foundation-list-kanban/specs/task-management/spec.md` L9-63
  - `openspec/changes/mvp-foundation-list-kanban/specs/kanban-board/spec.md` L9-67
  - `openspec/changes/mvp-foundation-list-kanban/specs/label-management/spec.md` L9-51

### 設問2（§1-2）: 都合の良い前提（暗黙の仮定）の告発

- **確認内容・回答**:
  (1) 破損退避後にユーザーが `.corrupt.bak` を自力修復できる／退避が常に成功するという前提、(2) 保存完了を待って閉じる・二重起動しないという前提、(3) フィルタ中にタスクを作っても消えたように見えて慌てない前提、(4) タスク・ラベル削除を押し間違えない前提が存在する。
- **確認根拠**:
  - `openspec/changes/mvp-foundation-list-kanban/specs/local-persistence/spec.md` L31-55
  - `openspec/changes/mvp-foundation-list-kanban/specs/task-management/spec.md` L12-14, L35-37, L43-56
  - `openspec/changes/mvp-foundation-list-kanban/specs/label-management/spec.md` L40-44

### 設問3（§4-1）: UIモック（`mockup.html`）の Zero-State（初期状態）の手抜き告発

- **確認内容・回答**:
  タスク作成/編集フォーム、列追加/編集モーダル、ラベル一覧/編集/削除 UI、カンバン全体 Zero-State が欠落している。また、ラベル Zero-State にエラー用 `.field-error` クラスが初期表示されサイドバーにダミー 3 ラベルが残存、リスト件数と表示件数の乖離、完了トグル欠落、`+ 列を追加 / 編集` ボタンの `col-delete` 誤配線、列内上下移動ボタン欠落がある。
- **確認根拠**:
  - `openspec/changes/mvp-foundation-list-kanban/mockup.html` L378-385, L400-413, L416-475, L495-562, L565-580

### 設問4（§4-2）: UIモック（`mockup.html`）の Error-State（エラー時）の回復導線

- **確認内容・回答**:
  破損画面で元ファイル退避済みのまま「再読込」を置いており「データフォルダを開く」導線・平易な説明がない。保存エラーバナーにも対象パスやフォルダを開く導線がなく、入力バリデーション・最後 1 列削除不可エラーのモックが欠落している。
- **確認根拠**:
  - `openspec/changes/mvp-foundation-list-kanban/mockup.html` L341-358, L391-397

---

## 2. Adversarial QA（破壊テスト実行結果）※Apply実装レビュー時のみ

対象外（Propose フェーズのため）

---

## 3. 指摘事項

### 指摘1: 破損データ検疫後の「再読込」導線の設計矛盾および読込・退避失敗時の回復導線欠落

- **内容**: 起動時に元ファイルを `.corrupt.<timestamp>.bak` へ移動してしまうと「再読込」時にファイル不在（初期シード）と誤判定される。また「データフォルダを開く」導線、平易な日本語説明、権限エラー（`EACCES`）で読込・退避失敗時の仕様が欠落している。
- **重要度**: Critical
- **対応方針**: 採用
- **理由**: 起動時破損・異常系においてデータ救出手段がなく実質データ喪失につながるため。起動時は元ファイルを移動せず保持し、「データフォルダを開く」「再読込」「バックアップして初期状態で再開」の 3 導線へ修正する。
- **対応コミット**: Cycle 2 修正反映予定

### 指摘2: フィルタ・完了非表示状態でのタスク作成 UX 破綻と、カンバン絞り込み仕様の `proposal.md` との不整合

- **内容**: `proposal.md` L26 のカンバンラベル絞り込みが `specs/kanban-board/spec.md`・`mockup.html` に欠落。完了列非表示の初期値が未定義で、フィルタ有効中や完了列非表示中に新規タスク作成した際の通知・表示復帰仕様が未定義。
- **重要度**: Major
- **対応方針**: 採用
- **理由**: `proposal.md` と `specs/` の不整合解消および「作成したのに消えた」誤認防止のため。
- **対応コミット**: Cycle 2 修正反映予定

### 指摘3: 未保存状態・保存処理中の終了・二重起動保護と保存エラーバナーの対処導線不足

- **内容**: 保存エラー中・保存処理中のウィンドウ終了時フラッシュ/確認ダイアログ、エラー中の編集継続キュー制御、二重起動排他制御が仕様に欠落。保存エラーバナーに保存先パス・フォルダを開く導線・平易な対処案内がない。
- **重要度**: Major
- **対応方針**: 採用
- **理由**: 即時終了や二重起動、永続 I/O 障害時の無言データ消失を防ぐため。
- **対応コミット**: Cycle 2 修正反映予定

### 指摘4: タスク編集バリデーション・誤削除防止・`is-done` 完了操作および同一列内アクセシブル移動の仕様欠落

- **内容**: 説明 2000 文字超過・不在列 ID 作成・既存タスク編集時の全バリデーション拒否、タスク/ラベル削除確認ダイアログ、タスクリストの完了トグルと `is-done` 列 0/複数/全列ルール、同一列内上下のアクセシブル移動仕様が欠落。
- **重要度**: Major
- **対応方針**: 採用
- **理由**: 基本操作の境界仕様とアクセシビリティ要件の曖昧さを排除するため。
- **対応コミット**: Cycle 2 修正反映予定

### 指摘5: UI モックの主要フォーム・エラー表示欠落、状態不整合、およびボタン配線ミス

- **内容**: タスク作成/編集フォーム、列追加/編集モーダル、ラベル管理一覧/編集/削除、各種エラー表示、カンバン Zero-State が欠落。`+ 列を追加 / 編集` の誤配線、ラベル 0 件時の `.field-error` 誤用・サイドバー不整合、列内上下移動ボタン欠落を修正要。
- **重要度**: Major
- **対応方針**: 採用
- **理由**: モック上で主要フォームと全エラー・空状態を事前検証可能にするため。
- **対応コミット**: Cycle 2 修正反映予定

### 指摘6: バージョン不一致の検疫表記、日付基準・ソート同値順、編集時自己重複判定などの細部仕様補強

- **内容**: 未来バージョンと破損の区別（`.incompatible.<ts>.bak`）、期限日付のローカルカレンダー基準とソートタイブレーク基準、改名なし編集時の自己重複除外、適用中ラベルフィルタチップの `×` 解除表示を補強する。
- **重要度**: Minor
- **対応方針**: 採用
- **理由**: エッジケースの曖昧さと UI 誤認を減らすため。
- **対応コミット**: Cycle 2 修正反映予定

---

## 4. 判定

- **LGTM**: false
- **条件付きLGTM**: なし
- **保留指摘（申し送り）**: なし
- **解消済み保留タグ**: なし
- **次のアクション**: 対応後再レビュー

---

# レビュー記録: mvp-foundation-list-kanban / propose / cycle-1 (se)

- **日時**: 2026-12-11
- **フェーズ**: propose
- **タスク**: Propose レビュー Cycle 1（§2 設計故障シミュレーション・§3 テスト計画死角・§5 タスク手戻り）
- **レビュアー**: se
- **使用プロトコル**: openspec/templates/checklist_propose.md (§2, §3, §5)
- **対象成果物**: `openspec/changes/mvp-foundation-list-kanban/{proposal.md,specs/*/spec.md,design.md,test_plan.md,tasks.md}`

---

## 1. 挑戦的設問への回答（担当セクションのみ）

### 設問1（§2-1）: 設計書（`design.md`）の外部依存ハング・切断時の連鎖崩壊検証

- **確認内容・回答**:
  (1) Node `fs` は非中断であり 5 秒タイムアウト後に物理ロックを解放するとゾンビ `rename` 競合・データ巻き戻りが発生する。また進行中 5 秒＋待機 5 秒＝最大 10 秒が Preload 6 秒 IPC タイムアウトを超過し、さらに `before-quit` 3 秒は 5 秒ハングより短く未保存消失が起きる。(2) 破損起動時に元ファイルを移動すると「再読込」でファイル不在（シード）へ誤遷移する。(3) Preload `:node-script` と Electron 既定 `sandbox: true` が衝突する恐れがある。
- **確認根拠**:
  - `openspec/changes/mvp-foundation-list-kanban/design.md` L30, L43-44, L59-60, L123-124, L136, L141, L148, L155

### 設問2（§2-2）: 設計書（`design.md`）の可観測性（調査可能性）の検証

- **確認内容・回答**:
  (1) `ENOSPC`/`EACCES` 時に `main.logger` も同ボリュームへ書き込んで共倒れしない非例外・`stderr` フォールバック契約が未定義、(2) Renderer 例外・Preload タイムアウトを Main ログへ集約するチャネルがない、(3) 合流された `supersededOpIds`・Malli 検証失敗詳細・ペイロード規模がログ項目に不足。
- **確認根拠**:
  - `openspec/changes/mvp-foundation-list-kanban/design.md` L42, L45, L57, L119-125, L139

### 設問3（§3-1）: テスト計画書（`test_plan.md`）の 100% パスしても抜けるバグ（最大の死角トップ2）

- **確認内容・回答**:
  (1) 読込時 I/O エラー（`io-error`・検疫失敗）、`before-quit` フラッシュ、`requestSingleInstanceLock()`、破損後「再読込」のテストが欠落。(2) `E2E-06` の実 HTML5 D&D 保証不足、IPC Malli 再検証のケース ID 欠落、`src/preload/` 計測漏れと `:browser` の計測方針未定義、テーブル A（削除対象列不在）・テーブル B 条件 4（`show-done? || !is-done` 分離）の C2 展開漏れ。
- **確認根拠**:
  - `openspec/changes/mvp-foundation-list-kanban/test_plan.md` L13-18, L32-40, L52, L77-104

### 設問4（§3-2）: テスト計画書（`test_plan.md`）のモックの嘘（偽の安心感）の検証

- **確認内容・回答**:
  (1) 単純な reject/中断タイマーの Fault Injection では実 `fs` の非中断性ゾンビ競合やロガー共倒れを再現できない。(2) `window.eiskubrixApi` を CLJS マップのままモックすると `contextBridge` の JS 変換バグや Tailwind v4 動的クラスパージを見逃す。
- **確認根拠**:
  - `openspec/changes/mvp-foundation-list-kanban/test_plan.md` L19-21, L39-40, L50-71

### 設問5（§5-1 & §5-2）: タスクリスト（`tasks.md`）の手戻りリスクと完了基準の検証可能性

- **確認内容・回答**:
  (1) `AGENTS.md` フォーマット/解析コマンド更新が `5.1` へ後回しになり Group 1〜4 の Gate 2 と依存関係が逆転している。(2) `3.1` が未定義の IPC Malli 再検証ケースを要求している。(3) `1.1`/`1.2` の Preload 実 IPC 疎通・JUnit XML 形式・`c8` 計測基準、`4.2` の `src/renderer/` C0/C1 達成と実 D&D 保証、`2.3`/`4.3` の L3 `se-reviewer` 関与が曖昧。
- **確認根拠**:
  - `openspec/changes/mvp-foundation-list-kanban/tasks.md` L5-7, L13, L17-19, L24-25, L29
  - `AGENTS.md` L16-21, L88

---

## 2. Adversarial QA（破壊テスト実行結果）※Apply実装レビュー時のみ

対象外（Propose フェーズのため）

---

## 3. 指摘事項

### 指摘1: タイムアウト不整合・ゾンビ I/O ロック解放によるデータ巻き戻りおよび終了時フラッシュ喪失リスク

- **内容**: 5 秒タイムアウト時のロック解放によるゾンビ `rename` 競合・`.tmp` 衝突、直列キュー最大 10 秒 vs Preload 6 秒のタイムアウト逆転、`before-quit` 3 秒打切り時の未保存データ喪失リスク。
- **重要度**: Critical
- **対応方針**: 採用
- **理由**: サイレントなデータ巻き戻り・消失を防ぐため。一意 `.tmp` 命名＋起動時孤立 `.tmp` 掃除、実 I/O 完了まで物理排他維持＋`revision` 単調増加ガード、Preload 保存タイムアウト 12 秒整合、`close` 時 5.5 秒フラッシュ＋未保存確認ダイアログへ設計改訂する。
- **対応コミット**: Cycle 2 修正反映予定

### 指摘2: 破損検疫（`.corrupt.<timestamp>.bak` 退避）後の「再読込」導線破綻と検疫 I/O 失敗の未設計

- **内容**: 読込時移動により「再読込」が `:seeded` と誤判定される矛盾、および検疫 `rename` 失敗・タイムスタンプ衝突時のフォールバック未設計。
- **重要度**: Major
- **対応方針**: 採用
- **理由**: 起動時検疫は元ファイルを移動せず保持し、`workspace:reset` 実行時のみ一意サフィックス（ミリ秒＋連番）で `.bak` 退避＋失敗時 `io-error` 返却とする設計へ改訂する。
- **対応コミット**: Cycle 2 修正反映予定

### 指摘3: Preload `:node-script` ターゲットと Electron 既定 `sandbox: true` の不整合

- **内容**: Preload に `:node-script` を採用すると既定 `sandbox: true` 下で起動失敗するリスク。
- **重要度**: Major
- **対応方針**: 採用
- **理由**: Preload を純粋 `electron`（`contextBridge`/`ipcRenderer` のみ）の極小 CommonJS モジュール `src/preload/index.cjs` とし、`sandbox: true, contextIsolation: true, nodeIntegration: false` を安全に維持する。
- **対応コミット**: Cycle 2 修正反映予定

### 指摘4: `ENOSPC`/`EACCES` 発生時のロガー共倒れリスクと Renderer/Preload/合流キューの診断情報欠損

- **内容**: ロガー書込失敗時の二次例外防止契約、Renderer/Preload エラー転送チャネル、`supersededOpIds`・Malli 失敗詳細・ペイロード規模のログ項目が不足。
- **重要度**: Major
- **対応方針**: 採用
- **理由**: 障害時のロガー共倒れを防ぎ MTTR 1 分以内での原因特定を可能にするため。
- **対応コミット**: Cycle 2 修正反映予定

### 指摘5: `test_plan.md` における読込 I/O 障害・終了/二重起動・再読込・IPC 再検証の検証漏れと C2 テーブル不備

- **内容**: 読込 I/O エラー・`before-quit`・単一インスタンスロック・破損後「再読込」・IPC Malli 再検証のケース欠落、`E2E-06` の実 D&D 分離不足、`src/preload/`・`src/renderer/` カバレッジ計測方針不足、テーブル A/B/C の C2 展開不足。
- **重要度**: Major
- **対応方針**: 採用
- **理由**: 本番すり抜け死角を完全に塞ぐため。
- **対応コミット**: Cycle 2 修正反映予定

### 指摘6: `test_plan.md` モック境界（I/O フック・`window.eiskubrixApi`）による偽の安心感リスク

- **内容**: 単純 reject/中断タイマーによるゾンビ I/O・ロガー共倒れ未検証、CLJS マップ直接モックによる `contextBridge` 変換漏れ、Tailwind v4 動的クラスパージ未検証。
- **重要度**: Major
- **対応方針**: 採用
- **理由**: 実 I/O 遅延完了シミュレーション・実 `contextBridge` 形式・ビルド済み CSS 検証を明記し偽の安心感を排除するため。
- **対応コミット**: Cycle 2 修正反映予定

### 指摘7: `tasks.md` の依存関係逆転・仕様未確定によるブロックリスクと完了基準の曖昧さ

- **内容**: `AGENTS.md` のフォーマット/解析コマンド更新の `5.1` 後回し、`3.1` の IPC 再検証ケース未定義、`1.1`/`1.2`/`4.2` の完了基準曖昧さ、L3 `se-reviewer` 関与の曖昧さ。
- **重要度**: Major
- **対応方針**: 採用
- **理由**: Group 1 からの Gate 2 通過と Apply 中の手戻りゼロを実現するため。
- **対応コミット**: Cycle 2 修正反映予定

### 指摘8: 永続化データ読み込み時の ID 一意性・`task.position` 連続性・非有限数値の不変条件明文化不足

- **内容**: `columns`/`labels`/`tasks` の ID 一意性、列別 `task.position` の `0..k-1` 連続性、`NaN`/`Infinity` 排除が `design.md` に未明記。
- **重要度**: Minor
- **対応方針**: 採用
- **理由**: 外部編集・破損 JSON 読み込み時の不整合混入を防ぐため。
- **対応コミット**: Cycle 2 修正反映予定

---

## 4. 判定

- **LGTM**: false
- **条件付きLGTM**: なし
- **保留指摘（申し送り）**: なし
- **解消済み保留タグ**: なし
- **次のアクション**: 対応後再レビュー

---

# レビュー記録: mvp-foundation-list-kanban / propose / cycle-2 (user)

- **日時**: 2026-12-11
- **フェーズ**: propose
- **タスク**: Propose 再レビュー Cycle 2（Cycle 1 指摘1〜6の差分検証）
- **レビュアー**: user
- **使用プロトコル**: openspec/templates/checklist_propose.md (§1, §4)
- **対象成果物**: `openspec/changes/mvp-foundation-list-kanban/proposal.md`, `openspec/changes/mvp-foundation-list-kanban/specs/*/spec.md`, `openspec/changes/mvp-foundation-list-kanban/mockup.html`

---

## 1. 挑戦的設問への回答（担当セクションのみ）

### 設問1（§1-1）: 異常系・境界条件の先出し突合（Cycle 1 未解消箇所の再検証）

- **確認内容・回答**:
  Cycle 1 指摘 1〜6 の全件（破損/非互換ファイルの非破壊保持＋「データフォルダを開く」「再読込」「バックアップして初期状態で再開」3導線と読込 `io-error` 分離、カンバン絞り込みと非表示相対順保持、`show-done=true` 既定とフィルタ中作成通知、終了時フラッシュ＆未保存確認ダイアログ＆単一インスタンスロック、編集時全バリデーション・削除確認・完了トグル・列内上下/列間左右移動、未来バージョン区別・ローカル暦日・タイブレーク・自己重複除外）が改訂済み `proposal.md` および `specs/*/spec.md` に反映済みであることを確認した。
- **確認根拠**:
  - `openspec/changes/mvp-foundation-list-kanban/proposal.md` L18, L26, L66-69, L79
  - `openspec/changes/mvp-foundation-list-kanban/specs/local-persistence/spec.md` L10-78
  - `openspec/changes/mvp-foundation-list-kanban/specs/task-management/spec.md` L10-82
  - `openspec/changes/mvp-foundation-list-kanban/specs/kanban-board/spec.md` L9-46
  - `openspec/changes/mvp-foundation-list-kanban/specs/label-management/spec.md` L10-51

### 設問2（§1-2）: 都合の良い前提（暗黙の仮定）の再検証

- **確認内容・回答**:
  Cycle 1 で指摘した 4 つの暗黙の仮定はすべて非破壊保持・終了保護・非表示作成通知・削除確認ダイアログの仕様化により解消された。
- **確認根拠**:
  - `openspec/changes/mvp-foundation-list-kanban/specs/local-persistence/spec.md` L31-78
  - `openspec/changes/mvp-foundation-list-kanban/specs/task-management/spec.md` L39-41, L69-71
  - `openspec/changes/mvp-foundation-list-kanban/specs/label-management/spec.md` L39-44

### 設問3（§4-1）: UIモック（`mockup.html`）の Zero-State および主要操作検証

- **確認内容・回答**:
  タスク作成/編集フォームと入力エラー（L387-446）、カンバン全体 0 件（L554-580）、`+ 列を追加` の正常配線・列編集/削除移送/最後 1 列ガード（L470, L583-628）、列内上下移動ボタン（L494-509）、リスト件数一致・完了トグル・フィルタ通知・`×` 解除チップ（L291-360）、ラベル 0 件の中立 `.field-hint` とサイドバー 0 件同期・一覧＆削除確認（L243-250, L644-667）を確認した。
- **確認根拠**:
  - `openspec/changes/mvp-foundation-list-kanban/mockup.html` L243-250, L291-446, L466-668, L676-730

### 設問4（§4-2）: UIモック（`mockup.html`）の Error-State 回復導線検証

- **確認内容・回答**:
  破損/非互換回復画面（L204-223）の元ファイル非破壊明記＋3導線、保存失敗バナー（L259-272）＋終了確認ダイアログプレビュー（L376-383）、入力・操作エラー表示（L396-415, L594-624）がすべて適切に整備されたことを確認した。
- **確認根拠**:
  - `openspec/changes/mvp-foundation-list-kanban/mockup.html` L204-223, L259-272, L376-383, L396-415, L594-624

---

## 2. Adversarial QA（破壊テスト実行結果）※Apply実装レビュー時のみ

対象外（Propose フェーズのため）

---

## 3. 指摘事項

なし（理由: Cycle 1 指摘 1〜6 の全件解消を改訂済み仕様書および UI モックで確認済み、新たな Critical / Major 指摘なし）

---

## 4. 判定

- **LGTM**: true
- **条件付きLGTM**: なし
- **保留指摘（申し送り）**: なし
- **解消済み保留タグ**: なし
- **次のアクション**: Gate 1 検証・Propose 合意へ

---

# レビュー記録: mvp-foundation-list-kanban / propose / cycle-2 (se)

- **日時**: 2026-12-11
- **フェーズ**: propose
- **タスク**: Propose 再レビュー Cycle 2（Cycle 1 指摘1〜8の差分検証）
- **レビュアー**: se
- **使用プロトコル**: openspec/templates/checklist_propose.md (§2, §3, §5)
- **対象成果物**: `openspec/changes/mvp-foundation-list-kanban/{proposal.md,specs/*/spec.md,design.md,test_plan.md,tasks.md}`

---

## 1. 挑戦的設問への回答（担当セクションのみ）

### 設問1（§2-1）: 設計書（`design.md`）の外部依存ハング・切断時の連鎖崩壊検証（Cycle 1 指摘1・2・3・8 解消確認）

- **確認内容・回答**:
  一意 `.tmp`（`<file>.<pid>.<opId>.tmp`）＋起動時掃除・物理単一実行＋`revision` 単調増加ガード・Preload `save: 12s`/他 `6s` タイムアウト整合・`close` 5.5s フラッシュ＆未保存確認ダイアログ・単一インスタンスロック・非破壊検疫＋`workspace:reset` 時の一意 `.bak` 退避と失敗時保護・純粋 `electron` CommonJS Preload（`sandbox: true` 維持）・ID/列別 `position`/有限数不変条件がすべて整合したことを確認した。
- **確認根拠**:
  - `openspec/changes/mvp-foundation-list-kanban/design.md` L10, L31-33, L65-66, L114, L119, L121, L139-144, L150-157, L161-168, L172-176, L190-191

### 設問2（§2-2）: 設計書（`design.md`）の可観測性（調査可能性）の検証（Cycle 1 指摘4 解消確認）

- **確認内容・回答**:
  `main.logger` の `try/catch`＋`process.stderr.write` 非例外フォールバック、`app:log-error` チャネル集約、`supersededOpIds`・`taskCount`・`payloadBytes`・`validationErrors` 出力が定義されたことを確認した。
- **確認根拠**:
  - `openspec/changes/mvp-foundation-list-kanban/design.md` L50, L62, L143, L180-183

### 設問3（§3-1 & §3-2）: テスト計画書（`test_plan.md`）の死角・モック偽安心感の解消確認（Cycle 1 指摘5・6 解消確認）

- **確認内容・回答**:
  `IT-07`〜`IT-14`・`E2E-06a`/`E2E-06b`・`E2E-10`〜`E2E-13`・`src/preload/` および `src/renderer/` の計測方針・C2 デシジョンテーブル A/B/C（`DT-01`〜`DT-19`）の完全展開、さらに 5.5s 遅延完了型フックによる実ファイルゾンビ I/O 検証・権限ロック時ロガー `stderr` フォールバック・プレーン JS モック・実 `contextBridge`/Tailwind CSS 算出スタイル検証が明記されたことを確認した。
- **確認根拠**:
  - `openspec/changes/mvp-foundation-list-kanban/test_plan.md` L13-24, L35-49, L65-67, L89-125

### 設問4（§5-1 & §5-2）: タスクリスト（`tasks.md`）の手戻りリスク・完了基準の解消確認（Cycle 1 指摘7 解消確認）

- **確認内容・回答**:
  Task 1.1 へのフォーマット/解析コマンド整備＆`AGENTS.md` 更新前倒し、Task 1.2 の実 Preload IPC 往復・`c8`・`verify-gate.ps1` 互換 JUnit XML 確認、`3.1`・`3.2`・`4.1`・`4.2` の明確な完了・カバレッジ基準、Group 1〜4 の L3 `se-reviewer` 関与が明文化されたことを確認した。
- **確認根拠**:
  - `openspec/changes/mvp-foundation-list-kanban/tasks.md` L5-7, L12-13, L17-19, L23-25, L29

---

## 2. Adversarial QA（破壊テスト実行結果）※Apply実装レビュー時のみ

対象外（Propose フェーズのため）

---

## 3. 指摘事項

なし（理由: Cycle 1 指摘 1〜8 の全件解消を確認済み、未解消の Critical / Major 指摘なし）

---

## 4. 判定

- **LGTM**: true
- **条件付きLGTM**: なし
- **保留指摘（申し送り）**: なし
- **解消済み保留タグ**: なし
- **次のアクション**: Gate 1 検証・Propose 合意へ

---

# レビュー記録: mvp-foundation-list-kanban / propose / cycle-3 (user: ユーザー要望改訂版)

- **日時**: 2026-12-11
- **フェーズ**: propose
- **タスク**: Propose 再レビュー Cycle 3（デザイン刷新・DataScript/EDN 変更・MVP スリム化後の §1・§4 検証）
- **レビュアー**: user
- **使用プロトコル**: openspec/templates/checklist_propose.md (§1, §4)
- **対象成果物**: `openspec/changes/mvp-foundation-list-kanban/proposal.md`, `openspec/changes/mvp-foundation-list-kanban/specs/*/spec.md`, `openspec/changes/mvp-foundation-list-kanban/mockup.html`

---

## 1. 挑戦的設問への回答（担当セクションのみ）

### 設問1（§1-1 & §1-2）: DataScript/EDN 移行・MVP スリム化後の整合検証

- **確認内容・回答**:
  DataScript/EDN 統一と `Non-goals` の移管は適切だが、`specs/task-management/spec.md` L13-14 の「既定列」定義欠落、および `proposal.md` L20 の「タイトル」ソートが `specs/task-management/spec.md` L31・`mockup.html` L503-505 から欠落している点、検索の大小文字無視・複数ラベル AND 結合の明記不足を検出した。
- **確認根拠**:
  - `openspec/changes/mvp-foundation-list-kanban/proposal.md` L20, L30
  - `openspec/changes/mvp-foundation-list-kanban/specs/task-management/spec.md` L13-14, L31

### 設問2（§4-1 & §4-2）: 刷新後 UI モック（`mockup.html`）の導線・データ整合・Error-State 検証

- **確認内容・回答**:
  Obsidian Spatial Minimal デザイン刷新自体は高品質だが、(1) `#labels-list`（L759-777）に 2 件目以降のラベル作成導線欠落、(2) タスク削除確認 UI・カンバン列操作不揃い・カード編集導線欠落、(3) `#view-list` / `#view-kanban` のフィルタ状態と表示タスクの自己矛盾、(4) `#view-corrupt` L387 の英語例外表記先祖返りと読込 I/O エラー分離未提示、(5) セグメント切替配置・フォーム上限ヒント・フィルタ 0 件ツールバーの細部統一不足を検出した。
- **確認根拠**:
  - `openspec/changes/mvp-foundation-list-kanban/mockup.html` L375-395, L480-558, L576, L598-600, L615-696, L747-777

---

## 2. Adversarial QA（破壊テスト実行結果）※Apply実装レビュー時のみ

対象外（Propose フェーズのため）

---

## 3. 指摘事項

### 指摘1: `task-management` 仕様の「既定列」定義欠落と、`proposal.md` とのソート項目不整合

- **内容**: 既定列決定ルール（最初の `is-done=false` 列、全列完了列時は先頭列）の明記、`proposal.md` 記載の「タイトル」ソートと大文字小文字無視検索・複数ラベル AND 絞込の追記が必要。
- **重要度**: Major
- **対応方針**: 採用
- **理由**: 仕様の曖昧さと `proposal.md` との不整合を解消するため。
- **対応コミット**: 再改訂で即時反映

### 指摘2: `mockup.html` の登録済みラベル一覧における追加導線欠落、タスク削除確認・カンバン操作の不整合

- **内容**: 登録済みラベル画面への新規作成フォーム追加、タスク削除確認表示、カンバン全列の編集/削除ボタン統一とカード編集/削除導線の追加が必要。
- **重要度**: Major
- **対応方針**: 採用
- **理由**: ラベル追加が 1 件目で詰む導線欠落とコア操作欠落を解消するため。
- **対応コミット**: 再改訂で即時反映

### 指摘3: `mockup.html` のフィルタ・表示件数・非表示通知の自己矛盾と、破損回復画面の英語エラー先祖返り

- **内容**: `#view-list`・`#view-kanban` のフィルタと表示件数の矛盾解消、`#view-corrupt` の平易な日本語原因説明化および読込 I/O エラー時のリセット非表示切替を追加する。
- **重要度**: Major
- **対応方針**: 採用
- **理由**: 初心者ユーザーの混乱防止と回復導線の明確化のため。
- **対応コミット**: 再改訂で即時反映

### 指摘4: `mockup.html` のビュー切替配置・フォーム上限ヒント・フィルタ0件ツールバーの軽微な統一不足

- **内容**: カンバンヘッダへのセグメント切替配置、説明 2000 文字上限と座標 `min="0" max="100"` 明記、フィルタ 0 件ツールバーの列・完了フィルタ統一。
- **重要度**: Minor
- **対応方針**: 採用
- **理由**: 画面間の一貫性を高めるため。
- **対応コミット**: 再改訂で即時反映

---

## 4. 判定

- **LGTM**: false
- **条件付きLGTM**: なし
- **保留指摘（申し送り）**: なし
- **解消済み保留タグ**: なし
- **次のアクション**: 対応後再レビュー

---

# レビュー記録: mvp-foundation-list-kanban / propose / cycle-3 (se: ユーザー要望改訂版)

- **日時**: 2026-12-11
- **フェーズ**: propose
- **タスク**: Propose 再レビュー Cycle 3（DataScript/EDN 設計刷新・MVP スリム化後の §2・§3・§5 検証）
- **レビュアー**: se
- **使用プロトコル**: openspec/templates/checklist_propose.md (§2, §3, §5)
- **対象成果物**: `openspec/changes/mvp-foundation-list-kanban/{proposal.md,specs/*/spec.md,design.md,test_plan.md,tasks.md}`

---

## 1. 挑戦的設問への回答（担当セクションのみ）

### 設問1（§2-1 & §2-2）: DataScript/EDN 設計の故障シミュレーションと可観測性検証

- **確認内容・回答**:
  (1) `design.md` 内で `cljs.reader/read-string` と Clojure JVM 専用の `clojure.edn/read-string`（CLJS 不在）が矛盾している。(2) 書込エラー時の `try/finally` による一意 `.tmp` 削除＆キューロック解放、および DataScript 投入前の ID 一意性・参照整合性・`position`/`order` 検証契約が不足。(3) ファイルログ除外に伴い、Main プロセスの `stderr` 構造化エラー出力契約まで消失している。
- **確認根拠**:
  - `openspec/changes/mvp-foundation-list-kanban/design.md` L17, L44-47, L56-59, L70-77, L103-110, L120, L126

### 設問2（§3-1, §3-2, §5-1, §5-2）: テスト計画・タスクリスト整合性検証

- **確認内容・回答**:
  (1) `test_plan.md` の `matches-task-filter?` C2 デシジョンテーブル欠落、`E2E-01` 実 HTML5 D&D の明記不足、`clojure.edn/read-string` 記載残存、`renderer/core.cljs` のブラウザ DOM 配線カバレッジ切り分け曖昧さ。(2) `IT-04` にエラー後 `.tmp` 削除＆キュー解放検証の明記が必要。(3) `tasks.md` `2.3`/`4.3` の L3 設計変更時 `se-reviewer` 注記と JUnit XML 出力方式の記載補完が必要。
- **確認根拠**:
  - `openspec/changes/mvp-foundation-list-kanban/test_plan.md` L13-25, L37-45, L58-77
  - `openspec/changes/mvp-foundation-list-kanban/tasks.md` L6, L11-13, L17-18, L24-25

---

## 2. Adversarial QA（破壊テスト実行結果）※Apply実装レビュー時のみ

対象外（Propose フェーズのため）

---

## 3. 指摘事項

### 指摘1: EDN リーダー名前空間の設計矛盾と `clojure.edn/read-string`（CLJS 不在）によるビルド不能リスク

- **内容**: `design.md`・`test_plan.md` 内の `cljs.reader/read-string` / `clojure.edn/read-string` 混在を ClojureScript 標準の **`cljs.edn/read-string`** へ統一する。
- **重要度**: Major
- **対応方針**: 採用
- **理由**: `clojure.edn` は CLJS に存在せずコンパイル失敗するため。
- **対応コミット**: 再改訂で即時反映

### 指摘2: 書込エラー時の `.tmp` 掃除／直列キュー解放契約および DataScript 投入前参照整合チェックの欠落

- **内容**: I/O 失敗時 `try/finally` での一意 `.tmp` `unlink`・キューロック解放・`revision` 照合、および DataScript 投入前の ID 一意性・参照整合性・列別 `position`/`order` 検証を `design.md` と `test_plan.md` `IT-04` へ明記する。
- **重要度**: Major
- **対応方針**: 採用
- **理由**: エラー後デッドロックおよび DataScript lookup-ref 例外クラッシュを防ぐため。
- **対応コミット**: 再改訂で即時反映

### 指摘3: MVP における Main エラー診断ログ（`stderr` 構造化出力）の欠落

- **内容**: Main プロセス（`main.storage`/`main.ipc`）で異常系発生時に構造化情報（`event`, `code`, `revision`, `dataPath`, Malli 失敗要約, OS `err.code`）を `stderr` へ出力する最小契約を `design.md` へ明記する。
- **重要度**: Major
- **対応方針**: 採用
- **理由**: ファイルログなしの MVP でも障害原因を即座に特定できるようにするため。
- **対応コミット**: 再改訂で即時反映

### 指摘4: `test_plan.md` のフィルタ C2 表欠落・`E2E-01` 実 D&D 曖昧さ・`renderer/core.cljs` カバレッジ計測境界と `tasks.md` の整合補完

- **内容**: `matches-task-filter?` C2 テーブル追加、`E2E-01` 実 HTML5 D&D 明記、`renderer/core.cljs` DOM マウント配線の Node カバレッジ除外方針、JUnit XML レポータ方針、および `tasks.md` `2.3`/`4.3` の L3 注記を追記する。
- **重要度**: Major
- **対応方針**: 採用
- **理由**: C2 網羅と Group 4 Gate 2 通過基準の曖昧さをなくすため。
- **対応コミット**: 再改訂で即時反映

### 指摘5: [HOLD-01] Post-MVP 運用硬化項目の将来対応申し送り

- **内容**: ユーザー確定方針により `Non-goals` へ移管した運用硬化項目（`userData/logs/` ファイルログローテーション、二重起動排他ロック、ウィンドウ終了時確認ダイアログ、5.5 秒遅延完了ゾンビ I/O テスト）は後続リリースへ申し送る。
- **重要度**: Suggestion
- **対応方針**: 保留
- **理由**: MVP の軽量・高速イテレーションを優先するユーザー合意に基づきスコープ外としたため、`handover.md` へ転記して次段へ引き継ぐ。
- **対応コミット**: Post-MVP 申し送り（`handover.md` 転記予定）

---

## 4. 判定

- **LGTM**: false
- **条件付きLGTM**: なし
- **保留指摘（申し送り）**: [HOLD-01] Post-MVP 運用硬化項目（ログローテーション・二重起動ロック・終了確認ダイアログ・5.5s 遅延ゾンビ I/O 検証）
- **解消済み保留タグ**: なし
- **次のアクション**: 対応後再レビュー

---

# レビュー記録: mvp-foundation-list-kanban / propose / cycle-4 (user: 改訂版最終確認)

- **日時**: 2026-12-11
- **フェーズ**: propose
- **タスク**: Propose 再レビュー Cycle 4（Cycle 3 指摘の修正差分検証）
- **レビュアー**: user
- **使用プロトコル**: openspec/templates/checklist_propose.md (§1, §4)
- **対象成果物**: `openspec/changes/mvp-foundation-list-kanban/specs/task-management/spec.md`, `openspec/changes/mvp-foundation-list-kanban/mockup.html`

---

## 1. 挑戦的設問への回答（担当セクションのみ）

### 設問1（§1-1 & §1-2）: 仕様書（`task-management/spec.md`）修正差分検証

- **確認内容・回答**:
  既定列決定ルール（最初の `is-done=false` 列、全列完了列時は先頭列）、ソート項目への「タイトル」追加、大小文字無視検索・複数ラベル AND 結合・タイブレーク、および読込 I/O エラー時のリセット非表示分離がすべて解消されたことを確認した。
- **確認根拠**:
  - `openspec/changes/mvp-foundation-list-kanban/specs/task-management/spec.md` L13-14, L28, L31-32
  - `openspec/changes/mvp-foundation-list-kanban/mockup.html` L377-418, L529

### 設問2（§4-1 & §4-2）: UIモック（`mockup.html`）修正差分検証

- **確認内容・回答**:
  登録済みラベル画面の新規作成フォーム（L819-826）、タスク削除確認ダイアログ（L537-546）、カンバン全列の編集/削除統一＋カード編集導線（L694-749）、リストのフィルタ整合（`1 / 3` ⇔ `3 / 3` 切替, L864-872）とカンバン初期状態の矛盾解消、`#view-corrupt` の平易な日本語原因説明＆読込 I/O エラー切替（L375-419）、および細部統一改善（L612-658, L673-678）を確認した。
- **確認根拠**:
  - `openspec/changes/mvp-foundation-list-kanban/mockup.html` L375-419, L505-749, L819-826, L864-880

---

## 2. Adversarial QA（破壊テスト実行結果）※Apply実装レビュー時のみ

対象外（Propose フェーズのため）

---

## 3. 指摘事項

なし（理由: Cycle 3 指摘 1〜4 の全件解消を確認済み）

---

## 4. 判定

- **LGTM**: true
- **条件付きLGTM**: なし
- **保留指摘（申し送り）**: なし
- **解消済み保留タグ**: なし
- **次のアクション**: Gate 1 検証・Propose 合意へ

---

# レビュー記録: mvp-foundation-list-kanban / propose / cycle-4 (se: 改訂版最終確認)

- **日時**: 2026-12-11
- **フェーズ**: propose
- **タスク**: Propose 再レビュー Cycle 4（Cycle 3 指摘の修正差分検証）
- **レビュアー**: se
- **使用プロトコル**: openspec/templates/checklist_propose.md (§2, §3, §5)
- **対象成果物**: `openspec/changes/mvp-foundation-list-kanban/{design.md,test_plan.md,tasks.md}`

---

## 1. 挑戦的設問への回答（担当セクションのみ）

### 設問1（§2-1 & §2-2）: 設計書（`design.md`）修正差分検証

- **確認内容・回答**:
  `cljs.edn/read-string` 統一、`main.storage` の `try/finally` 一意 `.tmp` `unlink`・キューロック解放・`revision` 照合、`shared.schema` の DataScript 投入前不変条件検証、`stderr` 構造化エラー診断出力、JUnit XML レポータおよび `renderer/core.cljs` 分離方針がすべて整合したことを確認した。
- **確認根拠**:
  - `openspec/changes/mvp-foundation-list-kanban/design.md` L56, L58-60, L110, L114-115, L127, L131

### 設問2（§3-1, §3-2, §5-1, §5-2）: `test_plan.md` / `tasks.md` 修正差分検証

- **確認内容・回答**:
  `cljs.edn/read-string` 修正、`IT-04` の `.tmp` 掃除・ロック解放・再試行、`E2E-01` の実 HTML5 D&D＋方向ボタン双方検証、テーブル C（`matches-task-filter?`, `DT-12`〜`DT-18`）、`renderer/core.cljs` カバレッジ除外と `renderer/{state,actions,views/*}.cljs` 計測基準、および `tasks.md` `2.3`/`4.3` L3 注記がすべて反映・整合したことを確認した。
- **確認根拠**:
  - `openspec/changes/mvp-foundation-list-kanban/test_plan.md` L15, L22, L24-25, L39, L43, L45, L79-91
  - `openspec/changes/mvp-foundation-list-kanban/tasks.md` L6, L11-13, L17, L23-25

---

## 2. Adversarial QA（破壊テスト実行結果）※Apply実装レビュー時のみ

対象外（Propose フェーズのため）

---

## 3. 指摘事項

なし（理由: Cycle 3 指摘 1〜4 の全件解消を確認済み。なお Cycle 3 の Suggestion `[HOLD-01]` は Post-MVP 申し送りとして継続保持）

---

## 4. 判定

- **LGTM**: true
- **条件付きLGTM**: なし
- **保留指摘（申し送り）**: [HOLD-01] Post-MVP 運用硬化項目（ファイルログローテーション・二重起動排他ロック・ウィンドウ終了時確認ダイアログ・5.5s 遅延ゾンビ I/O テスト）
- **解消済み保留タグ**: なし
- **次のアクション**: Gate 1 検証・Propose 合意へ

---

# レビュー記録: mvp-foundation-list-kanban / apply / group-1 / cycle-1 (pg)

- **日時**: 2026-12-11
- **フェーズ**: apply
- **タスク**: Group 1 (Electron + CLJS + DataScript 基盤)
- **レビュアー**: pg
- **使用プロトコル**: openspec/templates/checklist_apply_impl.md (§2, §3)
- **対象成果物**: `package.json`, `shadow-cljs.edn`, `playwright.config.mjs`, `.gitignore`, `.prettierignore`, `AGENTS.md`, `scripts/*`, `src/preload/index.cjs`, `src/main/eiskubrix/main/core.cljs`, `src/renderer/eiskubrix/renderer/core.cljs`, `src/renderer/index.html`, `src/renderer/styles/app.css`, `src/shared/eiskubrix/shared/smoke.cljs`

---

## 1. 挑戦的設問への回答（担当セクションのみ）

### 設問1（§2-1 & §2-2）: 暗黙の前提・例外握りつぶしの告発

- **確認内容・回答**:
  (1) `scripts/lint.mjs` L37 が `compile renderer` を実行し `build` の `release renderer` バンドルを dev ビルドで上書き破壊する。(2) `src/renderer/styles/app.css` L15-17 の `body` 生 CSS が `bg-obsidian` と重複し Tailwind v4 適用検証を形骸化している。(3) `main/core.cljs` の `.loadFile`/`.whenReady` に `.catch` ログがなく、`renderer/core.cljs` の `el`/`api`/`res`/`err` ガードが不足している。(4) `src/preload/index.cjs` L15 が Electron 下での `contextBridge` 不在をサイレントスキップする。(5) `AGENTS.md` と `.prettierignore`/`lint.mjs` の対象記述にズレがある。
- **確認根拠**: `scripts/lint.mjs` L22-52, `src/renderer/styles/app.css` L15-17, `src/main/eiskubrix/main/core.cljs` L12-27, `src/renderer/eiskubrix/renderer/core.cljs` L10-18, `src/preload/index.cjs` L15-17, `AGENTS.md` L17-19

### 設問2（§3-1 & §3-2）: 30%コード削減・過剰抽象化の告発

- **確認内容・回答**:
  `scripts/exec-all-tests.cjs`（8行）を `scripts/run-tests.mjs` の `--exec` モードへ統合し 2 ファイル→1 ファイル・約 40% 削減可能。`scripts/lint.mjs` の再帰 `walk` ヘルパーは `fs.readdirSync(..., {recursive: true})` で置換でき、`smoke.cljs` の `clamp-score` も `(-> v (max 0) (min 100))` で簡素化できる。
- **確認根拠**: `scripts/run-tests.mjs` L1-37, `scripts/exec-all-tests.cjs` L1-8, `scripts/lint.mjs` L5-31, `src/shared/eiskubrix/shared/smoke.cljs` L3-11

---

## 2. Adversarial QA（破壊テスト実行結果）※Apply実装レビュー時のみ

対象外（QA Reviewer 担当）

---

## 3. 指摘事項

### 指摘1: `scripts/lint.mjs` による `dist/renderer/js` dev 上書き破壊・`spawnSync.error` 未出力・`playwright.config.mjs` 漏れ

- **内容**: `lint.mjs` が `release renderer` を dev `compile` で上書きし、`playwright.config.mjs` と `spawnSync.error` を検査していない。
- **重要度**: Major
- **対応方針**: 採用
- **理由**: `build -> lint -> test:e2e` の標準手順で本番相当バンドルが破損するのを防ぐため。
- **対応コミット**: Group 1 Cycle 2 修正で対応

### 指摘2: `src/renderer/styles/app.css` の `body` 生 CSS 重複による Tailwind 検証形骸化

- **内容**: `body` の `background-color`/`color` 直書きを削除し Tailwind の `bg-obsidian text-zinc-50` のみで適用されるようにする。
- **重要度**: Major
- **対応方針**: 採用
- **理由**: Tailwind CSS v4 の `@theme`/`@source` 生成が実際に機能していることを E2E で確実に検証するため。
- **対応コミット**: Group 1 Cycle 2 修正で対応

### 指摘3: `main/core.cljs` および `renderer/core.cljs` の非同期エラー未捕捉・ガード不足

- **内容**: Main 側に `.catch`＋構造化 `console.error` ログを追加し、Renderer 側で `el`/`api`/`res`/`err` を安全にガードする。
- **重要度**: Major
- **対応方針**: 採用
- **理由**: 起動失敗・IPC 異常時の未処理 Promise 拒否や二次例外クラッシュを防ぐため。
- **対応コミット**: Group 1 Cycle 2 修正で対応

### 指摘4: `src/preload/index.cjs` の `contextBridge` 不在時サイレントスキップ

- **内容**: Electron 実行下（`process.versions.electron`）で `contextBridge` / `ipcRenderer` が不在なら明示的にエラーログ出力・送出する。
- **重要度**: Major
- **対応方針**: 採用
- **理由**: セキュリティ設定ミスによる無言の IPC 公開失敗を防ぐため。
- **対応コミット**: Group 1 Cycle 2 修正で対応

### 指摘5: テストランナー統合（コード削減）および `AGENTS.md` 対象記述整合

- **内容**: `exec-all-tests.cjs` を `run-tests.mjs --exec` へ統合し動的テスト探索化、また `AGENTS.md` のフォーマット/リント対象範囲を実態と一致させる。
- **重要度**: Minor
- **対応方針**: 採用
- **理由**: 冗長ファイルの削減とドキュメント整合性維持のため。
- **対応コミット**: Group 1 Cycle 2 修正で対応

---

## 4. 判定

- **LGTM**: false
- **条件付きLGTM**: なし
- **保留指摘（申し送り）**: なし
- **解消済み保留タグ**: なし
- **次のアクション**: 対応後再レビュー

---

# レビュー記録: mvp-foundation-list-kanban / apply / group-1 / cycle-1 (se)

- **日時**: 2026-12-11
- **フェーズ**: apply
- **タスク**: Group 1 (L3 基盤設計整合確認)
- **レビュアー**: se
- **使用プロトコル**: openspec/templates/checklist_apply_impl.md (L3 設計整合)
- **対象成果物**: `design.md`, `package.json`, `shadow-cljs.edn`, `src/preload/index.cjs`, `src/main/eiskubrix/main/core.cljs`, `src/renderer/index.html`, `scripts/*`, `test/runner/eiskubrix/test_runner.cljs`

---

## 1. 挑戦的設問への回答（担当セクションのみ）

### 設問1: セキュリティ境界・ビルド構成・カバレッジ/JUnit XML 整合確認

- **確認内容・回答**:
  `sandbox: true`・`.m2/repository` 隔離・`c8` ソースマップ解決は設計と整合している。一方で (1) `lint.mjs` による `dist/renderer/js` dev 上書き、(2) `preload.test.cjs` の JUnit XML 未出力と失敗時ショートサーキット、(3) `core.cljs` の `will-navigate`/`setWindowOpenHandler` 制限と CSP 補完、`test_runner.cljs` の制御文字・0 件ガード不足を検出した。
- **確認根拠**: `scripts/lint.mjs` L37, `scripts/run-tests.mjs` L13, `scripts/exec-all-tests.cjs` L5-7, `src/main/eiskubrix/main/core.cljs` L5-17, `src/renderer/index.html` L6-9, `test/runner/eiskubrix/test_runner.cljs` L12-91

---

## 2. Adversarial QA（破壊テスト実行結果）※Apply実装レビュー時のみ

対象外（QA Reviewer 担当）

---

## 3. 指摘事項

### 指摘1: `scripts/lint.mjs` によるリリースバンドル上書き破壊

- **内容**: `lint.mjs` で `:renderer` を `release` 検証に統一する。
- **重要度**: Major
- **対応方針**: 採用
- **理由**: CSP 互換バンドルの破損防止と最適化警告検知のため。
- **対応コミット**: Group 1 Cycle 2 修正で対応

### 指摘2: `preload.test.cjs` の JUnit XML 出力欠落・スイート継続実行とカバレッジ母集団確認

- **内容**: `node --test` の JUnit XML を `test/TestResults/node-junit.xml` へ出力し、CLJS テスト失敗時も全スイートを継続実行して終了コードを集約する。
- **重要度**: Major
- **対応方針**: 採用
- **理由**: 全テストのエビデンス出力と欠落防止のため。
- **対応コミット**: Group 1 Cycle 2 修正で対応

### 指摘3: `core.cljs` ナビゲーション制限・CSP 補完・`test_runner.cljs` XML 制御文字/0件ガード

- **内容**: `will-navigate` 拒否、`setWindowOpenHandler` 拒否、CSP `base-uri`/`form-action`/`object-src` 追加、XML 制御文字除去と 0 件テスト時 exit 1 を追加する。
- **重要度**: Minor
- **対応方針**: 採用
- **理由**: Electron 多層防御と JUnit XML 堅牢性確保のため。
- **対応コミット**: Group 1 Cycle 2 修正で対応

### 指摘4: [HOLD-02] `main` ビルドの `.shadow-cljs` ランタイム依存および `src/preload/index.cjs` 相対参照の将来パッケージ化対応

- **内容**: 現在はリポジトリルートからの開発・E2E 起動向け構成のため、将来の配布パッケージ（asar/インストーラ）作成時に `shadow-cljs release main`＋`dist/preload/` コピー構成へ移行する。
- **重要度**: Minor
- **対応方針**: 保留
- **理由**: MVP Stage 1 はローカル開発・E2E 実行が対象であり配布パッケージ生成はスコープ外のため。
- **対応コミット**: 将来パッケージ化フェーズへ申し送り（`handover.md` 転記対象）

---

## 4. 判定

- **LGTM**: false
- **条件付きLGTM**: なし
- **保留指摘（申し送り）**: [HOLD-02] `main` ビルドの `.shadow-cljs` ランタイム依存および `src/preload/index.cjs` 相対参照の将来パッケージ化対応
- **解消済み保留タグ**: なし
- **次のアクション**: 対応後再レビュー

---

# レビュー記録: mvp-foundation-list-kanban / apply / group-1 / cycle-1 (qa)

- **日時**: 2026-12-11
- **フェーズ**: apply
- **タスク**: Group 1 (基盤スモーク・テスト基盤)
- **レビュアー**: qa
- **使用プロトコル**: openspec/templates/checklist_apply_impl.md (§1), checklist_apply_test.md
- **対象成果物**: `src/shared/eiskubrix/shared/smoke.cljs`, `src/preload/index.cjs`, `scripts/run-tests.mjs`, `scripts/lint.mjs`, `test/runner/eiskubrix/test_runner.cljs`, `test/unit/eiskubrix/smoke_test.cljs`, `test/unit/preload.test.cjs`, `test/e2e/smoke.spec.mjs`

---

## 1. 挑戦的設問への回答（担当セクションのみ）

### 設問1（§1〜§4）: トートロジー・甘いアサーション・ミューテーション死角・フレーキー要因

- **確認内容・回答**:
  (1) `preload.test.cjs` L30 が `assert.ok(exposed.eiskubrixApi)` 止まりで公開 API 実メソッドと全 5 メソッドの引数ペイロードを検証しておらず、`Module._load` 書き換えに `try/finally`・`require.cache` クリアがない。(2) `smoke_test.cljs` に `-js/Infinity`, `nil`, `js/undefined`, `-0` 境界が欠落。(3) `smoke.spec.mjs` に一時 `--user-data-dir` 分離がない。
- **確認根拠**: `test/unit/preload.test.cjs` L7-60, `test/unit/eiskubrix/smoke_test.cljs` L5-15, `test/e2e/smoke.spec.mjs` L5-7

---

## 2. Adversarial QA（破壊テスト実行結果）※Apply実装レビュー時のみ

- **対象関数/モジュール**: `src/preload/index.cjs` (`createApi`), `src/shared/eiskubrix/shared/smoke.cljs` (`clamp-score`), `test/runner/eiskubrix/test_runner.cljs` (`escape-xml`)
- **破壊テストコード名**: 一時スクラッチ `adversarial_preload.test.cjs` / `adversarial_smoke.test.cjs`（実行後削除済み）
- **実行コマンド**: `node ".../scratch/adversarial_preload.test.cjs"` / `node ".../scratch/adversarial_smoke.test.cjs"`
- **実行判定**: バグ検出（Red / 落とせた）
- **実行ログ要約**:

```text
C1/C2: createApi(null) / ipcRenderer undefined -> TypeError: Cannot read properties of null/undefined (reading 'invoke')
smoke: clamp-score(-0) -> returned -0 instead of +0
escape_xml: leaves XML 1.0 invalid control characters (\u0000, \u0007)
test_runner: CLJS Tests: 2 tests (double-counted for 1 deftest)
```

---

## 3. 指摘事項

### 指摘1: `src/preload/index.cjs` の `ipc` / `ipcRenderer` 引数ガード欠如（破壊テストでクラッシュ検出）

- **内容**: `createApi(ipc)` で `ipc` / `ipc.invoke` を検証し不正引数時は即座に `TypeError` を明示送出、公開前にも `ipcRenderer` を検証する。
- **重要度**: Major
- **対応方針**: 採用
- **理由**: 破壊テストで未ガードクラッシュを検出したため。
- **対応コミット**: Group 1 Cycle 2 修正で対応

### 指摘2: `test/unit/preload.test.cjs` の甘いアサーション・死にモック・`Module._load` 復元漏れ

- **内容**: `try/finally`＋`require.cache` 隔離で `exposed.eiskubrixApi` の全 5 メソッドのチャネル・ペイロード双方を厳密検証し、`createApi(null)` 拒否テストも追加する。
- **重要度**: Major
- **対応方針**: 採用
- **理由**: ミューテーション死角とテスト間状態汚染を解消するため。
- **対応コミット**: Group 1 Cycle 2 修正で対応

### 指摘3: `test/runner/eiskubrix/test_runner.cljs` のテスト数二重カウント・`errors="0"` 固定・XML 制御文字未除去

- **内容**: 重複 `:test` カウント除去、`:error` の `<error>` 出力と `errors` 属性計上、`escape-xml` の制御文字除去・`'` エスケープ、0 件ガードを追加する。
- **重要度**: Major
- **対応方針**: 採用
- **理由**: 正確なテスト報告と `verify-gate.ps1` 互換 XML の堅牢性確保のため。
- **対応コミット**: Group 1 Cycle 2 修正で対応

### 指摘4: `smoke_test.cljs` / `smoke.cljs` の `-js/Infinity`・`nil`・`-0` 境界および `smoke.spec.mjs` の `--user-data-dir` 分離

- **内容**: `clamp-score` の `-0` 正規化、`smoke_test.cljs` の境界追加、`smoke.spec.mjs` の一時プロファイル分離を追加する。
- **重要度**: Minor
- **対応方針**: 採用
- **理由**: 境界網羅とテスト環境独立性を確保するため。
- **対応コミット**: Group 1 Cycle 2 修正で対応

---

## 4. 判定

- **LGTM**: false
- **条件付きLGTM**: なし
- **保留指摘（申し送り）**: なし
- **解消済み保留タグ**: なし
- **次のアクション**: 対応後再レビュー

---

# レビュー記録: mvp-foundation-list-kanban / apply / group-1 / cycle-2 (pg)

- **日時**: 2026-12-11
- **フェーズ**: apply
- **タスク**: Group 1 Cycle 2
- **レビュアー**: pg
- **使用プロトコル**: openspec/templates/checklist_apply_impl.md (§2, §3)
- **対象成果物**: `scripts/lint.mjs`, `src/renderer/styles/app.css`, `src/main/eiskubrix/main/core.cljs`, `src/renderer/eiskubrix/renderer/core.cljs`, `src/preload/index.cjs`, `scripts/run-tests.mjs`, `src/shared/eiskubrix/shared/smoke.cljs`, `AGENTS.md`

---

## 1. 挑戦的設問への回答（担当セクションのみ）

### 設問1（§2 & §3）: Cycle 1 指摘 1〜6 の差分検証

- **確認内容・回答**:
  `lint.mjs` の `release renderer` 統一・`playwright.config.mjs` 検査・`spawnSync.error` 出力、`app.css` の重複色削除、`main/core.cljs`・`renderer/core.cljs` の非同期エラー/ガード追加、`index.cjs` の Electron 欠落エラー送出、`exec-all-tests.cjs` 廃止と `run-tests.mjs --exec` 統合、`AGENTS.md` 整合のすべてが解消されたことを確認した。
- **確認根拠**: `scripts/lint.mjs` L5-46, `src/renderer/styles/app.css` L1-21, `src/main/eiskubrix/main/core.cljs` L5-40, `src/renderer/eiskubrix/renderer/core.cljs` L9-25, `src/preload/index.cjs` L5-45, `scripts/run-tests.mjs` L1-66, `AGENTS.md` L17-18

---

## 2. Adversarial QA（破壊テスト実行結果）※Apply実装レビュー時のみ

対象外（QA Reviewer 担当）

---

## 3. 指摘事項

なし（理由: Cycle 1 指摘 1〜6 の全件解消を確認済み）

---

## 4. 判定

- **LGTM**: true
- **条件付きLGTM**: なし
- **保留指摘（申し送り）**: なし
- **解消済み保留タグ**: なし
- **次のアクション**: 他ロール承認後に Gate 2 へ

---

# レビュー記録: mvp-foundation-list-kanban / apply / group-1 / cycle-2 (se)

- **日時**: 2026-12-11
- **フェーズ**: apply
- **タスク**: Group 1 Cycle 2 (L3 設計整合)
- **レビュアー**: se
- **使用プロトコル**: openspec/templates/checklist_apply_impl.md (L3 設計整合)
- **対象成果物**: `scripts/lint.mjs`, `scripts/run-tests.mjs`, `src/main/eiskubrix/main/core.cljs`, `src/renderer/index.html`, `src/preload/index.cjs`, `test/runner/eiskubrix/test_runner.cljs`, `test/TestResults/node-junit.xml`

---

## 1. 挑戦的設問への回答（担当セクションのみ）

### 設問1: Cycle 1 指摘解消確認および `node-junit.xml` Gate 3 互換性検証

- **確認内容・回答**:
  Cycle 1 指摘 1・3 は解消確認済み。新設した `test/TestResults/node-junit.xml` は Node 標準レポータの仕様により `<testsuite tests="...">` 属性を出力せず、`verify-gate.ps1` L842-875 で総数 0 件 FAIL となる問題を検出した。また `run-tests.mjs` に未ロードソースファイル検出ガード・`c8` `res.error` 出力・`--exec` 時 `mkdirSync` の追加が必要。
- **確認根拠**: `scripts/run-tests.mjs` L5-66, `test/TestResults/node-junit.xml` L1-14, `openspec/scripts/verify-gate.ps1` L842-875

---

## 2. Adversarial QA（破壊テスト実行結果）※Apply実装レビュー時のみ

対象外（QA Reviewer 担当）

---

## 3. 指摘事項

### 指摘1: `test/TestResults/node-junit.xml` の `tests` 属性欠落による `verify-gate.ps1` 非互換

- **内容**: `scripts/run-tests.mjs` で Node JUnit XML を `<testsuite name="eiskubrix-node" tests="..." failures="..." errors="..." skipped="...">` 形式へ正規化する。
- **重要度**: Critical
- **対応方針**: 採用
- **理由**: Gate 3 通過阻止バグのため。
- **対応コミット**: Group 1 Cycle 3 修正で対応

### 指摘2: `scripts/run-tests.mjs` の未ロードソースファイル検出ガード・`res.error` 出力・`--exec` 単独実行時 `mkdirSync`

- **内容**: `lcov.info` と対象 `src/` ファイル一覧の突合ガード、`res.error` ログ出力、`--exec` 先頭の `mkdirSync` を追加する。
- **重要度**: Minor
- **対応方針**: 採用
- **理由**: Group 2 以降の未テストファイル計測漏れを防ぐため。
- **対応コミット**: Group 1 Cycle 3 修正で対応

---

## 4. 判定

- **LGTM**: false
- **条件付きLGTM**: なし
- **保留指摘（申し送り）**: [HOLD-02] `main` ビルドの `.shadow-cljs` ランタイム依存および `src/preload/index.cjs` 相対参照の将来パッケージ化対応
- **解消済み保留タグ**: なし
- **次のアクション**: Cycle 3 再レビュー（se-reviewer）

---

# レビュー記録: mvp-foundation-list-kanban / apply / group-1 / cycle-2 (qa)

- **日時**: 2026-12-11
- **フェーズ**: apply
- **タスク**: Group 1 Cycle 2
- **レビュアー**: qa
- **使用プロトコル**: openspec/templates/checklist_apply_impl.md (§1), checklist_apply_test.md
- **対象成果物**: `src/preload/index.cjs`, `src/shared/eiskubrix/shared/smoke.cljs`, `scripts/run-tests.mjs`, `playwright.config.mjs`, `test/unit/preload.test.cjs`, `test/unit/eiskubrix/smoke_test.cljs`

---

## 1. 挑戦的設問への回答（担当セクションのみ）

### 設問1（§1〜§4）: Cycle 1 解消確認および XML / `playwright.config.mjs` / `assertPlainObject` 検証

- **確認内容・回答**:
  Cycle 1 指摘（`preload.test.cjs` の 5 メソッド検証・`Module._load` 復元、`smoke_test.cljs` 境界、`test_runner.cljs` 二重カウント・XML 制御文字、`smoke.spec.mjs` 分離）は解消。一方、(1) `node-junit.xml` の `tests` 属性欠落、(2) `playwright.config.mjs` の `outputDir` 未設定による `test-results/` 生成（`verify-gate.ps1` の優先探索誤解決）、(3) `assertPlainObject` の `Date`/`Map` 通過と `undefined` 分岐未テストを検出した。
- **確認根拠**: `scripts/run-tests.mjs` L25-38, `playwright.config.mjs` L3-11, `src/preload/index.cjs` L5-13, `test/unit/preload.test.cjs` L79-90

---

## 2. Adversarial QA（破壊テスト実行結果）※Apply実装レビュー時のみ

- **対象関数/モジュール**: `src/preload/index.cjs` (`assertPlainObject`), `verify-gate.ps1` XML 互換
- **破壊テストコード名**: 一時スクラッチ `re_adversarial.test.cjs`（実行後削除済み）
- **実行コマンド**: `node ".../scratch/re_adversarial.test.cjs"`, `verify-gate.ps1 -Gate archive -EvidenceDir test/TestResults -SkipGitCheck`
- **実行判定**: バグ検出（Red / 落とせた）
- **実行ログ要約**:

```text
PASS: C1-C4, C6, clamp-score 全13ケース, escape_xml
FAIL: C5: saveWorkspace(new Date()) / new Map() passes assertPlainObject
FAIL: verify-gate.ps1 -> node-junit.xml テスト総数0件 / test-results 優先探索誤解決
```

---

## 3. 指摘事項

### 指摘1: `test/TestResults/node-junit.xml` の `verify-gate.ps1` 非互換

- **内容**: `scripts/run-tests.mjs` で `<testsuite tests="..." failures="..." errors="..." skipped="...">` 属性を付与して正規化する。
- **重要度**: Major
- **対応方針**: 採用
- **理由**: Task 1.2 の `verify-gate.ps1` 互換 JUnit XML 要件を満たすため。
- **対応コミット**: Group 1 Cycle 3 修正で対応

### 指摘2: `playwright.config.mjs` の `outputDir` 未設定による `test-results/` 誤解決

- **内容**: `outputDir: "test/TestResults/playwright-artifacts"` を設定しルート `test-results/` を削除する。
- **重要度**: Major
- **対応方針**: 採用
- **理由**: `verify-gate.ps1` の既定エビデンス解決先が `test/TestResults` を正しく指すようにするため。
- **対応コミット**: Group 1 Cycle 3 修正で対応

### 指摘3: `src/preload/index.cjs` の `assertPlainObject` 厳格化と `undefined` 正規化テスト追加

- **内容**: `Object.getPrototypeOf(payload)` が `Object.prototype` または `null` であることを検証し、`Date`/`Map` を拒否する。`preload.test.cjs` に `undefined` 正規化・`Date`/`Map` 拒否テストを追加し分岐 100% とする。
- **重要度**: Minor
- **対応方針**: 採用
- **理由**: 破壊テスト C5 解消と分岐カバレッジ 100% 達成のため。
- **対応コミット**: Group 1 Cycle 3 修正で対応

---

## 4. 判定

- **LGTM**: false
- **条件付きLGTM**: なし
- **保留指摘（申し送り）**: なし
- **解消済み保留タグ**: なし
- **次のアクション**: Cycle 3 再レビュー（qa-reviewer）

---

# レビュー記録: mvp-foundation-list-kanban / apply / group-1 / cycle-3 (se)

- **日時**: 2026-12-11
- **フェーズ**: apply
- **タスク**: Group 1 Cycle 3 (L3 設計整合)
- **レビュアー**: se
- **使用プロトコル**: openspec/templates/checklist_apply_impl.md (L3 設計整合)
- **対象成果物**: `scripts/run-tests.mjs`, `playwright.config.mjs`, `src/preload/index.cjs`, `test/unit/preload.test.cjs`, `test/TestResults/{node,cljs,e2e}-junit.xml`, `test/TestResults/coverage/lcov.info`

---

## 1. 挑戦的設問への回答（担当セクションのみ）

### 設問1: Cycle 2 指摘 1・2（JUnit XML 互換性・未ロードソース検出・エラー伝搬）の解消確認

- **確認内容・回答**:
  `normalizeNodeJunit` により `node-junit.xml` が `<testsuite name="eiskubrix-node" tests="4" failures="0" errors="0" skipped="0">` 形式へ正規化され、3 XML ファイルすべてが `verify-gate.ps1` 互換であることを確認した。`checkAllSourcesCoveredInLcov()`、`outputDir` 分離、`res.error` 出力、`assertPlainObject` 厳格化により Group 1 基盤全体が `design.md` と完全整合した。
- **確認根拠**: `scripts/run-tests.mjs` L8-151, `playwright.config.mjs` L5, `src/preload/index.cjs` L5-17, `test/TestResults/{node,cljs,e2e}-junit.xml`

---

## 2. Adversarial QA（破壊テスト実行結果）※Apply実装レビュー時のみ

対象外（QA Reviewer 担当）

---

## 3. 指摘事項

なし（理由: Cycle 1〜2 指摘全件解消を確認済み。`[HOLD-02]` は継続保留申し送り）

---

## 4. 判定

- **LGTM**: true
- **条件付きLGTM**: なし
- **保留指摘（申し送り）**: [HOLD-02] `main` ビルドの `.shadow-cljs` ランタイム依存および `src/preload/index.cjs` 相対参照の将来パッケージ化対応
- **解消済み保留タグ**: なし
- **次のアクション**: Gate 2 通過・コミット後、Group 2 へ

---

# レビュー記録: mvp-foundation-list-kanban / apply / group-1 / cycle-3 (qa)

- **日時**: 2026-12-11
- **フェーズ**: apply
- **タスク**: Group 1 Cycle 3
- **レビュアー**: qa
- **使用プロトコル**: openspec/templates/checklist_apply_impl.md (§1), checklist_apply_test.md
- **対象成果物**: `src/preload/index.cjs`, `src/shared/eiskubrix/shared/smoke.cljs`, `scripts/run-tests.mjs`, `playwright.config.mjs`, `test/unit/preload.test.cjs`, `test/unit/eiskubrix/smoke_test.cljs`

---

## 1. 挑戦的設問への回答（担当セクションのみ）

### 設問1（§1〜§4）: Cycle 2 指摘 1〜3 の解消確認

- **確認内容・回答**:
  `node-junit.xml` 正規化、`playwright.config.mjs` の `outputDir` 分離、`assertPlainObject` のプロトタイプ検査と `undefined` 正規化テスト追加を確認。全ファイル C0 100% / C1 100%、`verify-gate.ps1` で 3 XML すべて PASS。
- **確認根拠**: `scripts/run-tests.mjs` L8-67, `playwright.config.mjs` L5, `src/preload/index.cjs` L5-17, `test/unit/preload.test.cjs` L87-113

---

## 2. Adversarial QA（破壊テスト実行結果）※Apply実装レビュー時のみ

- **対象関数/モジュール**: `src/preload/index.cjs` (`createApi`, `assertPlainObject`), `src/shared/eiskubrix/shared/smoke.cljs` (`clamp-score`), `test/runner/eiskubrix/test_runner.cljs` (`escape-xml`)
- **破壊テストコード名**: 一時スクラッチ `re_adversarial_c3.test.cjs`（実行後削除済み）
- **実行コマンド**: `node ".../scratch/re_adversarial_c3.test.cjs"`, `pnpm run lint`, `pnpm test`
- **実行判定**: 堅牢性確認（Green / 落とせず）
- **実行ログ要約**:

```text
PASS: createApi / assertPlainObject (all 14 invalid non-plain payloads rejected, undefined & null-proto safe)
PASS: clamp-score (all 13 adversarial inputs), escape_xml (invalid XML chars stripped)
All files: 100% Stmts | 100% Branch | 100% Funcs | 100% Lines
```

---

## 3. 指摘事項

なし（理由: Cycle 1〜2 の全指摘解消・破壊テスト堅牢性確認・C0/C1 100%・`verify-gate.ps1` 互換 XML 3 件確認済み）

---

## 4. 判定

- **LGTM**: true
- **条件付きLGTM**: なし
- **保留指摘（申し送り）**: なし
- **解消済み保留タグ**: なし
- **次のアクション**: Gate 2 通過・コミット後、Group 2 へ

---

# レビュー記録: mvp-foundation-list-kanban / apply / group-2 / cycle-1 (pg)

- **日時**: 2026-12-11
- **フェーズ**: apply
- **タスク**: Group 2 (DataScript・Malli・純粋ドメイン層)
- **レビュアー**: pg
- **使用プロトコル**: openspec/templates/checklist_apply_impl.md (§2, §3)
- **対象成果物**: `src/shared/eiskubrix/shared/{schema,db,codec,domain}.cljs`

---

## 1. 挑戦的設問への回答（担当セクションのみ）

### 設問1（§2 & §3）: 暗黙の前提・フォールバック・30%削減リファクタ案

- **確認内容・回答**:
  (1) `domain/unassign-label` の `label-id` 不在時 DataScript `entid_strict` 未捕捉例外、(2) `place-visible-task` の同列移動重複・`move-task`/`reorder-columns` の非整数 `target-index` クラッシュ、(3) `update-task`/`update-column` の `nil` パッチによる既定値破壊上書き、(4) `codec/parse-edn` の末尾ゴミ黙殺、(5) `create-*` の ID 重複サイレント Upsert と `validate-snapshot` の重複名未検証、(6) `matches-task-filter?` の `nil`/非文字列クラッシュを検出。また `domain.cljs` の逆参照 `tasks-in-column`・列/ラベル CRUD 共通化・重複 `get-*`/`err` 削減による約 25〜30% 簡素化案を提示。
- **確認根拠**: `domain.cljs` L9-376, `codec.cljs` L13-25, `db.cljs` L32-230, `schema.cljs` L69-257

---

## 2. Adversarial QA（破壊テスト実行結果）※Apply実装レビュー時のみ

対象外（QA Reviewer 担当）

---

## 3. 指摘事項

### 指摘1: `domain/unassign-label` の不在 `label-id` 未検証による未捕捉例外クラッシュ

- **内容**: `db/get-label` 不在時に `:E_LABEL_NOT_FOUND` を返さず DataScript `entid_strict` でクラッシュする。
- **重要度**: Critical
- **対応方針**: 採用
- **理由**: 純粋ドメイン層の Result 契約違反のため。
- **対応コミット**: Group 2 Cycle 2 修正で対応

### 指摘2: `place-visible-task` / `move-task` / `reorder-columns` の重複・位置破損・型ガード欠如

- **内容**: 同列移動時の `visible-ids` 非包含重複、非 Set `visible-ids` の無言フォールバック、非整数 `target-index` のクラッシュを修正する。
- **重要度**: Critical
- **対応方針**: 採用
- **理由**: DB の `position` 連続性不変条件破壊を防ぐため。
- **対応コミット**: Group 2 Cycle 2 修正で対応

### 指摘3: `update-task` / `update-column` の `nil` パッチによる既定値破壊上書き

- **内容**: `:due-date nil` 以外の必須項目への明示 `nil` を `:E_VALIDATION_FAILED` で拒否する。
- **重要度**: Major
- **対応方針**: 採用
- **理由**: 不正入力時に既存状態を不変に保つ仕様契約のため。
- **対応コミット**: Group 2 Cycle 2 修正で対応

### 指摘4: `codec/parse-edn` 末尾破損データ黙殺・`create-*` ID 重複 Upsert・`matches-task-filter?` 非文字列/nil クラッシュ・コード簡素化

- **内容**: `string-push-back-reader` + EOF 検証、ID 重複/空 ID 拒否、スナップショット名重複検査、フィルタ型ガード、`domain.cljs` の重複削減リファクタを実施する。
- **重要度**: Major
- **対応方針**: 採用
- **理由**: 堅牢性確保とコード簡素化のため。
- **対応コミット**: Group 2 Cycle 2 修正で対応

---

## 4. 判定

- **LGTM**: false
- **条件付きLGTM**: なし
- **保留指摘（申し送り）**: なし
- **解消済み保留タグ**: なし
- **次のアクション**: 対応後再レビュー

---

# レビュー記録: mvp-foundation-list-kanban / apply / group-2 / cycle-1 (se)

- **日時**: 2026-12-11
- **フェーズ**: apply
- **タスク**: Group 2 (L3 DataScript/EDN 設計整合確認)
- **レビュアー**: se
- **使用プロトコル**: openspec/templates/checklist_apply_impl.md (L3 設計整合)
- **対象成果物**: `design.md`, `src/shared/eiskubrix/shared/{schema,db,codec,domain}.cljs`

---

## 1. 挑戦的設問への回答（担当セクションのみ）

### 設問1: DataScript 参照整合・`cljs.tools.reader.edn/read-string`・状態不整合シミュレーション

- **確認内容・回答**:
  `cljs.tools.reader.edn/read-string`（`{:readers {} :default nil}`）と DataScript `:db.fn/retractEntity` 設計は整合。一方で (1) `domain/unassign-label` 不在 `label-id` 時の DataScript 例外クラッシュ、(2) `move-task` の `visible-ids` 非包含時 `position` 破壊、(3) `codec/parse-edn` 末尾ゴミ素通り、(4) `update-*` の `nil` パッチ上書き、(5) `tasks.md`/`shared_codec_test.cljs` の旧 `cljs.edn` 表記残存を検出。
- **確認根拠**: `domain.cljs` L85-376, `codec.cljs` L13-25, `tasks.md` L11/L17

---

## 2. Adversarial QA（破壊テスト実行結果）※Apply実装レビュー時のみ

対象外（QA Reviewer 担当）

---

## 3. 指摘事項

### 指摘1: `unassign-label` 例外クラッシュ・`move-task` 位置破壊・`parse-edn` EOF 検証・`update-*` `nil` ガード・`tasks.md` 旧表記

- **内容**: 上記 4 件の実装バグ修正および `tasks.md` / テスト内の `cljs.edn` → `cljs.tools.reader.edn/read-string` 表記統一。
- **重要度**: Critical
- **対応方針**: 採用
- **理由**: DataScript lookup-ref 例外防止・不変条件保護・設計整合のため。
- **対応コミット**: Group 2 Cycle 2 修正で対応

---

## 4. 判定

- **LGTM**: false
- **条件付きLGTM**: なし
- **保留指摘（申し送り）**: なし
- **解消済み保留タグ**: なし
- **次のアクション**: 対応後再レビュー

---

# レビュー記録: mvp-foundation-list-kanban / apply / group-2 / cycle-1 (qa)

- **日時**: 2026-12-11
- **フェーズ**: apply
- **タスク**: Group 2 (DataScript・Malli・純粋ドメイン層)
- **レビュアー**: qa
- **使用プロトコル**: openspec/templates/checklist_apply_impl.md (§1), checklist_apply_test.md
- **対象成果物**: `src/shared/eiskubrix/shared/{schema,db,codec,domain}.cljs`, `test/unit/eiskubrix/shared_{codec,domain}_test.cljs`

---

## 1. 挑戦的設問への回答（担当セクションのみ）

### 設問1（§1〜§4）: テスト品質・甘いアサーション・ミューテーション死角

- **確認内容・回答**:
  `shared_codec_test.cljs` L137/171/174/177 の曖昧なエラーコード集合チェック、L50 の `some?` 止まり、および `update-task` の `:due-date` クリア・ラベル解除、`kanban-columns-with-tasks` フィルタ付き 2-arity、`schema.cljs` 未カバー分岐、`opts` 省略パス、`:visible-task-ids` エッジケースのテスト死角を検出した。
- **確認根拠**: `shared_codec_test.cljs` L50, L108-179, `shared_domain_test.cljs` L110-460, `lcov.info` L70/L92

---

## 2. Adversarial QA（破壊テスト実行結果）※Apply実装レビュー時のみ

- **対象関数/モジュール**: `codec/parse-edn`, `domain/{create-task,update-task,move-task,reorder-columns,update-column}`, `db/matches-task-filter?`
- **破壊テストコード名**: 一時スクラッチ `adversarial_group2.mjs` / `adversarial_group2_part2.mjs`（実行後削除済み）
- **実行コマンド**: `node ".../scratch/adversarial_group2.mjs"`, `node ".../scratch/adversarial_group2_part2.mjs"`
- **実行判定**: バグ検出（Red / 落とせた）
- **実行ログ要約**:

```text
FAIL A2/A3: parse-edn accepted trailing garbage / multiple forms
FAIL A9/B1: move-task same-col with :visible-task-ids missing task-id corrupted position continuity
FAIL A12/B2: move-task / reorder-columns with nil/1.5/NaN target-index threw uncaught assert error
FAIL A13/B3: update-task {:urgency nil} / update-column {:is-done nil} silently reset fields
FAIL A16: create-task duplicate :id silently upserted and corrupted positions
FAIL A18/A20: matches-task-filter? with {:keyword 123} / nil :description threw TypeError
```

---

## 3. 指摘事項

### 指摘1: 破壊テストで検出された 6 件の実装バグおよび単体テストの死角・甘いアサーション補強

- **内容**: `place-visible-task` 位置破壊、`update-*` `nil` パッチ上書き、`move-task`/`reorder-columns` 非整数 `target-index` クラッシュ、`matches-task-filter?` 非文字列/`nil` クラッシュ、`parse-edn` 末尾ゴミ/複数フォーム素通り、`create-*` 重複 ID 上書きを修正し、テストの甘いアサーション・ミューテーション死角（`retract-due`, `retract-lbls`, `kanban-columns-with-tasks` 2-arity 等）を補強する。
- **重要度**: Critical
- **対応方針**: 採用
- **理由**: 破壊テストで DB 不変条件破壊および未捕捉例外を再現したため。
- **対応コミット**: Group 2 Cycle 2 修正で対応

---

## 4. 判定

- **LGTM**: false
- **条件付きLGTM**: なし
- **保留指摘（申し送り）**: なし
- **解消済み保留タグ**: なし
- **次のアクション**: `qa-tester` による回帰・死角補完テスト追加 → `pg-implementer` による修正＆簡素化リファクタ → Cycle 2 再レビュー

---

# レビュー記録: mvp-foundation-list-kanban / apply / group-2 / cycle-2 (se)

- **日時**: 2026-12-11
- **フェーズ**: apply
- **タスク**: Group 2 Cycle 2 (L3 設計整合)
- **レビュアー**: se
- **使用プロトコル**: openspec/templates/checklist_apply_impl.md (L3 設計整合)
- **対象成果物**: `src/shared/eiskubrix/shared/{domain,codec,schema,db}.cljs`, `tasks.md`, `test/unit/eiskubrix/shared_{codec,domain}_test.cljs`

---

## 1. 挑戦的設問への回答（担当セクションのみ）

### 設問1: Cycle 1 指摘 1〜5 の修正差分検証

- **確認内容・回答**:
  `unassign-label` の `resolve-task-and-label` 事前検証・noop 返却、`place-visible-task` の `others` ベース再配置・非整数/非 Set 拒否、`codec/parse-edn` の `string-push-back-reader`＋`::eof` 検証、`update-*` の明示 `nil` パッチ拒否、および `tasks.md`/テストの `cljs.tools.reader.edn` 表記統一のすべてが解消されたことを確認した。
- **確認根拠**: `domain.cljs` L9-363, `codec.cljs` L1-45, `schema.cljs` L120-283, `db.cljs` L36-206, `tasks.md` L11/L17

---

## 2. Adversarial QA（破壊テスト実行結果）※Apply実装レビュー時のみ

対象外（QA Reviewer 担当）

---

## 3. 指摘事項

なし（理由: Cycle 1 指摘 1〜5 の全件解消を確認済み）

---

## 4. 判定

- **LGTM**: true
- **条件付きLGTM**: なし
- **保留指摘（申し送り）**: なし
- **解消済み保留タグ**: なし
- **次のアクション**: 他ロール承認後に Gate 2 へ

---

# レビュー記録: mvp-foundation-list-kanban / apply / group-2 / cycle-2 (pg)

- **日時**: 2026-12-11
- **フェーズ**: apply
- **タスク**: Group 2 Cycle 2
- **レビュアー**: pg
- **使用プロトコル**: openspec/templates/checklist_apply_impl.md (§2, §3)
- **対象成果物**: `src/shared/eiskubrix/shared/{schema,db,codec,domain}.cljs`

---

## 1. 挑戦的設問への回答（担当セクションのみ）

### 設問1（§2 & §3）: Cycle 1 指摘 1〜7 の修正差分およびリファクタ検証

- **確認内容・回答**:
  暗黙の前提・サイレントフォールバック・重複実装（`tasks-in-column` 逆参照化、`place-visible-task` 11 行化、`schema/err` 共用、重複 `db/get-*` 排除）のすべてが解消されたことを確認した。
- **確認根拠**: `domain.cljs` L9-356, `codec.cljs` L14-34, `schema.cljs` L120-283, `db.cljs` L100-205

---

## 2. Adversarial QA（破壊テスト実行結果）※Apply実装レビュー時のみ

対象外（QA Reviewer 担当）

---

## 3. 指摘事項

なし（理由: Cycle 1 指摘 1〜7 全件解消を確認済み）

---

## 4. 判定

- **LGTM**: true
- **条件付きLGTM**: なし
- **保留指摘（申し送り）**: なし
- **解消済み保留タグ**: なし
- **次のアクション**: 他ロール承認後に Gate 2 へ

---

# レビュー記録: mvp-foundation-list-kanban / apply / group-2 / cycle-2 (qa)

- **日時**: 2026-12-11
- **フェーズ**: apply
- **タスク**: Group 2 Cycle 2
- **レビュアー**: qa
- **使用プロトコル**: openspec/templates/checklist_apply_impl.md (§1), checklist_apply_test.md
- **対象成果物**: `src/shared/eiskubrix/shared/{codec,schema,db,domain}.cljs`, `test/unit/eiskubrix/shared_{codec,domain}_test.cljs`

---

## 1. 挑戦的設問への回答（担当セクションのみ）

### 設問1（§1〜§4）: Cycle 1 回帰検証および新規破壊テスト検証

- **確認内容・回答**:
  Cycle 1 の全 6 系統バグ（R1〜R6）およびテスト死角（`retract-due`, `retract-lbls`, `kanban-columns-with-tasks` 2-arity 等）の解消を確認。新規破壊テストで `db/matches-task-filter?` への非コレクション `:label-ids` 入力（N1）および `db/kanban-columns-with-tasks` への非マップ `filter-opts` 入力（N8）の 2 件の `ISeqable` 例外を検出した。
- **確認根拠**: `src/shared/eiskubrix/shared/db.cljs` L166-168, L233

---

## 2. Adversarial QA（破壊テスト実行結果）※Apply実装レビュー時のみ

- **対象関数/モジュール**: `eiskubrix.shared.{codec,schema,db,domain}`
- **破壊テストコード名**: 一時スクラッチ `adversarial_cycle2.mjs`（実行後削除済み）
- **実行コマンド**: `node ".../scratch/adversarial_cycle2.mjs"`
- **実行判定**: バグ検出（Red / 落とせた）
- **実行ログ要約**:

```text
Summary Cycle 2: 12 green, 2 red
PASS: R1..R6, N2..N7 (all Cycle 1 fixes & 15 place-visible-task boundary moves verified)
FAIL N1: matches-task-filter? / query-tasks with {:label-ids 123} => Error: 123 is not ISeqable
FAIL N8: kanban-columns-with-tasks with non-map filter-opts 123 => Error: 123 is not ISeqable
```

---

## 3. 指摘事項

### 指摘1: `db/matches-task-filter?` の非コレクション `:label-ids` ガードおよび `db/kanban-columns-with-tasks` の非マップ `filter-opts` ガード欠如（N1/N8）

- **内容**: `db.cljs` L166 に `(coll? label-ids)` ガード、L233 に `(when (map? filter-opts) filter-opts)` ガードを追加する。
- **重要度**: Major
- **対応方針**: 採用
- **理由**: 破壊テスト N1/N8 で未捕捉例外を検出したため。
- **対応コミット**: Group 2 Cycle 3 修正で対応

### 指摘2: N1/N8 回帰テストおよび未カバー分岐（コメントのみ EDN・`:schema-version` 欠落）補完

- **内容**: `shared_codec_test.cljs` に `";; comment only"` と `:schema-version` 欠落マップ、`shared_domain_test.cljs` に N1/N8 回帰テストと同値アサーションを追加する。
- **重要度**: Minor
- **対応方針**: 採用
- **理由**: 再発防止と分岐カバレッジ向上のため。
- **対応コミット**: Group 2 Cycle 3 修正で対応

---

## 4. 判定

- **LGTM**: false
- **条件付きLGTM**: なし
- **保留指摘（申し送り）**: なし
- **解消済み保留タグ**: なし
- **次のアクション**: Cycle 3 再レビュー（qa-reviewer のみ）

---

# レビュー記録: mvp-foundation-list-kanban / apply / group-2 / cycle-3 (qa)

- **日時**: 2026-12-11
- **フェーズ**: apply
- **タスク**: Group 2 Cycle 3
- **レビュアー**: qa
- **使用プロトコル**: openspec/templates/checklist_apply_impl.md (§1), checklist_apply_test.md
- **対象成果物**: `src/shared/eiskubrix/shared/db.cljs`, `test/unit/eiskubrix/shared_{codec,domain}_test.cljs`

---

## 1. 挑戦的設問への回答（担当セクションのみ）

### 設問1（§1〜§4）: Cycle 2 指摘 1〜3 の解消確認

- **確認内容・回答**:
  `db/matches-task-filter?` の `(coll? label-ids)` ガード、`db/kanban-columns-with-tasks` の `(map? filter-opts)` ガード、コメントのみ EDN・`:schema-version` 欠落マップ・N1/N8 回帰テスト・`UT-05` 厳密値アサーションがすべて反映され、`src/shared/` C0 98.50% / C1 87.17% / C2 100% を達成したことを確認した。
- **確認根拠**: `src/shared/eiskubrix/shared/db.cljs` L166-169, L234, `test/unit/eiskubrix/shared_{codec,domain}_test.cljs`

---

## 2. Adversarial QA（破壊テスト実行結果）※Apply実装レビュー時のみ

- **対象関数/モジュール**: `eiskubrix.shared.{db,codec,schema,domain}`
- **破壊テストコード名**: 一時スクラッチ `adversarial_cycle3.mjs`（実行後削除済み）
- **実行コマンド**: `pnpm test`, `node ".../scratch/adversarial_cycle3.mjs"`
- **実行判定**: 堅牢性確認（Green / 落とせず）
- **実行ログ要約**:

```text
CLJS Tests: 15 tests, 427 assertions passed, 0 failed, 0 errors.
shared coverage: 98.5% Stmts | 87.17% Branch | 98.5% Lines
Summary Cycle 3: 3 green, 0 red (N1/N8 fixes + all Cycle 1 & 2 regressions robust)
```

---

## 3. 指摘事項

なし（理由: Cycle 1〜2 の全指摘解消・破壊テスト堅牢性確認・C0 98.50% / C1 87.17% / C2 100% 達成を確認済み）

---

## 4. 判定

- **LGTM**: true
- **条件付きLGTM**: なし
- **保留指摘（申し送り）**: なし
- **解消済み保留タグ**: なし
- **次のアクション**: Gate 2 通過・コミット後、Group 3 へ


---

# レビュー記録: mvp-foundation-list-kanban / apply / group-3 / cycle-1 (pg)

- **日時**: 2026-12-14
- **フェーズ**: apply
- **タスク**: Group 3 (アトミック EDN 永続化・IPC 境界)
- **レビュアー**: pg
- **使用プロトコル**: openspec/templates/checklist_apply_impl.md (§2, §3)
- **対象成果物**: `src/main/eiskubrix/main/storage.cljs`, `src/main/eiskubrix/main/ipc.cljs`, `src/main/eiskubrix/main/core.cljs`

---

## 1. 挑戦的設問への回答（担当セクションのみ）

### 設問1（§2.1 & §2.2）: 暗黙の前提・例外握りつぶし・根拠のないフォールバック

- **確認内容・回答**:
  (1) `load-workspace` の `:E_VALIDATION_FAILED` 分類に関する指摘（ただし正本 `test_plan.md` テーブル B `DT-10`/`DT-11` で構文エラー=`corrupt`、スキーマ/Malli 違反=`incompatible` と明記済みのため後述の通り却下）、(2) `write-atomic!` / `run-write-loop!` の同期例外・`emit-log!` 例外によるキューデッドロックおよび `reset-workspace` のキューバイパス競合、(3) `find-unique-backup-path` の非 `ENOENT` 握りつぶしおよび `safe-unlink!` の非 `ENOENT` 無言黙殺、(4) `ipc/payload->opts` の `Object.create(null)` 拒否・不正ペイロードの空 `{}` 化・`reset-workspace` 不正 `reason` の無言 `"corrupt"` 化・2 引数 `register-handlers!` の `nil` `open-folder-fn` クラッシュ、(5) `(name nil)`・非 Error `(.-message err)`・`core/resolve-data-dir` 空白チェック不足を検出。
- **確認根拠**: `src/main/eiskubrix/main/storage.cljs` L35-202, `src/main/eiskubrix/main/ipc.cljs` L5-68, `src/main/eiskubrix/main/core.cljs` L8-55

### 設問2（§3.1 & §3.2）: 30%コード削減・簡素化提案

- **確認内容・回答**:
  `format-backup-ts`（15行）の `toISOString` ベース簡素化、`storage.cljs` のエラー Result ビルダー共通化、`ipc/register-handlers!` のテーブル駆動 `doseq` 化により約 20〜28% の冗長記述削減が可能。
- **確認根拠**: `src/main/eiskubrix/main/storage.cljs` L151-165, `src/main/eiskubrix/main/ipc.cljs` L50-68

---

## 2. Adversarial QA（破壊テスト実行結果）※Apply実装レビュー時のみ

対象外（QA Reviewer 担当）

---

## 3. 指摘事項

### 指摘1: `load-workspace` における `:E_VALIDATION_FAILED` の `:incompatible` 分類

- **内容**: `storage.cljs` L85-87 で `:E_STORAGE_CORRUPT` 以外をすべて `:incompatible` / `:E_STORAGE_INCOMPATIBLE` にマップしている。
- **重要度**: Critical
- **対応方針**: 却下
- **理由**: 正本 `test_plan.md` テーブル B（`DT-10`/`DT-11`）で「EDN 構文無効→`:corrupt`、EDN 構文有効かつ `:schema-version == 1` & Malli/参照整合無効→`:incompatible`」と明示されており、`se-reviewer` からも仕様整合が確認されているため現行分類を維持する。
- **対応コミット**: なし（仕様正本に準拠）

### 指摘2: `find-unique-backup-path` と `safe-unlink!` の非 `ENOENT` エラー握りつぶし

- **内容**: `find-unique-backup-path` が `EACCES`/`EISDIR` 等をファイル不在と誤認し、`safe-unlink!` が `ENOENT` 以外の削除失敗をログなしで握りつぶしている。
- **重要度**: Major
- **対応方針**: 採用
- **理由**: 既存 `.bak` 上書き破壊および `.tmp` 残骸の不可視化を防ぐため。
- **対応コミット**: Group 3 Cycle 2 修正で対応

### 指摘3: 書込キューの同期例外・`emit-log!` 例外デッドロックおよび `reset-workspace` キューバイパス競合

- **内容**: `write-atomic!` / `run-write-loop!` が `try/finally` 相当の解放を持たず、`reset-workspace` が直列キューを経由しない。
- **重要度**: Major
- **対応方針**: 採用
- **理由**: 永続化キューの永久ロックと `save`/`reset` 並走上書きを防ぐため。
- **対応コミット**: Group 3 Cycle 2 修正で対応

### 指摘4: `ipc/payload->opts` の境界不整合・不正 `reason` 黙認・2 引数 `register-handlers!` クラッシュ

- **内容**: `Object.create(null)` 拒否、非プレーンペイロードの空 `{}` 化、不正 `reason` の黙認 `"corrupt"` 化、未設定 `open-folder-fn` の `TypeError` を修正する。
- **重要度**: Major
- **対応方針**: 採用
- **理由**: Preload との契約統一と IPC 防衛境界の徹底のため。
- **対応コミット**: Group 3 Cycle 2 修正で対応

### 指摘5: `nil`/非 Error 例外ガード・`load-workspace` `.catch` 限定・`core.cljs` 空白チェック・コード簡素化

- **内容**: `safe-name`/`safe-error-message` 導入、`load-workspace` の `.catch` を読込 I/O に限定、`resolve-data-dir` の空白トリム＆正規化、`format-backup-ts`・`register-handlers!` の簡素化を行う。
- **重要度**: Minor
- **対応方針**: 採用
- **理由**: 二次例外防止と保守性向上のため。
- **対応コミット**: Group 3 Cycle 2 修正で対応

---

## 4. 判定

- **LGTM**: false
- **条件付きLGTM**: なし
- **保留指摘（申し送り）**: なし
- **解消済み保留タグ**: なし
- **次のアクション**: 対応後再レビュー

---

# レビュー記録: mvp-foundation-list-kanban / apply / group-3 / cycle-1 (se)

- **日時**: 2026-12-14
- **フェーズ**: apply
- **タスク**: Group 3 (L3 耐障害・IPC 設計整合確認)
- **レビュアー**: se
- **使用プロトコル**: openspec/templates/checklist_apply_impl.md (L3 設計整合)
- **対象成果物**: `openspec/changes/mvp-foundation-list-kanban/design.md`, `openspec/changes/mvp-foundation-list-kanban/specs/local-persistence/spec.md`, `src/main/eiskubrix/main/{storage,ipc,core}.cljs`, `src/preload/index.cjs`

---

## 1. 挑戦的設問への回答（担当セクションのみ）

### 設問1: 直列合流キュー・一意 `.tmp` 掃除・ロック解放・排他制御の故障シミュレーション

- **確認内容・回答**:
  `write-atomic!` 内の同期例外・`emit-log!` 例外・非 Error リジェクト時に `run-write-loop!` が `:in-flight?` を解放せず永久デッドロックし `.tmp` も残存する点、および `reset-workspace` がキューを経由せず進行中 `save-workspace` と競合しデータ巻き戻りを起こし得る点を検出した。
- **確認根拠**: `openspec/changes/mvp-foundation-list-kanban/design.md` L59, L114, L125, `src/main/eiskubrix/main/storage.cljs` L59-76, L100-129, L188-202

### 設問2: 非破壊検疫・`.bak` バックアップ・`stderr` 構造化エラー出力の耐障害性と可観測性検証

- **確認内容・回答**:
  `load-workspace` の非破壊検疫・`ENOENT`/`io-error`/`corrupt`/`incompatible` 分離は `specs/local-persistence/spec.md` および `DT-07`〜`DT-11` と完全整合している。一方、`find-unique-backup-path` の `read-file` 依存と非 `ENOENT` 未判別・上限なし再帰、`nil`/非 Error 例外時の二次例外、`(or log-fn js/console.error)` の参照固定、`safe-unlink!` の非 `ENOENT` 黙殺を課題として検出した。
- **確認根拠**: `src/main/eiskubrix/main/storage.cljs` L25, L35-57, L75, L78-98, L166-186, `src/main/eiskubrix/main/ipc.cljs` L5-23, L34-48

### 設問3: IPC 境界・`EISKUBRIX_DATA_DIR`・`sandbox: true` セキュリティと結合テスト整合確認

- **確認内容・回答**:
  `sandbox: true`・チャネル定義・`cljs.tools.reader.edn` 再検証は設計と整合。`ipc/payload->opts` の `Object.create(null)` 不整合、`core/resolve-data-dir` の `path/resolve` 未適用、および異常系結合テスト不足を検出した（`preload` 相対パスは `[HOLD-02]` 継続）。
- **確認根拠**: `src/main/eiskubrix/main/core.cljs` L16-46, `src/main/eiskubrix/main/ipc.cljs` L25-32, `src/preload/index.cjs` L5-49, `test/integration/eiskubrix/main_storage_ipc_test.cljs`

---

## 2. Adversarial QA（破壊テスト実行結果）※Apply実装レビュー時のみ

対象外（QA Reviewer 担当）

---

## 3. 指摘事項

### 指摘1: `write-atomic!` / `run-write-loop!` の例外耐性欠如によるキュー永久デッドロックおよび `.tmp` 残骸リスク

- **内容**: 同期例外・`emit-log!` 例外・非 Error リジェクト時に `.tmp` 掃除と `:in-flight?` 解放・`waiters` 解決が保証されない。
- **重要度**: Critical
- **対応方針**: 採用
- **理由**: `design.md` L114 の `try/finally` ロック解放・掃除契約に準拠させるため。
- **対応コミット**: Group 3 Cycle 2 修正で対応

### 指摘2: `reset-workspace` と `save-workspace` の直列キュー非共有によるデータ巻き戻り競合

- **内容**: `reset-workspace` も直列キュー経由とし進行中 `save-workspace` や並行リセットとの競合を排除する。
- **重要度**: Major
- **対応方針**: 採用
- **理由**: 永続化ファイルの競合・巻き戻りを構造的に防止するため。
- **対応コミット**: Group 3 Cycle 2 修正で対応

### 指摘3: `find-unique-backup-path` の `read-file` 依存と非 `ENOENT` 判別欠如による既存 `.bak` 上書き・異常ループリスク

- **内容**: `:stat` による `ENOENT` 限定判定および試行上限（超過時 `:E_STORAGE_IO`）へ改める。
- **重要度**: Major
- **対応方針**: 採用
- **理由**: バックアップ保全の信頼性確保のため。
- **対応コミット**: Group 3 Cycle 2 修正で対応

### 指摘4: `ipc.cljs` / `storage.cljs` の非 Error 例外・`nil` 境界クラッシュと `payload->opts` / Preload 契約不統一

- **内容**: 安全なエラー抽出・`safe-name`・`Object.create(null)` 許容を実装する。
- **重要度**: Major
- **対応方針**: 採用
- **理由**: 二次例外防止と Preload/Main 契約統一のため。
- **対応コミット**: Group 3 Cycle 2 修正で対応

### 指摘5: `EISKUBRIX_DATA_DIR` 相対パス未正規化・`log-fn` 参照固定・`safe-unlink!` 非 `ENOENT` 黙殺および異常系結合テスト不足

- **内容**: `path/resolve` 正規化、`#(js/console.error %)` 化、`safe-unlink!` 非 `ENOENT` ログ出力、異常系結合テスト追加を行う。
- **重要度**: Minor
- **対応方針**: 採用
- **理由**: 診断可観測性とテスト網羅性向上のため。
- **対応コミット**: Group 3 Cycle 2 修正で対応

---

## 4. 判定

- **LGTM**: false
- **条件付きLGTM**: なし
- **保留指摘（申し送り）**: [HOLD-02] `main` ビルドの `.shadow-cljs` ランタイム依存および `src/preload/index.cjs` 相対参照の将来パッケージ化対応（Group 1 からの継続保留）
- **解消済み保留タグ**: なし
- **次のアクション**: 対応後再レビュー（se-reviewer）

---

# レビュー記録: mvp-foundation-list-kanban / apply / group-3 / cycle-1 (qa)

- **日時**: 2026-12-14
- **フェーズ**: apply
- **タスク**: Group 3 (アトミック EDN 永続化・IPC 境界)
- **レビュアー**: qa
- **使用プロトコル**: openspec/templates/checklist_apply_impl.md (§1), checklist_apply_test.md
- **対象成果物**: `src/main/eiskubrix/main/{storage,ipc}.cljs`, `src/preload/index.cjs`, `test/integration/eiskubrix/main_storage_ipc_test.cljs`, `test/unit/preload.test.cjs`

---

## 1. 挑戦的設問への回答（担当セクションのみ）

### 設問1（§1〜§4）: 偽グリーン分岐・甘いアサーション・ミューテーション死角・C1 73.11% 未達・フレーキー要因

- **確認内容・回答**:
  (1) `IT-02`（`main_storage_ipc_test.cljs` L198-207）の `Promise.race` + `if (:early-res race-val)` が合流検証を丸ごとスキップし得る偽グリーン兼フレーキー構造。(2) `IT-02` で `r1`/`r2` の `:revision` 未検証、`IT-03`/`IT-04` で `string?`/`some?` 止まりの甘いアサーション、`IT-04` のグローバル `js/console.error` モンキーパッチと `@logs`/`@console-errors` 混在検証。(3) `src/main/` C1 分岐網羅率が **73.11%**（`ipc.cljs` 75.00%, `storage.cljs` 72.72%）で目標 85%+ 未達（非整数 `revision`、`.bak` `-1` 連番、`ENOENT` リセット、1 引数/シード書込失敗、`safe-unlink!` `.catch`、デフォルト `:log-fn`/`:now-fn`、非プレーン `payload->opts`、2 引数 `register-handlers!`、`preload.test.cjs` の `Object.create(null)` 等が未網羅）。
- **確認根拠**: `test/integration/eiskubrix/main_storage_ipc_test.cljs` L198-218, L281, L434-449, L501-561, `test/unit/preload.test.cjs`, `test/TestResults/coverage/lcov.info`

---

## 2. Adversarial QA（破壊テスト実行結果）※Apply実装レビュー時のみ

- **対象関数/モジュール**: `eiskubrix.main.storage`, `eiskubrix.main.ipc`, `src/preload/index.cjs`
- **破壊テストコード名**: 一時スクラッチ `adversarial_qa.cjs`（検証終了後削除済み）
- **実行コマンド**: `pnpm test`, `node "<scratch>/adversarial_qa.cjs"`
- **実行判定**: バグ検出（Red / 落とせた）（全 17 ケース中 15 件バグ検出）
- **実行ログ要約**:

```text
CLJS Tests: 19 tests, 627 assertions passed, 0 failed, 0 errors.
Node Tests: 4 passed, 0 failed, 0 skipped.
src/main/ coverage: 94.44% Stmts | 73.11% Branch (ipc.cljs 75.00%, storage.cljs 72.72%)
Adversarial QA: Total 17, Bugs detected 15 (ATK-01..ATK-12, ATK-14, ATK-16, ATK-17), Robust 2 (ATK-13, ATK-15)
- Queue deadlock & .tmp leak on log-fn throw / NaN now-fn / null reject / sync mkdir throw
- Existing .bak overwritten on EACCES; reset-workspace seed-write failure loses dataPath & omits backupPath
- Concurrent reset TOCTOU & save/reset overwrite race
- Object.create(null) dropped by ipc/payload->opts; invalid reset reason executes destructive reset
- ipc/safe-handle & load-workspace crash on null error / log-fn throw; 2-arity register-handlers! TypeError
```

---

## 3. 指摘事項

### 指摘1: `storage.cljs` 書込キューのデッドロック・`.tmp` リーク・`emit-log!` / 非 Error 例外未捕捉拒否

- **内容**: `ATK-01`, `ATK-02`, `ATK-03`, `ATK-11`, `ATK-14`, `ATK-16` で検出された同期例外・`emit-log!` 例外・`NaN` 時刻・`nil` エラーによるデッドロックと `.tmp` 残存を修正する。
- **重要度**: Critical
- **対応方針**: 採用
- **理由**: `design.md` L114 の耐障害契約に必須のため。
- **対応コミット**: Group 3 Cycle 2 修正で対応

### 指摘2: `reset-workspace` のキューバイパス競合・`.bak` 上書き破壊・シード書込失敗時ファイル喪失

- **内容**: `ATK-04`, `ATK-05`, `ATK-06`, `ATK-12` のキュー直列化統合・`ENOENT` 限定 `.bak` 探索・シード書込失敗時の `.bak` ロールバック復元（復元失敗時は `:backup-path` 明示返却）を実装する。
- **重要度**: Critical
- **対応方針**: 採用
- **理由**: 非破壊復旧契約のデータ保全に直結するため。
- **対応コミット**: Group 3 Cycle 2 修正で対応

### 指摘3: `ipc.cljs` と `preload/index.cjs` の境界不整合・無検証リセット・`safe-handle` クラッシュ

- **内容**: `ATK-07`, `ATK-08`, `ATK-09`, `ATK-10`, `ATK-17` の `Object.create(null)` 許容、非プレーンペイロード・不正 `reason` 拒否、`safe-handle` 安全化、2 引数 `register-handlers!` ガードを修正する。
- **重要度**: Major
- **対応方針**: 採用
- **理由**: IPC 防衛境界の堅牢化のため。
- **対応コミット**: Group 3 Cycle 2 修正で対応

### 指摘4: `main_storage_ipc_test.cljs` の偽グリーン分岐・甘いアサーション・グローバル書き換え解消

- **内容**: `IT-02` の `Promise.race` 偽グリーン分岐削除・`r1`/`r2` `:revision` 検証追加、具体アサーション厳密化、`IT-04` の `js/console.error` モンキーパッチ解消を行う。
- **重要度**: Major
- **対応方針**: 採用
- **理由**: ミューテーション耐性と決定論的テスト再現性確保のため。
- **対応コミット**: Group 3 Cycle 2 修正で対応

### 指摘5: `src/main/` C1 カバレッジ 73.11% 未達および境界・破壊回帰テスト追加

- **内容**: `main_storage_ipc_test.cljs` と `preload.test.cjs` に未カバー分岐および全 15 件の破壊テスト回帰ケースを追加し `src/main/` C1 85%+ を達成する。
- **重要度**: Major
- **対応方針**: 採用
- **理由**: Gate 2 のカバレッジ基準達成のため。
- **対応コミット**: Group 3 Cycle 2 修正で対応

---

## 4. 判定

- **LGTM**: false
- **条件付きLGTM**: なし
- **保留指摘（申し送り）**: なし
- **解消済み保留タグ**: なし
- **次のアクション**: 対応後再レビュー


---

# レビュー記録: mvp-foundation-list-kanban / apply / group-3 / cycle-2 (se)

- **日時**: 2026-12-14
- **フェーズ**: apply
- **タスク**: Group 3 Cycle 2 (L3 耐障害・IPC 設計整合確認)
- **レビュアー**: se
- **使用プロトコル**: openspec/templates/checklist_apply_impl.md (L3 設計整合)
- **対象成果物**: `src/main/eiskubrix/main/{storage,ipc,core}.cljs`, `src/preload/index.cjs`, `test/integration/eiskubrix/main_storage_ipc_test.cljs`

---

## 1. 挑戦的設問への回答（担当セクションのみ）

### 設問1: Cycle 1 指摘 1〜5 の解消確認

- **確認内容・回答**:
  `write-atomic!`・`run-queue-loop!` の同期/非同期例外補償と `.tmp` 先行掃除、`save-workspace` と `reset-workspace` の直列 `:queue` 統一および `rollback-backup!`、`find-unique-backup-path` の `:stat` + `ENOENT` 限定＆上限 1000、`safe-name`/`safe-error-code`/`safe-error-message`、`ipc/parse-payload` の `Object.create(null)` 許容・非プレーン拒否、`core/resolve-data-dir` の `str/trim`＋`path/resolve`、異常系回帰テスト網羅の全件解消を確認した。
- **確認根拠**: `src/main/eiskubrix/main/storage.cljs` L9-339, `src/main/eiskubrix/main/ipc.cljs` L5-88, `src/main/eiskubrix/main/core.cljs` L9-68, `test/integration/eiskubrix/main_storage_ipc_test.cljs` L604-1164

---

## 2. Adversarial QA（破壊テスト実行結果）※Apply実装レビュー時のみ

対象外（QA Reviewer 担当）

---

## 3. 指摘事項

なし（理由: Cycle 1 指摘 1〜5 の全件解消および L3 耐障害・設計整合を確認済み。`[HOLD-02]` は継続保留）

---

## 4. 判定

- **LGTM**: true
- **条件付きLGTM**: なし
- **保留指摘（申し送り）**: [HOLD-02] `main` ビルドの `.shadow-cljs` ランタイム依存および `src/preload/index.cjs` 相対参照の将来パッケージ化対応
- **解消済み保留タグ**: なし
- **次のアクション**: 他ロール承認後に Gate 2 へ

---

# レビュー記録: mvp-foundation-list-kanban / apply / group-3 / cycle-2 (pg)

- **日時**: 2026-12-14
- **フェーズ**: apply
- **タスク**: Group 3 Cycle 2
- **レビュアー**: pg
- **使用プロトコル**: openspec/templates/checklist_apply_impl.md (§2, §3)
- **対象成果物**: `src/main/eiskubrix/main/storage.cljs`, `src/main/eiskubrix/main/ipc.cljs`, `src/main/eiskubrix/main/core.cljs`

---

## 1. 挑戦的設問への回答（担当セクションのみ）

### 設問1（§2 & §3）: Cycle 1 指摘解消確認および仕様整合検証

- **確認内容・回答**:
  `test_plan.md` L69-77 テーブル B（`DT-10`/`DT-11`）と `decode-loaded-edn` の整合を確認。書込キューロック解放補償、`reset-workspace` キュー統合・ロールバック、`find-unique-backup-path` `:stat`+`ENOENT` 限定、`safe-unlink!` 非 `ENOENT` ログ、`parse-payload` `Object.create(null)` 許容・非プレーン拒否、コード削減（`format-backup-ts`, `fail-result`, `run!` テーブル駆動, `storage/emit-log!` 統一）の全件解消を確認した。
- **確認根拠**: `openspec/changes/mvp-foundation-list-kanban/test_plan.md` L69-77, `src/main/eiskubrix/main/{storage,ipc,core}.cljs`

---

## 2. Adversarial QA（破壊テスト実行結果）※Apply実装レビュー時のみ

対象外（QA Reviewer 担当）

---

## 3. 指摘事項

なし（理由: Cycle 1 指摘の全件解消・仕様整合・コード品質基準達成を確認済み）

---

## 4. 判定

- **LGTM**: true
- **条件付きLGTM**: なし
- **保留指摘（申し送り）**: なし
- **解消済み保留タグ**: なし
- **次のアクション**: 次グループへ

---

# レビュー記録: mvp-foundation-list-kanban / apply / group-3 / cycle-2 (qa)

- **日時**: 2026-12-14
- **フェーズ**: apply
- **タスク**: Group 3 Cycle 2
- **レビュアー**: qa
- **使用プロトコル**: openspec/templates/checklist_apply_impl.md (§1), checklist_apply_test.md
- **対象成果物**: `src/main/eiskubrix/main/{storage,ipc,core}.cljs`, `src/preload/index.cjs`, `test/integration/eiskubrix/main_storage_ipc_test.cljs`, `test/unit/preload.test.cjs`

---

## 1. 挑戦的設問への回答（担当セクションのみ）

### 設問1（§1〜§4）: Cycle 1 破壊テスト 17 件全解消確認および新規境界 3 点検出

- **確認内容・回答**:
  Cycle 1 の全 17 破壊テスト（バグ 15 件含む）はすべて堅牢化を確認、偽グリーン分岐・甘いアサーション・フレーキー要因も解消し `src/main/` C0 96.25% / C1 85.35% を達成した。一方、新規境界攻撃で `Object.create(null)` のエラー値に対する `(str err)` の `TypeError: Cannot convert object to primitive value`（`ATK-18a`, `ATK-18c`）および非安全整数 `1e20` の `revision` 通過（`ATK-23`）、ならびに `save->reset->save` 混合キュー・`max-backup-attempts` 打ち切りの未カバー分岐を検出した。
- **確認根拠**: `src/main/eiskubrix/main/storage.cljs` L14-35, L146, L168-172, L281, L311, `src/main/eiskubrix/main/ipc.cljs` L68, `test/TestResults/coverage/lcov.info`

---

## 2. Adversarial QA（破壊テスト実行結果）※Apply実装レビュー時のみ

- **対象関数/モジュール**: `eiskubrix.main.storage`, `eiskubrix.main.ipc`, `src/preload/index.cjs`
- **破壊テストコード名**: 一時スクラッチ `adversarial_qa_cycle2.cjs`（実行後削除済み）
- **実行コマンド**: `pnpm test`, `node "<scratch>/adversarial_qa_cycle2.cjs"`
- **実行判定**: バグ検出（Red / 落とせた）（30 ケース中 Cycle 1 含む 27 件堅牢、新規 3 件検出）
- **実行ログ要約**:

```text
CLJS Tests: 24 tests, 808 assertions passed; Node Tests: 6 passed.
src/main/ coverage: 96.25% Stmts | 85.35% Branch (ipc.cljs 86.95%, storage.cljs 85.07%)
Adversarial QA Cycle 2: Total 30, Robust 27 (ATK-01..ATK-17 all robust), Bugs detected 3:
- ATK-18a/ATK-18c: Object.create(null) error throws TypeError in safe-error-message/safe-name (Cannot convert object to primitive value)
- ATK-23: save-workspace accepts unsafe integer revision 1e20
```

---

## 3. 指摘事項

### 指摘1: `safe-error-message` / `safe-name` が `Object.create(null)` 等で `TypeError` を投げ `load-workspace`・`ipc/safe-handle` が未捕捉 reject で落ちる

- **内容**: `storage.cljs` L19 (`safe-name`)・L34 (`safe-error-message`) の無ガード `(str ...)` を `try/catch` で保護し、文字列化不能オブジェクト（`Object.create(null)` 等）でクラッシュしないようにする。
- **重要度**: Major
- **対応方針**: 採用
- **理由**: 破壊テスト `ATK-18a`/`ATK-18c` で構造化 Result 契約破綻を確認したため。
- **対応コミット**: Group 3 Cycle 3 修正で対応

### 指摘2: `save-workspace` の `revision` 検証が非安全整数（`1e20` 等）を許容する

- **内容**: `storage.cljs` L311 で `(js/Number.isSafeInteger revision)` を併用し非安全整数を拒否する。
- **重要度**: Minor
- **対応方針**: 採用
- **理由**: リビジョン単調性・照合精度を保証するため。
- **対応コミット**: Group 3 Cycle 3 修正で対応

### 指摘3: テストの残存未カバー境界（`Object.create(null)` エラー、`1e20`、`save->reset->save` 混合キュー、`max-backup-attempts` 上限）追加

- **内容**: 上記 4 境界の回帰テストを `main_storage_ipc_test.cljs` に追加する。
- **重要度**: Minor
- **対応方針**: 採用
- **理由**: 再発防止とミューテーション耐性向上のため。
- **対応コミット**: Group 3 Cycle 3 修正で対応

---

## 4. 判定

- **LGTM**: false
- **条件付きLGTM**: なし
- **保留指摘（申し送り）**: なし
- **解消済み保留タグ**: なし
- **次のアクション**: Cycle 3 再レビュー（qa-reviewer のみ）


---

# レビュー記録: mvp-foundation-list-kanban / apply / group-3 / cycle-3 (qa)

- **日時**: 2026-12-14
- **フェーズ**: apply
- **タスク**: Group 3 Cycle 3
- **レビュアー**: qa
- **使用プロトコル**: openspec/templates/checklist_apply_impl.md (§1), checklist_apply_test.md
- **対象成果物**: `src/main/eiskubrix/main/storage.cljs`, `test/integration/eiskubrix/main_storage_ipc_test.cljs`

---

## 1. 挑戦的設問への回答（担当セクションのみ）

### 設問1（§1〜§4）: Cycle 2 指摘 1〜3 の解消確認

- **確認内容・回答**:
  `safe-stringify` 保護（`Object.create(null)` および `toString` 例外オブジェクト耐性）、`(js/Number.isSafeInteger revision)` による非安全整数拒否、混合キュー `save->reset->save` バリア、および `:max-backup-attempts 3` 上限打ち切りのすべてが適切に修正・回帰テスト化され、`src/main/` C0 96.79% / C1 86.66% を達成したことを確認した。
- **確認根拠**: `src/main/eiskubrix/main/storage.cljs` L14-41, L56-65, L172-194, L316-323, `test/integration/eiskubrix/main_storage_ipc_test.cljs` L627-654, L853-887, L1186-1276

---

## 2. Adversarial QA（破壊テスト実行結果）※Apply実装レビュー時のみ

- **対象関数/モジュール**: `eiskubrix.main.storage`, `eiskubrix.main.ipc`, `src/preload/index.cjs`
- **破壊テストコード名**: 一時スクラッチ `adversarial_qa_cycle3.cjs`（実行後削除済み）
- **実行コマンド**: `pnpm test`, `node "<scratch>/adversarial_qa_cycle3.cjs"`
- **実行判定**: 堅牢性確認（Green / 落とせず）（全 10 ケース 0 件バグ検出）
- **実行ログ要約**:

```text
CLJS Tests: 25 tests, 841 assertions passed, 0 failed, 0 errors.
Node Tests: 6 tests, 6 passed, 0 failed, 0 skipped.
src/main/ coverage: 96.79% Stmts | 86.66% Branch (ipc.cljs 86.95%, storage.cljs 86.61%)
Adversarial QA Cycle 3: Total 10, Bugs detected 0, Robust 10 (ATK-01, ATK-04, ATK-18a/b/c/e, ATK-20, ATK-21, ATK-23, ATK-29)
```

---

## 3. 指摘事項

なし（理由: Cycle 2 指摘 1〜3 の全件解消・Adversarial QA 全 10 ケース堅牢性確認・C0 96.79% / C1 86.66% 達成を確認済み）

---

## 4. 判定

- **LGTM**: true
- **条件付きLGTM**: なし
- **保留指摘（申し送り）**: なし
- **解消済み保留タグ**: なし
- **次のアクション**: Gate 2 通過・コミット後、Group 4 へ


---

# レビュー記録: mvp-foundation-list-kanban / apply / group-4 / cycle-1 (pg)

- **日時**: 2026-12-14
- **フェーズ**: apply
- **タスク**: Group 4 (Replicant UI — Obsidian Spatial Minimal・4 機能ビュー)
- **レビュアー**: pg
- **使用プロトコル**: openspec/templates/checklist_apply_impl.md (§2, §3)
- **対象成果物**: `src/renderer/eiskubrix/renderer/{state,actions,core}.cljs`, `src/renderer/eiskubrix/renderer/views/{root,list_view,kanban_view,labels_view,modals}.cljs`, `src/renderer/styles/app.css`

---

## 1. 挑戦的設問への回答（担当セクションのみ）

### 設問1（§2-1 & §2-2）: 暗黙の前提・例外握りつぶし

- **確認内容・回答**:
  (1) `reset-workspace!` の `when-let` による EDN 復元エラー無言黙殺、および `open-data-folder!` の `(false? ...)` 判定による `nil`/`{}` 応答黙殺・`err-msg` の空文字未フォールバック、(2) `apply-ready-db` が `:save-state` の `:revision` を `0` へリセットすることによる旧セッション遅延保存応答との競合（`:epoch` 欠如）、(3) `normalize-task-field` の即時数値パースによる `<input type="number">` での `-1` 等手入力阻害、(4) `hidden-created` 通知のカンバンビュー未対応およびビュー別可視判定不整合、(5) モーダル連打時の `:modal :type` ガード欠如、`kanban_view` の `:dragover`/`:drop` 二重登録、`core.cljs` の API メソッド確認不足を検出した。
- **確認根拠**: `src/renderer/eiskubrix/renderer/actions.cljs` L22-27, L103-200, L351-365, L396-417, L452-470, `src/renderer/eiskubrix/renderer/views/{kanban_view,list_view,modals}.cljs`, `src/renderer/eiskubrix/renderer/core.cljs` L78

### 設問2（§3-1 & §3-2）: 30%コード削減・簡素化および Tailwind v4 チェック

- **確認内容・回答**:
  Tailwind CSS v4 動的クラス結合は 0 件（完全準拠）。コード削減案として、`actions.cljs` の 38 個の 5 引数 `act-*` 関数＋`action-handlers` 二重定義を `commit-tx` 共通化と簡潔ディスパッチへ集約し、View 群の重複静的クラス配列・ラベルチップ・ラベルフィルタトグル・削除確認モーダル・方向ボタンを `views/ui.cljs` 共有部品へ統合することで約 30% 削減可能。
- **確認根拠**: `src/renderer/eiskubrix/renderer/actions.cljs` L77-337, `src/renderer/eiskubrix/renderer/views/*.cljs`

---

## 2. Adversarial QA（破壊テスト実行結果）※Apply実装レビュー時のみ

対象外（QA Reviewer 担当）

---

## 3. 指摘事項

### 指摘1: `reset-workspace!` / `open-data-folder!` におけるエラー握りつぶしの修正

- **内容**: `reset-workspace!` の `codec/edn->db` 失敗時に `:recovery` へエラー反映し、`open-data-folder!` は `(when-not (true? ...))` と `err-msg` 空白フォールバックへ修正する。
- **重要度**: Critical
- **対応方針**: 採用
- **理由**: 復旧導線での異常隠蔽による UI 無反応を防ぐため。
- **対応コミット**: Group 4 Cycle 2 修正で対応

### 指摘2: リロード/リセット時の `:save-state` 世代競合（`:epoch` 導入）

- **内容**: `:save-state` に `:epoch` を導入し `apply-ready-db` でインクリメント、応答到着時に世代不一致なら無視する。
- **重要度**: Major
- **対応方針**: 採用
- **理由**: 旧ワークスペース遅延保存応答による新セッション汚染・`:saving` 固着を防ぐため。
- **対応コミット**: Group 4 Cycle 2 修正で対応

### 指摘3: 座標入力の送信時パース化による手入力破壊解消

- **内容**: `:modal/set-task-field` では入力文字列を保持し、送信時の `build-task-input` で数値パースする。
- **重要度**: Major
- **対応方針**: 採用
- **理由**: `-1` 等のキーボード入力途中で入力文字が消去される問題を防ぐため。
- **対応コミット**: Group 4 Cycle 2 修正で対応

### 指摘4: `hidden-created` 通知のカンバンビュー対応およびビュー別可視判定の整合

- **内容**: `kanban_view.cljs` でも `hidden-created-notice` を描画し、`:kanban` ビュー時は `[:keyword :label-ids]` で可視判定する。
- **重要度**: Major
- **対応方針**: 採用
- **理由**: カンバン作成時のフィードバック欠落とリスト遷移時の誤通知を防ぐため。
- **対応コミット**: Group 4 Cycle 2 修正で対応

### 指摘5: モーダル連打ガード、D&D `dragover`/`drop` 二重発火解消、および API メソッド検証追加

- **内容**: 全モーダル操作の先頭で `:modal :type` を検証、`kanban_view` の重複 `:dragover`/`:drop` を `dropzone` へ一本化、`core.cljs` で必須 API メソッドを検証する。
- **重要度**: Minor
- **対応方針**: 採用
- **理由**: 二重クリック耐性・D&D 整合・IPC 防御強化のため。
- **対応コミット**: Group 4 Cycle 2 修正で対応

### 指摘6: `actions.cljs` のハンドラ集約と View 群の共有部品化（約 30% 削減）

- **内容**: `commit-tx` 共通化、`views/ui.cljs` による共有静的クラス・ラベルチップ・削除確認ダイアログ・方向ボタン `mapv` 化を行う。
- **重要度**: Suggestion
- **対応方針**: 採用
- **理由**: コード量削減と保守性向上のため。
- **対応コミット**: Group 4 Cycle 2 修正で対応

---

## 4. 判定

- **LGTM**: false
- **条件付きLGTM**: なし
- **保留指摘（申し送り）**: なし
- **解消済み保留タグ**: なし
- **次のアクション**: 対応後再レビュー

---

# レビュー記録: mvp-foundation-list-kanban / apply / group-4 / cycle-1 (qa)

- **日時**: 2026-12-14
- **フェーズ**: apply
- **タスク**: Group 4 (Replicant UI・コア E2E 2 本)
- **レビュアー**: qa
- **使用プロトコル**: openspec/templates/checklist_apply_impl.md (§1), checklist_apply_test.md
- **対象成果物**: `src/renderer/eiskubrix/renderer/{state,actions,core}.cljs`, `src/renderer/eiskubrix/renderer/views/{root,list_view,kanban_view,labels_view,modals}.cljs`, `test/unit/eiskubrix/renderer_ui_test.cljs`, `test/e2e/{smoke,e2e-01-workspace-flows,e2e-02-recovery-and-retry}.spec.mjs`

---

## 1. 挑戦的設問への回答（担当セクションのみ）

### 設問1（§1〜§4）: テスト品質・ミューテーション死角・E2E 待機・破壊テスト結果

- **確認内容・回答**:
  期待値計算のコピペ型トートロジーはなくモック境界も適切だが、(1) フィルタ中カンバン移動の `:visible-task-ids` 検証・タスクバリデーション具体的 `:code`/`:field`・`apply-save-result` 部分成功 `:saving` 維持分岐の死角、(2) `e2e-01` の `btn-reset-filters` 実クリック・タスク/ラベル編集削除・再起動後属性復元・`app.close()` 前の `"Offline • Saved"` 待機不足、(3) `e2e-02` の読込時 OS I/O エラーシナリオ不足を検出した。さらに Adversarial QA で 10 ケース中 9 件のバグ（ソート値不正クラッシュ、モーダル二重/異種送信汚染、リロード後保存世代競合・`reset-workspace!` サイレント失敗・`:api nil` 同期例外、`delete-task`/`delete-label` モーダルエラー非描画）を検出した。
- **確認根拠**: `src/renderer/eiskubrix/renderer/actions.cljs`, `src/renderer/eiskubrix/renderer/views/{list_view,modals}.cljs`, `test/unit/eiskubrix/renderer_ui_test.cljs`, `test/e2e/{e2e-01-workspace-flows,e2e-02-recovery-and-retry}.spec.mjs`

---

## 2. Adversarial QA（破壊テスト実行結果）※Apply実装レビュー時のみ

- **対象関数/モジュール**: `eiskubrix.renderer.actions`, `eiskubrix.renderer.views.{list-view,modals}`
- **破壊テストコード名**: 一時スクラッチ `adversarial-qa-group4.mjs`（実行後削除済み・`exists: false`）
- **実行コマンド**: `pnpm test`, `node "<scratch>/adversarial-qa-group4.mjs"`
- **実行判定**: バグ検出（Red / 落とせた）（全 10 ケース中 9 件検出）
- **実行ログ要約**:

```text
CLJS Tests: 36 tests, 1206 assertions passed; Node Tests: 6 passed.
c8 All files: 98.76% Stmts | 89.26% Branch
Adversarial QA Group 4: total=10, red=9, green=1
- ATK-01a/b: filter/set-sort-by nil & set-sort-dir 123 -> list-view/render throws Doesn't support name
- ATK-02a/b: Double/cross-modal submit mutates :modal into broken {:error ...} map
- ATK-03a/b/c: Stale save failure overwrites reloaded workspace; reset-workspace! drops corrupt EDN decode error; {:api nil} throws sync TypeError leaving :saving stuck
- ATK-04a/b: modals/render omits :error for :delete-task and :delete-label modals
- ATK-05: Robustness guard check GREEN
```

---

## 3. 指摘事項

### 指摘1: `filter/set-sort-by` / `filter/set-sort-dir` 不正値での `list-view/render` クラッシュ（ATK-01a/b）

- **内容**: ソート項目・方向を許可セットでホワイトリスト検証し、`list_view.cljs` でも nil-safe に描画する。
- **重要度**: Critical
- **対応方針**: 採用
- **理由**: UI 全体クラッシュに直結する破壊テスト失敗のため。
- **対応コミット**: Group 4 Cycle 2 修正で対応

### 指摘2: モーダル確定・フィールド操作の `:modal :type` ガード欠如（ATK-02a/b）

- **内容**: 全モーダル操作の先頭で `(:type (:modal state))` を検証し、非該当時は `no-effect` とする。
- **重要度**: Major
- **対応方針**: 採用
- **理由**: 二重送信・異種モーダル汚染を防ぐため。
- **対応コミット**: Group 4 Cycle 2 修正で対応

### 指摘3: `load-workspace!` / `reset-workspace!` と保存の世代競合・デコード失敗黙殺・IPC 同期例外（ATK-03a/b/c）

- **内容**: `:save-state` に `:epoch` を導入、`reset-workspace!` デコード失敗時の `:recovery` エラー反映、および全 IPC 呼出の非同期ラップ保護を実装する。
- **重要度**: Major
- **対応方針**: 採用
- **理由**: 非同期競合・復旧不能・`:saving` 固着を防ぐため。
- **対応コミット**: Group 4 Cycle 2 修正で対応

### 指摘4: `:delete-task` / `:delete-label` モーダルの `:error` 描画欠落（ATK-04a/b）

- **内容**: `modals.cljs` に `delete-task-error` / `delete-label-error` 描画を追加する。
- **重要度**: Major
- **対応方針**: 採用
- **理由**: 削除エラーがユーザーへ一切表示されないため。
- **対応コミット**: Group 4 Cycle 2 修正で対応

### 指摘5: 単体テストのミューテーション死角・E2E の保存待機および読込 I/O エラーシナリオ補強

- **内容**: `renderer_ui_test.cljs` にフィルタ中カンバン移動・具体的 `:code`/`:field`・部分成功 `:saving` 維持・ATK-01〜04 回帰を追加し、`e2e-01` に `btn-reset-filters` 実クリック・編集削除・属性復元・`"Offline • Saved"` 待機、`e2e-02` に読込時 OS I/O エラーシナリオを追加する。
- **重要度**: Major
- **対応方針**: 採用
- **理由**: ミューテーション耐性・フレーキー排除・全 17 Scenario 網羅のため。
- **対応コミット**: Group 4 Cycle 2 修正で対応

---

## 4. 判定

- **LGTM**: false
- **条件付きLGTM**: なし
- **保留指摘（申し送り）**: なし
- **解消済み保留タグ**: なし
- **次のアクション**: 対応後再レビュー


---

# レビュー記録: mvp-foundation-list-kanban / apply / group-4 / cycle-2 (pg)

- **日時**: 2026-12-14
- **フェーズ**: apply
- **タスク**: Group 4 Cycle 2
- **レビュアー**: pg
- **使用プロトコル**: openspec/templates/checklist_apply_impl.md (§2, §3)
- **対象成果物**: `src/renderer/eiskubrix/renderer/{state,actions,core}.cljs`, `src/renderer/eiskubrix/renderer/views/{ui,root,list_view,kanban_view,labels_view,modals}.cljs`, `src/renderer/styles/app.css`

---

## 1. 挑戦的設問への回答（担当セクションのみ）

### 設問1（§2 & §3）: Cycle 1 指摘 1〜6 の解消確認および Tailwind v4・コード削減確認

- **確認内容・回答**:
  `:save-state` の `:epoch` 導入による異世代応答遮断、座標入力の送信時パース化、`ui/hidden-created-banner` のカンバン対応とビュー別可視判定、`with-modal` による全モーダル `:type` ガード、`kanban_view` の重複 `:dragover`/`:drop` 一本化、`core.cljs` の 4 必須 API メソッド検証、`hydrate-or-recover`・`call-ipc`・`open-data-folder!` エラー表面化、および `views/ui.cljs` 新設による重複部品・静的クラス統一（Tailwind v4 動的クラス結合 0 件）のすべてが適切に解消されたことを確認した。
- **確認根拠**: `src/renderer/eiskubrix/renderer/{state,actions,core}.cljs`, `src/renderer/eiskubrix/renderer/views/{ui,root,list_view,kanban_view,labels_view,modals}.cljs`

---

## 2. Adversarial QA（破壊テスト実行結果）※Apply実装レビュー時のみ

対象外（QA Reviewer 担当）

---

## 3. 指摘事項

なし（理由: Cycle 1 指摘 1〜6 の全件解消・Tailwind v4 準拠・堅牢性・コード品質基準達成を確認済み）

---

## 4. 判定

- **LGTM**: true
- **条件付きLGTM**: なし
- **保留指摘（申し送り）**: なし
- **解消済み保留タグ**: なし
- **次のアクション**: Gate 2 通過・コミット後、Group 5（DoD・Verify）へ

---

# レビュー記録: mvp-foundation-list-kanban / apply / group-4 / cycle-2 (qa)

- **日時**: 2026-12-14
- **フェーズ**: apply
- **タスク**: Group 4 Cycle 2
- **レビュアー**: qa
- **使用プロトコル**: openspec/templates/checklist_apply_impl.md (§1), checklist_apply_test.md
- **対象成果物**: `src/renderer/eiskubrix/renderer/{state,actions,core}.cljs`, `src/renderer/eiskubrix/renderer/views/{ui,root,list_view,kanban_view,labels_view,modals}.cljs`, `test/unit/eiskubrix/renderer_ui_test.cljs`, `test/e2e/{smoke,e2e-01-workspace-flows,e2e-02-recovery-and-retry}.spec.mjs`

---

## 1. 挑戦的設問への回答（担当セクションのみ）

### 設問1（§1〜§4）: Cycle 1 指摘 1〜5 の解消およびミューテーション・フレーキー確認

- **確認内容・回答**:
  `renderer_ui_test.cljs` の全 7 種不正タスク入力 `:code`/`:field` 検証・フィルタ有効時カンバン移動 `:visible-task-ids` 伝搬・`delete-task-error`/`delete-label-error` 描画・部分保存 `:saving` 維持・`ATK-01`〜`04` 回帰、および `e2e-01` の `btn-reset-filters` 実クリック・編集削除・属性復元・`"Offline • Saved"` 待機・最後 1 列単一期待、`e2e-02` の Part 4 読込時 OS I/O エラーシナリオ追加のすべてを確認した。トートロジー・ミューテーション死角・フレーキー要因はいずれも解消済み。
- **確認根拠**: `test/unit/eiskubrix/renderer_ui_test.cljs` L1120-1343, `test/e2e/e2e-01-workspace-flows.spec.mjs` L58-315, `test/e2e/e2e-02-recovery-and-retry.spec.mjs` L156-189

---

## 2. Adversarial QA（破壊テスト実行結果）※Apply実装レビュー時のみ

- **対象関数/モジュール**: `eiskubrix.renderer.{state,actions}`, `eiskubrix.renderer.views.{ui,root,list_view,kanban_view,labels_view,modals}`
- **破壊テストコード名**: 一時スクラッチ `adversarial-qa-group4-cycle2.mjs`（実行後削除済み・`exists: false`）
- **実行コマンド**: `pnpm test`, `node "<scratch>/adversarial-qa-group4-cycle2.mjs"`
- **実行判定**: 堅牢性確認（Green / 落とせず）（全 16 ケース 0 件バグ検出）
- **実行ログ要約**:

```text
CLJS Tests: 37 tests, 1327 assertions passed; Node Tests: 6 passed.
c8 All files: 97.82% Stmts | 89.54% Branch | 91.61% Funcs
Adversarial QA Group 4 Cycle 2: total=16, red=0, green=16
(ATK-01a/b, ATK-02a/b, ATK-03a/b/c, ATK-04a/b, ATK-05, ATK-06a/b all GREEN)
```

---

## 3. 指摘事項

なし（理由: Cycle 1 指摘 1〜5 の全件解消・Adversarial QA 全 16 ケース堅牢性確認・`src/renderer/` C0 91%〜100% / C1 85.71%〜100% 達成を確認済み）

---

## 4. 判定

- **LGTM**: true
- **条件付きLGTM**: なし
- **保留指摘（申し送り）**: なし
- **解消済み保留タグ**: なし
- **次のアクション**: Gate 2 通過・コミット後、Group 5（DoD・Verify）へ


---

# レビュー記録: mvp-foundation-list-kanban / apply-verify / group-5

- **日時**: 2026-12-14
- **フェーズ**: apply-verify
- **タスク**: Group 5 (Apply 完了時 Verify)
- **レビュアー**: se (se-reviewer)
- **使用プロトコル**: .agents/skills/sdd-apply/references/verify-fallback.md
- **対象成果物**: `openspec/changes/mvp-foundation-list-kanban/{.openspec.yaml,proposal.md,design.md,test_plan.md,tasks.md,reviews.md}`, `openspec/changes/mvp-foundation-list-kanban/specs/{local-persistence,task-management,kanban-board,label-management}/spec.md`, `openspec/specs/`, `src/{shared,main,preload,renderer}/`, `test/{unit,integration,e2e,runner}/`, `test/TestResults/{cljs-junit.xml,node-junit.xml,e2e-junit.xml,coverage/cobertura-coverage.xml,coverage/lcov.info}`

---

## 1. 挑戦的設問への回答（担当セクションのみ）

### 設問1: Completeness（網羅性：全タスク・全 4 仕様・全 17 Scenario および削除/リネーム要件の検証）

- **確認内容・回答**:
  `tasks.md` の Group 1〜4（`1.1`〜`4.3`）はすべて `[x]` 完了済み、`5.1`（DoD 一括検証）はコミット `a203820` 上でエビデンス出力まで完了、`5.2` は本 `apply-verify` の `LGTM: true` および Gate 2 通過後に `[x]` 更新予定であることを確認した。4 仕様（`local-persistence`, `task-management`, `kanban-board`, `label-management`）の全 11 要件・全 17 Scenario はすべて実装および単体・結合・E2E テストへ漏れなくマッピングされている。`REMOVED` / `RENAMED` 要件の残存は 0 件。
- **確認根拠**: `openspec/changes/mvp-foundation-list-kanban/tasks.md` L1-34, `openspec/changes/mvp-foundation-list-kanban/specs/*/spec.md`

### 設問2: Correctness（正確性：実装マッピング・DoD 基準・C0/C1/C2・JUnit XML・Skip 0 件の検証）

- **確認内容・回答**:
  JUnit XML 3 件（`cljs-junit.xml` 37 tests, `node-junit.xml` 6 tests, `e2e-junit.xml` 3 tests — いずれも failures 0 / errors 0 / skipped 0）と `c8` カバレッジ実測値（All files C0 97.82% / C1 89.54%、`src/shared/` C0 98.50% / C1 87.97%、`src/main/` C0 96.79% / C1 86.66%、`src/preload/` 100%/100%、`src/renderer/` C0 96.64%〜98.25% / C1 90.90%〜91.98%）、C2 デシジョンテーブル `DT-01`〜`DT-18` 100% 網羅、skip・空 `catch` 0 件を直接照合して基準達成を確認した。
- **確認根拠**: `test/TestResults/{cljs-junit.xml,node-junit.xml,e2e-junit.xml}`, `test/TestResults/coverage/{cobertura-coverage.xml,lcov.info}`, `test/unit/eiskubrix/shared_domain_test.cljs`, `test/integration/eiskubrix/main_storage_ipc_test.cljs`

### 設問3: Coherence（一貫性：`design.md` アーキテクチャ・IPC 契約・EDN パーサ・`sandbox: true`・Tailwind v4 規約との整合）

- **確認内容・回答**:
  `cljs.tools.reader.edn/read`（`{:eof ::eof :readers {} :default nil}`）＋ `schema/validate-snapshot` 投入前検証、`sandbox: true, contextIsolation: true, nodeIntegration: false`・`will-navigate`/`setWindowOpenHandler`・純粋 `electron` Preload・厳格 CSP、IPC 4 チャネル契約・直列合流キュー・`stderr` 構造化 JSON 診断・Renderer `:epoch`/`:revision` 照合、および Tailwind CSS v4 静的クラスリテラル規約（動的結合 0 件）のすべてが `design.md` と一貫していることを確認した。
- **確認根拠**: `src/shared/eiskubrix/shared/{codec,schema}.cljs`, `src/main/eiskubrix/main/{core,ipc,storage}.cljs`, `src/preload/index.cjs`, `src/renderer/index.html`, `src/renderer/styles/app.css`, `src/renderer/eiskubrix/renderer/actions.cljs`

### 設問4: メイン仕様 SSoT 整合とロールバック安全性

- **確認内容・回答**:
  `openspec/specs/` はグリーンフィールド（`.gitkeep` のみ）であり既存恒久仕様との競合なし。トピックブランチ上の新規構築のため障害時は `git revert` でデータ・仕様を破壊せず安全に巻き戻せる。ユーザーデータも非破壊検疫・一意 `.tmp`→`rename`・重複回避 `.bak` 退避＋ロールバック復元により保全性が担保されている。
- **確認根拠**: `openspec/specs/.gitkeep`, `openspec/changes/mvp-foundation-list-kanban/{proposal.md,design.md}`, `src/main/eiskubrix/main/storage.cljs`

---

## 2. Adversarial QA（破壊テスト実行結果）※Apply実装レビュー時のみ

対象外（Apply 完了時 Verify フェーズのため。Group 1〜4 すべての Adversarial QA 記録は `reviews.md` 内で堅牢性確認済み）

---

## 3. 指摘事項

なし（理由: `.agents/skills/sdd-apply/references/verify-fallback.md` の全 4 観点において CRITICAL・WARNING・Not verified 該当事項 0 件。既存の保留申し送り `[HOLD-01]` および `[HOLD-02]` を次段へ継続引き継ぎとする）

---

## 4. 判定

- **LGTM**: true
- **条件付きLGTM**: なし
- **保留指摘（申し送り）**: [HOLD-01] Post-MVP 運用硬化項目（ファイルログローテーション・二重起動排他ロック・ウィンドウ終了時確認ダイアログ・5.5s 遅延ゾンビ I/O テスト） / [HOLD-02] `main` ビルドの `.shadow-cljs` ランタイム依存および `src/preload/index.cjs` 相対参照の将来パッケージ化対応
- **解消済み保留タグ**: なし
- **次のアクション**: Gate 2 通過・tasks.md Group 5 [x] 更新後、UAT へ


---

# レビュー記録: mvp-foundation-list-kanban / apply / uat-fix-cycle-1 (pg)

- **日時**: 2026-12-15
- **フェーズ**: apply
- **タスク**: UAT 指摘修正（4 件）
- **レビュアー**: pg
- **使用プロトコル**: openspec/templates/checklist_apply_impl.md (§2, §3)
- **対象成果物**: `src/renderer/eiskubrix/renderer/{state,actions,core}.cljs`, `src/renderer/eiskubrix/renderer/views/{modals,list_view}.cljs`, `src/renderer/styles/app.css`

---

## 1. 挑戦的設問への回答（担当セクションのみ）

### 設問1（§2 & §3）: UAT 修正 4 件の前提・例外・Tailwind v4・簡素化検証

- **確認内容・回答**:
  12 色パレット `suggest-label-color` のフォールバック保証、`format-timestamp` の `nil`/非文字列/`NaN` ガード、全 `<select>` の `<option :selected>` 明示、`input-task-due` `:type "date"`＋ベストエフォート `showPicker()`、および Tailwind v4 動的クラス結合 0 件とソート選択肢のデータ駆動整理を確認した。
- **確認根拠**: `src/renderer/eiskubrix/renderer/{state,actions,core}.cljs`, `src/renderer/eiskubrix/renderer/views/{modals,list_view}.cljs`, `src/renderer/styles/app.css`

---

## 2. Adversarial QA（破壊テスト実行結果）※Apply実装レビュー時のみ

対象外（QA Reviewer 担当）

---

## 3. 指摘事項

なし（理由: UAT 修正 4 件に暗黙の前提によるバグリスク・不適切な例外握りつぶし・Tailwind v4 違反・過剰抽象化なしを確認済み）

---

## 4. 判定

- **LGTM**: true
- **条件付きLGTM**: なし
- **保留指摘（申し送り）**: なし
- **解消済み保留タグ**: なし
- **次のアクション**: qa-reviewer 承認後にコミット・再 UAT へ

---

# レビュー記録: mvp-foundation-list-kanban / apply-verify / uat-fix-recheck

- **日時**: 2026-12-15
- **フェーズ**: apply-verify
- **タスク**: Group 5 (UAT 修正後 Apply 完了時 Verify 再確認)
- **レビュアー**: se (se-reviewer)
- **使用プロトコル**: .agents/skills/sdd-apply/references/verify-fallback.md
- **対象成果物**: `src/renderer/eiskubrix/renderer/{state,actions,core}.cljs`, `src/renderer/eiskubrix/renderer/views/{modals,list_view}.cljs`, `src/renderer/styles/app.css`, `test/unit/eiskubrix/renderer_ui_test.cljs`, `test/e2e/e2e-01-workspace-flows.spec.mjs`, `test/TestResults/`

---

## 1. 挑戦的設問への回答（担当セクションのみ）

### 設問1: Completeness / Correctness / Coherence / SSoT 整合とロールバック安全性

- **確認内容・回答**:
  UAT 指摘 4 件（`<input type="date">`＋`showPicker()`、全 `<option :selected>` 明示、12 色ランダム提案、作成・更新日時表示）が 4 仕様・`design.md`・`test_plan.md`・既存スキーマ/EDN/IPC 契約と完全に整合し、全テスト（CLJS 38 / Preload 6 / E2E 3）・カバレッジ（All files C0 97.87% / C1 89.79%）・SSoT 整合・ロールバック安全性を維持していることを確認した。
- **確認根拠**: `src/renderer/eiskubrix/renderer/`, `test/unit/eiskubrix/renderer_ui_test.cljs`, `test/e2e/e2e-01-workspace-flows.spec.mjs`, `test/TestResults/`

---

## 2. Adversarial QA（破壊テスト実行結果）※Apply実装レビュー時のみ

対象外（Apply 完了時 Verify 再確認フェーズのため）

---

## 3. 指摘事項

なし（理由: `.agents/skills/sdd-apply/references/verify-fallback.md` の全 4 観点で CRITICAL・WARNING・Not verified 0 件を確認済み。`[HOLD-01]`・`[HOLD-02]` 継続引き継ぎ）

---

## 4. 判定

- **LGTM**: true
- **条件付きLGTM**: なし
- **保留指摘（申し送り）**: [HOLD-01] Post-MVP 運用硬化項目（ファイルログローテーション・二重起動排他ロック・ウィンドウ終了時確認ダイアログ・5.5s 遅延ゾンビ I/O テスト） / [HOLD-02] `main` ビルドの `.shadow-cljs` ランタイム依存および `src/preload/index.cjs` 相対参照の将来パッケージ化対応
- **解消済み保留タグ**: なし
- **次のアクション**: qa-reviewer 承認後にコミット・再 UAT 提示へ

---

# レビュー記録: mvp-foundation-list-kanban / apply / uat-fix-cycle-1 (qa)

- **日時**: 2026-12-15
- **フェーズ**: apply
- **タスク**: UAT 指摘修正（4 件）
- **レビュアー**: qa
- **使用プロトコル**: openspec/templates/checklist_apply_impl.md (§1), checklist_apply_test.md
- **対象成果物**: `src/renderer/eiskubrix/renderer/{state,actions,core}.cljs`, `src/renderer/eiskubrix/renderer/views/{modals,list_view}.cljs`, `src/renderer/styles/app.css`, `test/unit/eiskubrix/renderer_ui_test.cljs`, `test/e2e/e2e-01-workspace-flows.spec.mjs`

---

## 1. 挑戦的設問への回答（担当セクションのみ）

### 設問1（§1〜§4）: UAT 修正テスト品質および破壊テスト結果

- **確認内容・回答**:
  トートロジーやフレーキー要因はなく `<option :selected>` や E2E の検証精度は良好。一方、Adversarial QA により `state/suggest-label-color` の非文字列 `prev-color`（`123`）・非関数 `:color-fn` での `TypeError` クラッシュ、および不正 `:color-fn` 返却時フォールバック分岐（`state.cljs` L49-50）・1 桁ゼロパディング境界のテスト不足を検出した。
- **確認根拠**: `src/renderer/eiskubrix/renderer/state.cljs` L36-69, `test/unit/eiskubrix/renderer_ui_test.cljs` L1358-1481

---

## 2. Adversarial QA（破壊テスト実行結果）※Apply実装レビュー時のみ

- **対象関数/モジュール**: `eiskubrix.renderer.state`, `eiskubrix.renderer.actions`, `eiskubrix.renderer.views.{modals,list_view}`
- **破壊テストコード名**: 一時スクラッチ `adversarial-qa-group4-uat.mjs`（実行後削除済み・`exists: false`）
- **実行コマンド**: `pnpm test`, `node "<scratch>/adversarial-qa-group4-uat.mjs"`
- **実行判定**: バグ検出（Red / 落とせた）（7 ケース中 2 件クラッシュ検出）
- **実行ログ要約**:

```text
CLJS Tests: 38 tests, 1375 assertions passed; Node Tests: 6 passed.
Adversarial QA UAT: total=7, red=2, green=5
- ATK-UAT-01b: suggest-label-color with prev-color=123 -> TypeError: s.toLowerCase is not a function
- ATK-UAT-01d: suggest-label-color with non-fn :color-fn -> TypeError: cf.call is not a function
```

---

## 3. 指摘事項

### 指摘1: `state/suggest-label-color` の `prev-color` 非文字列・`:color-fn` 非関数ガード欠如（`ATK-UAT-01b`, `ATK-UAT-01d`）

- **内容**: `state.cljs` L39 を `(when (string? prev-color) (str/lower-case prev-color))`、L47-48 を `(when (fn? cf) ...)` へ修正する。
- **重要度**: Major
- **対応方針**: 採用
- **理由**: 破壊テストで `TypeError` クラッシュを検出したため。
- **対応コミット**: UAT 修正 Cycle 2 で対応

### 指摘2: `state/suggest-label-color` 不正 `:color-fn` 返却フォールバック・1 桁ゼロパディング境界テスト追加

- **内容**: `renderer_ui_test.cljs` に非文字列 `prev-color`・非関数/不正返却 `:color-fn` および `"2026-01-02T00:05:00.000Z"` ゼロパディング検証を追加する。
- **重要度**: Minor
- **対応方針**: 採用
- **理由**: `state.cljs` L49-50 カバレッジおよびミューテーション耐性補完のため。
- **対応コミット**: UAT 修正 Cycle 2 で対応

---

## 4. 判定

- **LGTM**: false
- **条件付きLGTM**: なし
- **保留指摘（申し送り）**: なし
- **解消済み保留タグ**: なし
- **次のアクション**: Cycle 2 再レビュー（qa-reviewer のみ）


---

# レビュー記録: mvp-foundation-list-kanban / apply / uat-fix-cycle-2 (qa)

- **日時**: 2026-12-15
- **フェーズ**: apply
- **タスク**: UAT 指摘修正 Cycle 2
- **レビュアー**: qa
- **使用プロトコル**: openspec/templates/checklist_apply_impl.md (§1), checklist_apply_test.md
- **対象成果物**: `src/renderer/eiskubrix/renderer/state.cljs`, `test/unit/eiskubrix/renderer_ui_test.cljs`

---

## 1. 挑戦的設問への回答（担当セクションのみ）

### 設問1（§1〜§4）: Cycle 1 指摘 1・2 の解消確認

- **確認内容・回答**:
  `state/suggest-label-color` の `(when (string? prev-color) ...)`・`(when (fn? cf) ...)` 型ガード、不正 `:color-fn` 返却フォールバックテスト、および 1 桁ゼロパディング境界（`"2026-01-02T00:05:00.000Z"`）の追加により、`state.cljs` C0 100% / C1 92.59%（全体 C0 97.87% / C1 89.94%）を達成しミューテーション死角が解消されたことを確認した。
- **確認根拠**: `src/renderer/eiskubrix/renderer/state.cljs` L36-70, `test/unit/eiskubrix/renderer_ui_test.cljs` L1394-1490

---

## 2. Adversarial QA（破壊テスト実行結果）※Apply実装レビュー時のみ

- **対象関数/モジュール**: `eiskubrix.renderer.state`, `eiskubrix.renderer.actions`, `eiskubrix.renderer.views.{modals,list_view}`
- **破壊テストコード名**: 一時スクラッチ `adversarial-qa-group4-uat-cycle2.mjs`（実行後削除済み・`exists: false`）
- **実行コマンド**: `pnpm test`, `node "<scratch>/adversarial-qa-group4-uat-cycle2.mjs"`
- **実行判定**: 堅牢性確認（Green / 落とせず）（全 8 ケース 0 件バグ検出）
- **実行ログ要約**:

```text
CLJS Tests: 38 tests, 1380 assertions passed; Node Tests: 6 passed.
c8 All files: 97.87% Stmts | 89.94% Branch (state.cljs: 100% Stmts | 92.59% Branch)
Adversarial QA UAT Cycle 2: total=8, red=0, green=8 (ATK-UAT-01a..e, ATK-UAT-02..04 all GREEN)
```

---

## 3. 指摘事項

なし（理由: Cycle 1 指摘 1・2 の全件解消および Adversarial QA 全 8 ケース堅牢性確認済み）

---

## 4. 判定

- **LGTM**: true
- **条件付きLGTM**: なし
- **保留指摘（申し送り）**: なし
- **解消済み保留タグ**: なし
- **次のアクション**: Gate 2 通過・コミット後、ユーザー再 UAT へ


---

# レビュー記録: mvp-foundation-list-kanban / apply-verify / group-5-final

- **日時**: 2026-12-15
- **フェーズ**: apply-verify
- **タスク**: Group 5 (最終コミット e397cc0 Apply 完了時 Verify)
- **レビュアー**: se (se-reviewer)
- **使用プロトコル**: .agents/skills/sdd-apply/references/verify-fallback.md
- **対象成果物**: `src/renderer/eiskubrix/renderer/state.cljs`, `test/unit/eiskubrix/renderer_ui_test.cljs`, `test/TestResults/{cljs-junit.xml,node-junit.xml,e2e-junit.xml,coverage/cobertura-coverage.xml,coverage/lcov.info}`, `openspec/changes/mvp-foundation-list-kanban/{tasks.md,reviews.md,specs/*/spec.md,design.md,test_plan.md}`, `openspec/specs/`

---

## 1. 挑戦的設問への回答（担当セクションのみ）

### 設問1: Completeness / Correctness / Coherence / SSoT 整合とロールバック安全性（コミット `e397cc0` 最終確認）

- **確認内容・回答**:
  コミット `e397cc0` の `state/suggest-label-color` 型ガード 2 行および回帰テスト 4 ケース追記を含め、`tasks.md` 全タスク `[x]`・4 仕様全 17 Scenario 網羅、最新 JUnit XML 3 件（CLJS 38 / Preload 6 / E2E 3 すべて failures 0 / errors 0 / skipped 0）、カバレッジ（All files C0 97.87% / C1 89.94%、`state.cljs` C0 100% / C1 92.59%）、`design.md`・`openspec/specs/` SSoT 整合、およびロールバック安全性のすべてを確認した。
- **確認根拠**: `src/renderer/eiskubrix/renderer/state.cljs` L36-51, `test/unit/eiskubrix/renderer_ui_test.cljs` L1415-1473, `test/TestResults/{cljs-junit.xml,node-junit.xml,e2e-junit.xml}`, `test/TestResults/coverage/{cobertura-coverage.xml,lcov.info}`

---

## 2. Adversarial QA（破壊テスト実行結果）※Apply実装レビュー時のみ

対象外（最終コミット `e397cc0` に対する Apply 完了時 Verify のため。`qa-reviewer` Cycle 2 で全 8 ケース堅牢性確認済み）

---

## 3. 指摘事項

なし（理由: コミット `e397cc0` を含む全成果物において `.agents/skills/sdd-apply/references/verify-fallback.md` の全 4 観点で CRITICAL・WARNING・Not verified 0 件を確認済み。`[HOLD-01]`・`[HOLD-02]` を `handover.md` へ引き継ぐ）

---

## 4. 判定

- **LGTM**: true
- **条件付きLGTM**: なし
- **保留指摘（申し送り）**: [HOLD-01] Post-MVP 運用硬化項目（ファイルログローテーション・二重起動排他ロック・ウィンドウ終了時確認ダイアログ・5.5s 遅延ゾンビ I/O テスト） / [HOLD-02] `main` ビルドの `.shadow-cljs` ランタイム依存および `src/preload/index.cjs` 相対参照の将来パッケージ化対応
- **解消済み保留タグ**: なし
- **次のアクション**: Gate 3 検証・`openspec archive`・PR 作成へ
