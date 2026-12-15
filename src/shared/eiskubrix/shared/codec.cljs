(ns eiskubrix.shared.codec
  "Safe EDN serialization and deserialization for DataScript DB snapshots."
  (:require [cljs.tools.reader.edn :as edn]
            [cljs.tools.reader.reader-types :as rdr-types]
            [clojure.string :as str]
            [eiskubrix.shared.db :as db]
            [eiskubrix.shared.schema :as schema]))

(defn db->edn
  "Serializes DataScript DB to an EDN snapshot string."
  [db]
  (pr-str (db/db->snapshot db)))

(defn parse-edn
  "Safely parses a single EDN form using cljs.tools.reader.edn (no eval, no #js, no trailing data)."
  [edn-str]
  (if (or (not (string? edn-str)) (str/blank? edn-str))
    (schema/err :E_STORAGE_CORRUPT "Snapshot EDN is empty or not a string" :edn)
    (try
      (let [reader (rdr-types/string-push-back-reader edn-str)
            opts {:eof ::eof :readers {} :default nil}
            parsed (edn/read opts reader)
            trailing (edn/read opts reader)]
        (cond
          (= ::eof parsed)
          (schema/err :E_STORAGE_CORRUPT "Snapshot EDN is empty" :edn)

          (not= ::eof trailing)
          (schema/err :E_STORAGE_CORRUPT "Snapshot EDN contains trailing data" :edn)

          :else
          {:ok parsed}))
      (catch :default e
        (schema/err :E_STORAGE_CORRUPT (str "Failed to parse EDN: " (.-message e)) :edn)))))

(defn edn->db
  "Parses EDN string, validates schema & invariants, and hydrates DataScript DB."
  [edn-str]
  (let [parsed-res (parse-edn edn-str)]
    (if (:error parsed-res)
      parsed-res
      (let [valid-res (schema/validate-snapshot (:ok parsed-res))]
        (if (:error valid-res)
          valid-res
          {:ok (db/snapshot->db (:ok valid-res))})))))
