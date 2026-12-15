(ns eiskubrix.renderer-ui-test
  "Unit tests for Replicant UI state, actions, views, and IPC effects (UT-09, UT-10)."
  (:require [cljs.test :as t :refer [deftest is testing]]
            [clojure.string :as str]
            [eiskubrix.renderer.actions :as actions]
            [eiskubrix.renderer.state :as state]
            [eiskubrix.renderer.views.kanban-view :as kanban-view]
            [eiskubrix.renderer.views.labels-view :as labels-view]
            [eiskubrix.renderer.views.list-view :as list-view]
            [eiskubrix.renderer.views.modals :as modals]
            [eiskubrix.renderer.views.root :as root]
            [eiskubrix.shared.codec :as codec]
            [eiskubrix.shared.db :as db]
            [eiskubrix.shared.domain :as domain]
            [eiskubrix.shared.schema :as schema]))

(def t0 "2026-12-14T00:00:00.000Z")
(def t1 "2026-12-14T01:00:00.000Z")
(def t2 "2026-12-14T02:00:00.000Z")

;; ============================================================================
;; Hiccup traversal & mock helpers
;; ============================================================================

(defn- node-attrs [node]
  (when (and (vector? node) (map? (second node)))
    (second node)))

(defn- node-testid [node]
  (when-let [attrs (node-attrs node)]
    (or (:data-testid attrs) (get attrs "data-testid"))))

(defn- node-children [node]
  (when (vector? node)
    (if (map? (second node))
      (subvec node 2)
      (subvec node 1))))

(defn- collect-nodes
  ([tree] (collect-nodes tree (constantly true)))
  ([tree pred]
   (let [acc (transient [])]
     (letfn [(walk [node]
               (cond
                 (vector? node)
                 (do
                   (when (pred node)
                     (conj! acc node))
                   (run! walk (node-children node)))

                 (sequential? node)
                 (run! walk node)))]
       (walk tree)
       (persistent! acc)))))

(defn- find-by-testid [tree testid]
  (first (collect-nodes tree #(= testid (node-testid %)))))

(defn- find-all-by-testid-prefix [tree prefix]
  (collect-nodes tree #(when-let [tid (node-testid %)]
                         (str/starts-with? tid prefix))))

(defn- hiccup-text [node]
  (let [sb (js/Array.)]
    (letfn [(walk [x]
              (cond
                (or (string? x) (number? x))
                (.push sb (str x))

                (vector? x)
                (run! walk (node-children x))

                (sequential? x)
                (run! walk x)))]
      (walk node)
      (str/trim (.join sb " ")))))

(defn- disabled? [node]
  (let [attrs (node-attrs node)]
    (boolean (or (:disabled attrs) (get attrs "disabled")))))

(defn- make-deferred []
  (let [res-fn (atom nil)
        rej-fn (atom nil)
        p (js/Promise. (fn [resolve reject]
                         (reset! res-fn resolve)
                         (reset! rej-fn reject)))]
    {:promise p
     :resolve (fn [v] (@res-fn v))
     :reject (fn [e] (@rej-fn e))}))

(defn- make-mock-api
  [{:keys [load-fn save-fn reset-fn open-folder-fn ping-fn]}]
  #js {:ping (or ping-fn (fn [] (js/Promise.resolve #js {:ok true :app "Eiskubrix"})))
       :loadWorkspace (or load-fn (fn [] (js/Promise.resolve #js {:ok true :status "seeded" :edn (codec/db->edn (db/seed-db)) :dataPath "/tmp/eiskubrix-data.edn"})))
       :saveWorkspace (or save-fn (fn [^js payload] (js/Promise.resolve #js {:ok true :revision (.-revision payload)})))
       :resetWorkspace (or reset-fn (fn [_payload] (js/Promise.resolve #js {:ok true :edn (codec/db->edn (db/seed-db)) :backupPath "/tmp/eiskubrix-data.corrupt.bak" :dataPath "/tmp/eiskubrix-data.edn"})))
       :openDataFolder (or open-folder-fn (fn [] (js/Promise.resolve #js {:ok true})))})

(defn- make-ready-state
  ([] (make-ready-state (db/seed-db)))
  ([db-val]
   {:phase :ready
    :recovery nil
    :db db-val
    :data-path "/tmp/eiskubrix-data.edn"
    :view :list
    :filters {:keyword ""
              :column-id nil
              :label-ids #{}
              :show-done? true
              :sort-by :created-at
              :sort-dir :asc}
    :notice nil
    :save-state {:status :idle
                 :revision 0
                 :last-saved-revision 0
                 :error nil}
    :modal nil
    :label-form {:mode :create
                 :label-id nil
                 :name ""
                 :color "#38bdf8"
                 :error nil}
    :drag {:task-id nil :over-column-id nil}}))

(defn- seed-with-tasks-and-labels []
  (let [db0 (db/seed-db)
        db-l1 (get-in (domain/create-label db0 {:name "Frontend" :color "#38bdf8"} {:id "lbl-1"}) [:ok :db])
        db-l2 (get-in (domain/create-label db-l1 {:name "Urgent" :color "#f43f5e"} {:id "lbl-2"}) [:ok :db])
        db-t1 (get-in (domain/create-task db-l2
                                          {:title "Alpha spec"
                                           :description "Write unit specs"
                                           :column-id "col-todo"
                                           :due-date "2026-12-20"
                                           :label-ids ["lbl-1"]
                                           :urgency 30
                                           :importance 90
                                           :custom-metric 40}
                                          {:id "tsk-1" :now t0})
                      [:ok :db])
        db-t2 (get-in (domain/create-task db-t1
                                          {:title "Beta bugfix"
                                           :description "Fix parser edge"
                                           :column-id "col-doing"
                                           :due-date nil
                                           :label-ids ["lbl-1" "lbl-2"]
                                           :urgency 95
                                           :importance 50
                                           :custom-metric 80}
                                          {:id "tsk-2" :now t1})
                      [:ok :db])
        db-t3 (get-in (domain/create-task db-t2
                                          {:title "Gamma done"
                                           :description "Shipped"
                                           :column-id "col-done"
                                           :due-date "2026-12-15"
                                           :label-ids ["lbl-2"]
                                           :urgency 10
                                           :importance 20
                                           :custom-metric 10}
                                          {:id "tsk-3" :now t2})
                      [:ok :db])]
    db-t3))

(defn- run-async-steps [done f]
  (try
    (-> (js/Promise.resolve (f))
        (.catch (fn [^js err]
                  (is (nil? err) (str "Unexpected async test error: " (or (.-message err) err)))))
        (.finally (fn [] (done))))
    (catch :default err
      (is (nil? err) (str "Synchronous error before async chain: " (or (.-message err) err)))
      (done))))

;; ============================================================================
;; UT-09: Task list state, actions, validation, sorting, save revision & retry
;; ============================================================================

(deftest ut-09-initial-state-and-selectors-test
  (testing "UT-09: initial-state initializes default workspace shell structure"
    (let [s (state/initial-state)]
      (is (= :loading (:phase s)))
      (is (nil? (:recovery s)))
      (is (= ["Todo" "Doing" "Done"] (mapv :name (db/list-columns (:db s)))))
      (is (= [] (db/list-tasks (:db s))))
      (is (= [] (db/list-labels (:db s))))
      (is (= :list (:view s)))
      (is (= {:keyword ""
              :column-id nil
              :label-ids #{}
              :show-done? true
              :sort-by :created-at
              :sort-dir :asc}
             (:filters s)))
      (is (nil? (:notice s)))
      (is (= {:status :idle :epoch 0 :revision 0 :last-saved-revision 0 :error nil}
             (:save-state s)))
      (is (nil? (:modal s)))
      (is (= {:mode :create :label-id nil :name "" :color "#38bdf8" :error nil}
             (:label-form s)))
      (is (= {:task-id nil :over-column-id nil} (:drag s)))))

  (testing "UT-09: default-column-id picks first non-done column or falls back to first column"
    (let [db-normal (db/seed-db)
          db-done-first (db/snapshot->db
                         {:schema-version 1
                          :columns [{:id "c-done" :name "Done" :order 0 :is-done true}
                                    {:id "c-todo" :name "Todo" :order 1 :is-done false}]
                          :labels []
                          :tasks []
                          :settings {:custom-axis {:enabled false :name "" :min-label "Low" :max-label "High"}}})
          db-all-done (db/snapshot->db
                       {:schema-version 1
                        :columns [{:id "c-d1" :name "Done1" :order 0 :is-done true}
                                  {:id "c-d2" :name "Done2" :order 1 :is-done true}]
                        :labels []
                        :tasks []
                        :settings {:custom-axis {:enabled false :name "" :min-label "Low" :max-label "High"}}})]
      (is (= "col-todo" (state/default-column-id db-normal)))
      (is (= "c-todo" (state/default-column-id db-done-first)))
      (is (= "c-d1" (state/default-column-id db-all-done)))))

  (testing "UT-09: has-opposite-column?, active-filter?, label-usage-count, and column-task-count"
    (let [db-rich (seed-with-tasks-and-labels)
          db-no-done (db/snapshot->db
                      {:schema-version 1
                       :columns [{:id "c1" :name "Todo" :order 0 :is-done false}
                                 {:id "c2" :name "Doing" :order 1 :is-done false}]
                       :labels []
                       :tasks [{:id "t1" :title "Only open" :description "" :column-id "c1" :position 0
                                :due-date nil :label-ids [] :urgency 50 :importance 50 :custom-metric 50
                                :created-at t0 :updated-at t0}]
                       :settings {:custom-axis {:enabled false :name "" :min-label "Low" :max-label "High"}}})]
      (is (true? (state/has-opposite-column? db-rich (db/get-task db-rich "tsk-1"))))
      (is (false? (state/has-opposite-column? db-no-done (db/get-task db-no-done "t1"))))
      (is (false? (state/active-filter? {:keyword "" :column-id nil :label-ids #{} :show-done? true})))
      (is (false? (state/active-filter? {:keyword "   " :column-id "" :label-ids #{} :show-done? true})))
      (is (true? (state/active-filter? {:keyword "alpha" :column-id nil :label-ids #{} :show-done? true})))
      (is (true? (state/active-filter? {:keyword "" :column-id "col-todo" :label-ids #{} :show-done? true})))
      (is (true? (state/active-filter? {:keyword "" :column-id nil :label-ids #{"lbl-1"} :show-done? true})))
      (is (true? (state/active-filter? {:keyword "" :column-id nil :label-ids #{} :show-done? false})))
      (is (= 2 (state/label-usage-count db-rich "lbl-1")))
      (is (= 2 (state/label-usage-count db-rich "lbl-2")))
      (is (= 0 (state/label-usage-count db-rich "lbl-missing")))
      (is (= 1 (state/column-task-count db-rich "col-todo")))
      (is (= 0 (state/column-task-count db-rich "col-missing"))))))

(deftest ut-09-zero-state-and-list-rendering-test
  (testing "UT-09: empty workspace renders zero-state CTA, sidebar-labels-empty, and shell controls"
    (let [s (make-ready-state)
          root-tree (root/render s)
          list-tree (list-view/render s)]
      (is (some? (find-by-testid root-tree "app-shell")))
      (is (some? (find-by-testid root-tree "nav-list")))
      (is (some? (find-by-testid root-tree "nav-kanban")))
      (is (some? (find-by-testid root-tree "nav-labels")))
      (is (some? (find-by-testid root-tree "sidebar-labels")))
      (is (some? (find-by-testid root-tree "sidebar-labels-empty")))
      (is (some? (find-by-testid root-tree "save-status")))
      (is (nil? (find-by-testid root-tree "save-error-banner")))
      (is (nil? (find-by-testid root-tree "recovery-view")))
      (is (some? (find-by-testid list-tree "list-view")))
      (is (some? (find-by-testid list-tree "zero-state")))
      (is (some? (find-by-testid list-tree "btn-zero-new-task")))
      (is (some? (find-by-testid list-tree "btn-new-task")))
      (is (some? (find-by-testid list-tree "filter-keyword")))
      (is (some? (find-by-testid list-tree "filter-column")))
      (is (some? (find-by-testid list-tree "filter-show-done")))
      (is (some? (find-by-testid list-tree "filter-sort-by")))
      (is (some? (find-by-testid list-tree "filter-sort-dir")))
      (is (nil? (find-by-testid list-tree "filter-empty-state")))
      (is (nil? (find-by-testid list-tree "hidden-created-notice"))))))

(deftest ut-09-task-crud-validation-and-hidden-created-notice-test
  (testing "UT-09: valid task creation via modal updates DB, emits :save, and renders task row"
    (let [s0 (make-ready-state)
          r1 (actions/apply-action s0 [:modal/open-create-task nil] {})
          modal-tree (modals/render (:state r1))]
      (is (nil? (:effect r1)))
      (is (some? (find-by-testid modal-tree "task-modal")))
      (is (some? (find-by-testid modal-tree "input-task-title")))
      (is (some? (find-by-testid modal-tree "input-task-desc")))
      (is (some? (find-by-testid modal-tree "input-task-due")))
      (is (some? (find-by-testid modal-tree "select-task-column")))
      (is (some? (find-by-testid modal-tree "input-task-urgency")))
      (is (some? (find-by-testid modal-tree "input-task-importance")))
      (is (some? (find-by-testid modal-tree "input-task-custom")))
      (is (some? (find-by-testid modal-tree "btn-task-submit")))
      (is (some? (find-by-testid modal-tree "btn-task-cancel")))
      (let [s1 (-> (:state r1)
                   (actions/apply-action [:modal/set-task-field :title "Write UT-09"] {}) :state
                   (actions/apply-action [:modal/set-task-field :description "Verify UI"] {}) :state
                   (actions/apply-action [:modal/set-task-field :due-date "2026-12-25"] {}) :state
                   (actions/apply-action [:modal/set-task-field :urgency 85] {}) :state)
            r2 (actions/apply-action s1 [:modal/submit-task] {:id "tsk-new" :now t0})
            s2 (:state r2)
            created (db/get-task (:db s2) "tsk-new")
            list-tree (list-view/render s2)]
        (is (= :save (get-in r2 [:effect :type])))
        (is (nil? (:modal s2)))
        (is (nil? (:notice s2)))
        (is (= "Write UT-09" (:title created)))
        (is (= "col-todo" (:column-id created)))
        (is (= 85 (:urgency created)))
        (is (= 50 (:importance created)))
        (is (some? (find-by-testid list-tree "task-row-tsk-new")))
        (is (some? (find-by-testid list-tree "task-toggle-tsk-new")))
        (is (some? (find-by-testid list-tree "task-edit-tsk-new")))
        (is (some? (find-by-testid list-tree "task-delete-tsk-new"))))))

  (testing "UT-09: invalid task input (blank title, bad date, out-of-range coord) shows task-form-error without mutating DB"
    (let [s0 (make-ready-state)
          snap0 (db/db->snapshot (:db s0))]
      (doseq [patch [{:title "   "}
                     {:title "Valid" :due-date "2026-02-30"}
                     {:title "Valid" :urgency -1}
                     {:title "Valid" :importance 101}
                     {:title "Valid" :custom-metric 101}]]
        (let [s-open (:state (actions/apply-action s0 [:modal/open-create-task nil] {}))
              s-edited (reduce-kv (fn [st k v]
                                    (:state (actions/apply-action st [:modal/set-task-field k v] {})))
                                  s-open
                                  patch)
              res (actions/apply-action s-edited [:modal/submit-task] {:id "tsk-bad" :now t0})
              s-err (:state res)
              modal-tree (modals/render s-err)]
          (is (nil? (:effect res)))
          (is (some? (:modal s-err)))
          (is (= snap0 (db/db->snapshot (:db s-err))))
          (let [err-node (find-by-testid modal-tree "task-form-error")]
            (is (some? err-node) (str "Expected task-form-error for " (pr-str patch)))
            (is (not (str/blank? (hiccup-text err-node)))))))))

  (testing "UT-09: edit task with label toggle and delete task confirmation"
    (let [s0 (make-ready-state (seed-with-tasks-and-labels))
          s1 (:state (actions/apply-action s0 [:modal/open-edit-task "tsk-1"] {}))
          modal-tree (modals/render s1)]
      (is (some? (find-by-testid modal-tree "toggle-task-label-lbl-1")))
      (is (some? (find-by-testid modal-tree "toggle-task-label-lbl-2")))
      (let [s2 (-> s1
                   (actions/apply-action [:modal/set-task-field :title "Alpha updated"] {}) :state
                   (actions/apply-action [:modal/toggle-task-label "lbl-2"] {}) :state)
            r-save (actions/apply-action s2 [:modal/submit-task] {:now t1})
            s3 (:state r-save)
            updated (db/get-task (:db s3) "tsk-1")]
        (is (= :save (get-in r-save [:effect :type])))
        (is (= "Alpha updated" (:title updated)))
        (is (= ["lbl-1" "lbl-2"] (:label-ids updated)))
        (let [s4 (:state (actions/apply-action s3 [:modal/open-delete-task "tsk-1"] {}))
              del-tree (modals/render s4)
              r-del (actions/apply-action s4 [:modal/confirm-delete-task] {})]
          (is (some? (find-by-testid del-tree "delete-task-modal")))
          (is (some? (find-by-testid del-tree "btn-confirm-delete-task")))
          (is (= :save (get-in r-del [:effect :type])))
          (is (nil? (db/get-task (get-in r-del [:state :db]) "tsk-1")))))))

  (testing "UT-09: filter-empty-state, hidden-created-notice, clear-filters-and-dismiss, and filter/reset"
    (let [s0 (make-ready-state (seed-with-tasks-and-labels))
          s-filt (:state (actions/apply-action s0 [:filter/set-keyword "no-such-match-xyz"] {}))
          empty-tree (list-view/render s-filt)]
      (is (= [] (state/visible-tasks s-filt)))
      (is (nil? (find-by-testid empty-tree "zero-state")))
      (is (some? (find-by-testid empty-tree "filter-empty-state")))
      (is (some? (find-by-testid empty-tree "btn-reset-filters")))
      ;; Create task that does NOT match active keyword filter
      (let [s-open (:state (actions/apply-action s-filt [:modal/open-create-task nil] {}))
            s-title (:state (actions/apply-action s-open [:modal/set-task-field :title "Unmatched created task"] {}))
            r-create (actions/apply-action s-title [:modal/submit-task] {:id "tsk-hidden" :now t2})
            s-after (:state r-create)
            after-tree (list-view/render s-after)]
        (is (= :save (get-in r-create [:effect :type])))
        (is (some? (db/get-task (:db s-after) "tsk-hidden")))
        (is (false? (state/task-visible-under-filters? (:db s-after) (:filters s-after) "tsk-hidden")))
        (is (some? (:notice s-after)))
        (is (some? (find-by-testid after-tree "hidden-created-notice")))
        (is (some? (find-by-testid after-tree "btn-clear-hidden-filter")))
        ;; Dismiss only notice keeps filter active
        (let [s-dismissed (:state (actions/apply-action s-after [:notice/dismiss] {}))]
          (is (nil? (:notice s-dismissed)))
          (is (true? (state/active-filter? (:filters s-dismissed)))))
        ;; Clear filters and dismiss makes hidden task visible
        (let [s-cleared (:state (actions/apply-action s-after [:notice/clear-filters-and-dismiss] {}))
              cleared-tree (list-view/render s-cleared)]
          (is (nil? (:notice s-cleared)))
          (is (false? (state/active-filter? (:filters s-cleared))))
          (is (some #(= "tsk-hidden" (:id %)) (state/visible-tasks s-cleared)))
          (is (some? (find-by-testid cleared-tree "task-row-tsk-hidden")))))
      ;; filter/reset clears active filters
      (let [s-reset (:state (actions/apply-action s-filt [:filter/reset] {}))]
        (is (false? (state/active-filter? (:filters s-reset))))
        (is (= 3 (count (state/visible-tasks s-reset))))))))

(deftest ut-09-completion-toggle-and-sorting-test
  (testing "UT-09: completion toggle moves between opposite columns and disables when no opposite column exists"
    (let [s0 (make-ready-state (seed-with-tasks-and-labels))
          r-done (actions/apply-action s0 [:task/toggle-complete "tsk-1"] {:now t1})
          s1 (:state r-done)
          r-open (actions/apply-action s1 [:task/toggle-complete "tsk-1"] {:now t2})
          s2 (:state r-open)]
      (is (= :save (get-in r-done [:effect :type])))
      (is (= "col-done" (:column-id (db/get-task (:db s1) "tsk-1"))))
      (is (= :save (get-in r-open [:effect :type])))
      (is (= "col-todo" (:column-id (db/get-task (:db s2) "tsk-1")))))

    (let [db-only-open (db/snapshot->db
                        {:schema-version 1
                         :columns [{:id "c1" :name "Todo" :order 0 :is-done false}]
                         :labels []
                         :tasks [{:id "t-only" :title "Single col task" :description "" :column-id "c1" :position 0
                                  :due-date nil :label-ids [] :urgency 50 :importance 50 :custom-metric 50
                                  :created-at t0 :updated-at t0}]
                         :settings {:custom-axis {:enabled false :name "" :min-label "Low" :max-label "High"}}})
          s-single (make-ready-state db-only-open)
          r-noop (actions/apply-action s-single [:task/toggle-complete "t-only"] {:now t1})
          list-tree (list-view/render s-single)
          toggle-node (find-by-testid list-tree "task-toggle-t-only")]
      (is (nil? (:effect r-noop)))
      (is (= "c1" (:column-id (db/get-task (get-in r-noop [:state :db]) "t-only"))))
      (is (some? toggle-node))
      (is (true? (disabled? toggle-node)))))

  (testing "UT-09: default show-done?=true and deterministic sorting (created-at, due-date, urgency, importance, title)"
    (let [s0 (make-ready-state (seed-with-tasks-and-labels))]
      ;; Default show-done? = true includes Gamma done
      (is (= ["tsk-1" "tsk-2" "tsk-3"] (mapv :id (state/visible-tasks s0))))
      ;; show-done? = false excludes Gamma done
      (let [s-hide-done (:state (actions/apply-action s0 [:filter/set-show-done false] {}))]
        (is (= ["tsk-1" "tsk-2"] (mapv :id (state/visible-tasks s-hide-done)))))
      ;; Sort by due-date asc: tsk-3 (2026-12-15), tsk-1 (2026-12-20), tsk-2 (nil last)
      (let [s-due (:state (actions/apply-action s0 [:filter/set-sort-by :due-date] {}))]
        (is (= ["tsk-3" "tsk-1" "tsk-2"] (mapv :id (state/visible-tasks s-due)))))
      ;; Sort by urgency desc: tsk-2 (95), tsk-1 (30), tsk-3 (10)
      (let [s-urg (-> s0
                      (actions/apply-action [:filter/set-sort-by :urgency] {}) :state
                      (actions/apply-action [:filter/set-sort-dir :desc] {}) :state)]
        (is (= ["tsk-2" "tsk-1" "tsk-3"] (mapv :id (state/visible-tasks s-urg)))))
      ;; Sort by importance desc: tsk-1 (90), tsk-2 (50), tsk-3 (20)
      (let [s-imp (-> s0
                      (actions/apply-action [:filter/set-sort-by :importance] {}) :state
                      (actions/apply-action [:filter/set-sort-dir :desc] {}) :state)]
        (is (= ["tsk-1" "tsk-2" "tsk-3"] (mapv :id (state/visible-tasks s-imp)))))
      ;; Sort by title desc: tsk-3 (Gamma), tsk-2 (Beta), tsk-1 (Alpha)
      (let [s-title (-> s0
                        (actions/apply-action [:filter/set-sort-by :title] {}) :state
                        (actions/apply-action [:filter/set-sort-dir :desc] {}) :state)
            rows (find-all-by-testid-prefix (list-view/render s-title) "task-row-")]
        (is (= ["tsk-3" "tsk-2" "tsk-1"] (mapv :id (state/visible-tasks s-title))))
        (is (= ["task-row-tsk-3" "task-row-tsk-2" "task-row-tsk-1"]
               (mapv node-testid rows)))))))

(deftest ut-09-save-revision-race-and-retry-banner-test
  (t/async done
    (run-async-steps done
      (fn []
        (let [d1 (make-deferred)
              d2 (make-deferred)
              save-calls (atom [])
              should-fail-next? (atom false)
              api (make-mock-api
                   {:save-fn (fn [^js payload]
                               (let [rev (.-revision payload)
                                     edn (.-edn payload)]
                                 (swap! save-calls conj {:revision rev :edn edn})
                                 (cond
                                   (= 1 (count @save-calls)) (:promise d1)
                                   (= 2 (count @save-calls)) (:promise d2)
                                   @should-fail-next? (js/Promise.resolve #js {:ok false :revision rev :code "E_STORAGE_IO" :message "Permission denied"})
                                   :else (js/Promise.resolve #js {:ok true :revision rev}))))})
              env {:api api :id-fn #(str "id-" (random-uuid)) :now-fn (constantly t0)}
              app-atom (atom (make-ready-state))]
          ;; First edit + save (rev 1, still pending)
          (swap! app-atom update :db #(get-in (domain/create-task % {:title "Edit 1"} {:id "tsk-e1" :now t0}) [:ok :db]))
          (let [p1 (actions/persist-current-db! app-atom env)
                rev1 (get-in @app-atom [:save-state :revision])]
            ;; Second edit + save (rev 2, resolves first with success)
            (swap! app-atom update :db #(get-in (domain/create-task % {:title "Edit 2"} {:id "tsk-e2" :now t1}) [:ok :db]))
            (let [p2 (actions/persist-current-db! app-atom env)
                  rev2 (get-in @app-atom [:save-state :revision])]
              (is (> rev2 rev1))
              ((:resolve d2) #js {:ok true :revision rev2})
              (-> p2
                  (.then (fn [_]
                           (is (= :saved (get-in @app-atom [:save-state :status])))
                           (is (= rev2 (get-in @app-atom [:save-state :last-saved-revision])))
                           ;; Now resolve older rev1 with failure; MUST NOT overwrite newer saved state!
                           ((:resolve d1) #js {:ok false :revision rev1 :code "E_STORAGE_IO" :message "Stale disk error"})
                           p1))
                  (.then (fn [_]
                           (is (= :saved (get-in @app-atom [:save-state :status])))
                           (is (= rev2 (get-in @app-atom [:save-state :last-saved-revision])))
                           (is (nil? (find-by-testid (root/render @app-atom) "save-error-banner")))
                           ;; Now trigger a failing save (rev 3) and verify in-memory preservation + retry banner
                           (reset! should-fail-next? true)
                           (swap! app-atom update :db #(get-in (domain/create-task % {:title "Edit 3 unsaved"} {:id "tsk-e3" :now t2}) [:ok :db]))
                           (actions/persist-current-db! app-atom env)))
                  (.then (fn [_]
                           (is (= :error (get-in @app-atom [:save-state :status])))
                           (is (some? (db/get-task (:db @app-atom) "tsk-e3")) "In-memory edits must be preserved on save failure")
                           (let [tree (root/render @app-atom)]
                             (is (some? (find-by-testid tree "save-error-banner")))
                             (is (some? (find-by-testid tree "btn-retry-save")))
                             (is (some? (find-by-testid tree "btn-open-folder-banner"))))
                           ;; Clear fault and retry-save!
                           (reset! should-fail-next? false)
                           (actions/retry-save! app-atom env)))
                  (.then (fn [_]
                           (is (= :saved (get-in @app-atom [:save-state :status])))
                           (is (nil? (get-in @app-atom [:save-state :error])))
                           (is (some? (db/get-task (:db @app-atom) "tsk-e3")))
                           (is (nil? (find-by-testid (root/render @app-atom) "save-error-banner")))))))))))))

;; ============================================================================
;; UT-10: Kanban, Labels, Recovery View, and Async IPC Actions
;; ============================================================================

(deftest ut-10-kanban-empty-col-dnd-and-directional-move-test
  (testing "UT-10: empty column renders dropzone and add-task CTA; cards render directional buttons"
    (let [db0 (get-in (domain/create-task (db/seed-db) {:title "K1" :column-id "col-todo"} {:id "t1" :now t0}) [:ok :db])
          db1 (get-in (domain/create-task db0 {:title "K2" :column-id "col-todo"} {:id "t2" :now t1}) [:ok :db])
          s0 (assoc (make-ready-state db1) :view :kanban)
          tree (kanban-view/render s0)]
      (is (some? (find-by-testid tree "kanban-view")))
      (is (some? (find-by-testid tree "btn-add-column")))
      (is (some? (find-by-testid tree "kanban-col-col-todo")))
      (is (some? (find-by-testid tree "kanban-col-dropzone-col-todo")))
      (is (nil? (find-by-testid tree "kanban-empty-col-col-todo")))
      (is (some? (find-by-testid tree "kanban-empty-col-col-doing")))
      (is (some? (find-by-testid tree "kanban-col-dropzone-col-doing")))
      (is (some? (find-by-testid tree "btn-kanban-add-task-col-doing")))
      (is (some? (find-by-testid tree "kanban-card-t1")))
      (is (some? (find-by-testid tree "btn-card-left-t1")))
      (is (some? (find-by-testid tree "btn-card-right-t1")))
      (is (some? (find-by-testid tree "btn-card-up-t1")))
      (is (some? (find-by-testid tree "btn-card-down-t1")))
      (is (some? (find-by-testid tree "btn-card-edit-t1")))

      ;; D&D across columns + within column
      (let [s-drag (-> s0
                       (actions/apply-action [:kanban/drag-start "t1"] {}) :state
                       (actions/apply-action [:kanban/drag-over "col-doing"] {}) :state)
            r-drop (actions/apply-action s-drag [:kanban/drop "col-doing" 0] {:now t2})
            s-dropped (:state r-drop)]
        (is (= :save (get-in r-drop [:effect :type])))
        (is (= {:task-id nil :over-column-id nil} (:drag s-dropped)))
        (is (= "col-doing" (:column-id (db/get-task (:db s-dropped) "t1"))))
        (is (= 0 (:position (db/get-task (:db s-dropped) "t1"))))
        (is (= 0 (:position (db/get-task (:db s-dropped) "t2")))))

      ;; drag-end clears drag state without saving
      (let [s-dragged (:state (actions/apply-action s0 [:kanban/drag-start "t1"] {}))
            r-end (actions/apply-action s-dragged [:kanban/drag-end] {})]
        (is (nil? (:effect r-end)))
        (is (= {:task-id nil :over-column-id nil} (get-in r-end [:state :drag]))))

      ;; Directional move: right / left / down / up & boundary no-op
      (let [r-right (actions/apply-action s0 [:kanban/move-dir "t1" :right] {:now t2})
            s-right (:state r-right)
            r-left (actions/apply-action s-right [:kanban/move-dir "t1" :left] {:now t2})
            s-left (:state r-left)
            r-left-boundary (actions/apply-action s0 [:kanban/move-dir "t1" :left] {:now t2})
            r-down (actions/apply-action s0 [:kanban/move-dir "t1" :down] {:now t2})
            s-down (:state r-down)
            r-up (actions/apply-action s-down [:kanban/move-dir "t1" :up] {:now t2})]
        (is (= :save (get-in r-right [:effect :type])))
        (is (= "col-doing" (:column-id (db/get-task (:db s-right) "t1"))))
        (is (= :save (get-in r-left [:effect :type])))
        (is (= "col-todo" (:column-id (db/get-task (:db s-left) "t1"))))
        (is (nil? (:effect r-left-boundary)))
        (is (= :save (get-in r-down [:effect :type])))
        (is (= 1 (:position (db/get-task (:db s-down) "t1"))))
        (is (= 0 (:position (db/get-task (:db s-down) "t2"))))
        (is (= :save (get-in r-up [:effect :type])))
        (is (= 0 (:position (db/get-task (get-in r-up [:state :db]) "t1"))))))))

(deftest ut-10-kanban-column-crud-reorder-and-delete-guard-test
  (testing "UT-10: column create/edit/reorder, validation errors, migration delete, and last-column guard"
    (let [s0 (assoc (make-ready-state (seed-with-tasks-and-labels)) :view :kanban)
          ;; Open create column modal & verify invalid name
          s-open (:state (actions/apply-action s0 [:modal/open-create-column] {}))
          modal-tree (modals/render s-open)]
      (is (some? (find-by-testid modal-tree "column-modal")))
      (is (some? (find-by-testid modal-tree "input-col-name")))
      (is (some? (find-by-testid modal-tree "input-col-done")))
      (is (some? (find-by-testid modal-tree "btn-col-submit")))
      (doseq [bad-name ["" "todo" (apply str (repeat 51 "x"))]]
        (let [s-bad (:state (actions/apply-action s-open [:modal/set-col-field :name bad-name] {}))
              r-bad (actions/apply-action s-bad [:modal/submit-column] {:id "col-bad"})
              err-node (find-by-testid (modals/render (:state r-bad)) "col-form-error")]
          (is (nil? (:effect r-bad)))
          (is (some? err-node) (str "Expected col-form-error for " (pr-str bad-name)))))

      ;; Valid create column + reorder + self-edit
      (let [s-valid (-> s-open
                        (actions/apply-action [:modal/set-col-field :name "Review"] {}) :state
                        (actions/apply-action [:modal/set-col-field :is-done false] {}) :state)
            r-created (actions/apply-action s-valid [:modal/submit-column] {:id "col-review"})
            s1 (:state r-created)
            r-reordered (actions/apply-action s1 [:column/reorder "col-review" :left] {})
            s2 (:state r-reordered)
            k-tree (kanban-view/render s2)]
        (is (= :save (get-in r-created [:effect :type])))
        (is (= ["col-todo" "col-doing" "col-done" "col-review"]
               (mapv :id (db/list-columns (:db s1)))))
        (is (= :save (get-in r-reordered [:effect :type])))
        (is (= ["col-todo" "col-doing" "col-review" "col-done"]
               (mapv :id (db/list-columns (:db s2)))))
        (is (some? (find-by-testid k-tree "kanban-col-col-review")))
        (is (some? (find-by-testid k-tree "btn-col-left-col-review")))
        (is (some? (find-by-testid k-tree "btn-col-right-col-review")))
        (is (some? (find-by-testid k-tree "btn-col-edit-col-review")))
        (is (some? (find-by-testid k-tree "btn-col-delete-col-review")))

        ;; Edit column name (self-excluded duplicate check)
        (let [s-edit (-> s2
                         (actions/apply-action [:modal/open-edit-column "col-review"] {}) :state
                         (actions/apply-action [:modal/set-col-field :name "Review"] {}) :state
                         (actions/apply-action [:modal/set-col-field :is-done true] {}) :state)
              r-edited (actions/apply-action s-edit [:modal/submit-column] {})
              s3 (:state r-edited)]
          (is (= :save (get-in r-edited [:effect :type])))
          (is (true? (:is-done (db/get-column (:db s3) "col-review"))))

          ;; Delete empty column directly
          (let [s-del-empty (:state (actions/apply-action s3 [:modal/open-delete-column "col-review"] {}))
                r-del-empty (actions/apply-action s-del-empty [:modal/confirm-delete-column] {})
                s4 (:state r-del-empty)]
            (is (= :save (get-in r-del-empty [:effect :type])))
            (is (nil? (db/get-column (:db s4) "col-review")))

            ;; Delete non-empty column requires valid target column
            (let [s-del-busy (:state (actions/apply-action s4 [:modal/open-delete-column "col-todo"] {}))
                  busy-tree (modals/render s-del-busy)]
              (is (some? (find-by-testid busy-tree "delete-col-modal")))
              (is (some? (find-by-testid busy-tree "select-migrate-col")))
              (is (some? (find-by-testid busy-tree "btn-confirm-delete-col")))
              ;; Self/invalid target rejected
              (let [s-self (:state (actions/apply-action s-del-busy [:modal/set-delete-col-target "col-todo"] {}))
                    r-self-err (actions/apply-action s-self [:modal/confirm-delete-column] {})]
                (is (nil? (:effect r-self-err)))
                (is (some? (find-by-testid (modals/render (:state r-self-err)) "delete-col-error"))))
              ;; Valid target migrates tsk-1 to col-doing atomically
              (let [s-target (:state (actions/apply-action s-del-busy [:modal/set-delete-col-target "col-doing"] {}))
                    r-migrated (actions/apply-action s-target [:modal/confirm-delete-column] {})
                    s5 (:state r-migrated)]
                (is (= :save (get-in r-migrated [:effect :type])))
                (is (nil? (db/get-column (:db s5) "col-todo")))
                (is (= "col-doing" (:column-id (db/get-task (:db s5) "tsk-1"))))))))))

    ;; Last 1 column protection
    (let [db-last (db/snapshot->db
                   {:schema-version 1
                    :columns [{:id "c-only" :name "Only" :order 0 :is-done false}]
                    :labels []
                    :tasks []
                    :settings {:custom-axis {:enabled false :name "" :min-label "Low" :max-label "High"}}})
          s-last (assoc (make-ready-state db-last) :view :kanban)
          s-open-last (:state (actions/apply-action s-last [:modal/open-delete-column "c-only"] {}))
          r-last (actions/apply-action s-open-last [:modal/confirm-delete-column] {})]
      (is (nil? (:effect r-last)))
      (is (= 1 (count (db/list-columns (get-in r-last [:state :db])))))
      (is (some? (find-by-testid (modals/render (:state r-last)) "delete-col-error"))))))

(deftest ut-10-labels-zero-state-crud-and-filter-integrity-test
  (testing "UT-10: labels zero-state matches sidebar, validates inputs, updates, and cleans task/filter refs on delete"
    (let [s0 (assoc (make-ready-state) :view :labels)
          lbl-tree0 (labels-view/render s0)
          root-tree0 (root/render s0)]
      (is (some? (find-by-testid lbl-tree0 "labels-view")))
      (is (some? (find-by-testid lbl-tree0 "labels-zero-state")))
      (is (some? (find-by-testid lbl-tree0 "input-label-name")))
      (is (some? (find-by-testid lbl-tree0 "input-label-color")))
      (is (some? (find-by-testid lbl-tree0 "btn-label-submit")))
      (is (some? (find-by-testid root-tree0 "sidebar-labels-empty")))

      ;; Invalid label inputs
      (doseq [[bad-name bad-color] [["" "#38bdf8"]
                                    [(apply str (repeat 31 "a")) "#38bdf8"]
                                    ["Valid" "blue"]
                                    ["Valid" "#123"]]]
        (let [s-bad (-> s0
                        (actions/apply-action [:label-form/set-field :name bad-name] {}) :state
                        (actions/apply-action [:label-form/set-field :color bad-color] {}) :state)
              r-bad (actions/apply-action s-bad [:label-form/submit] {:id "lbl-bad"})]
          (is (nil? (:effect r-bad)))
          (is (= [] (db/list-labels (get-in r-bad [:state :db]))))
          (is (some? (find-by-testid (labels-view/render (:state r-bad)) "label-form-error")))))

      ;; Valid label create -> edit -> cancel
      (let [s-create (-> s0
                         (actions/apply-action [:label-form/set-field :name "Urgent"] {}) :state
                         (actions/apply-action [:label-form/set-field :color "#f43f5e"] {}) :state)
            r-created (actions/apply-action s-create [:label-form/submit] {:id "lbl-urg"})
            s1 (:state r-created)
            lbl-tree1 (labels-view/render s1)
            root-tree1 (root/render s1)]
        (is (= :save (get-in r-created [:effect :type])))
        (is (nil? (find-by-testid lbl-tree1 "labels-zero-state")))
        (is (nil? (find-by-testid root-tree1 "sidebar-labels-empty")))
        (is (some? (find-by-testid lbl-tree1 "label-item-lbl-urg")))
        (is (some? (find-by-testid lbl-tree1 "btn-label-edit-lbl-urg")))
        (is (some? (find-by-testid lbl-tree1 "btn-label-delete-lbl-urg")))
        (is (some? (find-by-testid (list-view/render s1) "filter-label-lbl-urg")))

        (let [s-edit (-> s1
                         (actions/apply-action [:label-form/edit "lbl-urg"] {}) :state
                         (actions/apply-action [:label-form/set-field :color "#22d3ee"] {}) :state)
              r-edited (actions/apply-action s-edit [:label-form/submit] {})
              s2 (:state r-edited)]
          (is (= :save (get-in r-edited [:effect :type])))
          (is (= "#22d3ee" (:color (db/get-label (:db s2) "lbl-urg")))))

        (let [s-cancel (-> s1
                           (actions/apply-action [:label-form/edit "lbl-urg"] {}) :state
                           (actions/apply-action [:label-form/cancel] {}) :state)]
          (is (= :create (get-in s-cancel [:label-form :mode])))))))

  (testing "UT-10: deleting assigned label retracts from all tasks and active :label-ids filter"
    (let [s0 (-> (make-ready-state (seed-with-tasks-and-labels))
                 (actions/apply-action [:filter/toggle-label "lbl-1"] {}) :state
                 (actions/apply-action [:filter/toggle-label "lbl-2"] {}) :state)
          s-open (:state (actions/apply-action s0 [:modal/open-delete-label "lbl-1"] {}))
          del-tree (modals/render s-open)
          r-del (actions/apply-action s-open [:modal/confirm-delete-label] {})
          s1 (:state r-del)]
      (is (some? (find-by-testid del-tree "delete-label-modal")))
      (is (some? (find-by-testid del-tree "btn-confirm-delete-label")))
      (is (= :save (get-in r-del [:effect :type])))
      (is (nil? (db/get-label (:db s1) "lbl-1")))
      (is (= [] (:label-ids (db/get-task (:db s1) "tsk-1"))))
      (is (= ["lbl-2"] (:label-ids (db/get-task (:db s1) "tsk-2"))))
      (is (= #{"lbl-2"} (get-in s1 [:filters :label-ids]))))))

(deftest ut-10-recovery-view-rendering-and-ipc-actions-test
  (testing "UT-10: recovery view renders reset button for :corrupt/:incompatible and omits it for :io-error"
    (doseq [status [:corrupt :incompatible]]
      (let [s (assoc (make-ready-state)
                     :phase :recovery
                     :recovery {:status status
                                :code (if (= status :corrupt) "E_STORAGE_CORRUPT" "E_STORAGE_INCOMPATIBLE")
                                :message "Recovery needed"
                                :data-path "/tmp/data/eiskubrix-data.edn"})
            tree (root/render s)]
        (is (some? (find-by-testid tree "recovery-view")))
        (is (some? (find-by-testid tree "recovery-reason")))
        (is (some? (find-by-testid tree "recovery-path")))
        (is (some? (find-by-testid tree "btn-recovery-open-folder")))
        (is (some? (find-by-testid tree "btn-recovery-reload")))
        (is (some? (find-by-testid tree "btn-recovery-reset"))
            (str "Expected btn-recovery-reset for status " status))))

    (let [s-io (assoc (make-ready-state)
                      :phase :recovery
                      :recovery {:status :io-error
                                 :code "E_STORAGE_IO"
                                 :message "EACCES: permission denied"
                                 :data-path "/tmp/data/eiskubrix-data.edn"})
          tree-io (root/render s-io)]
      (is (some? (find-by-testid tree-io "recovery-view")))
      (is (some? (find-by-testid tree-io "recovery-reason")))
      (is (some? (find-by-testid tree-io "recovery-path")))
      (is (some? (find-by-testid tree-io "btn-recovery-open-folder")))
      (is (some? (find-by-testid tree-io "btn-recovery-reload")))
      (is (nil? (find-by-testid tree-io "btn-recovery-reset"))
          "MUST NOT render btn-recovery-reset on :io-error")))

  (t/async done
    (run-async-steps done
      (fn []
        (let [rich-db (seed-with-tasks-and-labels)
              rich-edn (codec/db->edn rich-db)
              load-queue (atom [#js {:ok true :status "seeded" :edn (codec/db->edn (db/seed-db)) :dataPath "/tmp/a.edn"}
                                #js {:ok true :status "loaded" :edn rich-edn :dataPath "/tmp/a.edn"}
                                #js {:ok false :status "corrupt" :code "E_STORAGE_CORRUPT" :message "Bad EDN" :dataPath "/tmp/a.edn"}
                                #js {:ok false :status "incompatible" :code "E_STORAGE_INCOMPATIBLE" :message "Version 99" :dataPath "/tmp/a.edn"}
                                #js {:ok false :status "io-error" :code "E_STORAGE_IO" :message "EACCES" :dataPath "/tmp/a.edn"}])
              reset-calls (atom [])
              folder-calls (atom 0)
              api (make-mock-api
                   {:load-fn (fn []
                               (let [next-res (first @load-queue)]
                                 (swap! load-queue subvec 1)
                                 (js/Promise.resolve next-res)))
                    :reset-fn (fn [^js payload]
                                (swap! reset-calls conj (.-reason payload))
                                (js/Promise.resolve #js {:ok true
                                                         :edn (codec/db->edn (db/seed-db))
                                                         :backupPath "/tmp/a.corrupt.bak"
                                                         :dataPath "/tmp/a.edn"}))
                    :open-folder-fn (fn []
                                      (swap! folder-calls inc)
                                      (js/Promise.resolve #js {:ok true}))})
              env {:api api :id-fn (constantly "tsk-disp") :now-fn (constantly t0)}
              app-atom (atom (state/initial-state))]
          (-> (actions/load-workspace! app-atom env)
              (.then (fn [_]
                       (is (= :ready (:phase @app-atom)))
                       (is (= [] (db/list-tasks (:db @app-atom))))
                       (actions/load-workspace! app-atom env)))
              (.then (fn [_]
                       (is (= :ready (:phase @app-atom)))
                       (is (= 3 (count (db/list-tasks (:db @app-atom)))))
                       (actions/load-workspace! app-atom env)))
              (.then (fn [_]
                       (is (= :recovery (:phase @app-atom)))
                       (is (= :corrupt (get-in @app-atom [:recovery :status])))
                       (actions/load-workspace! app-atom env)))
              (.then (fn [_]
                       (is (= :recovery (:phase @app-atom)))
                       (is (= :incompatible (get-in @app-atom [:recovery :status])))
                       (actions/load-workspace! app-atom env)))
              (.then (fn [_]
                       (is (= :recovery (:phase @app-atom)))
                       (is (= :io-error (get-in @app-atom [:recovery :status])))
                       (actions/reset-workspace! app-atom env "corrupt")))
              (.then (fn [_]
                       (is (= ["corrupt"] @reset-calls))
                       (is (= :ready (:phase @app-atom)))
                       (is (nil? (:recovery @app-atom)))
                       (actions/open-data-folder! app-atom env)))
              (.then (fn [_]
                       (is (= 1 @folder-calls))
                       ;; dispatch! executes action and persists via mock API
                       (actions/dispatch! app-atom env [:nav/set-view :kanban])))
              (.then (fn [_]
                       (is (= :kanban (:view @app-atom)))
                       (actions/dispatch! app-atom env [:modal/open-create-task nil])))
              (.then (fn [_]
                       (actions/dispatch! app-atom env [:modal/set-task-field :title "Dispatched Task"])))
              (.then (fn [_]
                       (actions/dispatch! app-atom env [:modal/submit-task])))
              (.then (fn [_]
                       (is (some? (db/get-task (:db @app-atom) "tsk-disp")))
                       (is (= :saved (get-in @app-atom [:save-state :status])))))))))))

(deftest ut-09-ut-10-view-states-and-modal-branches-test
  (testing "UT-10: labels-view edit mode, invalid hex picker fallback, and cancel button"
    (let [s0 (assoc (make-ready-state (seed-with-tasks-and-labels)) :view :labels)
          s-edit (-> s0
                     (actions/apply-action [:label-form/edit "lbl-1"] {}) :state
                     (actions/apply-action [:label-form/set-field :color "not-hex"] {}) :state)
          tree (labels-view/render s-edit)]
      (is (str/includes? (hiccup-text tree) "ラベルを編集"))
      (is (= "更新" (hiccup-text (find-by-testid tree "btn-label-submit"))))
      (is (some? (find-by-testid tree "btn-label-cancel")))
      (let [picker (first (collect-nodes tree #(= "color" (:type (node-attrs %)))))]
        (is (= "#38bdf8" (:value (node-attrs picker)))))
      (let [s-cancel (:state (actions/apply-action s-edit [:label-form/cancel] {}))]
        (is (= :create (get-in s-cancel [:label-form :mode])))
        (is (nil? (find-by-testid (labels-view/render s-cancel) "btn-label-cancel"))))))

  (testing "UT-10: kanban-view drag highlight, active label filter, due-date presence/absence, and done column badge"
    (let [s0 (-> (make-ready-state (seed-with-tasks-and-labels))
                 (actions/apply-action [:nav/set-view :kanban] {}) :state
                 (actions/apply-action [:filter/toggle-label "lbl-1"] {}) :state
                 (actions/apply-action [:kanban/drag-start "tsk-1"] {}) :state
                 (actions/apply-action [:kanban/drag-over "col-doing"] {}) :state)
          tree (kanban-view/render s0)
          doing-col (find-by-testid tree "kanban-col-col-doing")
          done-col (find-by-testid tree "kanban-col-col-done")
          lbl1-btn (find-by-testid tree "kanban-filter-label-lbl-1")]
      (is (some #{"border-cyan-400/50"} (:class (node-attrs doing-col))))
      (is (str/includes? (hiccup-text done-col) "完了列"))
      (is (some #{"bg-cyan-500/15"} (:class (node-attrs lbl1-btn))))
      (is (str/includes? (hiccup-text (find-by-testid tree "kanban-card-tsk-1")) "2026-12-20"))
      (is (not (str/includes? (hiccup-text (find-by-testid tree "kanban-card-tsk-2")) "2026-12-20")))))

  (testing "UT-09: list-view active label filter styling, done checkmark, and descriptionless task"
    (let [db1 (get-in (domain/create-task (seed-with-tasks-and-labels)
                                          {:title "No desc task" :description "" :column-id "col-todo"}
                                          {:id "tsk-nodesc" :now t2})
                      [:ok :db])
          s0 (-> (make-ready-state db1)
                 (actions/apply-action [:filter/toggle-label "lbl-1"] {}) :state)
          tree (list-view/render s0)
          lbl1-btn (find-by-testid tree "filter-label-lbl-1")
          s-all (make-ready-state db1)
          tree-all (list-view/render s-all)
          done-toggle (find-by-testid tree-all "task-toggle-tsk-3")]
      (is (some #{"bg-cyan-500/15"} (:class (node-attrs lbl1-btn))))
      (is (= "✓" (hiccup-text done-toggle)))
      (is (some? (find-by-testid tree-all "task-row-tsk-nodesc")))))

  (testing "UT-09/UT-10: modals edit column, empty delete-column, zero-label task modal, delete fallbacks, and unknown modal"
    (let [s-rich (make-ready-state (seed-with-tasks-and-labels))
          s-col-edit (:state (actions/apply-action s-rich [:modal/open-edit-column "col-todo"] {}))
          col-edit-tree (modals/render s-col-edit)]
      (is (str/includes? (hiccup-text col-edit-tree) "列を編集"))
      (let [s-empty-del (:state (actions/apply-action (make-ready-state) [:modal/open-delete-column "col-todo"] {}))
            empty-del-tree (modals/render s-empty-del)]
        (is (some? (find-by-testid empty-del-tree "delete-col-modal")))
        (is (nil? (find-by-testid empty-del-tree "select-migrate-col"))))
      (let [s-task-nolbl (:state (actions/apply-action (make-ready-state) [:modal/open-create-task nil] {}))
            nolbl-tree (modals/render s-task-nolbl)]
        (is (some? (find-by-testid nolbl-tree "task-modal")))
        (is (empty? (find-all-by-testid-prefix nolbl-tree "toggle-task-label-"))))
      (let [s-task-edit (:state (actions/apply-action s-rich [:modal/open-edit-task "tsk-1"] {}))
            edit-tree (modals/render s-task-edit)]
        (is (str/includes? (hiccup-text edit-tree) "タスクを編集"))
        (is (str/includes? (hiccup-text (find-by-testid edit-tree "toggle-task-label-lbl-1")) "✓")))
      (let [del-task-missing (modals/render (assoc s-rich :modal {:type :delete-task :task-id "missing"}))
            del-lbl-missing (modals/render (assoc s-rich :modal {:type :delete-label :label-id "missing"}))
            unknown-modal (modals/render (assoc s-rich :modal {:type :unknown}))]
        (is (str/includes? (hiccup-text del-task-missing) "missing"))
        (is (str/includes? (hiccup-text del-lbl-missing) "missing"))
        (is (nil? unknown-modal)))))

  (testing "UT-09/UT-10: root phase :loading, save-state :saving/:saved/:error (with & without data-path), and view switching"
    (let [s-loading (state/initial-state)
          loading-tree (root/render s-loading)]
      (is (str/includes? (hiccup-text loading-tree) "Loading workspace..."))
      (is (nil? (find-by-testid loading-tree "app-shell"))))
    (let [s-saving (assoc (make-ready-state) :save-state {:status :saving :revision 1 :last-saved-revision 0 :error nil})
          s-saved (assoc (make-ready-state) :save-state {:status :saved :revision 1 :last-saved-revision 1 :error nil})
          s-err-no-path (assoc (make-ready-state) :save-state {:status :error :revision 1 :last-saved-revision 0 :error {:code "E_STORAGE_IO" :message "IO fail"}})
          s-err-with-path (assoc (make-ready-state) :save-state {:status :error :revision 1 :last-saved-revision 0 :error {:code "E_STORAGE_IO" :message "IO fail" :data-path "/tmp/x.edn"}})
          s-kanban (assoc (make-ready-state) :view :kanban)
          s-labels (assoc (make-ready-state) :view :labels)]
      (is (str/includes? (hiccup-text (find-by-testid (root/render s-saving) "save-status")) "Saving..."))
      (is (str/includes? (hiccup-text (find-by-testid (root/render s-saved) "save-status")) "Offline • Saved"))
      (is (some? (find-by-testid (root/render s-err-no-path) "save-error-banner")))
      (is (str/includes? (hiccup-text (find-by-testid (root/render s-err-with-path) "save-error-banner")) "/tmp/x.edn"))
      (is (some? (find-by-testid (root/render s-kanban) "kanban-view")))
      (is (some? (find-by-testid (root/render s-labels) "labels-view"))))))

(deftest ut-09-ut-10-actions-edge-cases-and-ipc-failures-test
  (testing "UT-09/UT-10: pure action edge cases, no-ops, normalization, filter cleanup, and unknown ops"
    (let [s0 (make-ready-state (seed-with-tasks-and-labels))]
      ;; modal/close & missing open/edit/delete targets
      (is (nil? (get-in (actions/apply-action (assoc s0 :modal {:type :task}) [:modal/close] {}) [:state :modal])))
      (is (= s0 (:state (actions/apply-action s0 [:modal/open-edit-task "missing"] {}))))
      (is (= s0 (:state (actions/apply-action s0 [:modal/open-edit-column "missing"] {}))))
      (is (= s0 (:state (actions/apply-action s0 [:label-form/edit "missing"] {}))))
      (is (some? (get-in (actions/apply-action (assoc s0 :modal {:type :delete-task :task-id "missing"})
                                               [:modal/confirm-delete-task] {})
                         [:state :modal :error])))
      (is (some? (get-in (actions/apply-action (assoc s0 :modal {:type :delete-label :label-id "missing"})
                                               [:modal/confirm-delete-label] {})
                         [:state :modal :error])))

      ;; Deleting a label currently loaded into :label-form resets :label-form
      (let [s-editing-lbl (-> s0
                                (actions/apply-action [:label-form/edit "lbl-1"] {}) :state
                                (actions/apply-action [:modal/open-delete-label "lbl-1"] {}) :state)
            r-del-lbl (actions/apply-action s-editing-lbl [:modal/confirm-delete-label] {})
            lf (get-in r-del-lbl [:state :label-form])]
        (is (= :save (get-in r-del-lbl [:effect :type])))
        (is (= :create (:mode lf)))
        (is (nil? (:label-id lf)))
        (is (= "" (:name lf)))
        (is (nil? (:error lf)))
        (is (schema/valid-hex-color? (:color lf))))

      ;; Deleting filtered column clears :filters :column-id
      (let [s-col-filt (-> s0
                             (actions/apply-action [:filter/set-column "col-todo"] {}) :state
                             (actions/apply-action [:modal/open-delete-column "col-todo"] {}) :state
                             (actions/apply-action [:modal/set-delete-col-target "col-doing"] {}) :state)
            r-del-col (actions/apply-action s-col-filt [:modal/confirm-delete-column] {})]
        (is (= :save (get-in r-del-col [:effect :type])))
        (is (nil? (get-in r-del-col [:state :filters :column-id]))))

      ;; Filter set-column blank -> nil, toggle-label OFF, task/toggle-complete missing
      (let [s-col1 (:state (actions/apply-action s0 [:filter/set-column "col-todo"] {}))
            s-col2 (:state (actions/apply-action s-col1 [:filter/set-column ""] {}))
            s-lbl1 (:state (actions/apply-action s0 [:filter/toggle-label "lbl-1"] {}))
            s-lbl2 (:state (actions/apply-action s-lbl1 [:filter/toggle-label "lbl-1"] {}))]
        (is (= "col-todo" (get-in s-col1 [:filters :column-id])))
        (is (nil? (get-in s-col2 [:filters :column-id])))
        (is (= #{"lbl-1"} (get-in s-lbl1 [:filters :label-ids])))
        (is (= #{} (get-in s-lbl2 [:filters :label-ids]))))
      (is (nil? (:effect (actions/apply-action s0 [:task/toggle-complete "missing"] {}))))

      ;; Numeric parsing at submit time in modal/submit-task & :id-fn / :now-fn option resolution (PG #3)
      (let [s-task (-> s0
                       (actions/apply-action [:modal/open-create-task nil] {}) :state
                       (actions/apply-action [:modal/set-task-field :title "Opts Task"] {}) :state
                       (actions/apply-action [:modal/set-task-field :urgency "85"] {}) :state
                       (actions/apply-action [:modal/set-task-field :importance ""] {}) :state)
            r-bad-imp (actions/apply-action s-task [:modal/submit-task] {:id-fn (constantly "t-opt") :now-fn (constantly t0)})
            s-neg (:state (actions/apply-action (:state r-bad-imp) [:modal/set-task-field :importance "-1"] {}))
            r-neg-imp (actions/apply-action s-neg [:modal/submit-task] {:id-fn (constantly "t-opt") :now-fn (constantly t0)})
            s-fixed (:state (actions/apply-action (:state r-neg-imp) [:modal/set-task-field :importance "75"] {}))
            r-ok (actions/apply-action s-fixed [:modal/submit-task] {:id-fn (constantly "t-opt") :now-fn (constantly t0)})]
        (is (= "85" (get-in s-task [:modal :fields :urgency])))
        (is (= "" (get-in s-task [:modal :fields :importance])))
        (is (= "-1" (get-in s-neg [:modal :fields :importance])))
        (is (nil? (:effect r-bad-imp)))
        (is (= :E_VALIDATION_FAILED (get-in r-bad-imp [:state :modal :error :code])))
        (is (= :importance (get-in r-bad-imp [:state :modal :error :field])))
        (is (nil? (:effect r-neg-imp)))
        (is (= :E_VALIDATION_FAILED (get-in r-neg-imp [:state :modal :error :code])))
        (is (= :importance (get-in r-neg-imp [:state :modal :error :field])))
        (is (= :save (get-in r-ok [:effect :type])))
        (is (= 85 (:urgency (db/get-task (get-in r-ok [:state :db]) "t-opt"))))
        (is (= 75 (:importance (db/get-task (get-in r-ok [:state :db]) "t-opt")))))

      ;; Kanban drop no-op, a3 fallback, invalid target column, missing move-dir, column reorder edges, unknown op
      (let [r-drop-noop (actions/apply-action s0 [:kanban/drop "col-doing" 0] {})
            r-drop-a3 (actions/apply-action s0 [:kanban/drop "col-doing" 0 "tsk-1"] {:now t2})
            r-drop-bad-col (actions/apply-action s0 [:kanban/drop "col-missing" 0 "tsk-1"] {:now t2})
            r-move-missing (actions/apply-action s0 [:kanban/move-dir "missing" :right] {})
            r-col-left-edge (actions/apply-action s0 [:column/reorder "col-todo" :left] {})
            r-col-right-edge (actions/apply-action s0 [:column/reorder "col-done" :right] {})
            r-col-bad-dir (actions/apply-action s0 [:column/reorder "col-todo" :up] {})
            r-col-missing (actions/apply-action s0 [:column/reorder "col-missing" :right] {})
            r-unknown (actions/apply-action s0 [:unknown/op] {})]
        (is (nil? (:effect r-drop-noop)))
        (is (= :save (get-in r-drop-a3 [:effect :type])))
        (is (= "col-doing" (:column-id (db/get-task (get-in r-drop-a3 [:state :db]) "tsk-1"))))
        (is (nil? (:effect r-drop-bad-col)))
        (is (nil? (:effect r-move-missing)))
        (is (nil? (:effect r-col-left-edge)))
        (is (nil? (:effect r-col-right-edge)))
        (is (nil? (:effect r-col-bad-dir)))
        (is (nil? (:effect r-col-missing)))
        (is (nil? (:effect r-unknown))))))

  (t/async done
    (run-async-steps done
      (fn []
        (let [null-err (.create js/Object nil)
              load-queue (atom [#js {:ok true :edn "{:corrupt" :dataPath "/tmp/c.edn"}
                                #js {:ok true :edn (pr-str (assoc (db/db->snapshot (db/seed-db)) :schema-version 99)) :dataPath "/tmp/i.edn"}
                                #js {:ok false}
                                :reject-err
                                :reject-null
                                :reject-str])
              d1 (make-deferred)
              d2 (make-deferred)
              save-queue (atom [(:promise d1) (:promise d2) :reject-save])
              reset-queue (atom [#js {:ok false :message "Denied"} :reject-reset])
              folder-queue (atom [#js {:ok false :message "No access"}
                                  #js {:ok false :message "No access recovery"}
                                  :reject-folder
                                  #js {:ok true}])
              api (make-mock-api
                   {:load-fn (fn []
                               (let [item (first @load-queue)]
                                 (swap! load-queue subvec 1)
                                 (cond
                                   (= :reject-err item) (js/Promise.reject (js/Error. "Load boom"))
                                   (= :reject-null item) (js/Promise.reject null-err)
                                   (= :reject-str item) (js/Promise.reject "String load error")
                                   :else (js/Promise.resolve item))))
                    :save-fn (fn [_]
                               (let [item (first @save-queue)]
                                 (swap! save-queue subvec 1)
                                 (if (= :reject-save item)
                                   (js/Promise.reject (js/Error. "Save boom"))
                                   item)))
                    :reset-fn (fn [_]
                                (let [item (first @reset-queue)]
                                  (swap! reset-queue subvec 1)
                                  (if (= :reject-reset item)
                                    (js/Promise.reject (js/Error. "Reset boom"))
                                    (js/Promise.resolve item))))
                    :open-folder-fn (fn []
                                      (let [item (first @folder-queue)]
                                        (swap! folder-queue subvec 1)
                                        (if (= :reject-folder item)
                                          (js/Promise.reject (js/Error. "Folder boom"))
                                          (js/Promise.resolve item))))})
              env {:api api :id-fn (constantly "id-x") :now-fn (constantly t0)}
              app-atom (atom (state/initial-state))]
          (-> (actions/load-workspace! app-atom env)
              (.then (fn [_]
                       (is (= :corrupt (get-in @app-atom [:recovery :status])))
                       (actions/load-workspace! app-atom env)))
              (.then (fn [_]
                       (is (= :incompatible (get-in @app-atom [:recovery :status])))
                       (actions/load-workspace! app-atom env)))
              (.then (fn [_]
                       (is (= :io-error (get-in @app-atom [:recovery :status])))
                       (is (= "Failed to load workspace" (get-in @app-atom [:recovery :message])))
                       (actions/load-workspace! app-atom env)))
              (.then (fn [_]
                       (is (= "Load boom" (get-in @app-atom [:recovery :message])))
                       (actions/load-workspace! app-atom env)))
              (.then (fn [_]
                       (is (= "Failed to load workspace" (get-in @app-atom [:recovery :message])))
                       (actions/load-workspace! app-atom env)))
              (.then (fn [_]
                       (is (= "String load error" (get-in @app-atom [:recovery :message])))
                       ;; reset-workspace! failure & reject
                       (actions/reset-workspace! app-atom env "corrupt")))
              (.then (fn [_]
                       (is (= "Denied" (get-in @app-atom [:recovery :message])))
                       (actions/reset-workspace! app-atom env "corrupt")))
              (.then (fn [_]
                       (is (= "Reset boom" (get-in @app-atom [:recovery :message])))
                       ;; open-data-folder! failure in :ready and :recovery, plus reject
                       (reset! app-atom (make-ready-state))
                       (actions/open-data-folder! app-atom env)))
              (.then (fn [_]
                       (is (= "No access" (get-in @app-atom [:save-state :error :message])))
                       (swap! app-atom assoc :phase :recovery :recovery {:status :corrupt :code "E" :message "m"})
                       (actions/open-data-folder! app-atom env)))
              (.then (fn [_]
                       (is (= "No access recovery" (get-in @app-atom [:recovery :message])))
                       (reset! app-atom (make-ready-state))
                       (actions/open-data-folder! app-atom env)))
              (.then (fn [_]
                       (is (= "Folder boom" (get-in @app-atom [:save-state :error :message])))
                       ;; dispatch! async handlers coverage
                       (actions/dispatch! app-atom env [:app/open-data-folder])))
              (.then (fn [_]
                       ;; persist-current-db!: resp-rev < cur-rev failure ignored; partial success keeps :saving; reject sets :error
                       (reset! app-atom (make-ready-state))
                       (let [p1 (actions/persist-current-db! app-atom env)
                             p2 (actions/persist-current-db! app-atom env)]
                         ((:resolve d1) #js {:ok false :revision 1 :code "E_STORAGE_IO" :message "Late rev1 fail"})
                         (-> p1
                             (.then (fn [_]
                                      (is (= :saving (get-in @app-atom [:save-state :status])))
                                      ;; Now resolve rev1-style partial ok on rev2? Wait: rev2=cur-rev, test reject next
                                      ((:resolve d2) #js {:ok true :revision 2})
                                      p2))
                             (.then (fn [_]
                                      (is (= :saved (get-in @app-atom [:save-state :status])))
                                      (actions/persist-current-db! app-atom env)))
                             (.then (fn [_]
                                      (is (= :error (get-in @app-atom [:save-state :status])))
                                      (is (= "Save boom" (get-in @app-atom [:save-state :error :message])))))))))))))))

(deftest atk-01-to-04-and-pg-qa-regression-test
  (testing "ATK-01a/b: invalid sort-by / sort-dir inputs safely fall back without crashing list-view/render"
    (let [s0 (make-ready-state (seed-with-tasks-and-labels))]
      (doseq [bad-by [nil "bogus" 123 :nonexistent]]
        (let [s1 (:state (actions/apply-action s0 [:filter/set-sort-by bad-by] {}))]
          (is (contains? #{:created-at :due-date :urgency :importance :custom-metric :title}
                         (get-in s1 [:filters :sort-by])))
          (is (some? (find-by-testid (list-view/render s1) "list-view")))))
      (doseq [bad-dir [nil 123 "sideways" :invalid]]
        (let [s1 (:state (actions/apply-action s0 [:filter/set-sort-dir bad-dir] {}))]
          (is (contains? #{:asc :desc} (get-in s1 [:filters :sort-dir])))
          (is (some? (find-by-testid (list-view/render s1) "list-view")))))))

  (testing "ATK-02a/b: modal :type guards prevent nil/wrong-type modal state corruption"
    (let [s0 (make-ready-state (seed-with-tasks-and-labels))
          snap0 (db/db->snapshot (:db s0))]
      (doseq [act [[:modal/submit-task]
                   [:modal/submit-column]
                   [:modal/confirm-delete-task]
                   [:modal/confirm-delete-column]
                   [:modal/confirm-delete-label]
                   [:modal/set-task-field :title "x"]
                   [:modal/toggle-task-label "lbl-1"]
                   [:modal/set-col-field :name "x"]
                   [:modal/set-delete-col-target "col-doing"]]]
        (let [res (actions/apply-action s0 act {:id "x" :now t0})]
          (is (nil? (:effect res)) (str "Expected nil effect for " (pr-str act)))
          (is (nil? (get-in res [:state :modal])) (str "Expected nil modal for " (pr-str act)))
          (is (= snap0 (db/db->snapshot (get-in res [:state :db]))))))
      ;; Opening :column modal and firing :modal/submit-task or :modal/set-task-field must not corrupt :column modal
      (let [s-col (:state (actions/apply-action s0 [:modal/open-create-column] {}))
            r1 (actions/apply-action s-col [:modal/submit-task] {:id "x" :now t0})
            r2 (actions/apply-action s-col [:modal/set-task-field :title "hack"] {})]
        (is (nil? (:effect r1)))
        (is (= :column (get-in r1 [:state :modal :type])))
        (is (= (:modal s-col) (get-in r1 [:state :modal])))
        (is (= snap0 (db/db->snapshot (get-in r1 [:state :db]))))
        (is (= (:modal s-col) (get-in r2 [:state :modal]))))))

  (testing "ATK-04a/b: delete-task-modal and delete-label-modal render delete-task-error / delete-label-error"
    (let [s0 (make-ready-state (seed-with-tasks-and-labels))
          r-del-task (actions/apply-action (assoc s0 :modal {:type :delete-task :task-id "missing" :error nil})
                                           [:modal/confirm-delete-task] {})
          task-tree (modals/render (:state r-del-task))
          r-del-lbl (actions/apply-action (assoc s0 :modal {:type :delete-label :label-id "missing" :error nil})
                                          [:modal/confirm-delete-label] {})
          lbl-tree (modals/render (:state r-del-lbl))]
      (is (some? (find-by-testid task-tree "delete-task-error")))
      (is (not (str/blank? (hiccup-text (find-by-testid task-tree "delete-task-error")))))
      (is (some? (find-by-testid lbl-tree "delete-label-error")))
      (is (not (str/blank? (hiccup-text (find-by-testid lbl-tree "delete-label-error")))))))

  (testing "PG #4: kanban-view renders hidden-created-notice for active keyword/label filter, and ignores list-only :show-done? false"
    (let [s-kb (-> (make-ready-state (seed-with-tasks-and-labels))
                   (actions/apply-action [:nav/set-view :kanban] {}) :state
                   (actions/apply-action [:filter/set-keyword "Alpha"] {}) :state)
          s-open (:state (actions/apply-action s-kb [:modal/open-create-task "col-todo"] {}))
          s-title (:state (actions/apply-action s-open [:modal/set-task-field :title "Hidden Kanban Task"] {}))
          r-create (actions/apply-action s-title [:modal/submit-task] {:id "tsk-kb-hidden" :now t2})
          kb-tree (kanban-view/render (:state r-create))]
      (is (= :save (get-in r-create [:effect :type])))
      (is (= :hidden-created (get-in r-create [:state :notice :type])))
      (is (some? (find-by-testid kb-tree "hidden-created-notice")))
      (is (some? (find-by-testid kb-tree "btn-clear-hidden-filter"))))
    ;; With :show-done? false (from List view) while in :kanban view, creating in Done column IS visible on Kanban -> NO false hidden notice
    (let [s-kb-done (-> (make-ready-state (seed-with-tasks-and-labels))
                        (actions/apply-action [:filter/set-show-done false] {}) :state
                        (actions/apply-action [:nav/set-view :kanban] {}) :state)
          s-open (:state (actions/apply-action s-kb-done [:modal/open-create-task "col-done"] {}))
          s-title (:state (actions/apply-action s-open [:modal/set-task-field :title "Visible Done In Kanban"] {}))
          r-create (actions/apply-action s-title [:modal/submit-task] {:id "tsk-kb-done" :now t2})]
      (is (= :save (get-in r-create [:effect :type])))
      (is (nil? (get-in r-create [:state :notice])))))

  (testing "QA #5: filtered kanban move preserves hidden task ordering (:visible-task-ids propagation)"
    (let [db0 (db/seed-db)
          db1 (get-in (domain/create-task db0 {:title "Vis First" :column-id "col-todo"} {:id "v1" :now t0}) [:ok :db])
          db2 (get-in (domain/create-task db1 {:title "Hidden Middle" :column-id "col-todo"} {:id "h1" :now t1}) [:ok :db])
          db3 (get-in (domain/create-task db2 {:title "Vis Second" :column-id "col-todo"} {:id "v2" :now t2}) [:ok :db])
          db4 (get-in (domain/create-task db3 {:title "Hidden Tail" :column-id "col-todo"} {:id "h2" :now t2}) [:ok :db])
          s0 (-> (make-ready-state db4)
                 (actions/apply-action [:nav/set-view :kanban] {}) :state
                 (actions/apply-action [:filter/set-keyword "Vis"] {}) :state)
          r-down (actions/apply-action s0 [:kanban/move-dir "v1" :down] {:now t2})
          db-after-down (get-in r-down [:state :db])]
      ;; Moving v1 down among visible tasks places v1 after v2 while preserving hidden h1 < h2 ordering
      (is (= :save (get-in r-down [:effect :type])))
      (is (= ["h1" "v2" "v1" "h2"]
             (mapv :id (sort-by :position (filter #(= "col-todo" (:column-id %)) (db/list-tasks db-after-down))))))
      ;; Also test filtered :kanban/drop to another column while preserving source hidden tasks order
      (let [r-drop (-> (:state r-down)
                       (actions/apply-action [:kanban/drag-start "v2"] {}) :state
                       (actions/apply-action [:kanban/drop "col-doing" 0] {:now t2}))
            db-after-drop (get-in r-drop [:state :db])]
        (is (= :save (get-in r-drop [:effect :type])))
        (is (= "col-doing" (:column-id (db/get-task db-after-drop "v2"))))
        (is (= ["h1" "v1" "h2"]
               (mapv :id (sort-by :position (filter #(= "col-todo" (:column-id %)) (db/list-tasks db-after-drop)))))))))

  (testing "QA #5: task validation exact :code/:field assertions, edit-mode errors, due-date clear, and initial Offline • Ready"
    (let [s0 (make-ready-state (seed-with-tasks-and-labels))
          snap0 (db/db->snapshot (:db s0))]
      (is (str/includes? (hiccup-text (find-by-testid (root/render s0) "save-status")) "Offline • Ready"))
      (doseq [[patch exp-code exp-field]
              [[{:title ""} :E_VALIDATION_FAILED :title]
               [{:title (apply str (repeat 201 "a"))} :E_VALIDATION_FAILED :title]
               [{:title "Ok" :due-date "2026-02-30"} :E_VALIDATION_FAILED :due-date]
               [{:title "Ok" :urgency "101"} :E_VALIDATION_FAILED :urgency]
               [{:title "Ok" :importance "-1"} :E_VALIDATION_FAILED :importance]
               [{:title "Ok" :custom-metric "abc"} :E_VALIDATION_FAILED :custom-metric]
               [{:title "Ok" :column-id "col-missing"} :E_COLUMN_NOT_FOUND :column-id]]]
        (let [s-open (:state (actions/apply-action s0 [:modal/open-create-task nil] {}))
              s-ed (reduce-kv (fn [st k v] (:state (actions/apply-action st [:modal/set-task-field k v] {}))) s-open patch)
              res (actions/apply-action s-ed [:modal/submit-task] {:id "t-bad" :now t0})]
          (is (nil? (:effect res)))
          (is (= exp-code (get-in res [:state :modal :error :code])))
          (is (= exp-field (get-in res [:state :modal :error :field])))
          (is (= snap0 (db/db->snapshot (get-in res [:state :db]))))))
      ;; Edit mode validation failure preserves DB, and clearing due-date "" sets :due-date nil
      (let [s-edit (:state (actions/apply-action s0 [:modal/open-edit-task "tsk-1"] {}))
            r-edit-bad (-> s-edit
                           (actions/apply-action [:modal/set-task-field :title ""] {}) :state
                           (actions/apply-action [:modal/submit-task] {:now t2}))
            r-edit-clear (-> s-edit
                             (actions/apply-action [:modal/set-task-field :due-date ""] {}) :state
                             (actions/apply-action [:modal/submit-task] {:now t2}))]
        (is (nil? (:effect r-edit-bad)))
        (is (= :E_VALIDATION_FAILED (get-in r-edit-bad [:state :modal :error :code])))
        (is (= snap0 (db/db->snapshot (get-in r-edit-bad [:state :db]))))
        (is (= :save (get-in r-edit-clear [:effect :type])))
        (is (nil? (:due-date (db/get-task (get-in r-edit-clear [:state :db]) "tsk-1")))))))

  (t/async done
    (run-async-steps done
      (fn []
        (let [;; ATK-03a: epoch isolation across load-workspace! while persist-current-db! is in flight
              d-stale-fail (make-deferred)
              d-stale-ok (make-deferred)
              d-partial-1 (make-deferred)
              d-partial-2 (make-deferred)
              save-calls (atom 0)
              api-epoch (make-mock-api
                         {:load-fn (fn [] (js/Promise.resolve #js {:ok true :status "loaded" :edn (codec/db->edn (db/seed-db)) :dataPath "/tmp/new.edn"}))
                          :save-fn (fn [_]
                                     (let [n (swap! save-calls inc)]
                                       (case n
                                         1 (:promise d-stale-fail)
                                         2 (:promise d-stale-ok)
                                         3 (:promise d-partial-1)
                                         (:promise d-partial-2))))})
              env-epoch {:api api-epoch :id-fn (constantly "t-ep") :now-fn (constantly t0)}
              app1 (atom (make-ready-state))
              ;; ATK-03b: reset-workspace! returns ok:true with corrupt EDN
              api-bad-reset (make-mock-api {:reset-fn (fn [_] (js/Promise.resolve #js {:ok true :edn "{:broken" :dataPath "/tmp/r.edn"}))})
              app-reset (atom (assoc (make-ready-state) :phase :recovery :recovery {:status :corrupt :code "E" :message "orig" :data-path "/tmp/r.edn"}))
              ;; ATK-03c: :api nil & missing methods + openDataFolder non-true ({} and nil)
              app-nil-api (atom (make-ready-state))
              api-empty-folder (make-mock-api {:open-folder-fn (fn [] (js/Promise.resolve #js {}))})
              api-nil-folder (make-mock-api {:open-folder-fn (fn [] (js/Promise.resolve nil))})]
          (-> (let [p-old-fail (actions/persist-current-db! app1 env-epoch)]
                ;; Complete load-workspace! while p-old-fail is still in flight
                (-> (actions/load-workspace! app1 env-epoch)
                    (.then (fn [_]
                             (is (= :idle (get-in @app1 [:save-state :status])))
                             ;; Now resolve stale save from previous epoch with failure -> MUST NOT touch new epoch's :idle
                             ((:resolve d-stale-fail) #js {:ok false :revision 1 :code "E_STORAGE_IO" :message "Old epoch fail"})
                             p-old-fail))
                    (.then (fn [_]
                             (is (= :idle (get-in @app1 [:save-state :status])))
                             (is (nil? (get-in @app1 [:save-state :error])))
                             ;; Now test stale success from previous epoch across another reload
                             (let [p-old-ok (actions/persist-current-db! app1 env-epoch)]
                               (-> (actions/load-workspace! app1 env-epoch)
                                   (.then (fn [_]
                                            ((:resolve d-stale-ok) #js {:ok true :revision 1})
                                            p-old-ok))
                                   (.then (fn [_]
                                            (is (= :idle (get-in @app1 [:save-state :status])))))))))))
              (.then (fn [_]
                       ;; QA #5: partial save success (rev 1 ok while rev 2 in flight) keeps :saving and updates :last-saved-revision
                       (reset! app1 (make-ready-state))
                       (let [p1 (actions/persist-current-db! app1 env-epoch)
                             p2 (actions/persist-current-db! app1 env-epoch)]
                         ((:resolve d-partial-1) #js {:ok true :revision 1})
                         (-> p1
                             (.then (fn [_]
                                      (is (= :saving (get-in @app1 [:save-state :status])))
                                      (is (= 1 (get-in @app1 [:save-state :last-saved-revision])))
                                      ((:resolve d-partial-2) #js {:ok true :revision 2})
                                      p2))
                             (.then (fn [_]
                                      (is (= :saved (get-in @app1 [:save-state :status])))
                                      (is (= 2 (get-in @app1 [:save-state :last-saved-revision])))))))))
              (.then (fn [_]
                       ;; ATK-03b: reset-workspace! returning corrupt EDN updates :recovery :message/:code
                       (actions/reset-workspace! app-reset {:api api-bad-reset} "corrupt")))
              (.then (fn [_]
                       (is (= :recovery (:phase @app-reset)))
                       (is (not= "orig" (get-in @app-reset [:recovery :message])))
                       (is (= "E_STORAGE_CORRUPT" (get-in @app-reset [:recovery :code])))))
              (.then (fn [_]
                       ;; ATK-03c: :api nil does not throw synchronously and surfaces error state cleanly
                       (actions/persist-current-db! app-nil-api {:api nil})))
              (.then (fn [_]
                       (is (= :error (get-in @app-nil-api [:save-state :status])))
                       (actions/load-workspace! app-nil-api {:api nil})))
              (.then (fn [_]
                       (is (= :recovery (:phase @app-nil-api)))
                       (actions/reset-workspace! app-nil-api {:api nil} "corrupt")))
              (.then (fn [_]
                       (is (= :recovery (:phase @app-nil-api)))
                       (reset! app-nil-api (make-ready-state))
                       (actions/open-data-folder! app-nil-api {:api nil})))
              (.then (fn [_]
                       (is (some? (get-in @app-nil-api [:save-state :error])))
                       ;; open-data-folder! non-true responses ({} and nil)
                       (reset! app-nil-api (make-ready-state))
                       (actions/open-data-folder! app-nil-api {:api api-empty-folder})))
              (.then (fn [_]
                       (is (some? (get-in @app-nil-api [:save-state :error])))
                       (reset! app-nil-api (make-ready-state))
                       (actions/open-data-folder! app-nil-api {:api api-nil-folder})))
              (.then (fn [_]
                       (is (some? (get-in @app-nil-api [:save-state :error])))))))))))

(defn- option-selected-map [select-node]
  (into {}
        (map (fn [opt]
               (let [attrs (node-attrs opt)]
                 [(:value attrs) (:selected attrs)])))
        (collect-nodes select-node #(= :option (first %)))))

(deftest uat-01-to-04-feedback-contracts-test
  (testing "UAT-1: due-date input uses type=\"date\" in task modal"
    (let [s0 (make-ready-state)
          s-open (:state (actions/apply-action s0 [:modal/open-create-task nil] {}))
          due-node (find-by-testid (modals/render s-open) "input-task-due")]
      (is (= "date" (:type (node-attrs due-node))))))

  (testing "UAT-2: <select> elements explicitly mark matching <option> :selected boolean"
    (let [s-rich (make-ready-state (seed-with-tasks-and-labels))
          ;; Task modal opened from Doing column marks col-doing :selected true and others :selected false
          s-create-doing (:state (actions/apply-action s-rich [:modal/open-create-task "col-doing"] {}))
          col-select (find-by-testid (modals/render s-create-doing) "select-task-column")
          col-opts (option-selected-map col-select)]
      (is (= {"col-todo" false "col-doing" true "col-done" false} col-opts))
      ;; List view filter-column, filter-sort-by, filter-sort-dir <option> :selected
      (let [s-filt (-> s-rich
                       (actions/apply-action [:filter/set-column "col-doing"] {}) :state
                       (actions/apply-action [:filter/set-sort-by :urgency] {}) :state
                       (actions/apply-action [:filter/set-sort-dir :desc] {}) :state)
            list-tree (list-view/render s-filt)
            fcol-opts (option-selected-map (find-by-testid list-tree "filter-column"))
            fsort-opts (option-selected-map (find-by-testid list-tree "filter-sort-by"))
            fdir-opts (option-selected-map (find-by-testid list-tree "filter-sort-dir"))
            default-fcol-opts (option-selected-map (find-by-testid (list-view/render s-rich) "filter-column"))]
        (is (= {"" false "col-todo" false "col-doing" true "col-done" false} fcol-opts))
        (is (= {"" true "col-todo" false "col-doing" false "col-done" false} default-fcol-opts))
        (is (true? (get fsort-opts "urgency")))
        (is (false? (get fsort-opts "created-at")))
        (is (= {"asc" false "desc" true} fdir-opts)))
      ;; Delete column modal select-migrate-col <option> :selected
      (let [s-del (-> s-rich
                      (actions/apply-action [:modal/open-delete-column "col-todo"] {}) :state
                      (actions/apply-action [:modal/set-delete-col-target "col-done"] {}) :state)
            mig-opts (option-selected-map (find-by-testid (modals/render s-del) "select-migrate-col"))]
        (is (= {"col-doing" false "col-done" true} mig-opts)))))

  (testing "UAT-3: label-color-palette and suggest-label-color avoid used and previous colors"
    (is (sequential? state/label-color-palette))
    (is (>= (count state/label-color-palette) 2))
    (is (every? schema/valid-hex-color? state/label-color-palette))
    (let [db0 (db/seed-db)
          first-color (first state/label-color-palette)
          db1 (get-in (domain/create-label db0 {:name "L1" :color first-color} {:id "lbl-u1"}) [:ok :db])
          suggested (state/suggest-label-color db1 first-color {})]
      (is (schema/valid-hex-color? suggested))
      (is (not= first-color suggested))
      ;; With :color-fn DI receiving candidate pool
      (is (= "#10b981" (state/suggest-label-color db1 first-color {:color-fn (constantly "#10b981")})))
      ;; Exhausting all palette colors still avoids prev-color
      (let [db-full (reduce-kv
                     (fn [d idx c]
                       (get-in (domain/create-label d {:name (str "C" idx) :color c} {:id (str "lbl-f-" idx)}) [:ok :db]))
                     db0
                     (vec state/label-color-palette))
            suggested-full (state/suggest-label-color db-full first-color {})]
        (is (schema/valid-hex-color? suggested-full))
        (is (not= first-color suggested-full)))
      ;; Non-string prev-color, non-fn :color-fn, and invalid :color-fn return fall back safely to palette
      (is (schema/valid-hex-color? (state/suggest-label-color db1 123 {})))
      (is (schema/valid-hex-color? (state/suggest-label-color db1 "#38bdf8" {:color-fn "not-a-fn"})))
      (is (some #{(state/suggest-label-color db1 "#38bdf8" {:color-fn (constantly "invalid-hex")})}
                state/label-color-palette))
      (is (some #{(state/suggest-label-color db1 "#38bdf8" {:color-fn (constantly nil)})}
                state/label-color-palette))))

  (testing "UAT-3: actions suggest new label color on :nav/set-view :labels, :label-form/submit, and :label-form/cancel"
    (let [s0 (make-ready-state)
          prev-col (get-in s0 [:label-form :color])
          ;; 1. :nav/set-view :labels suggests color when in :create mode with blank name
          s-nav-di (:state (actions/apply-action s0 [:nav/set-view :labels] {:color-fn (fn [cands] (last cands))}))
          s-nav-rand (:state (actions/apply-action s0 [:nav/set-view :labels] {}))
          ;; Does NOT overwrite when user already typed a name
          s-typed (-> s0
                      (actions/apply-action [:label-form/set-field :name "WIP"] {}) :state
                      (actions/apply-action [:label-form/set-field :color "#123456"] {}) :state)
          s-nav-keep (:state (actions/apply-action s-typed [:nav/set-view :labels] {}))]
      (is (schema/valid-hex-color? (get-in s-nav-di [:label-form :color])))
      (is (not= prev-col (get-in s-nav-di [:label-form :color])))
      (is (schema/valid-hex-color? (get-in s-nav-rand [:label-form :color])))
      (is (not= prev-col (get-in s-nav-rand [:label-form :color])))
      (is (= "#123456" (get-in s-nav-keep [:label-form :color])))

      ;; 2. :label-form/submit suggests a different valid color after creation
      (let [s-sub-in (-> s-nav-di
                         (actions/apply-action [:label-form/set-field :name "Backend"] {}) :state
                         (actions/apply-action [:label-form/set-field :color "#f43f5e"] {}) :state)
            r-sub-di (actions/apply-action s-sub-in [:label-form/submit]
                                           {:id "lbl-be" :color-fn (fn [cands] (first (remove #{"#f43f5e"} cands)))})
            r-sub-rand (actions/apply-action s-sub-in [:label-form/submit] {:id "lbl-be2"})]
        (is (= :save (get-in r-sub-di [:effect :type])))
        (is (schema/valid-hex-color? (get-in r-sub-di [:state :label-form :color])))
        (is (not= "#f43f5e" (get-in r-sub-di [:state :label-form :color])))
        (is (schema/valid-hex-color? (get-in r-sub-rand [:state :label-form :color])))
        (is (not= "#f43f5e" (get-in r-sub-rand [:state :label-form :color]))))

      ;; 3. :label-form/cancel suggests a valid color different from current form color
      (let [s-edit (-> s0
                       (actions/apply-action [:label-form/set-field :color "#f43f5e"] {}) :state)
            s-can-di (:state (actions/apply-action s-edit [:label-form/cancel]
                                                   {:color-fn (fn [cands] (first (remove #{"#f43f5e"} cands)))}))
            s-can-rand (:state (actions/apply-action s-edit [:label-form/cancel] {}))]
        (is (= :create (get-in s-can-di [:label-form :mode])))
        (is (schema/valid-hex-color? (get-in s-can-di [:label-form :color])))
        (is (not= "#f43f5e" (get-in s-can-di [:label-form :color])))
        (is (schema/valid-hex-color? (get-in s-can-rand [:label-form :color])))
        (is (not= "#f43f5e" (get-in s-can-rand [:label-form :color]))))))

  (testing "UAT-4: state/format-timestamp and created-at/updated-at rendering in list-view and modals"
    (is (= "" (state/format-timestamp nil)))
    (is (= "" (state/format-timestamp "")))
    (is (= "" (state/format-timestamp "   ")))
    (is (= "" (state/format-timestamp "not-a-timestamp")))
    (is (some? (re-matches #"\d{4}-\d{2}-\d{2} \d{2}:\d{2}"
                           (state/format-timestamp "2026-12-14T09:30:00.000Z"))))
    (is (some? (re-matches #"\d{4}-01-0[12] \d{2}:05"
                           (state/format-timestamp "2026-01-02T00:05:00.000Z"))))
    (let [s-rich (make-ready-state (seed-with-tasks-and-labels))
          list-tree (list-view/render s-rich)
          created-node (find-by-testid list-tree "task-created-at-tsk-1")
          s-edit (:state (actions/apply-action s-rich [:modal/open-edit-task "tsk-1"] {}))
          edit-tree (modals/render s-edit)
          modal-created (find-by-testid edit-tree "task-modal-created-at")
          modal-updated (find-by-testid edit-tree "task-modal-updated-at")
          s-create (:state (actions/apply-action s-rich [:modal/open-create-task nil] {}))
          create-tree (modals/render s-create)]
      (is (some? created-node))
      (is (some? (re-find #"\d{4}-\d{2}-\d{2} \d{2}:\d{2}" (hiccup-text created-node))))
      (is (some? modal-created))
      (is (some? (re-find #"\d{4}-\d{2}-\d{2} \d{2}:\d{2}" (hiccup-text modal-created))))
      (is (some? modal-updated))
      (is (some? (re-find #"\d{4}-\d{2}-\d{2} \d{2}:\d{2}" (hiccup-text modal-updated))))
      (is (nil? (find-by-testid create-tree "task-modal-created-at")))
      (is (nil? (find-by-testid create-tree "task-modal-updated-at"))))))
