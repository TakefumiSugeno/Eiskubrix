(ns eiskubrix.renderer.actions
  "Pure action reducer and async IPC effect handlers for the Eiskubrix renderer."
  (:require [clojure.string :as str]
            [eiskubrix.renderer.state :as state]
            [eiskubrix.shared.codec :as codec]
            [eiskubrix.shared.db :as db]
            [eiskubrix.shared.domain :as domain]))

(defn- no-effect [state]
  {:state state :effect nil})

(defn- with-save [state]
  {:state state :effect {:type :save}})

(defn- commit-tx [state err-path res on-ok]
  (if-let [err (:error res)]
    (no-effect (assoc-in state err-path err))
    (with-save (on-ok (assoc state :db (get-in res [:ok :db])) res))))

(defn- with-modal [modal-type f]
  (fn [state opts a1 a2 a3]
    (if (= modal-type (get-in state [:modal :type]))
      (f state opts a1 a2 a3)
      (no-effect state))))

(defn- resolve-opts [opts]
  (cond-> {}
    (contains? opts :id) (assoc :id (:id opts))
    (and (not (contains? opts :id)) (fn? (:id-fn opts))) (assoc :id ((:id-fn opts)))
    (contains? opts :now) (assoc :now (:now opts))
    (and (not (contains? opts :now)) (fn? (:now-fn opts))) (assoc :now ((:now-fn opts)))))

(defn- parse-coord [v]
  (if (string? v)
    (let [s (str/trim v)]
      (when-not (str/blank? s) (js/Number s)))
    v))

(defn- build-task-input [fields]
  (let [due (str/trim (str (:due-date fields)))]
    {:title (:title fields)
     :description (:description fields)
     :due-date (when-not (str/blank? due) due)
     :column-id (:column-id fields)
     :label-ids (vec (:label-ids fields))
     :urgency (parse-coord (:urgency fields))
     :importance (parse-coord (:importance fields))
     :custom-metric (parse-coord (:custom-metric fields))}))

(defn- parse-enum [allowed default-val v]
  (let [k (cond (keyword? v) v (string? v) (keyword v) :else nil)]
    (if (contains? allowed k) k default-val)))

(defn- index-of-id [items target-id]
  (first (keep-indexed #(when (= target-id (:id %2)) %1) items)))

(defn- kanban-move-spec [state task-id dir]
  (let [cols (state/kanban-columns state)
        task (db/get-task (:db state) task-id)
        col-idx (when task (index-of-id cols (:column-id task)))]
    (when (some? col-idx)
      (let [cur-col (nth cols col-idx)
            tasks (:tasks cur-col)
            pos-idx (index-of-id tasks task-id)]
        (cond
          (and (= dir :left) (> col-idx 0))
          (let [dst (nth cols (dec col-idx))] [(:id dst) (count (:tasks dst))])

          (and (= dir :right) (< col-idx (dec (count cols))))
          (let [dst (nth cols (inc col-idx))] [(:id dst) (count (:tasks dst))])

          (and (= dir :up) (some? pos-idx) (> pos-idx 0))
          [(:id cur-col) (dec pos-idx)]

          (and (= dir :down) (some? pos-idx) (< pos-idx (dec (count tasks))))
          [(:id cur-col) (inc pos-idx)]

          :else nil)))))

(defn- move-kanban-task [state task-id target-col-id target-index opts]
  (let [cols (state/kanban-columns state)
        visible-ids (into #{} (mapcat #(map :id (:tasks %))) cols)
        dst-col (first (filter #(= target-col-id (:id %)) cols))
        idx (if (integer? target-index) target-index (count (:tasks dst-col)))
        move-opts (assoc (resolve-opts opts) :visible-task-ids visible-ids)
        res (domain/move-task (:db state) task-id target-col-id idx move-opts)]
    (if (:ok res)
      (with-save (assoc state :db (get-in res [:ok :db]) :drag state/default-drag))
      (no-effect (assoc state :drag state/default-drag)))))

(defn- act-set-view [state opts a1 _ _]
  (let [s1 (assoc state :view a1)
        form (:label-form s1)]
    (if (and (= :labels a1)
             (= :create (:mode form))
             (str/blank? (str (:name form))))
      (no-effect (assoc-in s1 [:label-form :color]
                           (state/suggest-label-color (:db s1) (:color form) opts)))
      (no-effect s1))))

(defn- act-open-create-task [state _ a1 _ _]
  (no-effect (assoc state :modal
                    {:type :task :mode :create :task-id nil
                     :fields {:title "" :description "" :due-date ""
                              :column-id (or a1 (state/default-column-id (:db state)))
                              :label-ids [] :urgency 50 :importance 50 :custom-metric 50}
                     :error nil})))

(defn- act-open-edit-task [state _ a1 _ _]
  (if-let [task (db/get-task (:db state) a1)]
    (no-effect (assoc state :modal
                      {:type :task :mode :edit :task-id a1
                       :fields {:title (:title task)
                                :description (:description task)
                                :due-date (or (:due-date task) "")
                                :column-id (:column-id task)
                                :label-ids (vec (:label-ids task))
                                :urgency (:urgency task)
                                :importance (:importance task)
                                :custom-metric (:custom-metric task)}
                       :error nil}))
    (no-effect state)))

(defn- act-set-task-field [state _ a1 a2 _]
  (no-effect (-> state
                 (assoc-in [:modal :fields a1] a2)
                 (assoc-in [:modal :error] nil))))

(defn- act-toggle-task-label [state _ a1 _ _]
  (no-effect (update-in state [:modal :fields :label-ids]
                        (fn [ids]
                          (let [cur (vec ids)]
                            (if (some #{a1} cur)
                              (vec (remove #(= % a1) cur))
                              (conj cur a1)))))))

(defn- act-submit-task [state opts _ _ _]
  (let [modal (:modal state)
        input (build-task-input (:fields modal))
        tx-opts (resolve-opts opts)
        res (if (= :edit (:mode modal))
              (domain/update-task (:db state) (:task-id modal) input tx-opts)
              (domain/create-task (:db state) input tx-opts))]
    (commit-tx state [:modal :error] res
               (fn [s ok-res]
                 (let [task (get-in ok-res [:ok :task])
                       vis-filters (if (= :kanban (:view state))
                                     (assoc (select-keys (:filters state) [:keyword :label-ids])
                                            :show-done? true :column-id nil)
                                     (:filters state))
                       hidden? (and (= :create (:mode modal))
                                    (not (state/task-visible-under-filters? (:db s) vis-filters (:id task))))]
                   (assoc s :modal nil
                          :notice (when hidden? {:type :hidden-created :task-id (:id task) :title (:title task)})))))))

(defn- act-open-delete-task [state _ a1 _ _]
  (no-effect (assoc state :modal {:type :delete-task :task-id a1 :error nil})))

(defn- act-confirm-delete-task [state _ _ _ _]
  (commit-tx state [:modal :error]
             (domain/delete-task (:db state) (get-in state [:modal :task-id]))
             (fn [s _] (assoc s :modal nil))))

(defn- act-open-create-column [state _ _ _ _]
  (no-effect (assoc state :modal
                    {:type :column :mode :create :col-id nil
                     :fields {:name "" :is-done false} :error nil})))

(defn- act-open-edit-column [state _ a1 _ _]
  (if-let [col (db/get-column (:db state) a1)]
    (no-effect (assoc state :modal
                      {:type :column :mode :edit :col-id a1
                       :fields {:name (:name col) :is-done (:is-done col)} :error nil}))
    (no-effect state)))

(defn- act-set-col-field [state _ a1 a2 _]
  (no-effect (-> state
                 (assoc-in [:modal :fields a1] a2)
                 (assoc-in [:modal :error] nil))))

(defn- act-submit-column [state opts _ _ _]
  (let [modal (:modal state)
        fields (:fields modal)
        res (if (= :edit (:mode modal))
              (domain/update-column (:db state) (:col-id modal) fields)
              (domain/create-column (:db state) fields (resolve-opts opts)))]
    (commit-tx state [:modal :error] res (fn [s _] (assoc s :modal nil)))))

(defn- act-open-delete-column [state _ a1 _ _]
  (let [default-target (:id (first (remove #(= a1 (:id %)) (db/list-columns (:db state)))))]
    (no-effect (assoc state :modal
                      {:type :delete-column :col-id a1 :target-col-id default-target :error nil}))))

(defn- act-set-delete-col-target [state _ a1 _ _]
  (no-effect (-> state
                 (assoc-in [:modal :target-col-id] (when-not (str/blank? (str a1)) a1))
                 (assoc-in [:modal :error] nil))))

(defn- act-confirm-delete-column [state _ _ _ _]
  (let [{:keys [col-id target-col-id]} (:modal state)]
    (commit-tx state [:modal :error]
               (domain/delete-column (:db state) col-id target-col-id)
               (fn [s _]
                 (cond-> (assoc s :modal nil)
                   (= col-id (get-in s [:filters :column-id]))
                   (assoc-in [:filters :column-id] nil))))))

(defn- act-open-delete-label [state _ a1 _ _]
  (no-effect (assoc state :modal {:type :delete-label :label-id a1 :error nil})))

(defn- act-confirm-delete-label [state opts _ _ _]
  (let [label-id (get-in state [:modal :label-id])]
    (commit-tx state [:modal :error]
               (domain/delete-label (:db state) label-id)
               (fn [s _]
                 (let [s1 (-> s (assoc :modal nil) (update-in [:filters :label-ids] disj label-id))]
                   (if (= label-id (get-in s1 [:label-form :label-id]))
                     (assoc s1 :label-form (state/new-label-form (:db s1) (get-in s1 [:label-form :color]) opts))
                     s1))))))

(defn- act-close-modal [state _ _ _ _]
  (no-effect (assoc state :modal nil)))

(defn- act-filter-keyword [state _ a1 _ _]
  (no-effect (assoc-in state [:filters :keyword] (str a1))))

(defn- act-filter-column [state _ a1 _ _]
  (no-effect (assoc-in state [:filters :column-id] (when-not (str/blank? (str a1)) a1))))

(defn- act-filter-toggle-label [state _ a1 _ _]
  (no-effect (update-in state [:filters :label-ids]
                        (fn [s] (let [cur (set s)] (if (contains? cur a1) (disj cur a1) (conj cur a1)))))))

(defn- act-filter-show-done [state _ a1 _ _]
  (no-effect (assoc-in state [:filters :show-done?] (boolean a1))))

(defn- act-filter-sort-by [state _ a1 _ _]
  (no-effect (assoc-in state [:filters :sort-by] (parse-enum state/valid-sort-by :created-at a1))))

(defn- act-filter-sort-dir [state _ a1 _ _]
  (no-effect (assoc-in state [:filters :sort-dir] (parse-enum state/valid-sort-dir :asc a1))))

(defn- act-filter-reset [state _ _ _ _]
  (no-effect (assoc state :filters state/default-filters)))

(defn- act-notice-dismiss [state _ _ _ _]
  (no-effect (assoc state :notice nil)))

(defn- act-notice-clear-filters [state _ _ _ _]
  (no-effect (assoc state :filters state/default-filters :notice nil)))

(defn- act-toggle-complete [state opts a1 _ _]
  (let [res (domain/toggle-task-done (:db state) a1 (resolve-opts opts))]
    (if (:ok res)
      (with-save (assoc state :db (get-in res [:ok :db])))
      (no-effect state))))

(defn- act-drag-start [state _ a1 _ _]
  (no-effect (assoc state :drag {:task-id a1 :over-column-id nil})))

(defn- act-drag-over [state _ a1 _ _]
  (no-effect (assoc-in state [:drag :over-column-id] a1)))

(defn- act-drag-end [state _ _ _ _]
  (no-effect (assoc state :drag state/default-drag)))

(defn- act-drop [state opts a1 a2 a3]
  (let [task-id (or (get-in state [:drag :task-id]) a3)]
    (if task-id
      (move-kanban-task state task-id a1 a2 opts)
      (no-effect (assoc state :drag state/default-drag)))))

(defn- act-move-dir [state opts a1 a2 _]
  (if-let [[target-col-id target-idx] (kanban-move-spec state a1 a2)]
    (move-kanban-task state a1 target-col-id target-idx opts)
    (no-effect state)))

(defn- act-reorder-column [state _ a1 a2 _]
  (let [cols (db/list-columns (:db state))
        idx (index-of-id cols a1)
        delta (get {:left -1 :right 1} a2)
        target-idx (when (and delta (some? idx)) (+ idx delta))]
    (if (and (some? target-idx) (<= 0 target-idx (dec (count cols))))
      (let [res (domain/reorder-columns (:db state) a1 target-idx)]
        (if (:ok res)
          (with-save (assoc state :db (get-in res [:ok :db])))
          (no-effect state)))
      (no-effect state))))

(defn- act-label-set-field [state _ a1 a2 _]
  (no-effect (-> state
                 (assoc-in [:label-form a1] a2)
                 (assoc-in [:label-form :error] nil))))

(defn- act-label-edit [state _ a1 _ _]
  (if-let [lbl (db/get-label (:db state) a1)]
    (no-effect (assoc state :label-form
                      {:mode :edit :label-id a1 :name (:name lbl) :color (:color lbl) :error nil}))
    (no-effect state)))

(defn- act-label-cancel [state opts _ _ _]
  (no-effect (assoc state :label-form
                    (state/new-label-form (:db state) (get-in state [:label-form :color]) opts))))

(defn- act-label-submit [state opts _ _ _]
  (let [form (:label-form state)
        input {:name (:name form) :color (:color form)}
        res (if (= :edit (:mode form))
              (domain/update-label (:db state) (:label-id form) input)
              (domain/create-label (:db state) input (resolve-opts opts)))]
    (commit-tx state [:label-form :error] res
               (fn [s _] (assoc s :label-form (state/new-label-form (:db s) (:color form) opts))))))

(def ^:private action-handlers
  {:nav/set-view                    act-set-view
   :modal/open-create-task          act-open-create-task
   :modal/open-edit-task            act-open-edit-task
   :modal/set-task-field            (with-modal :task act-set-task-field)
   :modal/toggle-task-label         (with-modal :task act-toggle-task-label)
   :modal/submit-task               (with-modal :task act-submit-task)
   :modal/open-delete-task          act-open-delete-task
   :modal/confirm-delete-task       (with-modal :delete-task act-confirm-delete-task)
   :modal/open-create-column        act-open-create-column
   :modal/open-edit-column          act-open-edit-column
   :modal/set-col-field             (with-modal :column act-set-col-field)
   :modal/submit-column             (with-modal :column act-submit-column)
   :modal/open-delete-column        act-open-delete-column
   :modal/set-delete-col-target     (with-modal :delete-column act-set-delete-col-target)
   :modal/confirm-delete-column     (with-modal :delete-column act-confirm-delete-column)
   :modal/open-delete-label         act-open-delete-label
   :modal/confirm-delete-label      (with-modal :delete-label act-confirm-delete-label)
   :modal/close                     act-close-modal
   :filter/set-keyword              act-filter-keyword
   :filter/set-column               act-filter-column
   :filter/toggle-label             act-filter-toggle-label
   :filter/set-show-done            act-filter-show-done
   :filter/set-sort-by              act-filter-sort-by
   :filter/set-sort-dir             act-filter-sort-dir
   :filter/reset                    act-filter-reset
   :notice/dismiss                  act-notice-dismiss
   :notice/clear-filters-and-dismiss act-notice-clear-filters
   :task/toggle-complete            act-toggle-complete
   :kanban/drag-start               act-drag-start
   :kanban/drag-over                act-drag-over
   :kanban/drag-end                 act-drag-end
   :kanban/drop                     act-drop
   :kanban/move-dir                 act-move-dir
   :column/reorder                  act-reorder-column
   :label-form/set-field            act-label-set-field
   :label-form/edit                 act-label-edit
   :label-form/cancel               act-label-cancel
   :label-form/submit               act-label-submit})

(defn apply-action
  "Applies a pure action vector to state, returning {:state next-state :effect effect-or-nil}."
  ([state action] (apply-action state action {}))
  ([state action opts]
   (let [[op a1 a2 a3] action]
     (if-let [handler (get action-handlers op)]
       (handler state opts a1 a2 a3)
       (no-effect state)))))

(defn- js-prop [obj k]
  (when (some? obj) (aget ^js obj k)))

(defn- err-msg [err fallback]
  (let [m (if (string? err) err (js-prop err "message"))]
    (if (and (string? m) (not (str/blank? m))) m fallback)))

(defn- call-ipc [env method-name & args]
  (-> (js/Promise.resolve)
      (.then (fn [_]
               (let [api (:api env)
                     f (js-prop api method-name)]
                 (if (fn? f)
                   (.apply f api (to-array args))
                   (js/Promise.reject (js/Error. (str "IPC method unavailable: " method-name)))))))))

(defn- apply-ready-db [state db-val data-path]
  (let [next-epoch (inc (get-in state [:save-state :epoch] 0))]
    (assoc state
           :phase :ready
           :recovery nil
           :db db-val
           :data-path data-path
           :modal nil
           :notice nil
           :filters state/default-filters
           :label-form (state/new-label-form db-val (get-in state [:label-form :color]) {})
           :drag state/default-drag
           :save-state {:status :idle
                        :epoch next-epoch
                        :revision 0
                        :last-saved-revision 0
                        :error nil})))

(defn- apply-recovery [state status code message data-path]
  (assoc state
         :phase :recovery
         :recovery {:status status
                    :code code
                    :message message
                    :data-path (or data-path (:data-path state))}))

(defn- hydrate-or-recover [state ^js res]
  (let [db-res (codec/edn->db (.-edn res))
        dp (.-dataPath res)]
    (if-let [db-val (:ok db-res)]
      (apply-ready-db state db-val dp)
      (let [{:keys [code message]} (:error db-res)
            status (if (= :E_STORAGE_INCOMPATIBLE code) :incompatible :corrupt)]
        (apply-recovery state status (name code) message dp)))))

(defn load-workspace!
  "Loads workspace EDN via IPC and updates app-atom."
  [app-atom env]
  (-> (call-ipc env "loadWorkspace")
      (.then (fn [^js res]
               (if (true? (js-prop res "ok"))
                 (swap! app-atom hydrate-or-recover res)
                 (swap! app-atom apply-recovery
                        (keyword (or (js-prop res "status") "io-error"))
                        (or (js-prop res "code") "E_STORAGE_IO")
                        (err-msg res "Failed to load workspace")
                        (js-prop res "dataPath")))))
      (.catch (fn [err]
                (swap! app-atom apply-recovery
                       :io-error "E_IPC_FAILED" (err-msg err "Failed to load workspace") nil)))))

(defn- apply-save-result [st resp-epoch resp-rev ok? code message data-path]
  (let [cur-epoch (get-in st [:save-state :epoch] 0)
        last-saved (get-in st [:save-state :last-saved-revision] 0)
        cur-rev (get-in st [:save-state :revision] 0)]
    (cond
      (or (not= resp-epoch cur-epoch) (< resp-rev last-saved))
      st

      ok?
      (let [new-last (max last-saved resp-rev)]
        (-> st
            (assoc-in [:save-state :last-saved-revision] new-last)
            (assoc-in [:save-state :status] (if (>= new-last cur-rev) :saved :saving))
            (assoc-in [:save-state :error] nil)))

      (>= resp-rev cur-rev)
      (-> st
          (assoc-in [:save-state :status] :error)
          (assoc-in [:save-state :error] {:code (or code "E_STORAGE_IO")
                                          :message (or message "Save failed")
                                          :data-path (or data-path (:data-path st))}))

      :else st)))

(defn persist-current-db!
  "Persists the current DB snapshot via IPC with epoch and revision tracking."
  [app-atom env]
  (let [next-state (swap! app-atom
                          (fn [st]
                            (let [next-rev (inc (get-in st [:save-state :revision] 0))]
                              (-> st
                                  (assoc-in [:save-state :revision] next-rev)
                                  (assoc-in [:save-state :status] :saving)))))
        epoch (get-in next-state [:save-state :epoch] 0)
        rev (get-in next-state [:save-state :revision])
        edn-str (codec/db->edn (:db next-state))]
    (-> (call-ipc env "saveWorkspace" #js {:revision rev :edn edn-str})
        (.then (fn [^js res]
                 (swap! app-atom apply-save-result
                        epoch
                        (or (js-prop res "revision") rev)
                        (true? (js-prop res "ok"))
                        (js-prop res "code")
                        (js-prop res "message")
                        (js-prop res "dataPath"))))
        (.catch (fn [err]
                  (swap! app-atom apply-save-result
                         epoch rev false "E_IPC_FAILED" (err-msg err "Save failed") nil))))))

(defn retry-save!
  "Retries saving the current DB snapshot via IPC."
  [app-atom env]
  (persist-current-db! app-atom env))

(defn reset-workspace!
  "Resets a corrupt or incompatible workspace via IPC after backing up."
  [app-atom env reason]
  (-> (call-ipc env "resetWorkspace" #js {:reason (or reason "corrupt")})
      (.then (fn [^js res]
               (if (true? (js-prop res "ok"))
                 (swap! app-atom hydrate-or-recover res)
                 (swap! app-atom assoc-in [:recovery :message] (err-msg res "Reset failed")))))
      (.catch (fn [err]
                (swap! app-atom assoc-in [:recovery :message] (err-msg err "Reset failed"))))))

(defn- apply-folder-error [st msg]
  (if (= :recovery (:phase st))
    (assoc-in st [:recovery :message] msg)
    (assoc-in st [:save-state :error] {:code "E_IPC_FAILED" :message msg})))

(defn open-data-folder!
  "Opens the data directory in the OS file manager via IPC."
  [app-atom env]
  (-> (call-ipc env "openDataFolder")
      (.then (fn [^js res]
               (when-not (true? (js-prop res "ok"))
                 (swap! app-atom apply-folder-error (err-msg res "Failed to open data folder")))))
      (.catch (fn [err]
                (swap! app-atom apply-folder-error (err-msg err "Failed to open data folder"))))))

(def ^:private async-handlers
  {:workspace/reload      (fn [app-atom env _] (load-workspace! app-atom env))
   :workspace/reset       (fn [app-atom env action] (reset-workspace! app-atom env (second action)))
   :workspace/open-folder (fn [app-atom env _] (open-data-folder! app-atom env))
   :app/open-data-folder  (fn [app-atom env _] (open-data-folder! app-atom env))
   :workspace/retry-save  (fn [app-atom env _] (retry-save! app-atom env))})

(defn dispatch!
  "Applies action to app-atom and executes any resulting side effect."
  [app-atom env action]
  (if-let [async-fn (get async-handlers (first action))]
    (async-fn app-atom env action)
    (let [eff-atom (atom nil)]
      (swap! app-atom
             (fn [st]
               (let [{:keys [state effect]} (apply-action st action env)]
                 (reset! eff-atom effect)
                 state)))
      (if (= :save (:type @eff-atom))
        (persist-current-db! app-atom env)
        (js/Promise.resolve nil)))))
