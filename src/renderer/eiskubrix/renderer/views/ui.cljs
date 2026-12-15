(ns eiskubrix.renderer.views.ui
  "Shared Obsidian Spatial Minimal UI primitives and Tailwind class constants.")

(def btn-primary
  ["px-3.5" "py-1.5" "rounded-lg" "text-xs" "font-semibold"
   "bg-zinc-50" "text-zinc-950" "hover:bg-zinc-200" "cursor-pointer"])

(def btn-secondary
  ["px-3.5" "py-1.5" "rounded-lg" "text-xs" "bg-white/5"
   "border" "border-white/10" "text-zinc-200" "hover:bg-white/10" "cursor-pointer"])

(def btn-danger
  ["px-3.5" "py-1.5" "rounded-lg" "text-xs" "font-semibold"
   "bg-rose-500/20" "border" "border-rose-500/45" "text-rose-200"
   "hover:bg-rose-500/30" "cursor-pointer"])

(def input-cls
  ["w-full" "bg-obsidian/80" "text-zinc-100" "border" "border-white/10"
   "rounded-lg" "px-3" "py-2" "text-xs" "focus:outline-none" "focus:border-cyan-400/60"])

(def select-cls
  ["bg-obsidian/80" "text-zinc-100" "border" "border-white/10"
   "rounded-lg" "px-2.5" "py-1.5" "text-xs"])

(def pill-active-cls
  ["inline-flex" "items-center" "gap-1.5" "px-2.5" "py-1" "rounded-full"
   "text-xs" "bg-cyan-500/15" "border" "border-cyan-400/40" "text-cyan-200" "cursor-pointer"])

(def pill-idle-cls
  ["inline-flex" "items-center" "gap-1.5" "px-2.5" "py-1" "rounded-full"
   "text-xs" "bg-white/5" "border" "border-white/10" "text-zinc-300"
   "hover:bg-white/10" "cursor-pointer"])

(def ^:private seg-tabs
  [{:id :list :label "List"}
   {:id :kanban :label "Kanban"}])

(defn segmented-switcher
  "View mode switcher for List and Kanban headers."
  [active-view]
  (into [:div {:class ["inline-flex" "p-1" "rounded-lg" "bg-white/5" "border" "border-white/10"]}]
        (into (mapv (fn [{:keys [id label]}]
                      [:button {:key (name id)
                                :type "button"
                                :on {:click [[:nav/set-view id]]}
                                :class (if (= id active-view)
                                         ["px-3" "py-1" "rounded-md" "text-xs" "font-semibold" "bg-white/15" "text-white" "shadow-sm"]
                                         ["px-3" "py-1" "rounded-md" "text-xs" "text-zinc-400" "hover:text-zinc-100" "cursor-pointer"])}
                       label])
                    seg-tabs)
              [[:button {:key "2d" :type "button" :disabled true
                         :class ["px-3" "py-1" "rounded-md" "text-xs" "text-zinc-500" "opacity-40" "cursor-not-allowed"]}
                "2D"]
               [:button {:key "3d" :type "button" :disabled true
                         :class ["px-3" "py-1" "rounded-md" "text-xs" "text-zinc-500" "opacity-40" "cursor-not-allowed"]}
                "3D"]])))

(defn hidden-created-banner
  "Renders notice banner when a newly created task is hidden by active filters."
  [notice]
  (when (= :hidden-created (:type notice))
    [:div {:data-testid "hidden-created-notice"
           :role "status"
           :class ["flex" "items-center" "justify-between" "gap-3" "flex-wrap"
                   "px-3.5" "py-2.5" "rounded-xl" "bg-cyan-500/10"
                   "border" "border-cyan-400/30" "text-xs" "text-cyan-100"]}
     [:span (str "タスク「" (:title notice) "」を作成しましたが、現在のフィルタ条件により非表示になっています。")]
     [:div {:class ["flex" "items-center" "gap-2"]}
      [:button {:type "button"
                :data-testid "btn-clear-hidden-filter"
                :on {:click [[:notice/clear-filters-and-dismiss]]}
                :class ["px-2.5" "py-1" "rounded-md" "text-xs" "font-semibold"
                        "bg-zinc-50" "text-zinc-950" "hover:bg-zinc-200" "cursor-pointer"]}
       "フィルタを解除して表示"]
      [:button {:type "button"
                :data-testid "btn-dismiss-notice"
                :on {:click [[:notice/dismiss]]}
                :class ["px-2" "py-1" "rounded-md" "text-xs" "text-cyan-200"
                        "hover:bg-white/10" "cursor-pointer"]}
       "閉じる"]]]))

(defn label-pill
  "Renders a read-only colored label badge."
  [lbl]
  [:span {:key (:id lbl)
          :class ["inline-flex" "items-center" "gap-1.5" "px-2" "py-0.5" "rounded-full"
                  "text-[11px]" "bg-white/5" "border" "border-white/10" "text-zinc-300"]}
   [:span {:class ["w-2" "h-2" "rounded-full" "shrink-0"]
           :style {:background-color (:color lbl)}}]
   (:name lbl)])

(defn filter-label-pill
  "Renders a clickable label filter or task-modal toggle pill."
  [testid active? action lbl show-check?]
  [:button {:key (:id lbl)
            :type "button"
            :data-testid testid
            :on {:click [action]}
            :class (if active? pill-active-cls pill-idle-cls)}
   [:span {:class ["w-2" "h-2" "rounded-full" "shrink-0"]
           :style {:background-color (:color lbl)}}]
   (:name lbl)
   (when (and show-check? active?) " ✓")])

(defn error-box
  "Renders a validation/domain error box when err is non-nil."
  [testid err]
  (when err
    [:div {:data-testid testid
           :class ["text-xs" "text-rose-300" "bg-rose-500/10" "border" "border-rose-500/30"
                   "rounded-lg" "px-3" "py-2"]}
     (:message err)]))

(defn confirm-dialog
  "Renders a destructive confirmation modal with optional extra content and error box."
  [{:keys [testid title body extra error-testid error cancel-testid confirm-testid confirm-label on-confirm]}]
  [:div {:data-testid testid
         :role "dialog"
         :aria-modal "true"
         :class ["w-full" "max-w-md" "p-6" "rounded-2xl" "bg-zinc-900"
                 "border" "border-rose-500/35" "shadow-2xl" "flex" "flex-col" "gap-3.5"]}
   [:h3 {:class ["text-base" "font-semibold" "text-zinc-50"]} title]
   [:p {:class ["text-xs" "text-zinc-400"]} body]
   extra
   (error-box error-testid error)
   [:div {:class ["flex" "justify-end" "gap-2"]}
    [:button {:type "button"
              :data-testid cancel-testid
              :on {:click [[:modal/close]]}
              :class btn-secondary}
     "キャンセル"]
    [:button {:type "button"
              :data-testid confirm-testid
              :on {:click [on-confirm]}
              :class btn-danger}
     confirm-label]]])
