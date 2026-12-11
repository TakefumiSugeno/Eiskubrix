(ns eiskubrix.shared.domain
  "Pure DataScript domain transactions for tasks, columns, and labels."
  (:require [clojure.set :as set]
            [clojure.string :as str]
            [datascript.core :as d]
            [eiskubrix.shared.db :as db]
            [eiskubrix.shared.schema :as schema]))

(defn- resolve-new-id [opts prefix exists?]
  (if (contains? opts :id)
    (let [id (:id opts)]
      (cond
        (or (not (string? id)) (str/blank? id))
        (schema/err :E_VALIDATION_FAILED "ID must be a non-blank string" :id)

        (exists? id)
        (schema/err :E_VALIDATION_FAILED (str "ID already exists: " id) :id)

        :else {:ok id}))
    {:ok (str prefix "-" (random-uuid))}))

(defn- resolve-now [opts]
  (or (:now opts) (.toISOString (js/Date.))))

(defn- tasks-in-column [db col-id]
  (->> (:task/_column (d/entity db [:column/id col-id]))
       (map db/entity->task)
       (sort-by (juxt :position :id))
       vec))

(defn- renumber-txs [id-key pos-key items]
  (map-indexed (fn [idx item] {id-key (:id item) pos-key idx}) items))

(defn- clamp-index [idx max-val]
  (max 0 (min idx max-val)))

(defn- insert-at [coll idx item]
  (into (subvec coll 0 idx) (cons item (subvec coll idx))))

(defn- validate-task-refs [db col-id label-ids]
  (if-not (and (string? col-id) (db/get-column db col-id))
    (schema/err :E_COLUMN_NOT_FOUND "Target column not found" :column-id)
    (when-let [missing (first (filter #(nil? (db/get-label db %)) label-ids))]
      (schema/err :E_LABEL_NOT_FOUND (str "Label not found: " missing) :label-ids))))

(defn- task-base-tx [task-id valid col-id pos now]
  (cond-> {:task/id task-id
           :task/title (:title valid)
           :task/description (:description valid)
           :task/column [:column/id col-id]
           :task/position pos
           :task/label-order (:label-ids valid)
           :task/urgency (:urgency valid)
           :task/importance (:importance valid)
           :task/custom-metric (:custom-metric valid)
           :task/updated-at now}
    (some? (:due-date valid))
    (assoc :task/due-date (:due-date valid))))

(defn create-task
  "Creates a task in target or default column at tail position with default 50/50/50 coordinates."
  ([db input] (create-task db input {}))
  ([db input opts]
   (let [valid-res (schema/validate-task-input input)]
     (if (:error valid-res)
       valid-res
       (let [valid (:ok valid-res)
             cols (db/list-columns db)
             col-id (or (:column-id valid)
                        (:id (or (first (filter #(not (:is-done %)) cols)) (first cols))))
             id-res (resolve-new-id opts "tsk" #(some? (db/get-task db %)))]
         (if (:error id-res)
           id-res
           (or (validate-task-refs db col-id (:label-ids valid))
               (let [task-id (:ok id-res)
                     pos (count (tasks-in-column db col-id))
                     now (resolve-now opts)
                     lids (:label-ids valid)
                     tx-map (cond-> (assoc (task-base-tx task-id valid col-id pos now)
                                           :task/created-at now)
                              (seq lids)
                              (assoc :task/labels (mapv #(vector :label/id %) lids)))
                     db1 (d/db-with db [tx-map])]
                 {:ok {:db db1 :task (db/get-task db1 task-id)}}))))))))

(def ^:private task-patch-keys
  [:title :description :due-date :column-id :label-ids :urgency :importance :custom-metric])

(defn update-task
  "Updates task attributes, preserving created-at and keeping column positions contiguous."
  ([db task-id patch] (update-task db task-id patch {}))
  ([db task-id patch opts]
   (if-let [existing (db/get-task db task-id)]
     (let [candidate (merge (select-keys existing task-patch-keys)
                            (select-keys patch task-patch-keys))
           valid-res (schema/validate-task-input candidate)]
       (if (:error valid-res)
         valid-res
         (let [valid (:ok valid-res)
               new-col-id (:column-id valid)
               old-col-id (:column-id existing)]
           (or (validate-task-refs db new-col-id (:label-ids valid))
               (let [now (resolve-now opts)
                     [new-pos old-col-renumber]
                     (if (not= new-col-id old-col-id)
                       [(count (tasks-in-column db new-col-id))
                        (->> (tasks-in-column db old-col-id)
                             (remove #(= (:id %) task-id))
                             (renumber-txs :task/id :task/position))]
                       [(:position existing) nil])
                     old-lset (set (:label-ids existing))
                     new-lset (set (:label-ids valid))
                     retract-lbls (map #(vector :db/retract [:task/id task-id] :task/labels [:label/id %])
                                       (set/difference old-lset new-lset))
                     add-lbls (map #(vector :db/add [:task/id task-id] :task/labels [:label/id %])
                                   (set/difference new-lset old-lset))
                     retract-due (when (and (:due-date existing) (nil? (:due-date valid)))
                                   [[:db/retract [:task/id task-id] :task/due-date (:due-date existing)]])
                     db1 (d/db-with db (concat retract-due retract-lbls add-lbls
                                               [(task-base-tx task-id valid new-col-id new-pos now)]
                                               old-col-renumber))]
                 {:ok {:db db1 :task (db/get-task db1 task-id)}})))))
     (schema/err :E_TASK_NOT_FOUND "Task not found" :task-id))))

(defn delete-task
  "Deletes a task and renumbers remaining tasks in its column."
  [db task-id]
  (if-let [existing (db/get-task db task-id)]
    (let [remaining (remove #(= (:id %) task-id) (tasks-in-column db (:column-id existing)))
          db1 (d/db-with db (cons [:db.fn/retractEntity [:task/id task-id]]
                                  (renumber-txs :task/id :task/position remaining)))]
      {:ok {:db db1}})
    (schema/err :E_TASK_NOT_FOUND "Task not found" :task-id)))

(defn can-toggle-done?
  "Returns true when both done and incomplete columns exist."
  [db]
  (let [cols (db/list-columns db)]
    (boolean (and (some :is-done cols) (some #(not (:is-done %)) cols)))))

(defn- place-visible-task [col-tasks task visible-ids target-index]
  (let [others (vec (remove #(= (:id %) (:id task)) col-tasks))
        vis-others (vec (filter #(contains? visible-ids (:id %)) others))]
    (if (empty? vis-others)
      (insert-at others (clamp-index target-index (count others)) task)
      (let [vis-idx (clamp-index target-index (count vis-others))
            [anchor-id offset] (if (< vis-idx (count vis-others))
                                 [(:id (nth vis-others vis-idx)) 0]
                                 [(:id (peek vis-others)) 1])
            insert-pos (+ offset (first (keep-indexed #(when (= anchor-id (:id %2)) %1) others)))]
        (insert-at others insert-pos task)))))

(defn move-task
  "Moves a task within or across columns, preserving hidden task ordering when :visible-task-ids is given."
  ([db task-id target-col-id target-index]
   (move-task db task-id target-col-id target-index {}))
  ([db task-id target-col-id target-index opts]
   (let [task (db/get-task db task-id)
         col (db/get-column db target-col-id)
         visible-ids (:visible-task-ids opts)]
     (cond
       (not (integer? target-index))
       (schema/err :E_VALIDATION_FAILED "Target index must be an integer" :target-index)

       (and (some? visible-ids) (not (set? visible-ids)))
       (schema/err :E_VALIDATION_FAILED "visible-task-ids must be a set" :visible-task-ids)

       (nil? task)
       (schema/err :E_TASK_NOT_FOUND "Task not found" :task-id)

       (nil? col)
       (schema/err :E_COLUMN_NOT_FOUND "Column not found" :column-id)

       :else
       (let [src-col-id (:column-id task)
             now (resolve-now opts)
             dst-tasks (tasks-in-column db target-col-id)
             new-dst-order (if (set? visible-ids)
                             (place-visible-task dst-tasks task visible-ids target-index)
                             (let [others (vec (remove #(= (:id %) task-id) dst-tasks))]
                               (insert-at others (clamp-index target-index (count others)) task)))
             src-renumber (when (not= src-col-id target-col-id)
                            (->> (tasks-in-column db src-col-id)
                                 (remove #(= (:id %) task-id))
                                 (renumber-txs :task/id :task/position)))
             dst-txs (map-indexed (fn [idx t]
                                    (cond-> {:task/id (:id t) :task/position idx}
                                      (= (:id t) task-id)
                                      (assoc :task/column [:column/id target-col-id]
                                             :task/updated-at now)))
                                  new-dst-order)
             db1 (d/db-with db (concat src-renumber dst-txs))]
         {:ok {:db db1 :task (db/get-task db1 task-id)}})))))

(defn toggle-task-done
  "Moves a task to the tail of the first opposite-completion column."
  ([db task-id] (toggle-task-done db task-id {}))
  ([db task-id opts]
   (if-let [task (db/get-task db task-id)]
     (let [cur-col (db/get-column db (:column-id task))
           opposite-col (first (filter #(not= (:is-done %) (:is-done cur-col))
                                       (db/list-columns db)))]
       (if (nil? opposite-col)
         (schema/err :E_NO_OPPOSITE_COLUMN "No opposite completion column exists" :column-id)
         (move-task db task-id (:id opposite-col) (count (tasks-in-column db (:id opposite-col))) opts)))
     (schema/err :E_TASK_NOT_FOUND "Task not found" :task-id))))

(defn- check-unique-name [items name-str exclude-id label]
  (let [needle (str/lower-case name-str)]
    (when (some #(and (not= (:id %) exclude-id)
                      (= (str/lower-case (:name %)) needle))
                items)
      (schema/err :E_VALIDATION_FAILED (str label " name already exists") :name))))

(defn- commit-column [db col-id {:keys [name is-done]} order]
  (or (check-unique-name (db/list-columns db) name col-id "Column")
      (let [db1 (d/db-with db [{:column/id col-id
                                :column/name name
                                :column/order order
                                :column/is-done is-done}])]
        {:ok {:db db1 :column (db/get-column db1 col-id)}})))

(defn create-column
  "Creates a column with trimmed unique name (1..50, case-insensitive) at tail order."
  ([db input] (create-column db input {}))
  ([db input opts]
   (let [valid-res (schema/validate-column-input input)]
     (if (:error valid-res)
       valid-res
       (let [id-res (resolve-new-id opts "col" #(some? (db/get-column db %)))]
         (if (:error id-res)
           id-res
           (commit-column db (:ok id-res) (:ok valid-res) (count (db/list-columns db)))))))))

(defn update-column
  "Updates column name/is-done (self-excluded duplicate check)."
  [db col-id patch]
  (if-let [existing (db/get-column db col-id)]
    (let [candidate (merge (select-keys existing [:name :is-done])
                           (select-keys patch [:name :is-done]))
          valid-res (schema/validate-column-input candidate)]
      (if (:error valid-res)
        valid-res
        (commit-column db col-id (:ok valid-res) (:order existing))))
    (schema/err :E_COLUMN_NOT_FOUND "Column not found" :column-id)))

(defn reorder-columns
  "Moves a column to target-index and renumbers orders 0..n-1."
  [db col-id target-index]
  (if-not (integer? target-index)
    (schema/err :E_VALIDATION_FAILED "Target index must be an integer" :target-index)
    (if-let [target (db/get-column db col-id)]
      (let [others (vec (remove #(= (:id %) col-id) (db/list-columns db)))
            reordered (insert-at others (clamp-index target-index (count others)) target)
            db1 (d/db-with db (renumber-txs :column/id :column/order reordered))]
        {:ok {:db db1 :columns (db/list-columns db1)}})
      (schema/err :E_COLUMN_NOT_FOUND "Column not found" :column-id))))

(defn delete-column
  "Deletes a column, protecting the last column and atomically migrating tasks to target-col-id."
  [db col-id target-col-id]
  (let [cols (db/list-columns db)]
    (cond
      (not-any? #(= col-id (:id %)) cols)
      (schema/err :E_COLUMN_NOT_FOUND "Column not found" :column-id)

      (<= (count cols) 1)
      (schema/err :E_LAST_COLUMN_PROTECTED "Cannot delete the last remaining column" :column-id)

      :else
      (let [src-tasks (tasks-in-column db col-id)
            col-renumber (renumber-txs :column/id :column/order (remove #(= (:id %) col-id) cols))]
        (if (empty? src-tasks)
          {:ok {:db (d/db-with db (cons [:db.fn/retractEntity [:column/id col-id]] col-renumber))}}
          (if (or (= target-col-id col-id)
                  (not-any? #(= target-col-id (:id %)) cols))
            (schema/err :E_INVALID_TARGET_COLUMN "Invalid target column for task migration" :target-column-id)
            (let [dst-count (count (tasks-in-column db target-col-id))
                  migrate-txs (map-indexed (fn [idx t]
                                             {:task/id (:id t)
                                              :task/column [:column/id target-col-id]
                                              :task/position (+ dst-count idx)})
                                           src-tasks)
                  db1 (d/db-with db (concat migrate-txs
                                            [[:db.fn/retractEntity [:column/id col-id]]]
                                            col-renumber))]
              {:ok {:db db1}})))))))

(defn- commit-label [db label-id {:keys [name color]}]
  (or (check-unique-name (db/list-labels db) name label-id "Label")
      (let [db1 (d/db-with db [{:label/id label-id :label/name name :label/color color}])]
        {:ok {:db db1 :label (db/get-label db1 label-id)}})))

(defn create-label
  "Creates a label with trimmed unique name (1..30, case-insensitive) and #RRGGBB color."
  ([db input] (create-label db input {}))
  ([db input opts]
   (let [valid-res (schema/validate-label-input input)]
     (if (:error valid-res)
       valid-res
       (let [id-res (resolve-new-id opts "lbl" #(some? (db/get-label db %)))]
         (if (:error id-res)
           id-res
           (commit-label db (:ok id-res) (:ok valid-res))))))))

(defn update-label
  "Updates label name/color (self-excluded duplicate check)."
  [db label-id patch]
  (if-let [existing (db/get-label db label-id)]
    (let [candidate (merge (select-keys existing [:name :color])
                           (select-keys patch [:name :color]))
          valid-res (schema/validate-label-input candidate)]
      (if (:error valid-res)
        valid-res
        (commit-label db label-id (:ok valid-res))))
    (schema/err :E_LABEL_NOT_FOUND "Label not found" :label-id)))

(defn- resolve-task-and-label [db task-id label-id]
  (let [task (when (string? task-id) (db/get-task db task-id))
        lbl (when (string? label-id) (db/get-label db label-id))]
    (cond
      (nil? task) (schema/err :E_TASK_NOT_FOUND "Task not found" :task-id)
      (nil? lbl) (schema/err :E_LABEL_NOT_FOUND "Label not found" :label-id)
      :else {:ok task})))

(defn assign-label
  "Assigns an existing label to a task without duplicates, preserving assignment order."
  ([db task-id label-id] (assign-label db task-id label-id {}))
  ([db task-id label-id opts]
   (let [res (resolve-task-and-label db task-id label-id)]
     (if (:error res)
       res
       (let [task (:ok res)]
         (if (some #{label-id} (:label-ids task))
           {:ok {:db db :task task}}
           (let [db1 (d/db-with db [{:task/id task-id
                                     :task/labels [[:label/id label-id]]
                                     :task/label-order (conj (:label-ids task) label-id)
                                     :task/updated-at (resolve-now opts)}])]
             {:ok {:db db1 :task (db/get-task db1 task-id)}})))))))

(defn unassign-label
  "Removes a label from a task cleanly."
  ([db task-id label-id] (unassign-label db task-id label-id {}))
  ([db task-id label-id opts]
   (let [res (resolve-task-and-label db task-id label-id)]
     (if (:error res)
       res
       (let [task (:ok res)]
         (if (not-any? #{label-id} (:label-ids task))
           {:ok {:db db :task task}}
           (let [db1 (d/db-with db [[:db/retract [:task/id task-id] :task/labels [:label/id label-id]]
                                    {:task/id task-id
                                     :task/label-order (vec (remove #(= % label-id) (:label-ids task)))
                                     :task/updated-at (resolve-now opts)}])]
             {:ok {:db db1 :task (db/get-task db1 task-id)}})))))))

(defn delete-label
  "Deletes a label and retracts all task references atomically via :db.fn/retractEntity."
  [db label-id]
  (if (db/get-label db label-id)
    {:ok {:db (d/db-with db [[:db.fn/retractEntity [:label/id label-id]]])}}
    (schema/err :E_LABEL_NOT_FOUND "Label not found" :label-id)))
