(ns eiskubrix.shared.schema
  "Malli snapshot schemas, domain invariant checks, and input validators."
  (:require [clojure.string :as str]
            [malli.core :as m]
            [malli.error :as me]))

(defn err
  "Builds a structured domain error Result map."
  [code message field]
  {:error {:code code :message message :field field}})

(defn default-snapshot
  "Returns the initial :schema-version 1 workspace snapshot."
  []
  {:schema-version 1
   :columns [{:id "col-todo" :name "Todo" :order 0 :is-done false}
             {:id "col-doing" :name "Doing" :order 1 :is-done false}
             {:id "col-done" :name "Done" :order 2 :is-done true}]
   :labels []
   :tasks []
   :settings {:custom-axis {:enabled false
                            :name ""
                            :min-label "Low"
                            :max-label "High"}}})

(def ^:private month-days
  [0 31 28 31 30 31 30 31 31 30 31 30 31])

(defn- leap-year? [y]
  (and (zero? (mod y 4))
       (or (not (zero? (mod y 100)))
           (zero? (mod y 400)))))

(defn- days-in-month [y m]
  (if (and (= m 2) (leap-year? y))
    29
    (nth month-days m 0)))

(defn valid-date-str?
  "Returns true if s is a valid YYYY-MM-DD calendar date (including leap years)."
  [s]
  (if (and (string? s) (re-matches #"^\d{4}-\d{2}-\d{2}$" s))
    (let [[y-str m-str d-str] (str/split s #"-")
          y (js/parseInt y-str 10)
          m (js/parseInt m-str 10)
          d (js/parseInt d-str 10)]
      (and (<= 1 m 12)
           (<= 1 d (days-in-month y m))))
    false))

(defn valid-coord?
  "Returns true if v is a finite number in [0, 100]."
  [v]
  (and (number? v)
       (js/Number.isFinite v)
       (<= 0 v 100)))

(defn valid-hex-color?
  "Returns true if s is a #RRGGBB hex color string."
  [s]
  (and (string? s)
       (some? (re-matches #"^#[0-9a-fA-F]{6}$" s))))

(defn- non-blank-str? [s]
  (and (string? s) (not (str/blank? s))))

(defn- trimmed-len-between? [min-len max-len s]
  (and (string? s)
       (<= min-len (count (str/trim s)) max-len)))

(defn- non-neg-int? [v]
  (and (integer? v) (>= v 0)))

(def ColumnSchema
  [:map
   [:id [:fn {:error/message "must be a non-blank string"} non-blank-str?]]
   [:name [:fn {:error/message "must be 1..50 trimmed chars"} (partial trimmed-len-between? 1 50)]]
   [:order [:fn {:error/message "must be a non-negative integer"} non-neg-int?]]
   [:is-done :boolean]])

(def LabelSchema
  [:map
   [:id [:fn {:error/message "must be a non-blank string"} non-blank-str?]]
   [:name [:fn {:error/message "must be 1..30 trimmed chars"} (partial trimmed-len-between? 1 30)]]
   [:color [:fn {:error/message "must be #RRGGBB hex color"} valid-hex-color?]]])

(def TaskSchema
  [:map
   [:id [:fn {:error/message "must be a non-blank string"} non-blank-str?]]
   [:title [:fn {:error/message "must be 1..200 trimmed chars"} (partial trimmed-len-between? 1 200)]]
   [:description [:fn {:error/message "must be a string of at most 2000 chars"}
                  #(and (string? %) (<= (count %) 2000))]]
   [:column-id [:fn {:error/message "must be a non-blank string"} non-blank-str?]]
   [:position [:fn {:error/message "must be a non-negative integer"} non-neg-int?]]
   [:due-date [:maybe [:fn {:error/message "must be a valid YYYY-MM-DD calendar date"} valid-date-str?]]]
   [:label-ids [:vector [:fn {:error/message "must be a non-blank string"} non-blank-str?]]]
   [:urgency [:fn {:error/message "must be a finite number in 0..100"} valid-coord?]]
   [:importance [:fn {:error/message "must be a finite number in 0..100"} valid-coord?]]
   [:custom-metric [:fn {:error/message "must be a finite number in 0..100"} valid-coord?]]
   [:created-at [:fn {:error/message "must be a non-blank string"} non-blank-str?]]
   [:updated-at [:fn {:error/message "must be a non-blank string"} non-blank-str?]]])

(def SettingsSchema
  [:map
   [:custom-axis
    [:map
     [:enabled :boolean]
     [:name :string]
     [:min-label :string]
     [:max-label :string]]]])

(def SnapshotSchema
  [:map
   [:schema-version [:= 1]]
   [:columns [:vector ColumnSchema]]
   [:labels [:vector LabelSchema]]
   [:tasks [:vector TaskSchema]]
   [:settings SettingsSchema]])

(defn- unique-by? [f items]
  (= (count items) (count (set (map f items)))))

(defn- norm-name [item]
  (str/lower-case (str/trim (:name item))))

(defn- contiguous-seq? [nums]
  (= (sort nums) (range (count nums))))

(defn- check-snapshot-invariants
  [{:keys [columns labels tasks]}]
  (let [col-ids (set (map :id columns))
        lbl-ids (set (map :id labels))
        tasks-by-col (group-by :column-id tasks)]
    (cond
      (empty? columns)
      (err :E_VALIDATION_FAILED "Snapshot must contain at least one column" :columns)

      (not (unique-by? :id columns))
      (err :E_VALIDATION_FAILED "Duplicate column IDs found" :columns)

      (not (unique-by? norm-name columns))
      (err :E_VALIDATION_FAILED "Duplicate column names found" :columns)

      (not (unique-by? :id labels))
      (err :E_VALIDATION_FAILED "Duplicate label IDs found" :labels)

      (not (unique-by? norm-name labels))
      (err :E_VALIDATION_FAILED "Duplicate label names found" :labels)

      (not (unique-by? :id tasks))
      (err :E_VALIDATION_FAILED "Duplicate task IDs found" :tasks)

      (not (contiguous-seq? (map :order columns)))
      (err :E_VALIDATION_FAILED "Column orders must be contiguous 0..n-1" :columns)

      (some #(not (contains? col-ids (:column-id %))) tasks)
      (err :E_VALIDATION_FAILED "Task references unknown column-id" :tasks)

      (some (fn [t]
              (let [lids (:label-ids t)]
                (or (not= (count lids) (count (set lids)))
                    (some #(not (contains? lbl-ids %)) lids))))
            tasks)
      (err :E_VALIDATION_FAILED "Task references unknown or duplicate label-ids" :tasks)

      (some (fn [[_ col-tasks]]
              (not (contiguous-seq? (map :position col-tasks))))
            tasks-by-col)
      (err :E_VALIDATION_FAILED "Task positions within a column must be contiguous 0..k-1" :tasks)

      :else nil)))

(defn validate-snapshot
  "Validates snapshot structure via Malli and enforces referential and ordering invariants."
  [snapshot]
  (cond
    (not (map? snapshot))
    (err :E_VALIDATION_FAILED "Snapshot must be a map" :snapshot)

    (not (contains? snapshot :schema-version))
    (err :E_VALIDATION_FAILED "Missing :schema-version" :schema-version)

    (not= 1 (:schema-version snapshot))
    (err :E_STORAGE_INCOMPATIBLE
         (str "Unsupported schema version: " (pr-str (:schema-version snapshot)))
         :schema-version)

    :else
    (if-let [explanation (m/explain SnapshotSchema snapshot)]
      (let [humanized (me/humanize explanation)]
        {:error {:code :E_VALIDATION_FAILED
                 :message (str "Invalid snapshot structure: " (pr-str humanized))
                 :field :snapshot
                 :details humanized}})
      (or (check-snapshot-invariants snapshot)
          {:ok snapshot}))))

(defn- field-or-default [m k default]
  (if (contains? m k) (get m k) default))

(defn validate-task-input
  "Validates and normalizes task input map (defaults absent optional fields; rejects explicit nil on non-nullable fields)."
  [input]
  (if-not (map? input)
    (err :E_VALIDATION_FAILED "Task input must be a map" :task)
    (let [title (:title input)
          desc (field-or-default input :description "")
          due-date (:due-date input)
          has-col? (contains? input :column-id)
          column-id (:column-id input)
          lids (field-or-default input :label-ids [])
          urg (field-or-default input :urgency 50)
          imp (field-or-default input :importance 50)
          cst (field-or-default input :custom-metric 50)]
      (cond
        (not (trimmed-len-between? 1 200 title))
        (err :E_VALIDATION_FAILED "Title must be 1..200 non-whitespace characters" :title)

        (not (and (string? desc) (<= (count desc) 2000)))
        (err :E_VALIDATION_FAILED "Description must be a string of at most 2000 characters" :description)

        (and (some? due-date) (not (valid-date-str? due-date)))
        (err :E_VALIDATION_FAILED "Due date must be a valid YYYY-MM-DD calendar date" :due-date)

        (and has-col? (not (non-blank-str? column-id)))
        (err :E_VALIDATION_FAILED "Column ID must be a non-blank string" :column-id)

        (not (and (sequential? lids) (every? non-blank-str? lids)))
        (err :E_VALIDATION_FAILED "Label IDs must be non-blank strings" :label-ids)

        (not (valid-coord? urg))
        (err :E_VALIDATION_FAILED "Urgency must be a finite number between 0 and 100" :urgency)

        (not (valid-coord? imp))
        (err :E_VALIDATION_FAILED "Importance must be a finite number between 0 and 100" :importance)

        (not (valid-coord? cst))
        (err :E_VALIDATION_FAILED "Custom metric must be a finite number between 0 and 100" :custom-metric)

        :else
        {:ok (cond-> {:title (str/trim title)
                      :description desc
                      :due-date due-date
                      :label-ids (vec (distinct lids))
                      :urgency urg
                      :importance imp
                      :custom-metric cst}
               has-col? (assoc :column-id column-id))}))))

(defn validate-column-input
  "Validates and normalizes column input map."
  [input]
  (if-not (map? input)
    (err :E_VALIDATION_FAILED "Column input must be a map" :column)
    (let [name-val (:name input)
          done? (field-or-default input :is-done false)]
      (cond
        (not (trimmed-len-between? 1 50 name-val))
        (err :E_VALIDATION_FAILED "Column name must be 1..50 non-whitespace characters" :name)

        (not (boolean? done?))
        (err :E_VALIDATION_FAILED "Column is-done must be a boolean" :is-done)

        :else
        {:ok {:name (str/trim name-val)
              :is-done done?}}))))

(defn validate-label-input
  "Validates and normalizes label input map."
  [input]
  (if-not (map? input)
    (err :E_VALIDATION_FAILED "Label input must be a map" :label)
    (let [{:keys [name color]} input]
      (cond
        (not (trimmed-len-between? 1 30 name))
        (err :E_VALIDATION_FAILED "Label name must be 1..30 non-whitespace characters" :name)

        (not (valid-hex-color? color))
        (err :E_VALIDATION_FAILED "Label color must be a #RRGGBB hex string" :color)

        :else
        {:ok {:name (str/trim name)
              :color color}}))))
