(ns eiskubrix.main-storage-ipc-test
  "Integration tests for local EDN persistence and Electron IPC boundary (IT-01..IT-04, DT-07..DT-11)."
  (:require ["fs" :as fs]
            ["fs/promises" :as fsp]
            ["os" :as os]
            ["path" :as path]
            [cljs.test :as t :refer [deftest is testing]]
            [clojure.string :as str]
            [eiskubrix.main.ipc :as ipc]
            [eiskubrix.main.storage :as storage]
            [eiskubrix.shared.codec :as codec]
            [eiskubrix.shared.db :as db]
            [eiskubrix.shared.domain :as domain]))

(defn- make-tmp-dir []
  (fs/mkdtempSync (path/join (os/tmpdir) "eiskubrix-it-")))

(defn- cleanup-tmp-dir! [dir]
  (when (and (string? dir) (fs/existsSync dir))
    (fs/rmSync dir #js {:recursive true :force true})))

(defn- list-dir-files [dir]
  (if (fs/existsSync dir)
    (vec (fs/readdirSync dir))
    []))

(defn- tmp-files-in [dir]
  (filterv #(str/ends-with? % ".tmp") (list-dir-files dir)))

(defn- bak-files-in [dir]
  (filterv #(str/ends-with? % ".bak") (list-dir-files dir)))

(defn- non-blank-str? [v]
  (and (string? v) (not (str/blank? v))))

(defn- make-os-error [code message]
  (let [err (js/Error. message)]
    (set! (.-code err) code)
    err))

;; :fs-ops contract for storage/create-store:
;; {:read-file  (fn [path] -> Promise<string>)
;;  :write-file (fn [path content] -> Promise<void>)
;;  :rename     (fn [old-path new-path] -> Promise<void>)
;;  :unlink     (fn [path] -> Promise<void>)
;;  :mkdir      (fn [dir-path] -> Promise<void>)
;;  :stat       (fn [path] -> Promise<Stats>)}
(defn- make-fs-ops
  ([] (make-fs-ops {}))
  ([{:keys [on-read on-write on-rename on-unlink on-mkdir on-stat]}]
   {:read-file (fn [p]
                 (if on-read
                   (on-read p #(.readFile fsp p "utf8"))
                   (.readFile fsp p "utf8")))
    :write-file (fn [p content]
                  (if on-write
                    (on-write p content #(.writeFile fsp p content "utf8"))
                    (.writeFile fsp p content "utf8")))
    :rename (fn [old-p new-p]
              (if on-rename
                (on-rename old-p new-p #(.rename fsp old-p new-p))
                (.rename fsp old-p new-p)))
    :unlink (fn [p]
              (if on-unlink
                (on-unlink p #(.unlink fsp p))
                (.unlink fsp p)))
    :mkdir (fn [dir]
             (if on-mkdir
               (on-mkdir dir #(.mkdir fsp dir #js {:recursive true}))
               (.mkdir fsp dir #js {:recursive true})))
    :stat (fn [p]
            (if on-stat
              (on-stat p #(.stat fsp p))
              (.stat fsp p)))}))

(defn- parse-json-logs [entries]
  (mapv (fn [entry]
          (is (string? entry) "Structured log line must be a JSON string")
          (js->clj (js/JSON.parse entry) :keywordize-keys true))
        entries))

(defn- build-rich-edn []
  (let [db0 (db/seed-db)
        lbl1-res (domain/create-label db0 {:name "Frontend" :color "#38bdf8"} {:id "lbl-1"})
        lbl2-res (domain/create-label (get-in lbl1-res [:ok :db]) {:name "Urgent" :color "#f43f5e"} {:id "lbl-2"})
        col-res (domain/create-column (get-in lbl2-res [:ok :db]) {:name "Review" :is-done false} {:id "col-review"})
        t1-res (domain/create-task (get-in col-res [:ok :db])
                                   {:title "Implement atomic EDN"
                                    :description "Unique tmp -> rename"
                                    :column-id "col-doing"
                                    :due-date "2026-12-24"
                                    :label-ids ["lbl-2" "lbl-1"]
                                    :urgency 88
                                    :importance 94
                                    :custom-metric 65}
                                   {:id "tsk-1" :now "2026-12-14T00:00:00.000Z"})
        t2-res (domain/create-task (get-in t1-res [:ok :db])
                                   {:title "Verify reload"
                                    :description ""
                                    :column-id "col-done"
                                    :label-ids ["lbl-1"]
                                    :urgency 15
                                    :importance 40
                                    :custom-metric 90}
                                   {:id "tsk-2" :now "2026-12-14T00:05:00.000Z"})
        db-final (get-in t2-res [:ok :db])]
    {:db db-final
     :snapshot (db/db->snapshot db-final)
     :edn (codec/db->edn db-final)}))

(defn- make-fake-ipc-main []
  (let [handlers (atom {})]
    {:ipc-main #js {:handle (fn [channel handler-fn]
                              (swap! handlers assoc channel handler-fn))}
     :invoke (fn [channel payload]
               (if-let [h (get @handlers channel)]
                 (try
                   (js/Promise.resolve (h #js {} payload))
                   (catch :default e
                     (js/Promise.reject e)))
                 (js/Promise.reject (js/Error. (str "No handler registered for " channel)))))}))

(defn- make-deferred []
  (let [resolve-fn (atom nil)
        promise (js/Promise. (fn [resolve _reject]
                               (reset! resolve-fn resolve)))]
    {:promise promise
     :resolve (fn [v] (@resolve-fn v))}))

(defn- make-null-proto-obj [entries]
  (let [obj (.create js/Object nil)]
    (doseq [[k v] entries]
      (aset obj k v))
    obj))

;; ============================================================================
;; IT-01 + DT-07: ENOENT initial seed
;; ============================================================================

(deftest it-01-dt-07-enoent-initial-seed-test
  (t/async done
    (let [tmp-dir (make-tmp-dir)
          logs (atom [])
          expected-path (path/join tmp-dir "eiskubrix-data.edn")
          store (storage/create-store {:data-dir tmp-dir
                                       :log-fn #(swap! logs conj %)
                                       :now-fn (constantly 1700000000000)})]
      (testing "IT-01 / DT-07: ENOENT returns :seeded with default 3 columns and creates no .tmp or .bak files"
        (is (= expected-path (storage/data-file-path tmp-dir)))
        (-> (storage/load-workspace store)
            (.then (fn [res]
                     (is (true? (:ok res)))
                     (is (= :seeded (:status res)))
                     (is (= expected-path (:data-path res)))
                     (is (non-blank-str? (:edn res)))
                     (let [decoded (codec/edn->db (:edn res))]
                       (is (some? (:ok decoded)))
                       (when-let [hydrated (:ok decoded)]
                         (let [cols (db/list-columns hydrated)]
                           (is (= ["Todo" "Doing" "Done"] (mapv :name cols)))
                           (is (= [false false true] (mapv :is-done cols)))
                           (is (= [0 1 2] (mapv :order cols))))
                         (is (= [] (db/list-tasks hydrated)))
                         (is (= [] (db/list-labels hydrated)))
                         (is (= false (:enabled (db/get-custom-axis-settings hydrated))))))
                     (is (empty? (tmp-files-in tmp-dir)))
                     (is (empty? (bak-files-in tmp-dir)))
                     (is (empty? @logs))))
            (.catch (fn [^js err]
                      (is (nil? err) (str "Unexpected error in IT-01: " (.-message err)))))
            (.finally (fn []
                        (cleanup-tmp-dir! tmp-dir)
                        (done))))))))

;; ============================================================================
;; IT-02 + DT-08: Serialized coalescing queue + atomic .tmp->rename + reload
;; ============================================================================

(deftest it-02-dt-08-atomic-save-coalescing-and-reload-test
  (t/async done
    (let [tmp-dir (make-tmp-dir)
          logs (atom [])
          {:keys [snapshot edn]} (build-rich-edn)
          edn-r1 (codec/db->edn (db/seed-db))
          edn-r2 (codec/db->edn (get-in (domain/create-task (db/seed-db) {:title "Superseded rev 2"} {:id "tsk-sup"}) [:ok :db]))
          edn-r3 edn
          gate (make-deferred)
          entered-first-write (make-deferred)
          writes (atom [])
          renames (atom [])
          write-count (atom 0)
          fs-ops (make-fs-ops
                  {:on-write (fn [p content real-write]
                               (let [idx (swap! write-count inc)]
                                 (swap! writes conj {:path p :content content})
                                 (if (= idx 1)
                                   (do
                                     ((:resolve entered-first-write) true)
                                     (-> (:promise gate)
                                         (.then (fn [_] (real-write)))))
                                   (real-write))))
                   :on-rename (fn [old-p new-p real-rename]
                                (swap! renames conj {:from old-p :to new-p})
                                (real-rename))})
          store (storage/create-store {:data-dir tmp-dir
                                       :fs-ops fs-ops
                                       :log-fn #(swap! logs conj %)
                                       :now-fn (constantly 1700000000100)})
          data-path (storage/data-file-path tmp-dir)]
      (testing "IT-02 / DT-08: coalescing queue serializes writes, latest revision wins via unique .tmp -> rename, and reload restores all entities"
        (-> (let [p1 (storage/save-workspace store {:revision 1 :edn edn-r1})]
              (-> (:promise entered-first-write)
                  (.then (fn [_]
                           ;; Deterministically queue rev 2 and rev 3 while rev 1 is in-flight
                           (let [p2 (storage/save-workspace store {:revision 2 :edn edn-r2})
                                 p3 (storage/save-workspace store {:revision 3 :edn edn-r3})]
                             ((:resolve gate) true)
                             (js/Promise.all #js [p1 p2 p3]))))
                  (.then (fn [results]
                           (let [[r1 r2 r3] (vec results)]
                             (is (true? (:ok r1)))
                             (is (= 1 (:revision r1)))
                             (is (true? (:ok r2)))
                             (is (= 2 (:revision r2)))
                             (is (true? (:ok r3)))
                             (is (= 3 (:revision r3)))
                             ;; In-flight (rev 1) + coalesced latest pending (rev 3) = 2 writes
                             (is (= 2 (count @writes)))
                             (is (= 2 (count @renames)))
                             (let [tmp-paths (mapv :path @writes)]
                               (is (every? #(str/ends-with? % ".tmp") tmp-paths))
                               (is (every? #(not= data-path %) tmp-paths))
                               (is (= 2 (count (set tmp-paths))) "Each atomic write must use a unique .tmp path"))
                             (is (= (mapv :path @writes) (mapv :from @renames)))
                             (is (every? #(= data-path (:to %)) @renames))
                             (is (empty? (tmp-files-in tmp-dir)) "No .tmp remnants allowed after atomic rename"))
                           ;; Reload with a fresh store instance (default real fs, simulating restart)
                           (let [fresh-store (storage/create-store {:data-dir tmp-dir
                                                                    :log-fn #(swap! logs conj %)})]
                             (storage/load-workspace fresh-store))))
                  (.then (fn [loaded]
                           (is (true? (:ok loaded)))
                           (is (= :loaded (:status loaded)))
                           (is (= data-path (:data-path loaded)))
                           (let [decoded (codec/edn->db (:edn loaded))]
                             (is (some? (:ok decoded)))
                             (when-let [hydrated (:ok decoded)]
                               (is (= snapshot (db/db->snapshot hydrated)))))
                           (is (empty? @logs))))))
            (.catch (fn [^js err]
                      (is (nil? err) (str "Unexpected error in IT-02: " (.-message err)))))
            (.finally (fn []
                        ((:resolve gate) true)
                        (cleanup-tmp-dir! tmp-dir)
                        (done))))))))

;; ============================================================================
;; IT-03 + DT-10 + DT-11: Non-destructive corrupt/incompatible recovery & .bak reset
;; ============================================================================

(deftest it-03-dt-10-dt-11-non-destructive-recovery-and-reset-test
  (t/async done
    (let [tmp-dir (make-tmp-dir)
          logs (atom [])
          store (storage/create-store {:data-dir tmp-dir
                                       :log-fn #(swap! logs conj %)
                                       :now-fn (constantly 1700000000200)})
          data-path (storage/data-file-path tmp-dir)
          {:keys [snapshot edn]} (build-rich-edn)
          corrupt-cases ["{:schema-version 1 :columns ["
                         "{:schema-version 1} {:trailing 1}"
                         "#js {:schema-version 1}"
                         "   "]
          incompat-ver-edn (pr-str (assoc snapshot :schema-version 99))
          incompat-orphan-edn (pr-str (assoc-in snapshot [:tasks 0 :column-id] "col-orphan"))]
      (testing "IT-03 / DT-10: corrupt EDN is non-destructive, returns :corrupt/:E_STORAGE_CORRUPT, and logs structured JSON"
        (-> (reduce
             (fn [chain bad-edn]
               (.then chain
                      (fn [_]
                        (reset! logs [])
                        (fs/writeFileSync data-path bad-edn "utf8")
                        (-> (storage/load-workspace store)
                            (.then (fn [res]
                                     (is (false? (:ok res)))
                                     (is (= :corrupt (:status res)))
                                     (is (= :E_STORAGE_CORRUPT (:code res)))
                                     (is (= data-path (:data-path res)))
                                     (is (non-blank-str? (:message res)))
                                     ;; Original file untouched
                                     (is (true? (fs/existsSync data-path)))
                                     (is (= bad-edn (fs/readFileSync data-path "utf8")))
                                     (is (empty? (bak-files-in tmp-dir)))
                                     (is (empty? (tmp-files-in tmp-dir)))
                                     (let [parsed-logs (parse-json-logs @logs)]
                                       (is (pos? (count parsed-logs)))
                                       (is (= "E_STORAGE_CORRUPT" (:code (first parsed-logs))))
                                       (is (= data-path (:dataPath (first parsed-logs)))))))))))
             (js/Promise.resolve nil)
             corrupt-cases)

            ;; DT-11: Incompatible schema-version 99 and orphan column-id
            (.then (fn [_]
                     (reset! logs [])
                     (fs/writeFileSync data-path incompat-ver-edn "utf8")
                     (storage/load-workspace store)))
            (.then (fn [res]
                     (is (false? (:ok res)))
                     (is (= :incompatible (:status res)))
                     (is (= :E_STORAGE_INCOMPATIBLE (:code res)))
                     (is (= data-path (:data-path res)))
                     (is (non-blank-str? (:message res)))
                     (is (= incompat-ver-edn (fs/readFileSync data-path "utf8")))
                     (is (empty? (bak-files-in tmp-dir)))
                     (let [parsed-logs (parse-json-logs @logs)]
                       (is (pos? (count parsed-logs)))
                       (is (= "E_STORAGE_INCOMPATIBLE" (:code (first parsed-logs)))))))

            (.then (fn [_]
                     (reset! logs [])
                     (fs/writeFileSync data-path incompat-orphan-edn "utf8")
                     (storage/load-workspace store)))
            (.then (fn [res]
                     (is (false? (:ok res)))
                     (is (= :incompatible (:status res)))
                     (is (= :E_STORAGE_INCOMPATIBLE (:code res)))
                     (is (non-blank-str? (:message res)))
                     (is (= incompat-orphan-edn (fs/readFileSync data-path "utf8")))
                     (is (empty? (bak-files-in tmp-dir)))))

            ;; Repair file directly on disk and reload -> :loaded
            (.then (fn [_]
                     (fs/writeFileSync data-path edn "utf8")
                     (storage/load-workspace store)))
            (.then (fn [res]
                     (is (true? (:ok res)))
                     (is (= :loaded (:status res)))
                     (let [decoded (codec/edn->db (:edn res))]
                       (is (some? (:ok decoded)))
                       (when-let [hydrated (:ok decoded)]
                         (is (= snapshot (db/db->snapshot hydrated)))))))

            ;; reset-workspace with :reason "corrupt" -> .corrupt.<ts>.bak + default seed
            (.then (fn [_]
                     (let [corrupt-payload "{:corrupt-data"]
                       (fs/writeFileSync data-path corrupt-payload "utf8")
                       (-> (storage/reset-workspace store {:reason "corrupt"})
                           (.then (fn [res]
                                    (is (true? (:ok res)))
                                    (is (= data-path (:data-path res)))
                                    (is (non-blank-str? (:backup-path res)))
                                    (is (str/includes? (:backup-path res) ".corrupt."))
                                    (is (str/ends-with? (:backup-path res) ".bak"))
                                    (is (true? (fs/existsSync (:backup-path res))))
                                    (is (= corrupt-payload (fs/readFileSync (:backup-path res) "utf8")))
                                    (let [decoded (codec/edn->db (:edn res))]
                                      (is (some? (:ok decoded)))
                                      (when-let [hydrated (:ok decoded)]
                                        (is (= ["Todo" "Doing" "Done"]
                                               (mapv :name (db/list-columns hydrated))))))
                                    (is (empty? (tmp-files-in tmp-dir)))
                                    (storage/load-workspace store)))
                           (.then (fn [after-load]
                                    (is (true? (:ok after-load)))
                                    (is (= :loaded (:status after-load)))
                                    (let [decoded (codec/edn->db (:edn after-load))]
                                      (is (some? (:ok decoded)))
                                      (when-let [hydrated (:ok decoded)]
                                        (is (= [] (db/list-tasks hydrated)))))))))))

            ;; reset-workspace with :reason "incompatible" -> .incompatible.<ts>.bak
            (.then (fn [_]
                     (fs/writeFileSync data-path incompat-ver-edn "utf8")
                     (storage/reset-workspace store {:reason "incompatible"})))
            (.then (fn [res]
                     (is (true? (:ok res)))
                     (is (str/includes? (:backup-path res) ".incompatible."))
                     (is (str/ends-with? (:backup-path res) ".bak"))
                     (is (= incompat-ver-edn (fs/readFileSync (:backup-path res) "utf8")))))

            ;; reset-workspace backup failure -> preserves original file & returns :E_STORAGE_IO
            (.then (fn [_]
                     (reset! logs [])
                     (let [untouched-corrupt "{:keep-me-safe"
                           failing-store (storage/create-store
                                          {:data-dir tmp-dir
                                           :fs-ops (make-fs-ops
                                                    {:on-rename (fn [_old _new _real]
                                                                  (js/Promise.reject (make-os-error "EACCES" "Backup rename denied")))})
                                           :log-fn #(swap! logs conj %)
                                           :now-fn (constantly 1700000000300)})]
                       (fs/writeFileSync data-path untouched-corrupt "utf8")
                       (-> (storage/reset-workspace failing-store {:reason "corrupt"})
                           (.then (fn [res]
                                    (is (false? (:ok res)))
                                    (is (= :E_STORAGE_IO (:code res)))
                                    (is (non-blank-str? (:message res)))
                                    (is (= data-path (:data-path res)))
                                    (is (= untouched-corrupt (fs/readFileSync data-path "utf8")))
                                    (is (empty? (tmp-files-in tmp-dir)))
                                    (let [parsed-logs (parse-json-logs @logs)]
                                      (is (pos? (count parsed-logs)))
                                      (is (= "E_STORAGE_IO" (:code (first parsed-logs))))
                                      (is (= "EACCES" (:osErrorCode (first parsed-logs)))))))))))

            (.catch (fn [^js err]
                      (is (nil? err) (str "Unexpected error in IT-03: " (.-message err)))))
            (.finally (fn []
                        (cleanup-tmp-dir! tmp-dir)
                        (done))))))))

;; ============================================================================
;; IT-04 + DT-09: Load/Save OS I/O errors, cleanup, lock release, retry & IPC
;; ============================================================================

(deftest it-04-dt-09-io-errors-retry-and-ipc-contract-test
  (t/async done
    (let [tmp-dir (make-tmp-dir)
          logs (atom [])
          {:keys [snapshot edn]} (build-rich-edn)
          data-path (path/join tmp-dir "eiskubrix-data.edn")
          inject-mode (atom :none)
          fs-ops (make-fs-ops
                  {:on-read (fn [_p real-read]
                              (if (= @inject-mode :read-eacces)
                                (js/Promise.reject (make-os-error "EACCES" "Read permission denied"))
                                (real-read)))
                   :on-write (fn [_p _content real-write]
                               (if (= @inject-mode :write-enospc)
                                 (-> (real-write)
                                     (.then (fn [_]
                                              (js/Promise.reject (make-os-error "ENOSPC" "No space left on device")))))
                                 (real-write)))
                   :on-rename (fn [_old-p _new-p real-rename]
                                (if (= @inject-mode :rename-eacces)
                                  (js/Promise.reject (make-os-error "EACCES" "Rename permission denied"))
                                  (real-rename)))})
          store (storage/create-store {:data-dir tmp-dir
                                       :fs-ops fs-ops
                                       :log-fn #(swap! logs conj %)
                                       :now-fn (constantly 1700000000400)})
          opened-folder (atom nil)
          open-fail? (atom false)
          {:keys [ipc-main invoke]} (make-fake-ipc-main)]
      (testing "IT-04 / DT-09: load EACCES -> :io-error; save EACCES/ENOSPC -> .tmp unlink + lock release + manual retry; IPC plain JS contracts"
        (-> (do
              ;; 1. Load OS I/O error (EACCES) must NOT mis-transition to :seeded
              (reset! inject-mode :read-eacces)
              (storage/load-workspace store))
            (.then (fn [res]
                     (is (false? (:ok res)))
                     (is (= :io-error (:status res)))
                     (is (= :E_STORAGE_IO (:code res)))
                     (is (= data-path (:data-path res)))
                     (is (non-blank-str? (:message res)))
                     (let [parsed-logs (parse-json-logs @logs)]
                       (is (pos? (count parsed-logs)))
                       (is (= "E_STORAGE_IO" (:code (last parsed-logs))))
                       (is (= "EACCES" (:osErrorCode (last parsed-logs)))))

                     ;; 2. Save OS I/O error (EACCES on rename after .tmp written) -> unlink .tmp & release lock
                     (reset! logs [])
                     (reset! inject-mode :rename-eacces)
                     (storage/save-workspace store {:revision 1 :edn edn})))
            (.then (fn [res]
                     (is (false? (:ok res)))
                     (is (= 1 (:revision res)))
                     (is (= :E_STORAGE_IO (:code res)))
                     (is (non-blank-str? (:message res)))
                     (is (= data-path (:data-path res)))
                     (is (empty? (tmp-files-in tmp-dir)) ".tmp file must be unlinked on rename failure")
                     (let [parsed-logs (parse-json-logs @logs)]
                       (is (pos? (count parsed-logs)))
                       (is (= "E_STORAGE_IO" (:code (last parsed-logs))))
                       (is (= 1 (:revision (last parsed-logs))))
                       (is (= "EACCES" (:osErrorCode (last parsed-logs)))))

                     ;; Manual retry after clearing fault must succeed (queue lock released)
                     (reset! inject-mode :none)
                     (storage/save-workspace store {:revision 2 :edn edn})))
            (.then (fn [res]
                     (is (true? (:ok res)))
                     (is (= 2 (:revision res)))
                     (is (empty? (tmp-files-in tmp-dir)))

                     ;; 3. Save OS I/O error (ENOSPC on write after .tmp created) -> unlink .tmp & release lock
                     (reset! logs [])
                     (reset! inject-mode :write-enospc)
                     (storage/save-workspace store {:revision 3 :edn edn})))
            (.then (fn [res]
                     (is (false? (:ok res)))
                     (is (= 3 (:revision res)))
                     (is (= :E_STORAGE_IO (:code res)))
                     (is (non-blank-str? (:message res)))
                     (is (empty? (tmp-files-in tmp-dir)) ".tmp file must be unlinked on write ENOSPC failure")
                     (let [parsed-logs (parse-json-logs @logs)]
                       (is (= "E_STORAGE_IO" (:code (last parsed-logs))))
                       (is (= 3 (:revision (last parsed-logs))))
                       (is (= "ENOSPC" (:osErrorCode (last parsed-logs)))))

                     ;; Manual retry rev 4 succeeds
                     (reset! inject-mode :none)
                     (storage/save-workspace store {:revision 4 :edn edn})))
            (.then (fn [res]
                     (is (true? (:ok res)))
                     (is (= 4 (:revision res)))

                     ;; 4. IPC handlers via register-handlers!
                     (ipc/register-handlers!
                      ipc-main
                      store
                      {:open-folder-fn (fn [p]
                                         (if @open-fail?
                                           (throw (js/Error. "Cannot open folder"))
                                           (reset! opened-folder p)))})
                     (invoke "workspace:load" #js {})))
            (.then (fn [^js js-res]
                     (is (true? (.-ok js-res)))
                     (is (= "loaded" (.-status js-res)))
                     (is (= data-path (.-dataPath js-res)))
                     (let [decoded (codec/edn->db (.-edn js-res))]
                       (is (some? (:ok decoded)))
                       (when-let [hydrated (:ok decoded)]
                         (is (= snapshot (db/db->snapshot hydrated)))))

                     ;; workspace:save invalid EDN (#js tag) -> E_VALIDATION_FAILED + validationErrors, disk untouched
                     (reset! logs [])
                     (invoke "workspace:save" #js {:revision 10 :edn "#js {:a 1}"})))
            (.then (fn [^js js-res]
                     (is (false? (.-ok js-res)))
                     (is (= 10 (.-revision js-res)))
                     (is (= "E_VALIDATION_FAILED" (.-code js-res)))
                     (is (non-blank-str? (.-message js-res)))
                     (is (js/Array.isArray (.-validationErrors js-res)))
                     (is (pos? (.-length (.-validationErrors js-res))))
                     (is (every? non-blank-str? (vec (.-validationErrors js-res))))
                     ;; Disk snapshot must remain valid rev 4 data
                     (is (= edn (fs/readFileSync data-path "utf8")))
                     ;; Structured JSON error log emitted to store's :log-fn
                     (let [parsed-logs (parse-json-logs @logs)]
                       (is (some #(= "E_VALIDATION_FAILED" (:code %)) parsed-logs)))

                     ;; workspace:save orphan column-id -> E_VALIDATION_FAILED + validationErrors
                     (let [orphan-edn (pr-str (assoc-in snapshot [:tasks 0 :column-id] "col-missing"))]
                       (invoke "workspace:save" #js {:revision 11 :edn orphan-edn}))))
            (.then (fn [^js js-res]
                     (is (false? (.-ok js-res)))
                     (is (= 11 (.-revision js-res)))
                     (is (= "E_VALIDATION_FAILED" (.-code js-res)))
                     (is (non-blank-str? (.-message js-res)))
                     (is (js/Array.isArray (.-validationErrors js-res)))
                     (is (pos? (.-length (.-validationErrors js-res))))
                     (is (every? non-blank-str? (vec (.-validationErrors js-res))))
                     (is (= edn (fs/readFileSync data-path "utf8")))

                     ;; workspace:save valid EDN -> { ok: true, revision: 12 }
                     (let [db-updated (get-in (domain/create-task (db/snapshot->db snapshot)
                                                                  {:title "Saved via IPC"}
                                                                  {:id "tsk-ipc" :now "2026-12-14T00:10:00.000Z"})
                                              [:ok :db])
                           new-edn (codec/db->edn db-updated)]
                       (invoke "workspace:save" #js {:revision 12 :edn new-edn}))))
            (.then (fn [^js js-res]
                     (is (true? (.-ok js-res)))
                     (is (= 12 (.-revision js-res)))

                     ;; workspace:reset via IPC -> { ok: true, edn, backupPath, dataPath }
                     (invoke "workspace:reset" #js {:reason "corrupt"})))
            (.then (fn [^js js-res]
                     (is (true? (.-ok js-res)))
                     (is (= data-path (.-dataPath js-res)))
                     (is (non-blank-str? (.-backupPath js-res)))
                     (is (true? (fs/existsSync (.-backupPath js-res))))
                     (let [decoded (codec/edn->db (.-edn js-res))]
                       (is (some? (:ok decoded)))
                       (when-let [hydrated (:ok decoded)]
                         (is (= ["Todo" "Doing" "Done"]
                                (mapv :name (db/list-columns hydrated))))))

                     ;; app:open-data-folder success
                     (reset! open-fail? false)
                     (invoke "app:open-data-folder" #js {})))
            (.then (fn [^js js-res]
                     (is (true? (.-ok js-res)))
                     (is (= data-path @opened-folder))

                     ;; app:open-data-folder failure
                     (reset! open-fail? true)
                     (invoke "app:open-data-folder" #js {})))
            (.then (fn [^js js-res]
                     (is (false? (.-ok js-res)))
                     (is (non-blank-str? (.-message js-res)))
                     (is (str/includes? (.-message js-res) "Cannot open folder"))))
            (.catch (fn [^js err]
                      (is (nil? err) (str "Unexpected error in IT-04: " (.-message err)))))
            (.finally (fn []
                        (cleanup-tmp-dir! tmp-dir)
                        (done))))))))

;; ============================================================================
;; cljs-result->js contract (including nil :status/:code safety)
;; ============================================================================

(deftest cljs-result-to-js-contract-test
  (testing "cljs-result->js converts keywords, camelCase keys, arrays, and safely handles nil :status/:code"
    (let [data-path "/tmp/eiskubrix-data.edn"
          bak-path "/tmp/eiskubrix-data.corrupt.bak"
          ^js js-load (ipc/cljs-result->js {:ok true
                                            :status :seeded
                                            :edn "{:schema-version 1}"
                                            :data-path data-path
                                            :backup-path bak-path})
          ^js js-err (ipc/cljs-result->js {:ok false
                                           :revision 5
                                           :code :E_VALIDATION_FAILED
                                           :message "Bad"
                                           :validation-errors ["invalid"]
                                           :data-path data-path})
          ^js js-nil (ipc/cljs-result->js {:ok false
                                           :status nil
                                           :code nil
                                           :message "Unknown"})
          ^js js-custom (ipc/cljs-result->js {:ok false
                                              :status "custom-status"
                                              :code 500
                                              :message "Custom"})
          ^js js-null-proto (ipc/cljs-result->js {:ok false
                                                  :status (.create js/Object nil)
                                                  :code (.create js/Object nil)
                                                  :message "NullProto"})]
      (is (= js/Object (.-constructor js-load)))
      (is (true? (.-ok js-load)))
      (is (= "seeded" (.-status js-load)))
      (is (= "{:schema-version 1}" (.-edn js-load)))
      (is (= data-path (.-dataPath js-load)))
      (is (= bak-path (.-backupPath js-load)))
      (is (false? (.-ok js-err)))
      (is (= "E_VALIDATION_FAILED" (.-code js-err)))
      (is (= "Bad" (.-message js-err)))
      (is (= 5 (.-revision js-err)))
      (is (js/Array.isArray (.-validationErrors js-err)))
      (is (= ["invalid"] (vec (.-validationErrors js-err))))
      (is (false? (.-ok js-nil)))
      (is (nil? (.-status js-nil)))
      (is (nil? (.-code js-nil)))
      (is (= "Unknown" (.-message js-nil)))
      (is (false? (.-ok js-custom)))
      (is (= "custom-status" (.-status js-custom)))
      (is (= "500" (.-code js-custom)))
      (is (= "Custom" (.-message js-custom)))
      (is (false? (.-ok js-null-proto)))
      (is (non-blank-str? (.-status js-null-proto)))
      (is (non-blank-str? (.-code js-null-proto)))
      (is (= "NullProto" (.-message js-null-proto))))))

;; ============================================================================
;; Default :log-fn (js/console.error) and :now-fn isolation test
;; ============================================================================

(deftest default-log-and-now-fn-test
  (t/async done
    (let [tmp-dir (make-tmp-dir)
          data-path (path/join tmp-dir "eiskubrix-data.edn")
          orig-console-error js/console.error
          captured (atom [])]
      (set! js/console.error (fn [& args]
                               (swap! captured conj (apply str args))))
      (let [store (storage/create-store {:data-dir tmp-dir})]
        (fs/writeFileSync data-path "{:broken" "utf8")
        (-> (storage/load-workspace store)
            (.then (fn [res]
                     (is (false? (:ok res)))
                     (is (= :corrupt (:status res)))
                     (is (pos? (count @captured)))
                     (let [parsed (first (parse-json-logs @captured))]
                       (is (= "E_STORAGE_CORRUPT" (:code parsed)))
                       (is (non-blank-str? (:ts parsed))))))
            (.catch (fn [^js err]
                      (is (nil? err) (str "Unexpected error in default-log-and-now-fn-test: " (.-message err)))))
            (.finally (fn []
                        (set! js/console.error orig-console-error)
                        (cleanup-tmp-dir! tmp-dir)
                        (done))))))))

;; ============================================================================
;; Adversarial regression: queue deadlock resilience, .tmp unlink, log/now safety,
;; and save-workspace revision validation boundaries
;; ============================================================================

(deftest storage-queue-resilience-and-cleanup-regression-test
  (t/async done
    (let [tmp-dir (make-tmp-dir)
          valid-edn (codec/db->edn (db/seed-db))
          data-path (storage/data-file-path tmp-dir)]
      (testing "Queue lock release, safe logging/unlink, nil rejections, and revision validation boundaries"
        (-> ;; 1. log-fn throws during save EACCES error -> no unhandled error, .tmp unlinked, retry succeeds
         (let [fail-rename? (atom true)
               store (storage/create-store
                      {:data-dir tmp-dir
                       :fs-ops (make-fs-ops
                                {:on-rename (fn [_old _new real-rename]
                                              (if @fail-rename?
                                                (js/Promise.reject (make-os-error "EACCES" "Rename denied"))
                                                (real-rename)))})
                       :log-fn (fn [_] (throw (js/Error. "log sink exploded")))
                       :now-fn (constantly 1700000001000)})]
           (-> (storage/save-workspace store {:revision 1 :edn valid-edn})
               (.then (fn [res]
                        (is (false? (:ok res)))
                        (is (= :E_STORAGE_IO (:code res)))
                        (is (empty? (tmp-files-in tmp-dir)))
                        (reset! fail-rename? false)
                        (storage/save-workspace store {:revision 2 :edn valid-edn})))
               (.then (fn [res]
                        (is (true? (:ok res)))
                        (is (= 2 (:revision res)))
                        ;; 2. log-fn throws during save validation error -> resolves safely with :E_VALIDATION_FAILED
                        (storage/save-workspace store {:revision 3 :edn "{:bad"})))
               (.then (fn [res]
                        (is (false? (:ok res)))
                        (is (= :E_VALIDATION_FAILED (:code res)))
                        (is (= 3 (:revision res)))))))

            ;; 3. now-fn returns js/NaN -> emit-log! does not crash and queue does not deadlock
         (.then (fn [_]
                  (let [logs (atom [])
                        fail-rename? (atom true)
                        store (storage/create-store
                               {:data-dir tmp-dir
                                :fs-ops (make-fs-ops
                                         {:on-rename (fn [_old _new real-rename]
                                                       (if @fail-rename?
                                                         (js/Promise.reject (make-os-error "EACCES" "Rename denied"))
                                                         (real-rename)))})
                                :log-fn #(swap! logs conj %)
                                :now-fn (constantly js/NaN)})]
                    (-> (storage/save-workspace store {:revision 1 :edn valid-edn})
                        (.then (fn [res]
                                 (is (false? (:ok res)))
                                 (is (= :E_STORAGE_IO (:code res)))
                                 (is (= 1 (count @logs)))
                                 (reset! fail-rename? false)
                                 (storage/save-workspace store {:revision 2 :edn valid-edn})))
                        (.then (fn [res]
                                 (is (true? (:ok res)))
                                 (is (= 2 (:revision res)))))))))

            ;; 4. :mkdir throws synchronously -> :E_STORAGE_IO returned & retry succeeds
         (.then (fn [_]
                  (let [mkdir-throw? (atom true)
                        store (storage/create-store
                               {:data-dir tmp-dir
                                :fs-ops (make-fs-ops
                                         {:on-mkdir (fn [_dir real-mkdir]
                                                      (if @mkdir-throw?
                                                        (throw (make-os-error "EACCES" "mkdir sync boom"))
                                                        (real-mkdir)))})
                                :log-fn (constantly nil)
                                :now-fn (constantly 1700000001100)})]
                    (-> (storage/save-workspace store {:revision 1 :edn valid-edn})
                        (.then (fn [res]
                                 (is (false? (:ok res)))
                                 (is (= :E_STORAGE_IO (:code res)))
                                 (is (non-blank-str? (:message res)))
                                 (reset! mkdir-throw? false)
                                 (storage/save-workspace store {:revision 2 :edn valid-edn})))
                        (.then (fn [res]
                                 (is (true? (:ok res)))
                                 (is (= 2 (:revision res)))))))))

            ;; 5. :write-file rejects with nil -> :E_STORAGE_IO returned & retry succeeds
         (.then (fn [_]
                  (let [reject-nil? (atom true)
                        store (storage/create-store
                               {:data-dir tmp-dir
                                :fs-ops (make-fs-ops
                                         {:on-write (fn [_p _content real-write]
                                                      (if @reject-nil?
                                                        (js/Promise.reject nil)
                                                        (real-write)))})
                                :log-fn (constantly nil)
                                :now-fn (constantly 1700000001200)})]
                    (-> (storage/save-workspace store {:revision 1 :edn valid-edn})
                        (.then (fn [res]
                                 (is (false? (:ok res)))
                                 (is (= :E_STORAGE_IO (:code res)))
                                 (is (non-blank-str? (:message res)))
                                 (reset! reject-nil? false)
                                 (storage/save-workspace store {:revision 2 :edn valid-edn})))
                        (.then (fn [res]
                                 (is (true? (:ok res)))
                                 (is (= 2 (:revision res)))))))))

            ;; 6. safe-unlink!: ENOENT ignored, EPERM emits storage-tmp-cleanup-error
         (.then (fn [_]
                  (let [logs (atom [])
                        unlink-code (atom "ENOENT")
                        store (storage/create-store
                               {:data-dir tmp-dir
                                :fs-ops (make-fs-ops
                                         {:on-rename (fn [_old _new _real]
                                                       (js/Promise.reject (make-os-error "EACCES" "rename fail")))
                                          :on-unlink (fn [_p real-unlink]
                                                       (-> (real-unlink)
                                                           (.then (fn [_]
                                                                    (js/Promise.reject (make-os-error @unlink-code "unlink fail"))))))})
                                :log-fn #(swap! logs conj %)
                                :now-fn (constantly 1700000001300)})]
                    (-> (storage/save-workspace store {:revision 1 :edn valid-edn})
                        (.then (fn [res]
                                 (is (false? (:ok res)))
                                 (is (= :E_STORAGE_IO (:code res)))
                                 (let [parsed (parse-json-logs @logs)]
                                   (is (not-any? #(= "storage-tmp-cleanup-error" (:event %)) parsed)))
                                 (reset! logs [])
                                 (reset! unlink-code "EPERM")
                                 (storage/save-workspace store {:revision 2 :edn valid-edn})))
                        (.then (fn [res]
                                 (is (false? (:ok res)))
                                 (is (= :E_STORAGE_IO (:code res)))
                                 (let [parsed (parse-json-logs @logs)]
                                   (is (some #(and (= "storage-tmp-cleanup-error" (:event %))
                                                   (= "EPERM" (:osErrorCode %)))
                                             parsed)))))))))

            ;; 7. load-workspace with :read-file rejecting with nil or non-Error string -> :io-error / :E_STORAGE_IO
         (.then (fn [_]
                  (let [store (storage/create-store
                               {:data-dir tmp-dir
                                :fs-ops (make-fs-ops
                                         {:on-read (fn [_p _real] (js/Promise.reject nil))})
                                :log-fn (constantly nil)
                                :now-fn (constantly 1700000001400)})]
                    (storage/load-workspace store))))
         (.then (fn [res]
                  (is (false? (:ok res)))
                  (is (= :io-error (:status res)))
                  (is (= :E_STORAGE_IO (:code res)))
                  (is (non-blank-str? (:message res)))
                  (let [store-str (storage/create-store
                                   {:data-dir tmp-dir
                                    :fs-ops (make-fs-ops
                                             {:on-read (fn [_p _real] (js/Promise.reject "disk offline"))})
                                    :log-fn (constantly nil)
                                    :now-fn (constantly 1700000001450)})]
                    (storage/load-workspace store-str))))
         (.then (fn [res]
                  (is (false? (:ok res)))
                  (is (= :io-error (:status res)))
                  (is (= :E_STORAGE_IO (:code res)))
                  (is (= "disk offline" (:message res)))
                  ;; ATK-18: Object.create(null) rejection must not crash
                  (let [store-np (storage/create-store
                                  {:data-dir tmp-dir
                                   :fs-ops (make-fs-ops
                                            {:on-read (fn [_p _real] (js/Promise.reject (.create js/Object nil)))})
                                   :log-fn (constantly nil)
                                   :now-fn (constantly 1700000001475)})]
                    (storage/load-workspace store-np))))
         (.then (fn [res]
                  (is (false? (:ok res)))
                  (is (= :io-error (:status res)))
                  (is (= :E_STORAGE_IO (:code res)))
                  (is (non-blank-str? (:message res)))))

            ;; 8. Non-integer, negative & unsafe integer revision boundaries (nil, -1, "1", 1.5, js/NaN, 1e20) -> :E_VALIDATION_FAILED; revision 0 -> ok
         (.then (fn [_]
                  (let [sentinel-edn (codec/db->edn (get-in (domain/create-task (db/seed-db) {:title "Sentinel"} {:id "tsk-sentinel"}) [:ok :db]))
                        store (storage/create-store {:data-dir tmp-dir :log-fn (constantly nil)})]
                    (fs/writeFileSync data-path sentinel-edn "utf8")
                    (-> (reduce
                         (fn [chain bad-rev]
                           (.then chain
                                  (fn [_]
                                    (-> (storage/save-workspace store {:revision bad-rev :edn valid-edn})
                                        (.then (fn [res]
                                                 (is (false? (:ok res)))
                                                 (is (= :E_VALIDATION_FAILED (:code res)))
                                                 (is (non-blank-str? (:message res)))
                                                 (is (= sentinel-edn (fs/readFileSync data-path "utf8")))))))))
                         (js/Promise.resolve nil)
                         [nil -1 "1" 1.5 js/NaN 1e20])
                        (.then (fn [_]
                                 (storage/save-workspace store {:revision 0 :edn valid-edn})))
                        (.then (fn [res]
                                 (is (true? (:ok res)))
                                 (is (= 0 (:revision res)))))))))

         (.catch (fn [^js err]
                   (is (nil? err) (str "Unexpected error in queue resilience test: " (.-message err)))))
         (.finally (fn []
                     (cleanup-tmp-dir! tmp-dir)
                     (done))))))))

;; ============================================================================
;; Adversarial regression: reset-workspace serialization, .bak collision/stat,
;; rollback, and :reason validation
;; ============================================================================

(deftest reset-workspace-serialization-stat-and-rollback-regression-test
  (t/async done
    (let [tmp-dir (make-tmp-dir)
          data-path (storage/data-file-path tmp-dir)
          seed-db-sample (db/seed-db)
          non-empty-edn (codec/db->edn (get-in (domain/create-task seed-db-sample {:title "Stale in-flight task"} {:id "tsk-stale"}) [:ok :db]))]
      (testing "reset-workspace serializes with save queue, handles .bak suffix & :stat EACCES, validates :reason, and rolls back on seed failure"
        ;; 1. reset-workspace shares serialized queue with in-flight save-workspace
        (let [gate (make-deferred)
              entered-save (make-deferred)
              write-idx (atom 0)
              store (storage/create-store
                     {:data-dir tmp-dir
                      :fs-ops (make-fs-ops
                               {:on-write (fn [_p _content real-write]
                                            (let [idx (swap! write-idx inc)]
                                              (if (= idx 1)
                                                (do
                                                  ((:resolve entered-save) true)
                                                  (-> (:promise gate)
                                                      (.then (fn [_] (real-write)))))
                                                (real-write))))})
                      :log-fn (constantly nil)
                      :now-fn (constantly 1700000002000)})]
          (-> (let [p-save (storage/save-workspace store {:revision 1 :edn non-empty-edn})]
                (-> (:promise entered-save)
                    (.then (fn [_]
                             (let [p-reset (storage/reset-workspace store {:reason "corrupt"})]
                               ((:resolve gate) true)
                               (js/Promise.all #js [p-save p-reset]))))
                    (.then (fn [results]
                             (let [[r-save r-reset] (vec results)]
                               (is (true? (:ok r-save)))
                               (is (true? (:ok r-reset)))
                               ;; Delayed save must NOT overwrite the subsequent reset
                               (let [on-disk (codec/edn->db (fs/readFileSync data-path "utf8"))]
                                 (is (some? (:ok on-disk)))
                                 (when-let [hydrated (:ok on-disk)]
                                   (is (= [] (db/list-tasks hydrated))))))))))

              ;; 2. Concurrent reset-workspace calls serialize without .bak collision + existing .bak gets -1.bak
              (.then (fn [_]
                       (let [sub-dir (make-tmp-dir)
                             sub-path (storage/data-file-path sub-dir)
                             sub-store (storage/create-store {:data-dir sub-dir
                                                              :log-fn (constantly nil)
                                                              :now-fn (constantly 1700000002100)})]
                         (fs/writeFileSync sub-path "{:first-corrupt" "utf8")
                         (-> (js/Promise.all #js [(storage/reset-workspace sub-store {:reason "corrupt"})
                                                  (storage/reset-workspace sub-store {:reason "corrupt"})])
                             (.then (fn [results]
                                      (let [[r1 r2] (vec results)
                                            b1 (:backup-path r1)
                                            b2 (:backup-path r2)]
                                        (is (true? (:ok r1)))
                                        (is (true? (:ok r2)))
                                        (is (non-blank-str? b1))
                                        (is (non-blank-str? b2))
                                        (is (not= b1 b2) "Concurrent resets with same timestamp must produce distinct .bak paths")
                                        (is (str/ends-with? b2 "-1.bak"))
                                        (is (= "{:first-corrupt" (fs/readFileSync b1 "utf8")))
                                        ;; 3rd reset at same timestamp with pre-existing .bak -> -2.bak, preserves b1 & b2
                                        (fs/writeFileSync sub-path "{:third-corrupt" "utf8")
                                        (-> (storage/reset-workspace sub-store {:reason "corrupt"})
                                            (.then (fn [r3]
                                                     (is (true? (:ok r3)))
                                                     (is (non-blank-str? (:backup-path r3)))
                                                     (is (str/ends-with? (str (:backup-path r3)) "-2.bak"))
                                                     (is (= "{:first-corrupt" (fs/readFileSync b1 "utf8")))
                                                     (is (= "{:third-corrupt" (fs/readFileSync (:backup-path r3) "utf8")))))))))
                             (.finally (fn [] (cleanup-tmp-dir! sub-dir)))))))

              ;; 3. Pre-existing .bak + :stat EACCES -> must abort with :E_STORAGE_IO without overwriting .bak or data-path
              (.then (fn [_]
                       (let [sub-dir (make-tmp-dir)
                             sub-path (storage/data-file-path sub-dir)
                             base-store (storage/create-store {:data-dir sub-dir
                                                               :log-fn (constantly nil)
                                                               :now-fn (constantly 1700000002200)})]
                         (fs/writeFileSync sub-path "{:initial-bak" "utf8")
                         (-> (storage/reset-workspace base-store {:reason "corrupt"})
                             (.then (fn [r1]
                                      (let [existing-bak (:backup-path r1)
                                            stat-fail-store (storage/create-store
                                                             {:data-dir sub-dir
                                                              :fs-ops (make-fs-ops
                                                                       {:on-stat (fn [_p _real]
                                                                                   (js/Promise.reject (make-os-error "EACCES" "stat denied")))})
                                                              :log-fn (constantly nil)
                                                              :now-fn (constantly 1700000002200)})]
                                        (fs/writeFileSync sub-path "{:must-stay-untouched" "utf8")
                                        (-> (storage/reset-workspace stat-fail-store {:reason "corrupt"})
                                            (.then (fn [r2]
                                                     (is (false? (:ok r2)))
                                                     (is (= :E_STORAGE_IO (:code r2)))
                                                     (is (= "{:initial-bak" (fs/readFileSync existing-bak "utf8")))
                                                     (is (= "{:must-stay-untouched" (fs/readFileSync sub-path "utf8")))))))))
                             (.finally (fn [] (cleanup-tmp-dir! sub-dir)))))))

              ;; 4. ENOENT 1-arity reset-workspace + keyword :incompatible reason + invalid :reason rejection
              (.then (fn [_]
                       (let [sub-dir (make-tmp-dir)
                             sub-path (storage/data-file-path sub-dir)
                             sub-store (storage/create-store {:data-dir sub-dir
                                                              :log-fn (constantly nil)
                                                              :now-fn (constantly 1700000002300)})]
                         (-> (storage/reset-workspace sub-store)
                             (.then (fn [res]
                                      (is (true? (:ok res)))
                                      (is (nil? (:backup-path res)))
                                      (is (true? (fs/existsSync sub-path)))
                                      ;; Invalid :reason rejected without modifying disk or creating .bak
                                      (fs/writeFileSync sub-path "{:keep-intact" "utf8")
                                      (storage/reset-workspace sub-store {:reason 12345})))
                             (.then (fn [res]
                                      (is (false? (:ok res)))
                                      (is (= :E_VALIDATION_FAILED (:code res)))
                                      (is (= "{:keep-intact" (fs/readFileSync sub-path "utf8")))
                                      (is (empty? (bak-files-in sub-dir)))
                                      (storage/reset-workspace sub-store {:reason "invalid"})))
                             (.then (fn [res]
                                      (is (false? (:ok res)))
                                      (is (= :E_VALIDATION_FAILED (:code res)))
                                      (is (= "{:keep-intact" (fs/readFileSync sub-path "utf8")))
                                      (is (empty? (bak-files-in sub-dir)))
                                      ;; Keyword :incompatible accepted
                                      (storage/reset-workspace sub-store {:reason :incompatible})))
                             (.then (fn [res]
                                      (is (true? (:ok res)))
                                      (is (non-blank-str? (:backup-path res)))
                                      (is (str/includes? (str (:backup-path res)) ".incompatible."))
                                      (is (= "{:keep-intact" (fs/readFileSync (:backup-path res) "utf8")))))
                             (.finally (fn [] (cleanup-tmp-dir! sub-dir)))))))

              ;; 5. Seed write failure after .bak rename -> rollback success & rollback failure
              (.then (fn [_]
                       (let [sub-dir (make-tmp-dir)
                             sub-path (storage/data-file-path sub-dir)
                             rollback-fail? (atom false)
                             rename-count (atom 0)
                             captured-bak (atom nil)
                             store-rb (storage/create-store
                                       {:data-dir sub-dir
                                        :fs-ops (make-fs-ops
                                                 {:on-write (fn [_p _c _real]
                                                              (js/Promise.reject (make-os-error "ENOSPC" "disk full")))
                                                  :on-rename (fn [old-p new-p real-rename]
                                                               (let [n (swap! rename-count inc)]
                                                                 (when (= n 1)
                                                                   (reset! captured-bak new-p))
                                                                 (if (and @rollback-fail? (= n 2))
                                                                   (js/Promise.reject (make-os-error "EACCES" "rollback denied"))
                                                                   (real-rename))))})
                                        :log-fn (constantly nil)
                                        :now-fn (constantly 1700000002400)})]
                         ;; Case 5a: Rollback succeeds -> original file restored, no .bak left
                         (fs/writeFileSync sub-path "{:original-data-a" "utf8")
                         (-> (storage/reset-workspace store-rb {:reason "corrupt"})
                             (.then (fn [res]
                                      (is (false? (:ok res)))
                                      (is (= :E_STORAGE_IO (:code res)))
                                      (is (nil? (:backup-path res)))
                                      (is (= "{:original-data-a" (fs/readFileSync sub-path "utf8")))
                                      (is (empty? (bak-files-in sub-dir)))
                                      ;; Case 5b: Rollback rename also fails -> :backup-path returned so user can recover
                                      (reset! rename-count 0)
                                      (reset! rollback-fail? true)
                                      (fs/writeFileSync sub-path "{:original-data-b" "utf8")
                                      (storage/reset-workspace store-rb {:reason "corrupt"})))
                             (.then (fn [res]
                                      (is (false? (:ok res)))
                                      (is (= :E_STORAGE_IO (:code res)))
                                      (is (non-blank-str? (:backup-path res)))
                                      (is (= @captured-bak (:backup-path res)))
                                      (is (= "{:original-data-b" (fs/readFileSync (:backup-path res) "utf8")))))
                             (.finally (fn [] (cleanup-tmp-dir! sub-dir)))))))

              ;; 6. ENOENT reset-workspace seed write failure (EACCES) -> :E_STORAGE_IO without :revision or :backup-path
              (.then (fn [_]
                       (let [sub-dir (make-tmp-dir)
                             store-enoent-fail (storage/create-store
                                                {:data-dir sub-dir
                                                 :fs-ops (make-fs-ops
                                                          {:on-write (fn [_p _c _real]
                                                                       (js/Promise.reject (make-os-error "EACCES" "seed write denied")))})
                                                 :log-fn (constantly nil)
                                                 :now-fn (constantly 1700000002500)})]
                         (-> (storage/reset-workspace store-enoent-fail {:reason "corrupt"})
                             (.then (fn [res]
                                      (is (false? (:ok res)))
                                      (is (= :E_STORAGE_IO (:code res)))
                                      (is (not (contains? res :revision)))
                                      (is (nil? (:backup-path res)))
                                      (is (non-blank-str? (:message res)))))
                             (.finally (fn [] (cleanup-tmp-dir! sub-dir)))))))

              (.catch (fn [^js err]
                        (is (nil? err) (str "Unexpected error in reset-workspace regression test: " (.-message err)))))
              (.finally (fn []
                          ((:resolve gate) true)
                          (cleanup-tmp-dir! tmp-dir)
                          (done)))))))))

;; ============================================================================
;; Adversarial regression: IPC boundary payloads, 2-arity register-handlers!,
;; and open-folder-fn nil rejection + log-fn throw
;; ============================================================================

(deftest ipc-boundary-adversarial-regression-test
  (t/async done
    (let [tmp-dir (make-tmp-dir)
          data-path (storage/data-file-path tmp-dir)
          valid-edn (codec/db->edn (db/seed-db))]
      (testing "IPC accepts Object.create(null), rejects non-plain payloads, handles 2-arity register-handlers! & nil open-folder rejection"
        ;; 1. 2-arity register-handlers! + app:open-data-folder -> E_IPC_FAILED
        (let [{ipc-2 :ipc-main invoke-2 :invoke} (make-fake-ipc-main)
              store-2 (storage/create-store {:data-dir tmp-dir
                                             :log-fn (constantly nil)
                                             :now-fn (constantly 1700000003000)})]
          (ipc/register-handlers! ipc-2 store-2)
          (-> (invoke-2 "app:open-data-folder" #js {})
              (.then (fn [^js js-res]
                       (is (false? (.-ok js-res)))
                       (is (= "E_IPC_FAILED" (.-code js-res)))
                       (is (non-blank-str? (.-message js-res)))

                       ;; 2. Full register-handlers! tests: Object.create(null) & non-plain rejections
                       (let [{:keys [ipc-main invoke]} (make-fake-ipc-main)
                             throw-log? (atom false)
                             store (storage/create-store {:data-dir tmp-dir
                                                          :log-fn (fn [_]
                                                                    (when @throw-log?
                                                                      (throw (js/Error. "log throw"))))
                                                          :now-fn (constantly 1700000003100)})]
                         (ipc/register-handlers! ipc-main
                                                 store
                                                 {:open-folder-fn (fn [_] (js/Promise.reject nil))})
                         (-> (invoke "workspace:save" (make-null-proto-obj [["revision" 1] ["edn" valid-edn]]))
                             (.then (fn [^js res]
                                      (is (true? (.-ok res)))
                                      (is (= 1 (.-revision res)))
                                      ;; Non-plain payloads rejected on workspace:save
                                      (js/Promise.all
                                       #js [(invoke "workspace:save" nil)
                                            (invoke "workspace:save" 123)
                                            (invoke "workspace:save" #js [])
                                            (invoke "workspace:save" (js/Date.))])))
                             (.then (fn [bad-saves]
                                      (doseq [^js res (vec bad-saves)]
                                        (is (false? (.-ok res)))
                                        (is (= "E_VALIDATION_FAILED" (.-code res)))
                                        (is (non-blank-str? (.-message res))))
                                      ;; Non-plain payloads rejected on workspace:reset without touching disk or .bak
                                      (fs/writeFileSync data-path "{:protected-from-bad-reset" "utf8")
                                      (js/Promise.all
                                       #js [(invoke "workspace:reset" nil)
                                            (invoke "workspace:reset" 123)
                                            (invoke "workspace:reset" #js [])
                                            (invoke "workspace:reset" (js/Date.))])))
                             (.then (fn [bad-resets]
                                      (doseq [^js res (vec bad-resets)]
                                        (is (false? (.-ok res)))
                                        (is (= "E_VALIDATION_FAILED" (.-code res)))
                                        (is (non-blank-str? (.-message res))))
                                      (is (= "{:protected-from-bad-reset" (fs/readFileSync data-path "utf8")))
                                      (is (empty? (bak-files-in tmp-dir)))
                                      ;; undefined on workspace:reset defaults to "corrupt"
                                      (invoke "workspace:reset" js/undefined)))
                             (.then (fn [^js res]
                                      (is (true? (.-ok res)))
                                      (is (non-blank-str? (.-backupPath res)))
                                      (is (str/includes? (str (.-backupPath res)) ".corrupt."))
                                      ;; Object.create(null) on workspace:reset works
                                      (fs/writeFileSync data-path "{:null-proto-reset" "utf8")
                                      (invoke "workspace:reset" (make-null-proto-obj [["reason" "incompatible"]]))))
                             (.then (fn [^js res]
                                      (is (true? (.-ok res)))
                                      (is (non-blank-str? (.-backupPath res)))
                                      (is (str/includes? (str (.-backupPath res)) ".incompatible."))
                                      ;; open-folder-fn rejects with nil AND log-fn throws -> E_IPC_FAILED
                                      (reset! throw-log? true)
                                      (invoke "app:open-data-folder" #js {})))
                             (.then (fn [^js res]
                                      (is (false? (.-ok res)))
                                      (is (= "E_IPC_FAILED" (.-code res)))
                                      (is (non-blank-str? (.-message res)))
                                      ;; ATK-18: open-folder-fn rejecting with Object.create(null)
                                      (let [{ipc-np :ipc-main invoke-np :invoke} (make-fake-ipc-main)]
                                        (ipc/register-handlers! ipc-np
                                                                store
                                                                {:open-folder-fn (fn [_] (js/Promise.reject (.create js/Object nil)))})
                                        (invoke-np "app:open-data-folder" #js {}))))
                             (.then (fn [^js res]
                                      (is (false? (.-ok res)))
                                      (is (= "E_IPC_FAILED" (.-code res)))
                                      (is (non-blank-str? (.-message res)))))))))
              (.catch (fn [^js err]
                        (is (nil? err) (str "Unexpected error in IPC adversarial test: " (.-message err)))))
              (.finally (fn []
                          (cleanup-tmp-dir! tmp-dir)
                          (done)))))))))

;; ============================================================================
;; Cycle 2 QA regression: mixed queue save->reset->save barrier & max-backup-attempts cap
;; ============================================================================

(deftest mixed-queue-barrier-and-backup-cap-regression-test
  (t/async done
    (let [tmp-dir (make-tmp-dir)
          data-path (storage/data-file-path tmp-dir)
          edn-rev1 (codec/db->edn (get-in (domain/create-task (db/seed-db) {:title "Rev1 task"} {:id "tsk-r1"}) [:ok :db]))
          edn-rev2 (codec/db->edn (get-in (domain/create-task (db/seed-db) {:title "Rev2 task"} {:id "tsk-r2"}) [:ok :db]))
          gate (make-deferred)
          entered-save-1 (make-deferred)
          write-idx (atom 0)
          store (storage/create-store
                 {:data-dir tmp-dir
                  :fs-ops (make-fs-ops
                           {:on-write (fn [_p _c real-write]
                                        (let [n (swap! write-idx inc)]
                                          (if (= n 1)
                                            (do
                                              ((:resolve entered-save-1) true)
                                              (-> (:promise gate)
                                                  (.then (fn [_] (real-write)))))
                                            (real-write))))})
                  :log-fn (constantly nil)
                  :now-fn (constantly 1700000004000)})]
      (testing "Mixed queue save(1) -> reset -> save(2) preserves barrier and max-backup-attempts caps probe retries"
        (-> (let [p-save-1 (storage/save-workspace store {:revision 1 :edn edn-rev1})]
              (-> (:promise entered-save-1)
                  (.then (fn [_]
                           (let [p-reset (storage/reset-workspace store {:reason "corrupt"})
                                 p-save-2 (storage/save-workspace store {:revision 2 :edn edn-rev2})]
                             ((:resolve gate) true)
                             (js/Promise.all #js [p-save-1 p-reset p-save-2]))))
                  (.then (fn [results]
                           (let [[r1 r-reset r2] (vec results)]
                             (is (true? (:ok r1)))
                             (is (= 1 (:revision r1)))
                             (is (true? (:ok r-reset)))
                             (is (true? (:ok r2)))
                             (is (= 2 (:revision r2)))
                             ;; reset must have backed up rev 1 (not skipped or overwritten by rev 2)
                             (is (non-blank-str? (:backup-path r-reset)))
                             (is (true? (fs/existsSync (:backup-path r-reset))))
                             (let [bak-decoded (codec/edn->db (fs/readFileSync (:backup-path r-reset) "utf8"))]
                               (is (some? (:ok bak-decoded)))
                               (when-let [bak-db (:ok bak-decoded)]
                                 (is (= ["Rev1 task"] (mapv :title (db/list-tasks bak-db))))))
                             ;; Final disk state must be rev 2's task (not reset seed, not rev 1)
                             (let [disk-decoded (codec/edn->db (fs/readFileSync data-path "utf8"))]
                               (is (some? (:ok disk-decoded)))
                               (when-let [disk-db (:ok disk-decoded)]
                                 (is (= ["Rev2 task"] (mapv :title (db/list-tasks disk-db)))))))))))
            (.then (fn [_]
                     (let [sub-dir (make-tmp-dir)
                           sub-path (storage/data-file-path sub-dir)
                           stat-calls (atom 0)
                           capped-store (storage/create-store
                                         {:data-dir sub-dir
                                          :max-backup-attempts 3
                                          :fs-ops (make-fs-ops
                                                   {:on-stat (fn [_p _real]
                                                               (swap! stat-calls inc)
                                                               (js/Promise.resolve #js {}))})
                                          :log-fn (constantly nil)
                                          :now-fn (constantly 1700000004100)})]
                       (fs/writeFileSync sub-path "{:keep-on-cap" "utf8")
                       (-> (storage/reset-workspace capped-store {:reason "corrupt"})
                           (.then (fn [res]
                                    (is (false? (:ok res)))
                                    (is (= :E_STORAGE_IO (:code res)))
                                    (is (non-blank-str? (:message res)))
                                    (is (= 3 @stat-calls))
                                    (is (= "{:keep-on-cap" (fs/readFileSync sub-path "utf8")))))
                           (.finally (fn [] (cleanup-tmp-dir! sub-dir)))))))
            (.catch (fn [^js err]
                      (is (nil? err) (str "Unexpected error in mixed queue/backup cap test: " (.-message err)))))
            (.finally (fn []
                        ((:resolve gate) true)
                        (cleanup-tmp-dir! tmp-dir)
                        (done))))))))
