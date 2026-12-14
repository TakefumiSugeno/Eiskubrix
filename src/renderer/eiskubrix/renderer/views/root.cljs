(ns eiskubrix.renderer.views.root
  "Replicant root hiccup view for the Eiskubrix workspace shell and recovery screen."
  (:require [eiskubrix.renderer.state :as state]
            [eiskubrix.renderer.views.kanban-view :as kanban-view]
            [eiskubrix.renderer.views.labels-view :as labels-view]
            [eiskubrix.renderer.views.list-view :as list-view]
            [eiskubrix.renderer.views.modals :as modals]
            [eiskubrix.renderer.views.ui :as ui]
            [eiskubrix.shared.db :as db]))

(defn- render-recovery [state]
  (let [rec (:recovery state)
        io-error? (= :io-error (:status rec))
        path-str (or (:data-path rec) (:data-path state))
        reason-str (str (:code rec) " — " (:message rec))]
    [:section {:data-testid "recovery-view"
               :class ["min-h-screen" "bg-obsidian" "text-zinc-50" "p-6" "flex" "items-center" "justify-center"]}
     [:div {:role "alert"
            :class ["w-full" "max-w-xl" "p-7" "rounded-2xl" "bg-zinc-900/85"
                    "border" "border-rose-500/40" "shadow-2xl" "flex" "flex-col" "gap-4"]}
      [:div {:class ["flex" "items-center" "justify-between" "gap-2"]}
       [:h1 {:class ["text-sm" "font-semibold" "tracking-tight" "text-zinc-200"]} "Eiskubrix"]
       [:span {:class ["text-[11px]" "font-semibold" "uppercase" "tracking-wider" "text-rose-400"]}
        "Recovery Required"]]
      [:h2 {:class ["text-lg" "font-semibold" "text-zinc-50"]}
       (if io-error?
         "データファイルへアクセスできませんでした"
         "ローカルデータを読み込めませんでした")]
      [:p {:class ["text-xs" "text-zinc-300" "leading-relaxed"]}
       (if io-error?
         "保存先フォルダの読み取り権限不足、または他アプリによるロックにより読み込みに失敗しました。既存データを保護するため初期状態へのリセットは行いません。"
         "保存ファイル（eiskubrix-data.edn）の書式が壊れているか、このバージョンで未対応の形式です。元のファイルは変更・削除せずそのまま保持しています。")]
      [:div {:class ["p-3.5" "rounded-xl" "bg-obsidian/90" "border" "border-white/10"
                     "text-xs" "flex" "flex-col" "gap-1.5"]}
       [:div {:data-testid "recovery-reason" :class ["text-rose-200"]} reason-str]
       [:div {:data-testid "recovery-path" :class ["font-mono" "text-zinc-400" "break-all"]} path-str]]
      [:div {:class ["flex" "items-center" "justify-end" "gap-2" "flex-wrap" "pt-1"]}
       [:button {:type "button"
                 :data-testid "btn-recovery-open-folder"
                 :on {:click [[:workspace/open-folder]]}
                 :class ui/btn-secondary}
        "フォルダを開く"]
       [:button {:type "button"
                 :data-testid "btn-recovery-reload"
                 :on {:click [[:workspace/reload]]}
                 :class (if io-error? ui/btn-primary ui/btn-secondary)}
        "再読込"]
       (when-not io-error?
         [:button {:type "button"
                   :data-testid "btn-recovery-reset"
                   :on {:click [[:workspace/reset (name (or (:status rec) :corrupt))]]}
                   :class ui/btn-primary}
          "バックアップして初期状態で再開"])]]]))

(def ^:private save-status-labels
  {:saving "Saving..."
   :saved  "Offline • Saved"
   :error  "Save Error"})

(def ^:private nav-items
  [{:id :list   :testid "nav-list"   :label "タスクリスト" :kbd "1"}
   {:id :kanban :testid "nav-kanban" :label "カンバン"     :kbd "2"}])

(def ^:private future-nav-items
  [{:label "2D マトリックス" :stage "Stage 2"}
   {:label "3D マトリックス" :stage "Stage 3"}])

(defn- render-sidebar-label [db-val lbl]
  [:div {:key (:id lbl)
         :class ["flex" "items-center" "justify-between" "px-2.5" "py-1"
                 "rounded-lg" "text-xs" "text-zinc-300" "hover:bg-white/5"]}
   [:span {:class ["inline-flex" "items-center" "gap-2" "truncate"]}
    [:span {:class ["w-2" "h-2" "rounded-full" "shrink-0"]
            :style {:background-color (:color lbl)}}]
    (:name lbl)]
   [:span {:class ["text-[11px]" "font-mono" "text-zinc-500"]}
    (str (state/label-usage-count db-val (:id lbl)))]])

(defn- render-sidebar [state]
  (let [db-val (:db state)
        active-view (:view state)
        labels (db/list-labels db-val)
        save-state (:save-state state)
        nav-nodes (into (mapv (fn [{:keys [id testid label kbd]}]
                                [:button {:key (name id)
                                          :type "button"
                                          :data-testid testid
                                          :on {:click [[:nav/set-view id]]}
                                          :class (if (= id active-view)
                                                   ["w-full" "flex" "items-center" "justify-between" "px-2.5" "py-1.5"
                                                    "rounded-lg" "text-xs" "font-medium" "bg-white/10" "border" "border-white/10" "text-zinc-50" "cursor-pointer"]
                                                   ["w-full" "flex" "items-center" "justify-between" "px-2.5" "py-1.5"
                                                    "rounded-lg" "text-xs" "text-zinc-400" "border" "border-transparent" "hover:bg-white/5" "hover:text-zinc-100" "cursor-pointer"])}
                                 [:span label]
                                 [:span {:class ["text-[10px]" "font-mono" "text-zinc-500"]} kbd]])
                              nav-items)
                        (mapv (fn [{:keys [label stage]}]
                                [:button {:key stage
                                          :type "button"
                                          :disabled true
                                          :class ["w-full" "flex" "items-center" "justify-between" "px-2.5" "py-1.5"
                                                  "rounded-lg" "text-xs" "text-zinc-500" "opacity-45" "cursor-not-allowed"]}
                                 [:span label]
                                 [:span {:class ["text-[10px]" "px-1.5" "py-0.5" "rounded-full"
                                                 "bg-violet-500/15" "text-violet-300" "border" "border-violet-400/25"]}
                                  stage]])
                              future-nav-items))]
    [:aside {:class ["w-60" "shrink-0" "bg-zinc-950/80" "border-r" "border-white/10"
                     "p-4" "flex" "flex-col" "gap-5"]}
     [:div {:class ["flex" "items-center" "gap-2.5" "px-2"]}
      [:div {:class ["w-7" "h-7" "rounded-lg" "bg-white/10" "border" "border-white/15"
                     "grid" "place-items-center" "text-cyan-300" "text-xs" "font-bold"]}
       "◈"]
      [:div
       [:h1 {:class ["text-sm" "font-semibold" "tracking-tight" "text-zinc-50"]} "Eiskubrix"]
       [:div {:class ["text-[10px]" "uppercase" "tracking-widest" "text-zinc-500"]} "3D Task Matrix"]]]

     (into [:nav {:class ["flex" "flex-col" "gap-1"]}
            [:div {:class ["px-2.5" "mb-1" "text-[10px]" "font-semibold" "uppercase" "tracking-wider" "text-zinc-500"]}
             "Workspace"]]
           nav-nodes)

     [:div {:class ["flex" "flex-col" "gap-1.5"]}
      [:div {:class ["px-2.5" "text-[10px]" "font-semibold" "uppercase" "tracking-wider" "text-zinc-500"]}
       "Labels"]
      (if (empty? labels)
        [:div {:data-testid "sidebar-labels" :class ["flex" "flex-col" "gap-1"]}
         [:div {:data-testid "sidebar-labels-empty"
                :class ["px-2.5" "py-1" "text-xs" "text-zinc-500"]}
          "ラベルなし (0)"]]
        (into [:div {:data-testid "sidebar-labels" :class ["flex" "flex-col" "gap-1"]}]
              (mapv #(render-sidebar-label db-val %) labels)))
      [:button {:type "button"
                :data-testid "nav-labels"
                :on {:click [[:nav/set-view :labels]]}
                :class (if (= :labels active-view)
                         ["mt-1" "w-full" "py-1.5" "rounded-lg" "text-xs" "font-medium"
                          "bg-white/15" "border" "border-white/20" "text-zinc-50" "cursor-pointer"]
                         ["mt-1" "w-full" "py-1.5" "rounded-lg" "text-xs"
                          "bg-white/5" "border" "border-white/10" "text-zinc-300" "hover:bg-white/10" "cursor-pointer"])}
       "ラベルを管理"]]

     [:div {:data-testid "save-status"
            :class ["mt-auto" "p-2.5" "rounded-xl" "bg-white/5" "border" "border-white/10"
                    "text-[11px]" "text-zinc-400"]}
      [:div {:class ["font-medium" "text-zinc-300"]} "Local DataScript + EDN"]
      [:div {:class (if (= :error (:status save-state))
                      ["font-mono" "text-rose-300" "mt-0.5"]
                      ["font-mono" "text-zinc-400" "mt-0.5"])}
       (get save-status-labels (:status save-state) "Offline • Ready")]]]))

(defn- render-save-error-banner [save-state]
  (let [err (:error save-state)]
    [:div {:data-testid "save-error-banner"
           :role "alert"
           :class ["flex" "items-start" "justify-between" "gap-3" "flex-wrap"
                   "p-3.5" "rounded-xl" "bg-rose-500/10" "border" "border-rose-500/40"]}
     [:div {:class ["flex" "flex-col" "gap-0.5"]}
      [:strong {:class ["text-xs" "text-rose-200"]}
       "ローカル保存に失敗しました（画面上の編集は保持されています）"]
      [:div {:class ["text-[11px]" "text-rose-200/80"]}
       (str (or (:code err) "E_STORAGE_IO") " — " (or (:message err) "Write failed"))]
      (when-let [dp (:data-path err)]
        [:div {:class ["text-[11px]" "font-mono" "text-rose-300/70"]} dp])]
     [:div {:class ["flex" "items-center" "gap-2"]}
      [:button {:type "button"
                :data-testid "btn-open-folder-banner"
                :on {:click [[:workspace/open-folder]]}
                :class ["px-2.5" "py-1" "rounded-md" "text-xs" "bg-white/5"
                        "border" "border-white/10" "text-zinc-200" "hover:bg-white/10" "cursor-pointer"]}
       "フォルダを開く"]
      [:button {:type "button"
                :data-testid "btn-retry-save"
                :on {:click [[:workspace/retry-save]]}
                :class ["px-2.5" "py-1" "rounded-md" "text-xs" "font-semibold"
                        "bg-rose-500/25" "border" "border-rose-400/50" "text-rose-100"
                        "hover:bg-rose-500/35" "cursor-pointer"]}
       "再試行"]]]))

(def ^:private view-renderers
  {:kanban kanban-view/render
   :labels labels-view/render})

(defn- render-ready [state]
  [:div {:data-testid "app-shell"
         :class ["min-h-screen" "bg-obsidian" "text-zinc-50" "flex"]}
   (render-sidebar state)
   [:main {:class ["flex-1" "min-w-0" "p-6" "flex" "flex-col" "gap-4"]}
    (when (= :error (get-in state [:save-state :status]))
      (render-save-error-banner (:save-state state)))
    ((get view-renderers (:view state) list-view/render) state)]
   (modals/render state)])

(defn- render-loading [_state]
  [:main {:class ["min-h-screen" "bg-obsidian" "text-zinc-50" "p-8"]}
   [:h1 {:class ["text-xl" "font-semibold" "tracking-tight"]} "Eiskubrix"]
   [:p {:class ["text-xs" "text-zinc-400" "mt-2"]} "Loading workspace..."]])

(def ^:private phase-renderers
  {:recovery render-recovery
   :ready    render-ready})

(defn render
  "Renders the root application hiccup for the given state."
  [state]
  ((get phase-renderers (:phase state) render-loading) state))
