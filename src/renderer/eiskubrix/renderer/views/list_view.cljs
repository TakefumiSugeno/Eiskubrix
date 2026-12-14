(ns eiskubrix.renderer.views.list-view
  "Replicant hiccup view for the task list."
  (:require [clojure.string :as str]
            [eiskubrix.renderer.state :as state]
            [eiskubrix.renderer.views.ui :as ui]
            [eiskubrix.shared.db :as db]))

(def ^:private sort-by-options
  [["created-at" "作成日"]
   ["due-date" "期限"]
   ["urgency" "緊急度"]
   ["importance" "重要度"]
   ["custom-metric" "独自 Z"]
   ["title" "タイトル"]])

(def ^:private sort-dir-options
  [["asc" "昇順"]
   ["desc" "降順"]])

(defn- render-task-row [db-val cols-by-id labels-by-id task]
  (let [col (get cols-by-id (:column-id task))
        done? (boolean (:is-done col))
        can-toggle? (state/has-opposite-column? db-val task)
        task-id (:id task)
        chips (mapv ui/label-pill (keep labels-by-id (:label-ids task)))
        right-items (into chips
                          [[:span {:class ["inline-flex" "items-center" "gap-1.5" "px-2" "py-0.5" "rounded-md"
                                           "bg-white/5" "border" "border-white/10" "text-[11px]" "font-mono" "text-zinc-400"]}
                            [:span [:b {:class ["text-rose-300"]} "U"] " " (:urgency task)]
                            [:span [:b {:class ["text-cyan-300"]} "I"] " " (:importance task)]
                            [:span [:b {:class ["text-violet-300"]} "Z"] " " (:custom-metric task)]]
                           [:span {:class (if done?
                                            ["text-[11px]" "px-2" "py-0.5" "rounded" "bg-emerald-500/15"
                                             "text-emerald-300" "border" "border-emerald-500/30"]
                                            ["text-[11px]" "px-2" "py-0.5" "rounded" "bg-white/5"
                                             "text-zinc-300" "border" "border-white/10"])}
                            (:name col)]
                           (when-let [due (:due-date task)]
                             [:span {:class ["text-[11px]" "font-mono" "text-zinc-400"]} due])
                           [:button {:type "button"
                                     :data-testid (str "task-edit-" task-id)
                                     :on {:click [[:modal/open-edit-task task-id]]}
                                     :class ["px-2" "py-1" "rounded-md" "text-xs" "text-zinc-300"
                                             "hover:bg-white/10" "cursor-pointer"]}
                            "編集"]
                           [:button {:type "button"
                                     :data-testid (str "task-delete-" task-id)
                                     :on {:click [[:modal/open-delete-task task-id]]}
                                     :class ["px-2" "py-1" "rounded-md" "text-xs" "text-rose-300"
                                             "hover:bg-rose-500/15" "cursor-pointer"]}
                            "削除"]])]
    [:article {:key task-id
               :data-testid (str "task-row-" task-id)
               :class ["grid" "grid-cols-[24px_1fr_auto]" "gap-3" "items-center"
                       "px-4" "py-3" "border-b" "border-white/10" "last:border-b-0"
                       "hover:bg-white/5" "transition-colors"]}
     [:button {:type "button"
               :data-testid (str "task-toggle-" task-id)
               :disabled (not can-toggle?)
               :aria-label (if done? "未完了にする" "完了にする")
               :title (if can-toggle?
                        (if done? "未完了列へ戻す" "完了列へ移動")
                        "反対属性の列がないため切替不可")
               :on {:click [[:task/toggle-complete task-id]]}
               :class (if done?
                        ["w-4" "h-4" "rounded-full" "bg-emerald-400" "border" "border-emerald-400"
                         "text-zinc-950" "text-[11px]" "font-bold" "grid" "place-items-center" "cursor-pointer"]
                        (if can-toggle?
                          ["w-4" "h-4" "rounded-full" "border" "border-zinc-500" "hover:border-cyan-400"
                           "bg-transparent" "grid" "place-items-center" "cursor-pointer"]
                          ["w-4" "h-4" "rounded-full" "border" "border-zinc-700" "opacity-40"
                           "cursor-not-allowed"]))}
      (when done? "✓")]
     [:div {:class ["min-w-0"]}
      [:div {:class (if done?
                      ["text-sm" "font-medium" "line-through" "text-zinc-500" "truncate"]
                      ["text-sm" "font-medium" "text-zinc-100" "truncate"])}
       (:title task)]
      (when-not (str/blank? (str (:description task)))
        [:div {:class ["text-xs" "text-zinc-400" "mt-0.5" "truncate"]}
         (:description task)])
      [:div {:data-testid (str "task-created-at-" task-id)
             :class ["text-[11px]" "font-mono" "text-zinc-500" "mt-0.5"]}
       (str "作成 " (state/format-timestamp (:created-at task)))]]
     (into [:div {:class ["flex" "items-center" "gap-2" "flex-wrap" "justify-end"]}]
           right-items)]))

(defn render
  "Renders the task list view hiccup for the given state."
  [state]
  (let [db-val (:db state)
        filters (:filters state)
        cols (db/list-columns db-val)
        cols-by-id (into {} (map (juxt :id identity) cols))
        labels (db/list-labels db-val)
        labels-by-id (into {} (map (juxt :id identity) labels))
        total-count (count (db/list-tasks db-val))
        vis-tasks (state/visible-tasks state)
        sel-col (or (:column-id filters) "")
        sel-sort (name (or (:sort-by filters) :created-at))
        sel-dir (name (or (:sort-dir filters) :asc))]
    [:section {:data-testid "list-view" :class ["flex" "flex-col" "gap-4"]}
     [:div {:class ["flex" "items-center" "justify-between" "gap-3" "flex-wrap"]}
      [:div {:class ["flex" "items-center" "gap-3"]}
       [:h2 {:class ["text-lg" "font-semibold" "tracking-tight" "text-zinc-50"]} "タスクリスト"]
       [:span {:class ["px-2.5" "py-0.5" "rounded-full" "text-xs" "font-mono"
                       "bg-white/5" "border" "border-white/10" "text-zinc-300"]}
        (str (count vis-tasks) " / " total-count)]]
      [:div {:class ["flex" "items-center" "gap-2.5" "flex-wrap"]}
       (ui/segmented-switcher :list)
       [:button {:type "button"
                 :data-testid "btn-new-task"
                 :on {:click [[:modal/open-create-task nil]]}
                 :class ui/btn-primary}
        "+ 新規タスク"]]]

     (ui/hidden-created-banner (:notice state))

     (into [:div {:class ["flex" "items-center" "gap-2" "flex-wrap" "p-2.5" "rounded-xl"
                          "bg-zinc-900/60" "border" "border-white/10"]}
            [:input {:data-testid "filter-keyword"
                     :type "search"
                     :value (:keyword filters)
                     :placeholder "キーワードで検索（タイトル・説明）..."
                     :on {:input [[:filter/set-keyword :event/target-value]]}
                     :class ["flex-1" "min-w-[200px]" "bg-obsidian/80" "text-zinc-100"
                             "border" "border-white/10" "rounded-lg" "px-3" "py-1.5" "text-xs"
                             "focus:outline-none" "focus:border-cyan-400/60"]}]
            (into [:select {:data-testid "filter-column"
                            :aria-label "列フィルタ"
                            :value sel-col
                            :on {:change [[:filter/set-column :event/target-value]]}
                            :class ui/select-cls}
                   [:option {:key "" :value "" :selected (= "" sel-col)} "すべての列"]]
                  (mapv (fn [c]
                          [:option {:key (:id c) :value (:id c) :selected (= (:id c) sel-col)}
                           (:name c)])
                        cols))
            (into [:select {:data-testid "filter-sort-by"
                            :aria-label "ソート項目"
                            :value sel-sort
                            :on {:change [[:filter/set-sort-by :event/target-value]]}
                            :class ui/select-cls}]
                  (mapv (fn [[v lbl]]
                          [:option {:key v :value v :selected (= v sel-sort)} lbl])
                        sort-by-options))
            (into [:select {:data-testid "filter-sort-dir"
                            :aria-label "ソート順"
                            :value sel-dir
                            :on {:change [[:filter/set-sort-dir :event/target-value]]}
                            :class ui/select-cls}]
                  (mapv (fn [[v lbl]]
                          [:option {:key v :value v :selected (= v sel-dir)} lbl])
                        sort-dir-options))
            [:label {:class ["inline-flex" "items-center" "gap-1.5" "text-xs" "text-zinc-300" "px-1.5" "cursor-pointer"]}
             [:input {:data-testid "filter-show-done"
                      :type "checkbox"
                      :checked (boolean (:show-done? filters))
                      :on {:change [[:filter/set-show-done :event/target-checked]]}}]
             "完了も表示"]]
           (mapv (fn [lbl]
                   (ui/filter-label-pill (str "filter-label-" (:id lbl))
                                         (contains? (:label-ids filters) (:id lbl))
                                         [:filter/toggle-label (:id lbl)]
                                         lbl
                                         false))
                 labels))

     (cond
       (zero? total-count)
       [:div {:data-testid "zero-state"
              :class ["max-w-lg" "mx-auto" "my-8" "p-8" "rounded-2xl"
                      "bg-zinc-900/75" "border" "border-white/10" "text-center" "shadow-2xl"]}
        [:div {:class ["w-11" "h-11" "mx-auto" "mb-3.5" "rounded-xl"
                       "bg-white/5" "border" "border-white/15" "grid" "place-items-center" "text-lg" "text-cyan-300"]}
         "◇"]
        [:h3 {:class ["text-lg" "font-semibold" "text-zinc-50" "mb-1.5"]}
         "ワークスペースの準備ができました"]
        [:p {:class ["text-xs" "text-zinc-400" "mb-5" "leading-relaxed"]}
         "最初のタスクを作成しましょう。既定の列（Todo / Doing / Done）が用意されており、データはローカルの EDN ファイルへ自動保存されます。"]
        [:button {:type "button"
                  :data-testid "btn-zero-new-task"
                  :on {:click [[:modal/open-create-task nil]]}
                  :class ui/btn-primary}
         "+ 最初のタスクを作成"]]

       (empty? vis-tasks)
       [:div {:data-testid "filter-empty-state"
              :class ["max-w-lg" "mx-auto" "my-8" "p-7" "rounded-2xl"
                      "bg-zinc-900/75" "border" "border-white/10" "text-center"]}
        [:h3 {:class ["text-base" "font-semibold" "text-zinc-100" "mb-1.5"]}
         "条件に一致するタスクがありません"]
        [:p {:class ["text-xs" "text-zinc-400" "mb-4"]}
         "検索語や列・ラベルフィルタを解除すると全タスクが表示されます。"]
        [:button {:type "button"
                  :data-testid "btn-reset-filters"
                  :on {:click [[:filter/reset]]}
                  :class ui/btn-primary}
         "フィルタをリセット"]]

       :else
       (into [:div {:class ["rounded-2xl" "bg-zinc-900/55" "border" "border-white/10" "overflow-hidden"]}]
             (mapv #(render-task-row db-val cols-by-id labels-by-id %) vis-tasks)))]))
