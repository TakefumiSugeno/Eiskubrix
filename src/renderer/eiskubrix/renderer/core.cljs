(ns eiskubrix.renderer.core
  (:require [replicant.dom :as r]))

(defn root-view [status]
  [:main {:class ["min-h-screen" "bg-obsidian" "text-zinc-50" "p-8"]}
   [:h1 {:class ["text-xl" "font-semibold" "tracking-tight"]} "Eiskubrix"]
   [:p {:id "ipc-status" :class ["text-sm" "text-zinc-400" "mt-2"]} status]])

(defn- format-err [err]
  (or (when (and err (.-message ^js err)) (.-message ^js err))
      (str err)))

(defn ^:export init! []
  (when-let [el (.getElementById js/document "app")]
    (r/render el (root-view "Loading..."))
    (let [^js api (.-eiskubrixApi js/window)]
      (if (and api (fn? (.-ping api)))
        (-> (.ping api)
            (.then (fn [^js res]
                     (if (and res (true? (.-ok res)) (string? (.-app res)))
                       (r/render el (root-view (str "IPC OK: " (.-app res))))
                       (r/render el (root-view "IPC ERR: invalid response")))))
            (.catch (fn [err]
                      (r/render el (root-view (str "IPC ERR: " (format-err err)))))))
        (r/render el (root-view "IPC unavailable"))))))
