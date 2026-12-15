(ns eiskubrix.shared-codec-test
  (:require [cljs.test :refer [deftest is testing]]
            [eiskubrix.shared.codec :as codec]
            [eiskubrix.shared.db :as db]
            [eiskubrix.shared.schema :as schema]))

(defn- base-valid-snapshot []
  {:schema-version 1
   :columns [{:id "col-todo" :name "Todo" :order 0 :is-done false}
             {:id "col-doing" :name "Doing" :order 1 :is-done false}
             {:id "col-done" :name "Done" :order 2 :is-done true}]
   :labels [{:id "lbl-1" :name "Frontend" :color "#38bdf8"}
            {:id "lbl-2" :name "Urgent" :color "#f43f5e"}]
   :tasks [{:id "tsk-1"
            :title "設計レビュー"
            :description "DataScript スキーマ確認"
            :column-id "col-todo"
            :position 0
            :due-date "2026-12-20"
            :label-ids ["lbl-2" "lbl-1"]
            :urgency 80
            :importance 90
            :custom-metric 40
            :created-at "2026-12-11T00:00:00.000Z"
            :updated-at "2026-12-11T01:00:00.000Z"}
           {:id "tsk-2"
            :title "環境構築"
            :description ""
            :column-id "col-done"
            :position 0
            :due-date nil
            :label-ids []
            :urgency 50
            :importance 50
            :custom-metric 50
            :created-at "2026-12-11T00:10:00.000Z"
            :updated-at "2026-12-11T00:10:00.000Z"}]
   :settings {:custom-axis {:enabled false :name "" :min-label "Low" :max-label "High"}}})

(deftest schema-default-snapshot-and-seed-test
  (testing "default-snapshot provides schema-version 1 and 3 default columns"
    (let [snap (schema/default-snapshot)]
      (is (= 1 (:schema-version snap)))
      (is (= 3 (count (:columns snap))))
      (is (= ["Todo" "Doing" "Done"] (mapv :name (:columns snap))))
      (is (= [0 1 2] (mapv :order (:columns snap))))
      (is (= [false false true] (mapv :is-done (:columns snap))))
      (is (= [] (:labels snap)))
      (is (= [] (:tasks snap)))
      (is (= snap (:ok (schema/validate-snapshot snap))))))
  (testing "seed-db initializes DataScript DB from default-snapshot and empty-db is empty"
    (let [seeded (db/seed-db)
          empty-d (db/empty-db)]
      (is (= #{:column/id :label/id :task/id :task/column :task/labels :settings/key}
             (set (keys db/schema))))
      (is (= ["Todo" "Doing" "Done"] (mapv :name (db/list-columns seeded))))
      (is (= [] (db/list-tasks seeded)))
      (is (= [] (db/list-labels seeded)))
      (is (= [] (db/list-columns empty-d)))
      (is (= [] (db/list-tasks empty-d)))
      (is (= [] (db/list-labels empty-d))))))

(deftest schema-valid-date-str-boundary-test
  (testing "valid-date-str? validates calendar dates including leap years"
    (is (true? (schema/valid-date-str? "2026-02-28")))
    (is (true? (schema/valid-date-str? "2024-02-29")))
    (is (true? (schema/valid-date-str? "2000-02-29")))
    (is (true? (schema/valid-date-str? "2026-12-31")))
    (is (false? (schema/valid-date-str? "2026-02-29")))
    (is (false? (schema/valid-date-str? "2026-02-30")))
    (is (false? (schema/valid-date-str? "1900-02-29")))
    (is (false? (schema/valid-date-str? "2026-04-31")))
    (is (false? (schema/valid-date-str? "2026-13-01")))
    (is (false? (schema/valid-date-str? "2026-00-10")))
    (is (false? (schema/valid-date-str? "2026-2-5")))
    (is (false? (schema/valid-date-str? "not-a-date")))
    (is (false? (schema/valid-date-str? "")))
    (is (false? (schema/valid-date-str? nil)))))

(deftest codec-parse-edn-test
  (testing "parse-edn reads valid EDN safely with cljs.tools.reader.edn/read-string"
    (let [res (codec/parse-edn "{:schema-version 1 :columns [] :labels [] :tasks []}")]
      (is (= {:schema-version 1 :columns [] :labels [] :tasks []} (:ok res)))))
  (testing "parse-edn rejects malformed EDN, trailing garbage, multiple forms, non-string inputs, and arbitrary/eval tags with :E_STORAGE_CORRUPT"
    (doseq [bad-edn ["{:schema-version 1"
                     "{:schema-version 1} {{{corrupt"
                     "{:schema-version 1} {:extra 2}"
                     ";; comment only"
                     ""
                     "   "
                     nil
                     123
                     "#js {:a 1}"
                     "#=(+ 1 2)"
                     "#unknown/tag {:x 1}"]]
      (let [res (codec/parse-edn bad-edn)]
        (is (= :E_STORAGE_CORRUPT (get-in res [:error :code]))
            (str "Expected :E_STORAGE_CORRUPT for input: " (pr-str bad-edn)))
        (is (string? (get-in res [:error :message])))))))

(deftest schema-validate-snapshot-invariants-test
  (testing "valid snapshot passes validate-snapshot"
    (let [snap (base-valid-snapshot)
          res (schema/validate-snapshot snap)]
      (is (= snap (:ok res)))))

  (testing "unknown :schema-version returns :E_STORAGE_INCOMPATIBLE"
    (doseq [ver [0 2 99 "1" nil]]
      (let [snap (assoc (base-valid-snapshot) :schema-version ver)
            res (schema/validate-snapshot snap)]
        (is (= :E_STORAGE_INCOMPATIBLE (get-in res [:error :code]))))))

  (testing "non-map input, orphan column-id / label-ids, duplicate IDs/names, non-contiguous order/position, and invalid values fail with :E_VALIDATION_FAILED"
    (let [base (base-valid-snapshot)
          invalid-cases
          [["non-map nil" nil]
           ["non-map vector" []]
           ["non-map string" "not-a-map"]
           ["missing :schema-version key"
            (dissoc (schema/default-snapshot) :schema-version)]
           ["orphan column-id"
            (assoc-in base [:tasks 0 :column-id] "col-missing")]
           ["orphan label-ids"
            (assoc-in base [:tasks 0 :label-ids] ["lbl-1" "lbl-missing"])]
           ["duplicate column IDs"
            (update base :columns conj {:id "col-todo" :name "Dup" :order 3 :is-done false})]
           ["duplicate column names (case-insensitive)"
            (update base :columns conj {:id "col-dup" :name "TODO" :order 3 :is-done false})]
           ["duplicate label IDs"
            (update base :labels conj {:id "lbl-1" :name "DupLabel" :color "#ffffff"})]
           ["duplicate label names (case-insensitive)"
            (update base :labels conj {:id "lbl-dup" :name "frontend" :color "#ffffff"})]
           ["duplicate task IDs"
            (update base :tasks conj (assoc (first (:tasks base)) :position 1))]
           ["non-contiguous column order"
            (assoc-in base [:columns 2 :order] 5)]
           ["non-contiguous task position"
            (assoc-in base [:tasks 0 :position] 2)]
           ["NaN coordinate"
            (assoc-in base [:tasks 0 :urgency] js/NaN)]
           ["Infinity coordinate"
            (assoc-in base [:tasks 0 :importance] js/Infinity)]
           ["out-of-range coordinate"
            (assoc-in base [:tasks 0 :custom-metric] 101)]
           ["invalid due-date"
            (assoc-in base [:tasks 0 :due-date] "2026-02-30")]
           ["empty columns vector"
            (assoc base :columns [] :tasks [])]]]
      (doseq [[label bad-snap] invalid-cases]
        (let [res (schema/validate-snapshot bad-snap)]
          (is (= :E_VALIDATION_FAILED (get-in res [:error :code]))
              (str "Expected :E_VALIDATION_FAILED for " label)))))))

(deftest schema-input-validators-test
  (testing "validate-task-input, validate-column-input, validate-label-input normalize valid inputs and reject invalid inputs"
    (let [task-ok (schema/validate-task-input {:title "  Task  "})
          col-ok (schema/validate-column-input {:name "  Backlog  "})
          lbl-ok (schema/validate-label-input {:name "  Bug  " :color "#f43f5e"})]
      (is (= "Task" (get-in task-ok [:ok :title])))
      (is (= 50 (get-in task-ok [:ok :urgency])))
      (is (= "Backlog" (get-in col-ok [:ok :name])))
      (is (= "Bug" (get-in lbl-ok [:ok :name])))
      (is (= :E_VALIDATION_FAILED (get-in (schema/validate-task-input {:title ""}) [:error :code])))
      (is (= :E_VALIDATION_FAILED (get-in (schema/validate-task-input {:title "Ok" :column-id ""}) [:error :code])))
      (is (= :column-id (get-in (schema/validate-task-input {:title "Ok" :column-id 123}) [:error :field])))
      (is (= :E_VALIDATION_FAILED (get-in (schema/validate-task-input {:title "Ok" :label-ids "lbl-1"}) [:error :code])))
      (is (= :label-ids (get-in (schema/validate-task-input {:title "Ok" :label-ids [123]}) [:error :field])))
      (is (= :E_VALIDATION_FAILED (get-in (schema/validate-task-input {:title "Ok" :label-ids [""]}) [:error :code])))
      (is (= :E_VALIDATION_FAILED (get-in (schema/validate-column-input {:name ""}) [:error :code])))
      (is (= :E_VALIDATION_FAILED (get-in (schema/validate-label-input {:name "Ok" :color "red"}) [:error :code]))))))

(deftest codec-roundtrip-and-edn->db-rejection-test
  (testing "DataScript DB <-> EDN roundtrip preserves all entities, label order, coordinates, and settings"
    (let [snap (base-valid-snapshot)
          db1 (db/snapshot->db snap)
          edn-str (codec/db->edn db1)
          decoded (codec/edn->db edn-str)]
      (is (string? edn-str))
      (is (some? (:ok decoded)))
      (let [roundtripped (db/db->snapshot (:ok decoded))]
        (is (= snap roundtripped)))))

  (testing "edn->db rejects corrupt EDN (:E_STORAGE_CORRUPT), unknown schema-version (:E_STORAGE_INCOMPATIBLE), and referential/invariant errors"
    (is (= :E_STORAGE_CORRUPT
           (get-in (codec/edn->db "{:broken") [:error :code])))
    (is (= :E_STORAGE_INCOMPATIBLE
           (get-in (codec/edn->db (pr-str (assoc (base-valid-snapshot) :schema-version 2)))
                   [:error :code])))
    (is (= :E_VALIDATION_FAILED
           (get-in (codec/edn->db (pr-str (assoc-in (base-valid-snapshot) [:tasks 0 :column-id] "col-nope")))
                   [:error :code])))
    (is (= :E_VALIDATION_FAILED
           (get-in (codec/edn->db (pr-str (assoc-in (base-valid-snapshot) [:tasks 0 :label-ids] ["lbl-nope"])))
                   [:error :code])))
    (is (= :E_VALIDATION_FAILED
           (get-in (codec/edn->db (pr-str (assoc-in (base-valid-snapshot) [:columns 1 :order] 9)))
                   [:error :code])))))
