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
