(ns eiskubrix.main.ipc
  "Electron IPC handlers and plain JS Result serialization."
  (:require [eiskubrix.main.storage :as storage]))

(def ^:private result-key-map
  [[:status "status" storage/safe-name]
   [:edn "edn" identity]
   [:data-path "dataPath" identity]
   [:backup-path "backupPath" identity]
   [:revision "revision" identity]
   [:code "code" storage/safe-name]
   [:message "message" identity]
   [:validation-errors "validationErrors" clj->js]])

(defn cljs-result->js
  "Converts a CLJS Result map to a plain JS object with camelCase keys."
  [res]
  (let [obj #js {:ok (boolean (:ok res))}]
    (run! (fn [[k js-key xf]]
            (when (contains? res k)
              (aset obj js-key (xf (get res k)))))
          result-key-map)
    obj))

(defn- parse-payload [^js payload]
  (cond
    (undefined? payload)
    {:ok {}}

    (and (some? payload)
         (= "object" (goog/typeOf payload))
         (let [proto (.getPrototypeOf js/Object payload)]
           (or (nil? proto) (= proto (.-prototype js/Object)))))
    {:ok {:revision (.-revision payload)
          :edn (.-edn payload)
          :reason (.-reason payload)}}

    :else
    {:error {:code :E_VALIDATION_FAILED
             :message "Invalid IPC payload: expected plain object"
             :field :payload}}))

(defn- handle-payload-with [store payload f]
  (let [parsed (parse-payload payload)]
    (if-let [err-map (:error parsed)]
      (let [errs [(str (storage/safe-name (:field err-map)) ": " (:message err-map))]]
        (storage/emit-log! store {:event "ipc-validation-error"
                                  :code :E_VALIDATION_FAILED
                                  :validation-errors errs})
        {:ok false
         :code :E_VALIDATION_FAILED
         :message (:message err-map)
         :validation-errors errs
         :data-path (:data-path store)})
      (f (:ok parsed)))))

(defn- safe-handle [store handler-fn]
  (fn [_event payload]
    (-> (js/Promise.resolve)
        (.then (fn [_] (handler-fn payload)))
        (.then cljs-result->js)
        (.catch (fn [err]
                  (storage/emit-log! store {:event "ipc-handler-error"
                                            :code :E_IPC_FAILED
                                            :os-error err})
                  (cljs-result->js {:ok false
                                    :code :E_IPC_FAILED
                                    :message (storage/safe-error-message err)
                                    :data-path (:data-path store)}))))))

(defn register-handlers!
  "Registers workspace and app IPC handlers on ipc-main."
  ([ipc-main store] (register-handlers! ipc-main store {}))
  ([^js ipc-main store {:keys [open-folder-fn]}]
   (run! (fn [[channel handler-fn]]
           (.handle ipc-main channel (safe-handle store handler-fn)))
         [["workspace:load"
           (fn [_] (storage/load-workspace store))]
          ["workspace:save"
           (fn [payload] (handle-payload-with store payload #(storage/save-workspace store %)))]
          ["workspace:reset"
           (fn [payload] (handle-payload-with store payload #(storage/reset-workspace store %)))]
          ["app:open-data-folder"
           (fn [_]
             (if-not (fn? open-folder-fn)
               (throw (js/Error. "Data folder opener is not configured"))
               (-> (js/Promise.resolve (open-folder-fn (:data-path store)))
                   (.then (fn [_] {:ok true :data-path (:data-path store)})))))]])))
