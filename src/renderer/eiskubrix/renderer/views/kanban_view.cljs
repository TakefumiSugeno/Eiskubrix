(ns eiskubrix.renderer.views.kanban-view
  "Replicant hiccup view for the Kanban board."
  (:require [eiskubrix.renderer.state :as state]
            [eiskubrix.renderer.views.ui :as ui]
            [eiskubrix.shared.db :as db]))

(def ^:private card-move-dirs
  [{:dir :left  :prefix "btn-card-left-"  :label "←" :title "左の列へ"
    :cls ["px-2" "py-0.5" "rounded" "text-xs" "text-zinc-300" "bg-white/5"
          "hover:bg-white/10" "disabled:opacity-30" "cursor-pointer" "disabled:cursor-not-allowed"]}
   {:dir :up    :prefix "btn-card-up-"    :label "↑" :title "上へ"
    :cls ["px-2" "py-0.5" "rounded" "text-xs" "text-zinc-300" "bg-white/5"
          "hover:bg-white/10" "disabled:opacity-30" "cursor-pointer" "disabled:cursor-not-allowed"]}
   {:dir :down  :prefix "btn-card-down-"  :label "↓" :title "下へ"
    :cls ["px-2" "py-0.5" "rounded" "text-xs" "text-zinc-300" "bg-white/5"
          "hover:bg-white/10" "disabled:opacity-30" "cursor-pointer" "disabled:cursor-not-allowed"]}
   {:dir :right :prefix "btn-card-right-" :label "→" :title "右の列へ"
    :cls ["ml-auto" "px-2" "py-0.5" "rounded" "text-xs" "text-zinc-300" "bg-white/5"
          "hover:bg-white/10" "disabled:opacity-30" "cursor-pointer" "disabled:cursor-not-allowed"]}])

(def ^:private col-move-dirs
  [{:dir :left  :prefix "btn-col-left-"  :label "←" :title "列を左へ"}
   {:dir :right :prefix "btn-col-right-" :label "→" :title "列を右へ"}])

(defn- render-card [col-id col-idx n-cols labels-by-id t-idx n-tasks task]
  (let [task-id (:id task)
        chips (mapv ui/label-pill (keep labels-by-id (:label-ids task)))
        meta-items (conj chips
                         (when-let [due (:due-date task)]
                           [:span {:class ["text-[11px]" "font-mono" "text-zinc-400"]} due])
                         [:span {:class ["ml-auto" "text-[10px]" "font-mono" "text-zinc-500"]}
                          [:span {:class ["text-rose-300"]} (:urgency task)]
                          "/"
                          [:span {:class ["text-cyan-300"]} (:importance task)]
                          "/"
                          [:span {:class ["text-violet-300"]} (:custom-metric task)]])
        edge-disabled {:left (zero? col-idx)
                       :up (zero? t-idx)
                       :down (= t-idx (dec n-tasks))
                       :right (= col-idx (dec n-cols))}]
    [:div {:key task-id
           :data-testid (str "kanban-card-" task-id)
           :draggable true
           :on {:dragstart [[:kanban/drag-start task-id]]
                :dragend [[:kanban/drag-end]]
                :dragover [[:kanban/drag-over col-id]]
                :drop [[:kanban/drop col-id t-idx]]}
           :class ["p-3" "rounded-xl" "bg-zinc-800/85" "border" "border-white/10"
                   "hover:border-white/20" "cursor-grab" "transition-all"]}
     [:div {:class ["flex" "items-start" "justify-between" "gap-2"]}
      [:div {:class ["text-sm" "font-medium" "text-zinc-100" "leading-snug"]} (:title task)]
      [:button {:type "button"
                :data-testid (str "btn-card-edit-" task-id)
                :on {:click [[:modal/open-edit-task task-id]]}
                :class ["px-1.5" "py-0.5" "rounded" "text-[11px]" "text-zinc-400"
                        "hover:bg-white/10" "hover:text-zinc-100" "shrink-0" "cursor-pointer"]}
       "編集"]]
     (into [:div {:class ["flex" "items-center" "gap-1.5" "flex-wrap" "mt-2"]}]
           meta-items)
     (into [:div {:class ["flex" "items-center" "gap-1" "mt-2.5" "pt-2" "border-t" "border-white/10"]}]
           (mapv (fn [{:keys [dir prefix label title cls]}]
                   [:button {:key (name dir)
                             :type "button"
                             :data-testid (str prefix task-id)
                             :disabled (get edge-disabled dir)
                             :title title
                             :on {:click [[:kanban/move-dir task-id dir]]}
                             :class cls}
                    label])
                 card-move-dirs))]))

(defn- render-column [drag labels-by-id n-cols col-idx col]
  (let [col-id (:id col)
        tasks (:tasks col)
        n-tasks (count tasks)
        over? (= col-id (:over-column-id drag))
        col-disabled {:left (zero? col-idx) :right (= col-idx (dec n-cols))}
        dropzone-attrs {:data-testid (str "kanban-col-dropzone-" col-id)
                        :on {:dragover [[:kanban/drag-over col-id]]
                             :drop [[:kanban/drop col-id nil]]}
                        :class ["flex" "flex-col" "gap-2.5" "min-h-[120px]" "flex-1"]}]
    [:div {:key col-id
           :data-testid (str "kanban-col-" col-id)
           :class (if over?
                    ["w-[304px]" "shrink-0" "rounded-2xl" "p-3" "flex" "flex-col" "gap-2.5"
                     "bg-zinc-900/80" "border" "border-cyan-400/50"]
                    ["w-[304px]" "shrink-0" "rounded-2xl" "p-3" "flex" "flex-col" "gap-2.5"
                     "bg-zinc-900/65" "border" "border-white/10"])}
     [:div {:class ["flex" "items-center" "justify-between" "gap-1.5" "px-1"]}
      [:div {:class ["flex" "items-center" "gap-1.5" "min-w-0"]}
       [:span {:class ["text-xs" "font-semibold" "text-zinc-100" "truncate"]} (:name col)]
       (when (:is-done col)
         [:span {:class ["text-[10px]" "px-1.5" "py-0.5" "rounded"
                         "bg-emerald-500/15" "text-emerald-300" "border" "border-emerald-500/30"]}
          "完了列"])
       [:span {:class ["text-[11px]" "font-mono" "px-1.5" "py-0.5" "rounded-full"
                       "bg-white/5" "border" "border-white/10" "text-zinc-400"]}
        (str n-tasks)]]
      (into [:div {:class ["flex" "items-center" "gap-0.5"]}]
            (conj (mapv (fn [{:keys [dir prefix label title]}]
                          [:button {:key (name dir)
                                    :type "button"
                                    :data-testid (str prefix col-id)
                                    :disabled (get col-disabled dir)
                                    :title title
                                    :on {:click [[:column/reorder col-id dir]]}
                                    :class ["px-1.5" "py-0.5" "rounded" "text-[11px]" "text-zinc-400"
                                            "hover:bg-white/10" "disabled:opacity-30" "cursor-pointer" "disabled:cursor-not-allowed"]}
                           label])
                        col-move-dirs)
                  [:button {:key "edit"
                            :type "button"
                            :data-testid (str "btn-col-edit-" col-id)
                            :on {:click [[:modal/open-edit-column col-id]]}
                            :class ["px-1.5" "py-0.5" "rounded" "text-[11px]" "text-zinc-400"
                                    "hover:bg-white/10" "hover:text-zinc-100" "cursor-pointer"]}
                   "編集"]
                  [:button {:key "del"
                            :type "button"
                            :data-testid (str "btn-col-delete-" col-id)
                            :on {:click [[:modal/open-delete-column col-id]]}
                            :class ["px-1.5" "py-0.5" "rounded" "text-[11px]" "text-rose-300"
                                    "hover:bg-rose-500/15" "cursor-pointer"]}
                   "削除"]))]

     (if (empty? tasks)
       [:div dropzone-attrs
        [:div {:data-testid (str "kanban-empty-col-" col-id)
               :class ["flex" "flex-col" "items-center" "justify-center" "gap-2"
                       "py-6" "px-3" "rounded-xl" "border" "border-dashed"
                       "border-white/15" "text-xs" "text-zinc-500"]}
         [:span "ここにドロップ"]
         [:button {:type "button"
                   :data-testid (str "btn-kanban-add-task-" col-id)
                   :on {:click [[:modal/open-create-task col-id]]}
                   :class ["px-2.5" "py-1" "rounded-md" "text-xs" "bg-white/5"
                           "border" "border-white/10" "text-zinc-200" "hover:bg-white/10" "cursor-pointer"]}
          "+ 追加"]]]
       (into [:div dropzone-attrs]
             (conj (mapv (fn [idx t] (render-card col-id col-idx n-cols labels-by-id idx n-tasks t))
                         (range n-tasks)
                         tasks)
                   [:button {:key (str "add-" col-id)
                             :type "button"
                             :data-testid (str "btn-kanban-add-task-" col-id)
                             :on {:click [[:modal/open-create-task col-id]]}
                             :class ["w-full" "py-1.5" "rounded-lg" "text-xs" "text-zinc-400"
                                     "hover:bg-white/5" "hover:text-zinc-200" "cursor-pointer"]}
                    "+ タスク追加"])))]))

(defn render
  "Renders the Kanban board view hiccup for the given state."
  [state]
  (let [db-val (:db state)
        filters (:filters state)
        cols (state/kanban-columns state)
        n-cols (count cols)
        labels (db/list-labels db-val)
        labels-by-id (into {} (map (juxt :id identity) labels))
        drag (:drag state)]
    [:section {:data-testid "kanban-view" :class ["flex" "flex-col" "gap-4"]}
     [:div {:class ["flex" "items-center" "justify-between" "gap-3" "flex-wrap"]}
      [:div {:class ["flex" "items-center" "gap-3"]}
       [:h2 {:class ["text-lg" "font-semibold" "tracking-tight" "text-zinc-50"]} "カンバン"]
       [:span {:class ["px-2.5" "py-0.5" "rounded-full" "text-xs" "font-mono"
                       "bg-white/5" "border" "border-white/10" "text-zinc-300"]}
        (str n-cols " cols")]]
      [:div {:class ["flex" "items-center" "gap-2" "flex-wrap"]}
       (ui/segmented-switcher :kanban)
       [:button {:type "button"
                 :data-testid "btn-add-column"
                 :on {:click [[:modal/open-create-column]]}
                 :class ui/btn-secondary}
        "+ 列を追加"]
       [:button {:type "button"
                 :data-testid "btn-kanban-new-task"
                 :on {:click [[:modal/open-create-task nil]]}
                 :class ui/btn-primary}
        "+ 新規タスク"]]]

     (ui/hidden-created-banner (:notice state))

     (into [:div {:class ["flex" "items-center" "gap-2" "flex-wrap" "p-2.5" "rounded-xl"
                          "bg-zinc-900/60" "border" "border-white/10"]}
            [:input {:data-testid "kanban-filter-keyword"
                     :type "search"
                     :value (:keyword filters)
                     :placeholder "カンバンを絞り込み..."
                     :on {:input [[:filter/set-keyword :event/target-value]]}
                     :class ["flex-1" "min-w-[200px]" "bg-obsidian/80" "text-zinc-100"
                             "border" "border-white/10" "rounded-lg" "px-3" "py-1.5" "text-xs"
                             "focus:outline-none" "focus:border-cyan-400/60"]}]]
           (mapv (fn [lbl]
                   (ui/filter-label-pill (str "kanban-filter-label-" (:id lbl))
                                         (contains? (:label-ids filters) (:id lbl))
                                         [:filter/toggle-label (:id lbl)]
                                         lbl
                                         false))
                 labels))

     (into [:div {:class ["flex" "items-start" "gap-3.5" "overflow-x-auto" "pb-3"]}]
           (mapv (fn [idx col] (render-column drag labels-by-id n-cols idx col))
                 (range n-cols)
                 cols))]))
