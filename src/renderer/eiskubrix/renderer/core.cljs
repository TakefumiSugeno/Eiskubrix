(ns eiskubrix.renderer.core
  "Renderer entry point: mounts Replicant UI, configures DOM event dispatch, and loads workspace."
  (:require [eiskubrix.renderer.actions :as actions]
            [eiskubrix.renderer.state :as state]
            [eiskubrix.renderer.views.root :as root]
            [replicant.dom :as r]))

(defn- make-id []
  (if (and (exists? js/crypto) (fn? (.-randomUUID js/crypto)))
    (.randomUUID js/crypto)
    (str (random-uuid))))

(defn- interpolate-action [dom-event action]
  (let [target (when dom-event (.-target dom-event))]
    (mapv (fn [item]
            (case item
              :event/target-value (when target (.-value target))
              :event/target-checked (boolean (when target (.-checked target)))
              item))
          action)))

(defn- prepare-dom-event! [app-atom dom-event action]
  (if-not dom-event
    action
    (let [[op arg1] action
          dt (.-dataTransfer dom-event)]
      (case op
        :kanban/drag-start
        (when dt
          (.setData dt "text/plain" (str arg1))
          (set! (.-effectAllowed dt) "move"))

        :kanban/drag-over
        (do
          (.preventDefault dom-event)
          (when dt
            (set! (.-dropEffect dt) "move")))

        :kanban/drop
        (do
          (.preventDefault dom-event)
          (.stopPropagation dom-event))

        (:modal/submit-task :modal/submit-column :label-form/submit)
        (.preventDefault dom-event)

        :ui/show-picker
        (when-let [t (.-currentTarget dom-event)]
          (when (fn? (.-showPicker t))
            (try (.showPicker t) (catch :default _ nil))))

        nil)
      (if (and (= :kanban/drop op)
               (nil? (get-in @app-atom [:drag :task-id])))
        (let [fallback-id (when dt (.getData dt "text/plain"))]
          (if (and fallback-id (not= "" fallback-id))
            [op (nth action 1 nil) (nth action 2 nil) fallback-id]
            action))
        action))))

(defn- handle-dispatch! [app-atom env event-data actions]
  (let [dom-event (:replicant/dom-event event-data)]
    (doseq [raw-action actions
            :when (vector? raw-action)]
      (let [action (->> raw-action
                        (interpolate-action dom-event)
                        (prepare-dom-event! app-atom dom-event))]
        (actions/dispatch! app-atom env action)))))

(def ^:private required-api-methods
  ["loadWorkspace" "saveWorkspace" "resetWorkspace" "openDataFolder"])

(defn- valid-api? [^js api]
  (and (some? api)
       (every? #(fn? (aget api %)) required-api-methods)))

(defn ^:export init! []
  (when-let [el (.getElementById js/document "app")]
    (let [app-atom (atom (state/initial-state))
          ^js api (.-eiskubrixApi js/window)
          env {:api api
               :id-fn make-id
               :now-fn #(.toISOString (js/Date.))}]
      (r/set-dispatch! (fn [event-data actions]
                         (handle-dispatch! app-atom env event-data actions)))
      (add-watch app-atom ::render
                 (fn [_ _ _ next-state]
                   (r/render el (root/render next-state))))
      (r/render el (root/render @app-atom))
      (if (valid-api? api)
        (actions/load-workspace! app-atom env)
        (swap! app-atom assoc
               :phase :recovery
               :recovery {:status :io-error
                          :code "E_IPC_UNAVAILABLE"
                          :message "window.eiskubrixApi required methods are unavailable"
                          :data-path nil})))))
