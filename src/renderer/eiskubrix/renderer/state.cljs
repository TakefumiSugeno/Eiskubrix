(ns eiskubrix.renderer.state
  "Pure UI state helpers and selectors for the Eiskubrix renderer."
  (:require [clojure.string :as str]
            [eiskubrix.shared.db :as db]))

(def valid-sort-by
  #{:created-at :due-date :urgency :importance :custom-metric :title})

(def valid-sort-dir
  #{:asc :desc})

(def default-filters
  {:keyword ""
   :column-id nil
   :label-ids #{}
   :show-done? true
   :sort-by :created-at
   :sort-dir :asc})

(def default-label-form
  {:mode :create
   :label-id nil
   :name ""
   :color "#38bdf8"
   :error nil})

(def default-drag
  {:task-id nil
   :over-column-id nil})

(defn initial-state
  "Returns the initial renderer state map."
  []
  {:phase :loading
   :recovery nil
   :db (db/seed-db)
   :data-path nil
   :view :list
   :filters default-filters
   :notice nil
   :save-state {:status :idle
                :epoch 0
                :revision 0
                :last-saved-revision 0
                :error nil}
   :modal nil
   :label-form default-label-form
   :drag default-drag})

(defn default-column-id
  "Returns the first non-done column ID, or the first column ID if all columns are done."
  [db-val]
  (let [cols (db/list-columns db-val)]
    (:id (or (first (remove :is-done cols))
             (first cols)))))

(defn has-opposite-column?
  "Returns true if a column with opposite is-done status exists for the task."
  [db-val task]
  (when-let [cur-col (db/get-column db-val (:column-id task))]
    (boolean (some #(not= (:is-done %) (:is-done cur-col))
                   (db/list-columns db-val)))))

(defn visible-tasks
  "Returns filtered and sorted tasks for the current state."
  [state]
  (db/query-tasks (:db state) (:filters state)))

(defn kanban-columns
  "Returns ordered Kanban columns with filtered tasks."
  [state]
  (db/kanban-columns-with-tasks (:db state)
                                (select-keys (:filters state) [:keyword :label-ids])))

(defn active-filter?
  "Returns true if any filter criterion is active."
  [filters]
  (let [{:keys [keyword column-id label-ids show-done?]} filters]
    (boolean
     (or (not (str/blank? (str (or keyword ""))))
         (not (str/blank? (str (or column-id ""))))
         (boolean (seq label-ids))
         (false? show-done?)))))

(defn task-visible-under-filters?
  "Returns true if task-id exists and satisfies the given filters."
  [db-val filters task-id]
  (if-let [task (db/get-task db-val task-id)]
    (let [col (db/get-column db-val (:column-id task))]
      (boolean (and col (db/matches-task-filter? task col filters))))
    false))

(defn label-usage-count
  "Returns the number of tasks assigned to label-id."
  [db-val label-id]
  (count (filter #(some #{label-id} (:label-ids %))
                 (db/list-tasks db-val))))

(defn column-task-count
  "Returns the number of tasks currently in col-id."
  [db-val col-id]
  (count (filter #(= col-id (:column-id %))
                 (db/list-tasks db-val))))
