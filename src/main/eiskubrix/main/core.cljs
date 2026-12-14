(ns eiskubrix.main.core
  (:require ["electron" :refer [app BrowserWindow ipcMain shell]]
            ["fs" :as fs]
            ["path" :as path]
            [clojure.string :as str]
            [eiskubrix.main.ipc :as ipc]
            [eiskubrix.main.storage :as storage]))

(defn- resolve-data-dir []
  (let [env-dir (.-EISKUBRIX_DATA_DIR (.-env js/process))]
    (if (and (string? env-dir) (not (str/blank? env-dir)))
      (path/resolve (str/trim env-dir))
      (.getPath app "userData"))))

(defn- open-data-folder! [data-dir data-path]
  (if (and (string? data-path) (fs/existsSync data-path))
    (.showItemInFolder shell data-path)
    (do
      (fs/mkdirSync data-dir #js {:recursive true})
      (-> (.openPath shell data-dir)
          (.then (fn [err-msg]
                   (when (not= "" err-msg)
                     (throw (js/Error. err-msg)))))))))

(defn- create-window [store]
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
        (.catch (fn [err]
                  (storage/emit-log! store {:event "window-load-failed"
                                            :code :E_WINDOW_LOAD_FAILED
                                            :os-error err}))))
    win))

(defn main [& _args]
  (let [data-dir (resolve-data-dir)
        store (storage/create-store {:data-dir data-dir})]
    (.handle ipcMain "app:ping" (fn [_event] #js {:ok true :app "Eiskubrix"}))
    (ipc/register-handlers!
     ipcMain
     store
     {:open-folder-fn (fn [data-path] (open-data-folder! data-dir data-path))})
    (-> (.whenReady app)
        (.then (fn []
                 (create-window store)
                 (.on app "activate"
                      (fn []
                        (when (zero? (.-length (.getAllWindows BrowserWindow)))
                          (create-window store))))))
        (.catch (fn [err]
                  (storage/emit-log! store {:event "app-ready-failed"
                                            :code :E_APP_READY_FAILED
                                            :os-error err}))))
    (.on app "window-all-closed"
         (fn []
           (when (not= js/process.platform "darwin")
             (.quit app))))))
