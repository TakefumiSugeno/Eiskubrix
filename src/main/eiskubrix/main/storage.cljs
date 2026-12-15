(ns eiskubrix.main.storage
  "Serialized atomic EDN persistence for Eiskubrix workspace data."
  (:require ["fs/promises" :as fsp]
            ["path" :as path]
            [clojure.string :as str]
            [eiskubrix.shared.codec :as codec]
            [eiskubrix.shared.db :as db]))

(def ^:private allowed-reset-reasons
  #{nil "corrupt" :corrupt "incompatible" :incompatible})

(def ^:private default-max-backup-attempts 1000)

(defn- safe-stringify [v]
  (try
    (str v)
    (catch :default _
      "[unstringifiable object]")))

(defn safe-name
  "Safely converts keyword, symbol, or arbitrary non-nil value to string."
  [v]
  (cond
    (or (keyword? v) (symbol? v)) (name v)
    (some? v) (safe-stringify v)
    :else nil))

(defn safe-error-code
  "Safely reads .-code from a JS error or returns nil."
  [err]
  (when (some? err)
    (.-code ^js err)))

(defn safe-error-message
  "Safely extracts a non-blank message from an error value."
  [err]
  (let [msg (when (some? err) (.-message ^js err))]
    (cond
      (and (string? msg) (not (str/blank? msg))) msg
      (some? err) (safe-stringify err)
      :else "Unknown error")))

(defn data-file-path
  "Returns the full path to eiskubrix-data.edn inside data-dir."
  [data-dir]
  (path/join data-dir "eiskubrix-data.edn"))

(defn- default-fs-ops []
  {:read-file  #(.readFile fsp % "utf8")
   :write-file #(.writeFile fsp %1 %2 "utf8")
   :rename     #(.rename fsp %1 %2)
   :unlink     #(.unlink fsp %)
   :mkdir      #(.mkdir fsp % #js {:recursive true})
   :stat       #(.stat fsp %)})

(defn create-store
  "Creates a workspace storage handle from {:data-dir :fs-ops :log-fn :now-fn :max-backup-attempts}."
  [{:keys [data-dir fs-ops log-fn now-fn max-backup-attempts]}]
  {:data-dir data-dir
   :data-path (data-file-path data-dir)
   :fs-ops (merge (default-fs-ops) fs-ops)
   :log-fn (or log-fn #(js/console.error %))
   :now-fn (or now-fn #(.now js/Date))
   :max-backup-attempts (or max-backup-attempts default-max-backup-attempts)
   :state (atom {:in-flight? false :queue [] :tmp-seq 0})})

(defn- safe-date [ms]
  (let [d (js/Date. ms)]
    (if (js/Number.isNaN (.getTime d))
      (js/Date.)
      d)))

(defn emit-log!
  "Emits a structured JSON error log line via store's :log-fn without throwing."
  [{:keys [log-fn now-fn data-path]} {:keys [event code revision validation-errors os-error]}]
  (try
    (let [ts (.toISOString (safe-date (now-fn)))
          payload #js {:ts ts
                       :event event
                       :code (safe-name code)
                       :revision revision
                       :dataPath data-path
                       :validationErrors (when validation-errors (clj->js validation-errors))
                       :osErrorCode (safe-error-code os-error)
                       :osErrorMessage (when (some? os-error) (safe-error-message os-error))}]
      (log-fn (js/JSON.stringify payload)))
    (catch :default _ nil)))

(defn- format-validation-errors [err-map]
  [(str (or (safe-name (:field err-map)) "unknown")
        ": "
        (or (:message err-map) "Validation failed"))])

(defn- fail-result
  ([store code message]
   {:ok false :code code :message message :data-path (:data-path store)})
  ([store code message extra]
   (merge (fail-result store code message) extra)))

(defn- safe-unlink! [{:keys [fs-ops] :as store} file-path]
  (-> (js/Promise.resolve)
      (.then (fn [_] ((:unlink fs-ops) file-path)))
      (.catch (fn [err]
                (when (not= "ENOENT" (safe-error-code err))
                  (emit-log! store {:event "storage-tmp-cleanup-error"
                                    :code :E_STORAGE_IO
                                    :os-error err}))
                nil))))

(defn- write-atomic!
  [{:keys [data-dir data-path fs-ops state] :as store} rev edn log-event]
  (let [seq-id (:tmp-seq (swap! state update :tmp-seq inc))
        tmp-path (path/join data-dir
                            (str "eiskubrix-data." (.-pid js/process) "." (or rev "reset") "." seq-id ".tmp"))]
    (-> (js/Promise.resolve)
        (.then (fn [_] ((:mkdir fs-ops) data-dir)))
        (.then (fn [_] ((:write-file fs-ops) tmp-path edn)))
        (.then (fn [_] ((:rename fs-ops) tmp-path data-path)))
        (.then (fn [_] {:ok true :revision rev :data-path data-path}))
        (.catch (fn [err]
                  (-> (safe-unlink! store tmp-path)
                      (.then (fn [_]
                               (emit-log! store {:event log-event
                                                 :code :E_STORAGE_IO
                                                 :revision rev
                                                 :os-error err})
                               (fail-result store :E_STORAGE_IO (safe-error-message err)
                                            {:revision rev})))))))))

(defn- decode-loaded-edn [store data-path raw-edn]
  (let [decoded (codec/edn->db raw-edn)]
    (if-let [err-map (:error decoded)]
      (let [corrupt? (= :E_STORAGE_CORRUPT (:code err-map))
            status (if corrupt? :corrupt :incompatible)
            code (if corrupt? :E_STORAGE_CORRUPT :E_STORAGE_INCOMPATIBLE)]
        (emit-log! store {:event "storage-load-error"
                          :code code
                          :validation-errors (format-validation-errors err-map)})
        (fail-result store code (:message err-map) {:status status}))
      {:ok true :status :loaded :edn raw-edn :data-path data-path})))

(defn load-workspace
  "Loads and validates workspace EDN snapshot without mutating corrupt/incompatible files."
  [{:keys [data-path fs-ops] :as store}]
  (-> (js/Promise.resolve)
      (.then (fn [_] ((:read-file fs-ops) data-path)))
      (.then (fn [raw-edn] {:ok true :raw-edn raw-edn})
             (fn [err]
               (if (= "ENOENT" (safe-error-code err))
                 {:ok true :seeded? true}
                 (do
                   (emit-log! store {:event "storage-load-error" :code :E_STORAGE_IO :os-error err})
                   (fail-result store :E_STORAGE_IO (safe-error-message err) {:status :io-error})))))
      (.then (fn [read-res]
               (cond
                 (:seeded? read-res)
                 {:ok true :status :seeded :edn (codec/db->edn (db/seed-db)) :data-path data-path}

                 (:ok read-res)
                 (decode-loaded-edn store data-path (:raw-edn read-res))

                 :else
                 read-res)))))

(defn- format-backup-ts [ms]
  (let [iso (.toISOString (safe-date ms))]
    (-> (.slice iso 0 23)
        (.replace (js/RegExp. "[-:]" "g") "")
        (.replace "T" "-")
        (.replace "." "-"))))

(defn- find-unique-backup-path [{:keys [data-dir fs-ops now-fn max-backup-attempts] :as store} reason-str]
  (let [base (str "eiskubrix-data." reason-str "." (format-backup-ts (now-fn)))
        limit (or max-backup-attempts default-max-backup-attempts)]
    (letfn [(probe [suffix]
              (if (>= suffix limit)
                (do
                  (emit-log! store {:event "storage-reset-error" :code :E_STORAGE_IO})
                  (js/Promise.resolve
                   (fail-result store :E_STORAGE_IO "Exceeded backup filename collision limit")))
                (let [fname (str base (when (pos? suffix) (str "-" suffix)) ".bak")
                      candidate (path/join data-dir fname)]
                  (-> (js/Promise.resolve)
                      (.then (fn [_] ((:stat fs-ops) candidate)))
                      (.then (fn [_] (probe (inc suffix)))
                             (fn [err]
                               (if (= "ENOENT" (safe-error-code err))
                                 {:ok true :backup-path candidate}
                                 (do
                                   (emit-log! store {:event "storage-reset-error"
                                                     :code :E_STORAGE_IO
                                                     :os-error err})
                                   (fail-result store :E_STORAGE_IO (safe-error-message err))))))))))]
      (probe 0))))

(defn- rollback-backup! [{:keys [data-path fs-ops] :as store} bak-path write-res]
  (-> (js/Promise.resolve)
      (.then (fn [_] ((:rename fs-ops) bak-path data-path)))
      (.then (fn [_] (dissoc write-res :revision))
             (fn [rb-err]
               (emit-log! store {:event "storage-reset-rollback-error"
                                 :code :E_STORAGE_IO
                                 :os-error rb-err})
               (-> (dissoc write-res :revision)
                   (assoc :backup-path bak-path))))))

(defn- perform-reset! [{:keys [data-path fs-ops] :as store} reason-str]
  (let [seed-edn (codec/db->edn (db/seed-db))]
    (-> (find-unique-backup-path store reason-str)
        (.then (fn [probe-res]
                 (if-not (:ok probe-res)
                   probe-res
                   (let [bak-path (:backup-path probe-res)]
                     (-> (js/Promise.resolve)
                         (.then (fn [_] ((:rename fs-ops) data-path bak-path)))
                         (.then (fn [_] {:ok true :backup-path bak-path})
                                (fn [err]
                                  (if (= "ENOENT" (safe-error-code err))
                                    {:ok true :backup-path nil}
                                    (do
                                      (emit-log! store {:event "storage-reset-error"
                                                        :code :E_STORAGE_IO
                                                        :os-error err})
                                      (fail-result store :E_STORAGE_IO (safe-error-message err)))))))))))
        (.then (fn [bak-res]
                 (if-not (:ok bak-res)
                   bak-res
                   (-> (write-atomic! store nil seed-edn "storage-reset-error")
                       (.then (fn [write-res]
                                (cond
                                  (:ok write-res)
                                  {:ok true
                                   :edn seed-edn
                                   :backup-path (:backup-path bak-res)
                                   :data-path data-path}

                                  (:backup-path bak-res)
                                  (rollback-backup! store (:backup-path bak-res) write-res)

                                  :else
                                  (dissoc write-res :revision)))))))))))

(defn- resolve-item! [item res]
  (if (= :save (:kind item))
    (run! (fn [{rev :revision resolve-fn :resolve}]
            (resolve-fn (assoc res :revision rev)))
          (:waiters item))
    ((:resolve item) res)))

(defn- execute-queue-item! [store item]
  (if (= :save (:kind item))
    (write-atomic! store (:revision item) (:edn item) "storage-save-error")
    (perform-reset! store (:reason-str item))))

(defn- run-queue-loop! [{:keys [state] :as store} item]
  (-> (js/Promise.resolve)
      (.then (fn [_] (execute-queue-item! store item)))
      (.catch (fn [err]
                (emit-log! store {:event "storage-queue-error"
                                  :code :E_STORAGE_IO
                                  :revision (:revision item)
                                  :os-error err})
                (cond-> (fail-result store :E_STORAGE_IO (safe-error-message err))
                  (= :save (:kind item)) (assoc :revision (:revision item)))))
      (.then (fn [res]
               (let [[old _] (swap-vals!
                              state
                              (fn [{:keys [queue] :as st}]
                                (if (seq queue)
                                  (assoc st :queue (subvec queue 1) :in-flight? true)
                                  (assoc st :queue [] :in-flight? false))))
                     next-item (first (:queue old))]
                 (resolve-item! item res)
                 (when next-item
                   (run-queue-loop! store next-item)))))))

(defn- enqueue-save! [{:keys [state] :as store} rev edn]
  (js/Promise.
   (fn [resolve _reject]
     (let [waiter {:revision rev :resolve resolve}
           [old _]
           (swap-vals!
            state
            (fn [{:keys [in-flight? queue] :as st}]
              (if-not in-flight?
                (assoc st :in-flight? true :queue [])
                (let [last-idx (dec (count queue))
                      tail (when (pos? (count queue)) (nth queue last-idx))]
                  (if (= :save (:kind tail))
                    (assoc st :queue (assoc queue last-idx
                                            {:kind :save
                                             :revision rev
                                             :edn edn
                                             :waiters (conj (:waiters tail) waiter)}))
                    (assoc st :queue (conj queue {:kind :save
                                                  :revision rev
                                                  :edn edn
                                                  :waiters [waiter]})))))))]
       (when-not (:in-flight? old)
         (run-queue-loop! store {:kind :save :revision rev :edn edn :waiters [waiter]}))))))

(defn- enqueue-reset! [{:keys [state] :as store} reason-str]
  (js/Promise.
   (fn [resolve _reject]
     (let [item {:kind :reset :reason-str reason-str :resolve resolve}
           [old _]
           (swap-vals!
            state
            (fn [{:keys [in-flight? queue] :as st}]
              (if-not in-flight?
                (assoc st :in-flight? true :queue [])
                (assoc st :queue (conj queue item)))))]
       (when-not (:in-flight? old)
         (run-queue-loop! store item))))))

(defn save-workspace
  "Enqueues an atomic EDN write for {:revision :edn} via serialized coalescing queue."
  [store {:keys [revision edn]}]
  (let [err-map (if (and (integer? revision)
                         (js/Number.isSafeInteger revision)
                         (>= revision 0))
                  (:error (codec/edn->db edn))
                  {:field :revision :message "Invalid revision: must be a non-negative safe integer"})]
    (if err-map
      (let [errs (format-validation-errors err-map)]
        (emit-log! store {:event "storage-save-validation-error"
                          :code :E_VALIDATION_FAILED
                          :revision revision
                          :validation-errors errs})
        (js/Promise.resolve
         (fail-result store :E_VALIDATION_FAILED (:message err-map)
                      {:revision revision :validation-errors errs})))
      (enqueue-save! store revision edn))))

(defn reset-workspace
  "Backs up existing data file to .bak and reinitializes workspace to default seed."
  ([store] (reset-workspace store {}))
  ([store {:keys [reason]}]
   (if-not (contains? allowed-reset-reasons reason)
     (let [err-map {:field :reason
                    :message "Invalid reset reason: expected \"corrupt\" or \"incompatible\""}
           errs (format-validation-errors err-map)]
       (emit-log! store {:event "storage-reset-validation-error"
                         :code :E_VALIDATION_FAILED
                         :validation-errors errs})
       (js/Promise.resolve
        (fail-result store :E_VALIDATION_FAILED (:message err-map) {:validation-errors errs})))
     (let [reason-str (if (#{"incompatible" :incompatible} reason) "incompatible" "corrupt")]
       (enqueue-reset! store reason-str)))))
