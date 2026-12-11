(ns eiskubrix.main.core
  (:require ["electron" :refer [app BrowserWindow ipcMain]]
            ["path" :as path]))

(defn- log-error! [event err]
  (js/console.error
   (js/JSON.stringify
    #js {:ts (.toISOString (js/Date.))
         :event event
         :errorCode (when err (.-code err))
         :errorMessage (or (when err (.-message err)) (str err))})))

(defn- create-window []
  (let [win (BrowserWindow.
             #js {:width 1280
                  :height 840
                  :minWidth 960
                  :minHeight 640
                  :backgroundColor "#09090b"
                  :webPreferences #js {:preload (path/resolve js/__dirname "../../src/preload/index.cjs")
                                       :contextIsolation true
                                       :nodeIntegration false
                                       :sandbox true}})
        contents (.-webContents win)]
    (.on contents "will-navigate" (fn [^js evt] (.preventDefault evt)))
    (.setWindowOpenHandler contents (fn [_details] #js {:action "deny"}))
    (-> (.loadFile win (path/resolve js/__dirname "../renderer/index.html"))
        (.catch (fn [err] (log-error! "window-load-failed" err))))
    win))

(defn main [& _args]
  (.handle ipcMain "app:ping" (fn [_event] #js {:ok true :app "Eiskubrix"}))
  (-> (.whenReady app)
      (.then (fn []
               (create-window)
               (.on app "activate"
                    (fn []
                      (when (zero? (.-length (.getAllWindows BrowserWindow)))
                        (create-window))))))
      (.catch (fn [err] (log-error! "app-ready-failed" err))))
  (.on app "window-all-closed"
       (fn []
         (when (not= js/process.platform "darwin")
           (.quit app)))))
