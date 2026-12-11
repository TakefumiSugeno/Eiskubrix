(ns eiskubrix.shared.db
  "DataScript schema, snapshot conversion, seed, and Datalog queries."
  (:require [clojure.string :as str]
            [datascript.core :as d]
            [eiskubrix.shared.schema :as schema]))

(def schema
  {:column/id    {:db/unique :db.unique/identity}
   :label/id     {:db/unique :db.unique/identity}
   :task/id      {:db/unique :db.unique/identity}
   :task/column  {:db/valueType :db.type/ref}
   :task/labels  {:db/valueType :db.type/ref
                  :db/cardinality :db.cardinality/many}
   :settings/key {:db/unique :db.unique/identity}})

(defn empty-db
  "Creates an empty DataScript DB with Eiskubrix schema."
  []
  (d/empty-db schema))

(defn- entity->column [ent]
  {:id (:column/id ent)
   :name (:column/name ent)
   :order (:column/order ent)
   :is-done (:column/is-done ent)})

(defn- entity->label [ent]
  {:id (:label/id ent)
   :name (:label/name ent)
   :color (:label/color ent)})

(defn- resolved-label-ids [ent]
  (let [present (set (map :label/id (:task/labels ent)))]
    (vec (distinct (filter present (:task/label-order ent))))))

(defn entity->task
  "Converts a DataScript task entity into a plain task map."
  [ent]
  {:id (:task/id ent)
   :title (:task/title ent)
   :description (:task/description ent)
   :column-id (:column/id (:task/column ent))
   :position (:task/position ent)
   :due-date (:task/due-date ent)
   :label-ids (resolved-label-ids ent)
   :urgency (:task/urgency ent)
   :importance (:task/importance ent)
   :custom-metric (:task/custom-metric ent)
   :created-at (:task/created-at ent)
   :updated-at (:task/updated-at ent)})

(defn get-column
  "Returns column map for col-id or nil."
  [db col-id]
  (when-let [ent (d/entity db [:column/id col-id])]
    (entity->column ent)))

(defn get-label
  "Returns label map for label-id or nil."
  [db label-id]
  (when-let [ent (d/entity db [:label/id label-id])]
    (entity->label ent)))

(defn get-task
  "Returns task map for task-id or nil."
  [db task-id]
  (when-let [ent (d/entity db [:task/id task-id])]
    (entity->task ent)))

(defn list-columns
  "Returns all columns sorted by :order asc, :id asc."
  [db]
  (->> (d/q '[:find [?e ...] :where [?e :column/id]] db)
       (map #(entity->column (d/entity db %)))
       (sort-by (juxt :order :id))
       vec))

(defn list-labels
  "Returns all labels in insertion order."
  [db]
  (->> (d/q '[:find [?e ...] :where [?e :label/id]] db)
       sort
       (map #(entity->label (d/entity db %)))
       vec))

(defn list-tasks
  "Returns all tasks in insertion order."
  [db]
  (->> (d/q '[:find [?e ...] :where [?e :task/id]] db)
       sort
       (map #(entity->task (d/entity db %)))
       vec))

(defn get-custom-axis-settings
  "Returns the custom-axis settings map from db or default."
  [db]
  (or (:settings/value (d/entity db [:settings/key :custom-axis]))
      (:custom-axis (:settings (schema/default-snapshot)))))

(defn snapshot->db
  "Hydrates a DataScript DB from a validated snapshot map."
  [snapshot]
  (let [col-tempids (into {} (map-indexed (fn [idx col] [(:id col) (- -1 idx)]) (:columns snapshot)))
        lbl-offset (inc (count col-tempids))
        lbl-tempids (into {} (map-indexed (fn [idx lbl] [(:id lbl) (- (- lbl-offset) idx)]) (:labels snapshot)))
        col-txs (map (fn [col]
                       {:db/id (get col-tempids (:id col))
                        :column/id (:id col)
                        :column/name (:name col)
                        :column/order (:order col)
                        :column/is-done (:is-done col)})
                     (:columns snapshot))
        lbl-txs (map (fn [lbl]
                       {:db/id (get lbl-tempids (:id lbl))
                        :label/id (:id lbl)
                        :label/name (:name lbl)
                        :label/color (:color lbl)})
                     (:labels snapshot))
        task-txs (map (fn [t]
                        (let [lids (vec (distinct (:label-ids t)))]
                          (cond-> {:task/id (:id t)
                                   :task/title (:title t)
                                   :task/description (:description t)
                                   :task/column (get col-tempids (:column-id t))
                                   :task/position (:position t)
                                   :task/label-order lids
                                   :task/urgency (:urgency t)
                                   :task/importance (:importance t)
                                   :task/custom-metric (:custom-metric t)
                                   :task/created-at (:created-at t)
                                   :task/updated-at (:updated-at t)}
                            (some? (:due-date t))
                            (assoc :task/due-date (:due-date t))

                            (seq lids)
                            (assoc :task/labels (mapv #(get lbl-tempids %) lids)))))
                      (:tasks snapshot))
        settings-tx [{:settings/key :custom-axis
                      :settings/value (get-in snapshot [:settings :custom-axis])}]]
    (d/db-with (empty-db) (concat col-txs lbl-txs task-txs settings-tx))))

(defn db->snapshot
  "Extracts a :schema-version 1 snapshot map from DataScript DB."
  [db]
  {:schema-version 1
   :columns (list-columns db)
   :labels (list-labels db)
   :tasks (list-tasks db)
   :settings {:custom-axis (get-custom-axis-settings db)}})

(defn seed-db
  "Initializes a DataScript DB from default-snapshot."
  []
  (snapshot->db (schema/default-snapshot)))

(defn matches-task-filter?
  "Returns true if task and its column satisfy filter-opts."
  [task column filter-opts]
  (let [{:keys [keyword column-id label-ids]} filter-opts
        show-done? (if (some? (:show-done? filter-opts))
                     (boolean (:show-done? filter-opts))
                     true)]
    (and
     (or show-done? (not (:is-done column)))
     (or (not (string? column-id)) (str/blank? column-id) (= (:column-id task) column-id))
     (or (not (coll? label-ids))
         (empty? label-ids)
         (let [task-labels (set (:label-ids task))]
           (every? #(contains? task-labels %) label-ids)))
     (or (not (string? keyword))
         (str/blank? keyword)
         (let [kw (str/lower-case (str/trim keyword))
               title (str/lower-case (str (or (:title task) "")))
               desc (str/lower-case (str (or (:description task) "")))]
           (or (str/includes? title kw)
               (str/includes? desc kw)))))))

(def ^:private allowed-sort-keys
  #{:created-at :due-date :urgency :importance :custom-metric :title})

(defn- tie-break-compare [a b]
  (let [c (compare (:created-at a) (:created-at b))]
    (if (zero? c)
      (compare (:id a) (:id b))
      c)))

(defn- compare-due-date [dir a b]
  (let [da (:due-date a)
        db-val (:due-date b)]
    (if (and (some? da) (some? db-val))
      (* dir (compare da db-val))
      (compare (nil? da) (nil? db-val)))))

(defn- make-task-comparator [sort-by-key sort-dir]
  (let [safe-key (if (contains? allowed-sort-keys sort-by-key) sort-by-key :created-at)
        dir (if (= sort-dir :desc) -1 1)]
    (fn [a b]
      (let [primary
            (cond
              (= safe-key :due-date) (compare-due-date dir a b)
              (= safe-key :title) (* dir (compare (str/lower-case (str (:title a)))
                                                  (str/lower-case (str (:title b)))))
              :else (* dir (compare (get a safe-key) (get b safe-key))))]
        (if (zero? primary)
          (tie-break-compare a b)
          primary)))))

(defn- matching-tasks [db filter-opts]
  (->> (d/q '[:find ?t ?c
              :where
              [?t :task/id]
              [?t :task/column ?c]]
            db)
       (keep (fn [[t-eid c-eid]]
               (let [task (entity->task (d/entity db t-eid))
                     col (entity->column (d/entity db c-eid))]
                 (when (matches-task-filter? task col filter-opts)
                   task))))))

(defn query-tasks
  "Queries tasks via Datalog join, applies filter-opts, and sorts deterministically."
  ([db] (query-tasks db {}))
  ([db filter-opts]
   (let [opts (or filter-opts {})
         sort-key (or (:sort-by opts) :created-at)
         sort-dir (or (:sort-dir opts) :asc)]
     (vec (sort (make-task-comparator sort-key sort-dir)
                (matching-tasks db opts))))))

(defn kanban-columns-with-tasks
  "Returns columns ordered by :order, each with :tasks ordered by :position."
  ([db] (kanban-columns-with-tasks db {}))
  ([db filter-opts]
   (let [opts (merge {:show-done? true} (when (map? filter-opts) filter-opts))
         tasks-by-col (group-by :column-id (matching-tasks db opts))]
     (mapv (fn [col]
             (assoc col :tasks (->> (get tasks-by-col (:id col) [])
                                    (sort-by (juxt :position :id))
                                    vec)))
           (list-columns db)))))
