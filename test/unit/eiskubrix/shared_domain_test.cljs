(ns eiskubrix.shared-domain-test
  (:require [cljs.test :refer [deftest is testing]]
            [eiskubrix.shared.db :as db]
            [eiskubrix.shared.domain :as domain]
            [eiskubrix.shared.schema :as schema]))

(def t0 "2026-12-11T00:00:00.000Z")
(def t1 "2026-12-11T01:00:00.000Z")
(def t2 "2026-12-11T02:00:00.000Z")

(defn- make-db
  ([] (make-db {}))
  ([{:keys [columns labels tasks]
     :or {columns [{:id "col-todo" :name "Todo" :order 0 :is-done false}
                   {:id "col-doing" :name "Doing" :order 1 :is-done false}
                   {:id "col-done" :name "Done" :order 2 :is-done true}]
          labels [{:id "lbl-1" :name "Frontend" :color "#38bdf8"}
                  {:id "lbl-2" :name "Urgent" :color "#f43f5e"}]
          tasks []}}]
   (db/snapshot->db
    {:schema-version 1
     :columns columns
     :labels labels
     :tasks tasks
     :settings {:custom-axis {:enabled false :name "" :min-label "Low" :max-label "High"}}})))

(deftest ut-01-create-task-defaults-and-boundaries-test
  (testing "UT-01: creates valid task with default column (first is-done=false) and default 50/50/50 coordinates"
    (let [db0 (make-db)
          res (domain/create-task db0 {:title "  First Task  "} {:id "tsk-1" :now t0})
          task (get-in res [:ok :task])
          db1 (get-in res [:ok :db])]
      (is (some? db1))
      (is (= "tsk-1" (:id task)))
      (is (= "First Task" (:title task)))
      (is (= "" (:description task)))
      (is (= "col-todo" (:column-id task)))
      (is (= 0 (:position task)))
      (is (nil? (:due-date task)))
      (is (= [] (:label-ids task)))
      (is (= 50 (:urgency task)))
      (is (= 50 (:importance task)))
      (is (= 50 (:custom-metric task)))
      (is (= t0 (:created-at task)))
      (is (= t0 (:updated-at task)))
      (is (= task (db/get-task db1 "tsk-1")))))

  (testing "UT-01: default column picks first is-done=false even when done column has order 0, and falls back to order 0 when all columns are is-done=true"
    (let [db-done-first (make-db {:columns [{:id "col-done" :name "Done" :order 0 :is-done true}
                                            {:id "col-backlog" :name "Backlog" :order 1 :is-done false}
                                            {:id "col-active" :name "Active" :order 2 :is-done false}]})
          res1 (domain/create-task db-done-first {:title "Task A"} {:id "tsk-a" :now t0})
          db-all-done (make-db {:columns [{:id "col-d1" :name "Done1" :order 0 :is-done true}
                                          {:id "col-d2" :name "Done2" :order 1 :is-done true}]})
          res2 (domain/create-task db-all-done {:title "Task B"} {:id "tsk-b" :now t0})]
      (is (= "col-backlog" (get-in res1 [:ok :task :column-id])))
      (is (= "col-d1" (get-in res2 [:ok :task :column-id])))))

  (testing "UT-01: title length boundaries (empty, whitespace, 200 ok, trimmed 200 ok, 201 rejected)"
    (let [db0 (make-db)
          snap0 (db/db->snapshot db0)
          title-200 (apply str (repeat 200 "a"))
          title-201 (apply str (repeat 201 "a"))]
      (is (some? snap0))
      (is (= title-200 (get-in (domain/create-task db0 {:title title-200} {:id "t-200" :now t0})
                               [:ok :task :title])))
      (is (= title-200 (get-in (domain/create-task db0 {:title (str "  " title-200 "  ")} {:id "t-trim" :now t0})
                               [:ok :task :title])))
      (doseq [bad-title ["" "   \t\n  " nil title-201]]
        (let [res (domain/create-task db0 {:title bad-title} {:id "t-bad" :now t0})]
          (is (= :E_VALIDATION_FAILED (get-in res [:error :code])))
          (is (= :title (get-in res [:error :field])))
          (is (= snap0 (db/db->snapshot db0)))))))

  (testing "UT-01: description boundaries (2000 ok, 2001 rejected)"
    (let [db0 (make-db)
          desc-2000 (apply str (repeat 2000 "d"))
          desc-2001 (apply str (repeat 2001 "d"))]
      (is (= desc-2000 (get-in (domain/create-task db0 {:title "Ok" :description desc-2000} {:id "t-d2000" :now t0})
                               [:ok :task :description])))
      (let [res (domain/create-task db0 {:title "Bad" :description desc-2001} {:id "t-d2001" :now t0})]
        (is (= :E_VALIDATION_FAILED (get-in res [:error :code])))
        (is (= :description (get-in res [:error :field]))))))

  (testing "UT-01: calendar due-date boundaries (2026-02-28 ok, 2024-02-29 ok, 2026-02-30 rejected)"
    (let [db0 (make-db)]
      (is (= "2026-02-28" (get-in (domain/create-task db0 {:title "D1" :due-date "2026-02-28"} {:id "t-1" :now t0})
                                  [:ok :task :due-date])))
      (is (= "2024-02-29" (get-in (domain/create-task db0 {:title "D2" :due-date "2024-02-29"} {:id "t-2" :now t0})
                                  [:ok :task :due-date])))
      (doseq [bad-date ["2026-02-30" "2026-02-29" "2026-13-01"]]
        (let [res (domain/create-task db0 {:title "BadDate" :due-date bad-date} {:id "t-bad" :now t0})]
          (is (= :E_VALIDATION_FAILED (get-in res [:error :code])))
          (is (= :due-date (get-in res [:error :field])))))))

  (testing "UT-01: coordinate boundaries (0/100 ok, -1/101/NaN/Infinity rejected) and missing column rejected"
    (let [db0 (make-db)
          res-min (domain/create-task db0 {:title "Min" :urgency 0 :importance 0 :custom-metric 0} {:id "t-min" :now t0})
          res-max (domain/create-task db0 {:title "Max" :urgency 100 :importance 100 :custom-metric 100} {:id "t-max" :now t0})]
      (is (= 0 (get-in res-min [:ok :task :urgency])))
      (is (= 100 (get-in res-max [:ok :task :custom-metric])))
      (doseq [[field bad-val] [[:urgency -1] [:urgency 101] [:urgency js/NaN] [:urgency js/Infinity]
                               [:importance -1] [:importance 101] [:importance js/NaN] [:importance (- js/Infinity)]
                               [:custom-metric -1] [:custom-metric 101] [:custom-metric js/NaN] [:custom-metric js/Infinity]]]
        (let [res (domain/create-task db0 (assoc {:title "BadCoord"} field bad-val) {:id "t-bc" :now t0})]
          (is (= :E_VALIDATION_FAILED (get-in res [:error :code])))
          (is (= field (get-in res [:error :field])))))
      (let [res-col (domain/create-task db0 {:title "NoCol" :column-id "col-missing"} {:id "t-nc" :now t0})]
        (is (= :E_COLUMN_NOT_FOUND (get-in res-col [:error :code]))))
      (let [db1 (get-in (domain/create-task db0 {:title "Existing"} {:id "t-dup" :now t0}) [:ok :db])
            snap1 (db/db->snapshot db1)]
        (doseq [bad-id ["t-dup" "" "   "]]
          (let [res (domain/create-task db1 {:title "BadId"} {:id bad-id :now t0})]
            (is (= :E_VALIDATION_FAILED (get-in res [:error :code])))
            (is (= snap1 (db/db->snapshot db1))))))
      (let [res-default (domain/create-task db0 {:title "Default Opts"})]
        (is (some? (get-in res-default [:ok :db])))
        (is (string? (get-in res-default [:ok :task :id])))
        (is (not= "" (get-in res-default [:ok :task :id])))
        (is (string? (get-in res-default [:ok :task :created-at])))
        (is (string? (get-in res-default [:ok :task :updated-at])))))))

(deftest ut-02-edit-and-delete-task-test
  (testing "UT-02: updates all task attributes, bumps updated-at while preserving created-at, and keeps state unchanged on invalid input"
    (let [db0 (make-db)
          db1 (get-in (domain/create-task db0 {:title "Init" :column-id "col-todo"} {:id "t-1" :now t0}) [:ok :db])
          db2 (get-in (domain/create-task db1 {:title "Stay" :column-id "col-todo"} {:id "t-2" :now t0}) [:ok :db])
          upd (domain/update-task db2 "t-1"
                                  {:title "  Updated  "
                                   :description "Details"
                                   :due-date "2026-12-25"
                                   :column-id "col-doing"
                                   :label-ids ["lbl-2" "lbl-1"]
                                   :urgency 95
                                   :importance 85
                                   :custom-metric 75}
                                  {:now t1})
          db3 (get-in upd [:ok :db])
          task1 (get-in upd [:ok :task])]
      (is (= "Updated" (:title task1)))
      (is (= "Details" (:description task1)))
      (is (= "2026-12-25" (:due-date task1)))
      (is (= "col-doing" (:column-id task1)))
      (is (= 0 (:position task1)))
      (is (= ["lbl-2" "lbl-1"] (:label-ids task1)))
      (is (= 95 (:urgency task1)))
      (is (= 85 (:importance task1)))
      (is (= 75 (:custom-metric task1)))
      (is (= t0 (:created-at task1)))
      (is (= t1 (:updated-at task1)))
      (is (= 0 (:position (db/get-task db3 "t-2"))))
      (let [snap-before (db/db->snapshot db3)
            bad-upd (domain/update-task db3 "t-1" {:title "" :urgency 101} {:now t2})]
        (is (some? snap-before))
        (is (= :E_VALIDATION_FAILED (get-in bad-upd [:error :code])))
        (is (= snap-before (db/db->snapshot db3)))
        (doseq [[field bad-patch] [[:urgency {:urgency nil}]
                                   [:description {:description nil}]
                                   [:label-ids {:label-ids nil}]]]
          (let [res-nil (domain/update-task db3 "t-1" bad-patch {:now t2})]
            (is (= :E_VALIDATION_FAILED (get-in res-nil [:error :code])))
            (is (= field (get-in res-nil [:error :field])))
            (is (= snap-before (db/db->snapshot db3))))))
      ;; Clear due-date (2026-12-25 -> nil) and unassign labels via update-task
      (let [res-clear (domain/update-task db3 "t-1" {:due-date nil :label-ids ["lbl-1"]} {:now t2})
            db4 (get-in res-clear [:ok :db])
            t1-c (get-in res-clear [:ok :task])
            res-empty-lbl (domain/update-task db4 "t-1" {:label-ids []})
            t1-e (get-in res-empty-lbl [:ok :task])]
        (is (nil? (:due-date t1-c)))
        (is (= ["lbl-1"] (:label-ids t1-c)))
        (is (= 95 (:urgency t1-c)))
        (is (= [] (:label-ids t1-e)))
        (is (string? (:updated-at t1-e))))
      (is (= :E_TASK_NOT_FOUND (get-in (domain/update-task db3 "t-missing" {:title "X"} {:now t2})
                                       [:error :code])))))

  (testing "UT-02: delete-task renumbers remaining column positions 0..k-1 and rejects missing task ID"
    (let [db0 (make-db {:tasks [{:id "t-0" :title "T0" :description "" :column-id "col-todo" :position 0
                                 :due-date nil :label-ids [] :urgency 50 :importance 50 :custom-metric 50
                                 :created-at t0 :updated-at t0}
                                {:id "t-1" :title "T1" :description "" :column-id "col-todo" :position 1
                                 :due-date nil :label-ids [] :urgency 50 :importance 50 :custom-metric 50
                                 :created-at t0 :updated-at t0}
                                {:id "t-2" :title "T2" :description "" :column-id "col-todo" :position 2
                                 :due-date nil :label-ids [] :urgency 50 :importance 50 :custom-metric 50
                                 :created-at t0 :updated-at t0}]})
          res (domain/delete-task db0 "t-1")
          db1 (get-in res [:ok :db])]
      (is (nil? (db/get-task db1 "t-1")))
      (is (= 0 (:position (db/get-task db1 "t-0"))))
      (is (= 1 (:position (db/get-task db1 "t-2"))))
      (is (= :E_TASK_NOT_FOUND (get-in (domain/delete-task db1 "t-missing") [:error :code]))))))

(deftest ut-03-completion-toggle-test
  (testing "UT-03: can-toggle-done? is true when both done/incomplete columns exist, false when all incomplete or all done"
    (let [db-mixed (make-db)
          db-all-incomplete (make-db {:columns [{:id "c1" :name "Todo" :order 0 :is-done false}
                                                {:id "c2" :name "Doing" :order 1 :is-done false}]})
          db-all-done (make-db {:columns [{:id "c1" :name "Done1" :order 0 :is-done true}
                                          {:id "c2" :name "Done2" :order 1 :is-done true}]})]
      (is (true? (domain/can-toggle-done? db-mixed)))
      (is (false? (domain/can-toggle-done? db-all-incomplete)))
      (is (false? (domain/can-toggle-done? db-all-done)))
      (let [db-inc-with-task (get-in (domain/create-task db-all-incomplete {:title "Solo"} {:id "t-s" :now t0}) [:ok :db])
            res-blocked (domain/toggle-task-done db-inc-with-task "t-s" {:now t1})]
        (is (= :E_NO_OPPOSITE_COLUMN (get-in res-blocked [:error :code]))))))

  (testing "UT-03: toggle-task-done moves incomplete->first done column end and done->first incomplete column end with position renumbering"
    (let [db0 (make-db {:columns [{:id "col-todo" :name "Todo" :order 0 :is-done false}
                                  {:id "col-doing" :name "Doing" :order 1 :is-done false}
                                  {:id "col-done1" :name "Done" :order 2 :is-done true}
                                  {:id "col-done2" :name "Archive" :order 3 :is-done true}]
                        :tasks [{:id "t-1" :title "T1" :description "" :column-id "col-doing" :position 0
                                 :due-date nil :label-ids [] :urgency 50 :importance 50 :custom-metric 50
                                 :created-at t0 :updated-at t0}
                                {:id "t-2" :title "T2" :description "" :column-id "col-doing" :position 1
                                 :due-date nil :label-ids [] :urgency 50 :importance 50 :custom-metric 50
                                 :created-at t0 :updated-at t0}
                                {:id "t-d" :title "TD" :description "" :column-id "col-done1" :position 0
                                 :due-date nil :label-ids [] :urgency 50 :importance 50 :custom-metric 50
                                 :created-at t0 :updated-at t0}]})
          res1 (domain/toggle-task-done db0 "t-1" {:now t1})
          db1 (get-in res1 [:ok :db])
          t1-after (get-in res1 [:ok :task])]
      (is (= "col-done1" (:column-id t1-after)))
      (is (= 1 (:position t1-after)))
      (is (= t1 (:updated-at t1-after)))
      (is (= 0 (:position (db/get-task db1 "t-2"))))
      (let [res2 (domain/toggle-task-done db1 "t-1" {:now t2})
            db2 (get-in res2 [:ok :db])
            t1-reopened (get-in res2 [:ok :task])]
        (is (= "col-todo" (:column-id t1-reopened)))
        (is (= 0 (:position t1-reopened)))
        (is (= t2 (:updated-at t1-reopened)))
        (is (= 0 (:position (db/get-task db2 "t-d")))))
      (is (= :E_TASK_NOT_FOUND (get-in (domain/toggle-task-done db0 "t-missing" {:now t1})
                                       [:error :code]))))))

(deftest ut-04-dt-12-to-18-filter-and-sort-test
  (testing "DT-12..DT-18: matches-task-filter? MC/DC all 7 rows"
    (let [col-done {:id "col-done" :name "Done" :order 1 :is-done true}
          col-todo {:id "col-todo" :name "Todo" :order 0 :is-done false}
          task-done {:id "t-d" :title "Build Matrix" :description "Alpha release"
                     :column-id "col-done" :label-ids ["lbl-1" "lbl-2"]}
          task-todo {:id "t-t" :title "Build Matrix" :description "Alpha release"
                     :column-id "col-todo" :label-ids ["lbl-1" "lbl-2"]}]
      ;; DT-12: kw=T, col=T, labels=T, show-done?=T, col.is-done=T -> true
      (is (true? (db/matches-task-filter? task-done col-done
                                          {:keyword "MATRIX" :column-id "col-done" :label-ids ["lbl-1" "lbl-2"] :show-done? true})))
      ;; DT-13: kw=T, col=T, labels=T, show-done?=F, col.is-done=F -> true
      (is (true? (db/matches-task-filter? task-todo col-todo
                                          {:keyword "alpha" :column-id "col-todo" :label-ids ["lbl-1"] :show-done? false})))
      ;; DT-14: kw=T, col=T, labels=T, show-done?=F, col.is-done=T -> false
      (is (false? (db/matches-task-filter? task-done col-done
                                           {:keyword "matrix" :column-id "col-done" :label-ids ["lbl-1"] :show-done? false})))
      ;; DT-15: kw=F, col=T, labels=T, show-done?=F, col.is-done=F -> false
      (is (false? (db/matches-task-filter? task-todo col-todo
                                           {:keyword "nomatch" :column-id "col-todo" :label-ids ["lbl-1"] :show-done? false})))
      ;; DT-16: kw=T, col=F, labels=T, show-done?=F, col.is-done=F -> false
      (is (false? (db/matches-task-filter? task-todo col-todo
                                           {:keyword "build" :column-id "col-other" :label-ids ["lbl-1"] :show-done? false})))
      ;; DT-17: kw=T, col=T, labels=F, show-done?=F, col.is-done=F -> false (AND requires all labels)
      (is (false? (db/matches-task-filter? task-todo col-todo
                                           {:keyword "build" :column-id "col-todo" :label-ids ["lbl-1" "lbl-3"] :show-done? false})))
      ;; DT-18: kw=T, col=T, labels=T, show-done?=T, col.is-done=F -> true
      (is (true? (db/matches-task-filter? task-todo col-todo
                                          {:keyword "" :column-id nil :label-ids [] :show-done? true})))
      ;; Edge safety: non-string :keyword, nil :description, {:show-done? nil}, non-coll :label-ids do not throw
      (let [task-nil-desc {:id "t-nd" :title "Alpha" :description nil :column-id "col-todo" :label-ids []}]
        (is (true? (db/matches-task-filter? task-nil-desc col-todo {:keyword "alpha" :show-done? false})))
        (is (false? (db/matches-task-filter? task-nil-desc col-todo {:keyword "missing" :show-done? false})))
        (is (boolean? (db/matches-task-filter? task-nil-desc col-todo {:keyword 123 :show-done? nil})))
        (is (true? (db/matches-task-filter? task-done col-done {:keyword "" :show-done? nil})))
        (is (boolean? (db/matches-task-filter? task-todo col-todo {:label-ids 123 :show-done? false})))
        (is (boolean? (db/matches-task-filter? task-todo col-todo {:label-ids "lbl-1" :show-done? false}))))))

  (testing "UT-04: query-tasks defaults show-done?=true, supports combined Datalog filters, and sorts deterministically with unset due-date last and created-at->id asc tie-breaker"
    (let [db0 (make-db {:tasks [{:id "t1" :title "Delta" :description "core api"
                                 :column-id "col-todo" :position 0 :due-date "2026-03-10"
                                 :label-ids ["lbl-1" "lbl-2"] :urgency 50 :importance 80 :custom-metric 50
                                 :created-at "2026-01-02T00:00:00.000Z" :updated-at t0}
                                {:id "t2" :title "Alpha" :description "ui work"
                                 :column-id "col-todo" :position 1 :due-date nil
                                 :label-ids ["lbl-1"] :urgency 50 :importance 20 :custom-metric 50
                                 :created-at "2026-01-01T00:00:00.000Z" :updated-at t0}
                                {:id "t3" :title "Charlie" :description "core db"
                                 :column-id "col-done" :position 0 :due-date "2026-03-01"
                                 :label-ids ["lbl-1" "lbl-2"] :urgency 90 :importance 80 :custom-metric 50
                                 :created-at "2026-01-01T00:00:00.000Z" :updated-at t0}
                                {:id "t4" :title "Bravo" :description "docs"
                                 :column-id "col-doing" :position 0 :due-date "2026-03-05"
                                 :label-ids ["lbl-2"] :urgency 10 :importance 50 :custom-metric 50
                                 :created-at "2026-01-03T00:00:00.000Z" :updated-at t0}]})]
      ;; Default show-done?=true returns all 4 tasks
      (is (= 4 (count (db/query-tasks db0 {}))))
      ;; N1: non-collection :label-ids in query-tasks does not throw
      (is (vector? (db/query-tasks db0 {:label-ids 123})))
      (is (vector? (db/query-tasks db0 {:label-ids "lbl-1"})))
      ;; Combined filter: show-done? false excludes t3, multi-label AND keeps only t1
      (is (= ["t1"] (mapv :id (db/query-tasks db0 {:keyword "CORE" :label-ids ["lbl-1" "lbl-2"] :show-done? false}))))
      ;; All 5 sort axes (asc/desc) + unset due-date always last + created-at->id asc tie-breaker
      (is (= ["t2" "t3" "t1" "t4"] (mapv :id (db/query-tasks db0 {:sort-by :created-at :sort-dir :asc}))))
      (is (= ["t4" "t1" "t2" "t3"] (mapv :id (db/query-tasks db0 {:sort-by :created-at :sort-dir :desc}))))
      (is (= ["t3" "t4" "t1" "t2"] (mapv :id (db/query-tasks db0 {:sort-by :due-date :sort-dir :asc}))))
      (is (= ["t1" "t4" "t3" "t2"] (mapv :id (db/query-tasks db0 {:sort-by :due-date :sort-dir :desc}))))
      (is (= ["t4" "t2" "t1" "t3"] (mapv :id (db/query-tasks db0 {:sort-by :urgency :sort-dir :asc}))))
      (is (= ["t3" "t2" "t1" "t4"] (mapv :id (db/query-tasks db0 {:sort-by :urgency :sort-dir :desc}))))
      (is (= ["t2" "t4" "t3" "t1"] (mapv :id (db/query-tasks db0 {:sort-by :importance :sort-dir :asc}))))
      (is (= ["t3" "t1" "t4" "t2"] (mapv :id (db/query-tasks db0 {:sort-by :importance :sort-dir :desc}))))
      (is (= ["t2" "t4" "t3" "t1"] (mapv :id (db/query-tasks db0 {:sort-by :title :sort-dir :asc}))))
      (is (= ["t1" "t3" "t4" "t2"] (mapv :id (db/query-tasks db0 {:sort-by :title :sort-dir :desc})))))
    (testing "UT-04: title tie-breaker uses created-at asc then id asc"
      (let [db-tie (make-db {:tasks [{:id "t-b" :title "Same" :description "" :column-id "col-todo" :position 0
                                      :due-date nil :label-ids [] :urgency 50 :importance 50 :custom-metric 50
                                      :created-at "2026-01-01T00:00:00.000Z" :updated-at t0}
                                     {:id "t-a" :title "Same" :description "" :column-id "col-todo" :position 1
                                      :due-date nil :label-ids [] :urgency 50 :importance 50 :custom-metric 50
                                      :created-at "2026-01-01T00:00:00.000Z" :updated-at t0}
                                     {:id "t-c" :title "Same" :description "" :column-id "col-todo" :position 2
                                      :due-date nil :label-ids [] :urgency 50 :importance 50 :custom-metric 50
                                      :created-at "2026-01-02T00:00:00.000Z" :updated-at t0}]})]
        (is (= ["t-a" "t-b" "t-c"] (mapv :id (db/query-tasks db-tie {:sort-by :title :sort-dir :asc}))))
        (is (= ["t-a" "t-b" "t-c"] (mapv :id (db/query-tasks db-tie {:sort-by :title :sort-dir :desc}))))))))

(deftest ut-05-kanban-move-and-filtered-order-test
  (testing "UT-05: cross-column and within-column moves renumber position 0..k-1 and reject missing task/column"
    (let [db0 (make-db {:tasks [{:id "a0" :title "A0" :description "" :column-id "col-todo" :position 0
                                 :due-date nil :label-ids [] :urgency 50 :importance 50 :custom-metric 50
                                 :created-at t0 :updated-at t0}
                                {:id "a1" :title "A1" :description "" :column-id "col-todo" :position 1
                                 :due-date nil :label-ids [] :urgency 50 :importance 50 :custom-metric 50
                                 :created-at t0 :updated-at t0}
                                {:id "a2" :title "A2" :description "" :column-id "col-todo" :position 2
                                 :due-date nil :label-ids [] :urgency 50 :importance 50 :custom-metric 50
                                 :created-at t0 :updated-at t0}
                                {:id "b0" :title "B0" :description "" :column-id "col-doing" :position 0
                                 :due-date nil :label-ids [] :urgency 50 :importance 50 :custom-metric 50
                                 :created-at t0 :updated-at t0}
                                {:id "b1" :title "B1" :description "" :column-id "col-doing" :position 1
                                 :due-date nil :label-ids [] :urgency 50 :importance 50 :custom-metric 50
                                 :created-at t0 :updated-at t0}]})
          ;; Cross-column move a1 -> col-doing index 1 (middle)
          db1 (get-in (domain/move-task db0 "a1" "col-doing" 1 {:now t1}) [:ok :db])
          cols1 (db/kanban-columns-with-tasks db1)
          todo1 (first (filter #(= "col-todo" (:id %)) cols1))
          doing1 (first (filter #(= "col-doing" (:id %)) cols1))]
      (is (= ["a0" "a2"] (mapv :id (:tasks todo1))))
      (is (= [0 1] (mapv :position (:tasks todo1))))
      (is (= ["b0" "a1" "b1"] (mapv :id (:tasks doing1))))
      (is (= [0 1 2] (mapv :position (:tasks doing1))))
      ;; Within-column move b1 -> col-doing index 0 (start)
      (let [db2 (get-in (domain/move-task db1 "b1" "col-doing" 0 {:now t2}) [:ok :db])
            doing2 (first (filter #(= "col-doing" (:id %)) (db/kanban-columns-with-tasks db2)))]
        (is (= ["b1" "b0" "a1"] (mapv :id (:tasks doing2))))
        (is (= [0 1 2] (mapv :position (:tasks doing2))))
        ;; Within-column move b1 -> end (index 2)
        (let [db3 (get-in (domain/move-task db2 "b1" "col-doing" 2 {:now t2}) [:ok :db])
              doing3 (first (filter #(= "col-doing" (:id %)) (db/kanban-columns-with-tasks db3)))]
          (is (= ["b0" "a1" "b1"] (mapv :id (:tasks doing3))))
          (is (= [0 1 2] (mapv :position (:tasks doing3))))))
      (is (= :E_TASK_NOT_FOUND (get-in (domain/move-task db0 "missing" "col-doing" 0 {:now t1}) [:error :code])))
      (is (= :E_COLUMN_NOT_FOUND (get-in (domain/move-task db0 "a0" "col-missing" 0 {:now t1}) [:error :code])))))

  (testing "UT-05: filtered move with :visible-task-ids preserves hidden tasks' column membership and relative order"
    (let [db0 (make-db {:tasks [{:id "h1" :title "Hidden 1" :description "" :column-id "col-todo" :position 0
                                 :due-date nil :label-ids [] :urgency 50 :importance 50 :custom-metric 50
                                 :created-at t0 :updated-at t0}
                                {:id "v1" :title "Visible 1" :description "" :column-id "col-todo" :position 1
                                 :due-date nil :label-ids ["lbl-1"] :urgency 50 :importance 50 :custom-metric 50
                                 :created-at t0 :updated-at t0}
                                {:id "h2" :title "Hidden 2" :description "" :column-id "col-todo" :position 2
                                 :due-date nil :label-ids [] :urgency 50 :importance 50 :custom-metric 50
                                 :created-at t0 :updated-at t0}
                                {:id "v2" :title "Visible 2" :description "" :column-id "col-todo" :position 3
                                 :due-date nil :label-ids ["lbl-1"] :urgency 50 :importance 50 :custom-metric 50
                                 :created-at t0 :updated-at t0}
                                {:id "h3" :title "Hidden 3" :description "" :column-id "col-todo" :position 4
                                 :due-date nil :label-ids [] :urgency 50 :importance 50 :custom-metric 50
                                 :created-at t0 :updated-at t0}
                                {:id "v3" :title "Visible 3" :description "" :column-id "col-doing" :position 0
                                 :due-date nil :label-ids ["lbl-1"] :urgency 50 :importance 50 :custom-metric 50
                                 :created-at t0 :updated-at t0}]})
          visible-ids #{"v1" "v2" "v3"}
          ;; Move v2 before v1 (visible index 0) within col-todo
          db1 (get-in (domain/move-task db0 "v2" "col-todo" 0 {:now t1 :visible-task-ids visible-ids}) [:ok :db])
          todo1 (:tasks (first (filter #(= "col-todo" (:id %)) (db/kanban-columns-with-tasks db1))))]
      (is (= [0 1 2 3 4] (mapv :position todo1)))
      (is (= ["v2" "v1"] (mapv :id (filter #(contains? visible-ids (:id %)) todo1))))
      (is (= ["h1" "h2" "h3"] (mapv :id (remove #(contains? visible-ids (:id %)) todo1))))
      ;; Cross-column filtered move v3 into col-todo visible index 1 (between v2 and v1)
      (let [db2 (get-in (domain/move-task db1 "v3" "col-todo" 1 {:now t2 :visible-task-ids visible-ids}) [:ok :db])
            todo2 (:tasks (first (filter #(= "col-todo" (:id %)) (db/kanban-columns-with-tasks db2))))]
        (is (= [0 1 2 3 4 5] (mapv :position todo2)))
        (is (= ["v2" "v3" "v1"] (mapv :id (filter #(contains? visible-ids (:id %)) todo2))))
        (is (= ["h1" "h2" "h3"] (mapv :id (remove #(contains? visible-ids (:id %)) todo2))))
        ;; 2-arity filtered kanban-columns-with-tasks + N8 non-map filter-opts returns all tasks safely
        (let [filtered-cols (db/kanban-columns-with-tasks db2 {:keyword "Visible" :label-ids ["lbl-1"] :show-done? false})
              filtered-todo (first (filter #(= "col-todo" (:id %)) filtered-cols))]
          (is (= ["col-todo" "col-doing" "col-done"] (mapv :id filtered-cols)))
          (is (= ["v2" "v3" "v1"] (mapv :id (:tasks filtered-todo))))
          (is (= (db/kanban-columns-with-tasks db2)
                 (db/kanban-columns-with-tasks db2 123))))
        ;; Same-column move with empty visible-task-ids or visible-task-ids excluding moved task keeps position 0..k-1 valid
        (let [res-empty-vis (domain/move-task db2 "h1" "col-todo" 2 {:now t2 :visible-task-ids #{}})
              db3 (get-in res-empty-vis [:ok :db])
              snap3 (db/db->snapshot db3)
              todo3 (:tasks (first (filter #(= "col-todo" (:id %)) (db/kanban-columns-with-tasks db3))))
              res-excl-vis (domain/move-task db3 "h2" "col-todo" 0 {:now t2 :visible-task-ids #{"v1" "v2"}})
              db4 (get-in res-excl-vis [:ok :db])
              snap4 (db/db->snapshot db4)
              todo4 (:tasks (first (filter #(= "col-todo" (:id %)) (db/kanban-columns-with-tasks db4))))]
          (is (= [0 1 2 3 4 5] (mapv :position todo3)))
          (is (= snap3 (:ok (schema/validate-snapshot snap3))))
          (is (= [0 1 2 3 4 5] (mapv :position todo4)))
          (is (= snap4 (:ok (schema/validate-snapshot snap4))))
          (doseq [bad-idx [nil 1.5 js/NaN]]
            (let [res-bad-idx (domain/move-task db4 "v1" "col-todo" bad-idx {:now t2})]
              (is (= :E_VALIDATION_FAILED (get-in res-bad-idx [:error :code])))
              (is (= :target-index (get-in res-bad-idx [:error :field])))
              (is (= snap4 (db/db->snapshot db4)))))
          (let [res-bad-vis (domain/move-task db4 "v1" "col-todo" 0 {:now t2 :visible-task-ids ["v1"]})]
            (is (= :E_VALIDATION_FAILED (get-in res-bad-vis [:error :code])))
            (is (= snap4 (db/db->snapshot db4)))))))))

(deftest ut-06-kanban-column-crud-and-reorder-test
  (testing "UT-06: create-column validates trimmed unique name (1..50, case-insensitive), explicit IDs, and default opts"
    (let [db0 (make-db)
          name-50 (apply str (repeat 50 "c"))
          name-51 (apply str (repeat 51 "c"))
          res-ok (domain/create-column db0 {:name (str "  " name-50 "  ") :is-done false} {:id "col-50"})
          db1 (get-in res-ok [:ok :db])
          snap1 (db/db->snapshot db1)]
      (is (= name-50 (get-in res-ok [:ok :column :name])))
      (is (= 3 (get-in res-ok [:ok :column :order])))
      (doseq [bad ["" "   " name-51 "todo" "TODO"]]
        (let [res (domain/create-column db1 {:name bad} {:id "col-bad"})]
          (is (= :E_VALIDATION_FAILED (get-in res [:error :code])))
          (is (= :name (get-in res [:error :field])))
          (is (= snap1 (db/db->snapshot db1)))))
      (doseq [bad-id ["col-50" "" "   "]]
        (let [res (domain/create-column db1 {:name "Unique"} {:id bad-id})]
          (is (= :E_VALIDATION_FAILED (get-in res [:error :code])))
          (is (= snap1 (db/db->snapshot db1)))))
      (let [res-def (domain/create-column db1 {:name "Backlog"})]
        (is (string? (get-in res-def [:ok :column :id])))
        (is (not= "" (get-in res-def [:ok :column :id]))))))

  (testing "UT-06: update-column supports self-excluded rename and is-done toggle, rejects duplicates, nil is-done, and missing ID"
    (let [db0 (make-db)
          self-res (domain/update-column db0 "col-todo" {:name "  TODO  " :is-done true})
          db1 (get-in self-res [:ok :db])
          snap1 (db/db->snapshot db1)]
      (is (= "TODO" (get-in self-res [:ok :column :name])))
      (is (true? (get-in self-res [:ok :column :is-done])))
      (doseq [bad-name ["doing" "" (apply str (repeat 51 "c"))]]
        (let [res (domain/update-column db1 "col-todo" {:name bad-name})]
          (is (= :E_VALIDATION_FAILED (get-in res [:error :code])))
          (is (= :name (get-in res [:error :field])))
          (is (= snap1 (db/db->snapshot db1)))))
      (let [res-nil-done (domain/update-column db1 "col-todo" {:is-done nil})]
        (is (= :E_VALIDATION_FAILED (get-in res-nil-done [:error :code])))
        (is (= :is-done (get-in res-nil-done [:error :field])))
        (is (true? (:is-done (db/get-column db1 "col-todo"))))
        (is (= snap1 (db/db->snapshot db1))))
      (is (= :E_COLUMN_NOT_FOUND (get-in (domain/update-column db1 "col-missing" {:name "X"}) [:error :code])))))

  (testing "UT-06: reorder-columns keeps contiguous order 0..n-1, preserves tasks, and rejects non-integer target-index"
    (let [db0 (make-db {:tasks [{:id "t-1" :title "T1" :description "" :column-id "col-done" :position 0
                                 :due-date nil :label-ids [] :urgency 50 :importance 50 :custom-metric 50
                                 :created-at t0 :updated-at t0}]})
          res (domain/reorder-columns db0 "col-done" 0)
          db1 (get-in res [:ok :db])
          snap1 (db/db->snapshot db1)
          cols (db/list-columns db1)]
      (is (= ["col-done" "col-todo" "col-doing"] (mapv :id cols)))
      (is (= [0 1 2] (mapv :order cols)))
      (is (= "col-done" (:column-id (db/get-task db1 "t-1"))))
      (doseq [bad-idx [nil 1.5 js/NaN]]
        (let [res-bad (domain/reorder-columns db1 "col-done" bad-idx)]
          (is (= :E_VALIDATION_FAILED (get-in res-bad [:error :code])))
          (is (= :target-index (get-in res-bad [:error :field])))
          (is (= snap1 (db/db->snapshot db1)))))
      (is (= :E_COLUMN_NOT_FOUND (get-in (domain/reorder-columns db0 "col-missing" 0) [:error :code]))))))

(deftest ut-07-dt-01-to-06-column-delete-guards-test
  (testing "DT-01: delete empty column succeeds and renumbers remaining column orders 0..n-1"
    (let [db0 (make-db)
          res (domain/delete-column db0 "col-doing" nil)
          db1 (get-in res [:ok :db])
          cols (db/list-columns db1)]
      (is (= ["col-todo" "col-done"] (mapv :id cols)))
      (is (= [0 1] (mapv :order cols)))))

  (testing "DT-02: delete non-empty column migrates tasks atomically to target column tail and renumbers orders"
    (let [db0 (make-db {:tasks [{:id "t-src-0" :title "S0" :description "" :column-id "col-todo" :position 0
                                 :due-date nil :label-ids [] :urgency 50 :importance 50 :custom-metric 50
                                 :created-at t0 :updated-at t0}
                                {:id "t-src-1" :title "S1" :description "" :column-id "col-todo" :position 1
                                 :due-date nil :label-ids [] :urgency 50 :importance 50 :custom-metric 50
                                 :created-at t0 :updated-at t0}
                                {:id "t-dst-0" :title "D0" :description "" :column-id "col-doing" :position 0
                                 :due-date nil :label-ids [] :urgency 50 :importance 50 :custom-metric 50
                                 :created-at t0 :updated-at t0}]})
          res (domain/delete-column db0 "col-todo" "col-doing")
          db1 (get-in res [:ok :db])
          cols (db/kanban-columns-with-tasks db1)
          doing (first (filter #(= "col-doing" (:id %)) cols))]
      (is (= ["col-doing" "col-done"] (mapv :id cols)))
      (is (= [0 1] (mapv :order cols)))
      (is (= ["t-dst-0" "t-src-0" "t-src-1"] (mapv :id (:tasks doing))))
      (is (= [0 1 2] (mapv :position (:tasks doing))))))

  (testing "DT-03 / DT-04 / DT-05 / DT-06: invalid target, self target, last column, and missing column are rejected without mutating DB"
    (let [db-multi (make-db {:tasks [{:id "t-1" :title "T1" :description "" :column-id "col-todo" :position 0
                                      :due-date nil :label-ids [] :urgency 50 :importance 50 :custom-metric 50
                                      :created-at t0 :updated-at t0}]})
          db-single (make-db {:columns [{:id "col-only" :name "Only" :order 0 :is-done false}]})
          snap-multi (db/db->snapshot db-multi)]
      (is (some? snap-multi))
      ;; DT-03: nil or missing target-column-id
      (is (= :E_INVALID_TARGET_COLUMN (get-in (domain/delete-column db-multi "col-todo" nil) [:error :code])))
      (is (= :E_INVALID_TARGET_COLUMN (get-in (domain/delete-column db-multi "col-todo" "col-missing") [:error :code])))
      ;; DT-04: self as target-column-id
      (is (= :E_INVALID_TARGET_COLUMN (get-in (domain/delete-column db-multi "col-todo" "col-todo") [:error :code])))
      (is (= snap-multi (db/db->snapshot db-multi)))
      ;; DT-05: last remaining column
      (is (= :E_LAST_COLUMN_PROTECTED (get-in (domain/delete-column db-single "col-only" nil) [:error :code])))
      ;; DT-06: missing column to delete
      (is (= :E_COLUMN_NOT_FOUND (get-in (domain/delete-column db-multi "col-missing" "col-doing") [:error :code]))))))

(deftest ut-08-label-crud-assign-and-retract-test
  (testing "UT-08: create-label and update-label validate trimmed unique name (1..30, case-insensitive, self-excluded) and #RRGGBB color"
    (let [db0 (make-db {:labels []})
          name-30 (apply str (repeat 30 "L"))
          name-31 (apply str (repeat 31 "L"))
          res1 (domain/create-label db0 {:name (str "  " name-30 "  ") :color "#00aB9f"} {:id "lbl-1"})
          db1 (get-in res1 [:ok :db])
          res2 (domain/create-label db1 {:name "Backend" :color "#ffffff"} {:id "lbl-2"})
          db2 (get-in res2 [:ok :db])
          snap2 (db/db->snapshot db2)]
      (is (= name-30 (get-in res1 [:ok :label :name])))
      (is (= "#00aB9f" (get-in res1 [:ok :label :color])))
      (doseq [bad-name ["" "   " name-31 "backend" "BACKEND"]]
        (let [res (domain/create-label db2 {:name bad-name :color "#112233"} {:id "lbl-bad"})]
          (is (= :E_VALIDATION_FAILED (get-in res [:error :code])))
          (is (= :name (get-in res [:error :field])))
          (is (= snap2 (db/db->snapshot db2)))))
      (doseq [bad-color ["blue" "#123" "123456" "#gggggg" "#1234567" ""]]
        (let [res (domain/create-label db2 {:name "Valid" :color bad-color} {:id "lbl-bad"})]
          (is (= :E_VALIDATION_FAILED (get-in res [:error :code])))
          (is (= :color (get-in res [:error :field])))
          (is (= snap2 (db/db->snapshot db2)))))
      (doseq [bad-id ["lbl-2" "" "   "]]
        (let [res (domain/create-label db2 {:name "Another" :color "#112233"} {:id bad-id})]
          (is (= :E_VALIDATION_FAILED (get-in res [:error :code])))
          (is (= snap2 (db/db->snapshot db2)))))
      (let [res-def (domain/create-label db2 {:name "Docs" :color "#a78bfa"})]
        (is (string? (get-in res-def [:ok :label :id])))
        (is (not= "" (get-in res-def [:ok :label :id]))))
      ;; Self-excluded rename + color update
      (let [upd-self (domain/update-label db2 "lbl-2" {:name "BACKEND" :color "#123456"})]
        (is (= "BACKEND" (get-in upd-self [:ok :label :name])))
        (is (= "#123456" (get-in upd-self [:ok :label :color]))))
      (let [res-dup (domain/update-label db2 "lbl-2" {:name name-30})]
        (is (= :E_VALIDATION_FAILED (get-in res-dup [:error :code])))
        (is (= :name (get-in res-dup [:error :field])))
        (is (= snap2 (db/db->snapshot db2))))
      (is (= :E_LABEL_NOT_FOUND (get-in (domain/update-label db2 "lbl-missing" {:name "X"}) [:error :code])))))

  (testing "UT-08: assign-label deduplicates & preserves order, unassign-label removes cleanly, and delete-label retracts all task refs via :db.fn/retractEntity"
    (let [db0 (make-db {:tasks [{:id "t-1" :title "T1" :description "" :column-id "col-todo" :position 0
                                 :due-date nil :label-ids [] :urgency 50 :importance 50 :custom-metric 50
                                 :created-at t0 :updated-at t0}
                                {:id "t-2" :title "T2" :description "" :column-id "col-todo" :position 1
                                 :due-date nil :label-ids ["lbl-2" "lbl-1"] :urgency 50 :importance 50 :custom-metric 50
                                 :created-at t0 :updated-at t0}]})
          db1 (get-in (domain/assign-label db0 "t-1" "lbl-2" {:now t1}) [:ok :db])
          db2 (get-in (domain/assign-label db1 "t-1" "lbl-1" {:now t1}) [:ok :db])
          db3 (get-in (domain/assign-label db2 "t-1" "lbl-2" {:now t2}) [:ok :db])]
      (is (= ["lbl-2" "lbl-1"] (:label-ids (db/get-task db3 "t-1"))))
      (is (= :E_TASK_NOT_FOUND (get-in (domain/assign-label db3 "t-missing" "lbl-1" {:now t2}) [:error :code])))
      (is (= :E_LABEL_NOT_FOUND (get-in (domain/assign-label db3 "t-1" "lbl-missing" {:now t2}) [:error :code])))
      ;; Delete lbl-2 -> retracted from both t-1 and t-2 atomically
      (let [db4 (get-in (domain/delete-label db3 "lbl-2") [:ok :db])]
        (is (nil? (db/get-label db4 "lbl-2")))
        (is (= ["lbl-1"] (:label-ids (db/get-task db4 "t-1"))))
        (is (= ["lbl-1"] (:label-ids (db/get-task db4 "t-2"))))
        ;; Unassign remaining lbl-1 from t-1, and verify missing label-id in unassign-label returns :E_LABEL_NOT_FOUND
        (let [db5 (get-in (domain/unassign-label db4 "t-1" "lbl-1" {:now t2}) [:ok :db])
              snap5 (db/db->snapshot db5)]
          (is (= [] (:label-ids (db/get-task db5 "t-1"))))
          (is (= :E_LABEL_NOT_FOUND (get-in (domain/delete-label db5 "lbl-2") [:error :code])))
          (is (= :E_TASK_NOT_FOUND (get-in (domain/unassign-label db5 "t-missing" "lbl-1" {:now t2}) [:error :code])))
          (doseq [missing-lbl ["lbl-missing" nil]]
            (let [res (domain/unassign-label db5 "t-1" missing-lbl {:now t2})]
              (is (= :E_LABEL_NOT_FOUND (get-in res [:error :code])))
              (is (= snap5 (db/db->snapshot db5))))))))))
