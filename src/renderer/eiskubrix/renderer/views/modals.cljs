(ns eiskubrix.renderer.views.modals
  "Replicant hiccup view for task, column, and delete confirmation modals."
  (:require [eiskubrix.renderer.state :as state]
            [eiskubrix.renderer.views.ui :as ui]
            [eiskubrix.shared.db :as db]))

(defn- render-col-option [selected-id c]
  [:option {:key (:id c) :value (:id c) :selected (= (:id c) selected-id)} (:name c)])

(defn- render-coord-input [label-text dot-class testid field-key val-num]
  [:div
   [:label {:class ["block" "text-xs" "text-zinc-400" "mb-1"]}
    [:span {:class [dot-class]} "● "] label-text]
   [:input {:data-testid testid
            :type "number" :min "0" :max "100"
            :value (str val-num)
            :on {:input [[:modal/set-task-field field-key :event/target-value]]}
            :class ["w-full" "bg-obsidian/80" "text-zinc-100" "font-mono" "border" "border-white/10"
                    "rounded-lg" "px-2.5" "py-1.5" "text-xs"]}]])

(defn- render-task-modal [db-val modal]
  (let [fields (:fields modal)
        cols (db/list-columns db-val)
        labels (db/list-labels db-val)
        selected-labels (set (:label-ids fields))]
    [:div {:data-testid "task-modal"
           :role "dialog"
           :aria-modal "true"
           :class ["w-full" "max-w-lg" "p-6" "rounded-2xl" "bg-zinc-900"
                   "border" "border-white/15" "shadow-2xl"]}
     [:h3 {:class ["text-base" "font-semibold" "text-zinc-50" "mb-4"]}
      (if (= :edit (:mode modal)) "タスクを編集" "新規タスク")]
     [:form {:on {:submit [[:modal/submit-task]]}
             :class ["flex" "flex-col" "gap-3.5"]}
      [:div
       [:label {:class ["block" "text-xs" "text-zinc-400" "mb-1"]} "タイトル（必須・1〜200文字）"]
       [:input {:data-testid "input-task-title"
                :type "text"
                :value (:title fields)
                :placeholder "タスク名を入力..."
                :on {:input [[:modal/set-task-field :title :event/target-value]]}
                :class ui/input-cls}]]
      [:div
       [:label {:class ["block" "text-xs" "text-zinc-400" "mb-1"]} "説明（任意・最大 2000 文字）"]
       [:textarea {:data-testid "input-task-desc"
                   :rows 3
                   :value (:description fields)
                   :placeholder "メモや完了条件..."
                   :on {:input [[:modal/set-task-field :description :event/target-value]]}
                   :class ui/input-cls}]]
      [:div {:class ["grid" "grid-cols-2" "gap-3"]}
       [:div
        [:label {:class ["block" "text-xs" "text-zinc-400" "mb-1"]} "所属列"]
        (into [:select {:data-testid "select-task-column"
                        :value (:column-id fields)
                        :on {:change [[:modal/set-task-field :column-id :event/target-value]]}
                        :class (conj ui/select-cls "w-full")}]
              (mapv #(render-col-option (:column-id fields) %) cols))]
       [:div
        [:label {:class ["block" "text-xs" "text-zinc-400" "mb-1"]} "期限 (YYYY-MM-DD)"]
        [:input {:data-testid "input-task-due"
                 :type "date"
                 :value (:due-date fields)
                 :on {:input [[:modal/set-task-field :due-date :event/target-value]]
                      :change [[:modal/set-task-field :due-date :event/target-value]]
                      :click [[:ui/show-picker]]}
                 :class (conj ui/input-cls "font-mono" "cursor-pointer")}]]]
      (when (seq labels)
        [:div
         [:label {:class ["block" "text-xs" "text-zinc-400" "mb-1.5"]} "ラベル"]
         (into [:div {:class ["flex" "items-center" "gap-1.5" "flex-wrap"]}]
               (mapv (fn [lbl]
                       (let [lid (:id lbl)]
                         (ui/filter-label-pill (str "toggle-task-label-" lid)
                                               (contains? selected-labels lid)
                                               [:modal/toggle-task-label lid]
                                               lbl
                                               true)))
                     labels))])
      [:div {:class ["grid" "grid-cols-3" "gap-2.5"]}
       (render-coord-input "緊急度 (0-100)" "text-rose-400" "input-task-urgency" :urgency (:urgency fields))
       (render-coord-input "重要度 (0-100)" "text-cyan-400" "input-task-importance" :importance (:importance fields))
       (render-coord-input "独自 Z (0-100)" "text-violet-400" "input-task-custom" :custom-metric (:custom-metric fields))]
      (when-let [task (and (= :edit (:mode modal)) (db/get-task db-val (:task-id modal)))]
        [:div {:class ["flex" "items-center" "justify-between" "gap-3" "text-[11px]" "font-mono"
                       "text-zinc-500" "pt-1" "border-t" "border-white/10"]}
         [:span {:data-testid "task-modal-created-at"}
          (str "作成: " (state/format-timestamp (:created-at task)))]
         [:span {:data-testid "task-modal-updated-at"}
          (str "更新: " (state/format-timestamp (:updated-at task)))]])
      (ui/error-box "task-form-error" (:error modal))
      [:div {:class ["flex" "justify-end" "gap-2" "pt-2"]}
       [:button {:type "button"
                 :data-testid "btn-task-cancel"
                 :on {:click [[:modal/close]]}
                 :class ui/btn-secondary}
        "キャンセル"]
       [:button {:type "submit"
                 :data-testid "btn-task-submit"
                 :class ui/btn-primary}
        "保存"]]]]))

(defn- render-delete-task-modal [db-val modal]
  (let [task (db/get-task db-val (:task-id modal))]
    (ui/confirm-dialog
     {:testid "delete-task-modal"
      :title "タスクを削除しますか？"
      :body (str "「" (or (:title task) (:task-id modal)) "」を削除すると、タスクリストおよびカンバンから完全に除去されます。")
      :error-testid "delete-task-error"
      :error (:error modal)
      :cancel-testid "btn-cancel-delete-task"
      :confirm-testid "btn-confirm-delete-task"
      :confirm-label "削除を確定"
      :on-confirm [:modal/confirm-delete-task]})))

(defn- render-column-modal [_db-val modal]
  (let [fields (:fields modal)]
    [:div {:data-testid "column-modal"
           :role "dialog"
           :aria-modal "true"
           :class ["w-full" "max-w-md" "p-6" "rounded-2xl" "bg-zinc-900"
                   "border" "border-white/15" "shadow-2xl"]}
     [:h3 {:class ["text-base" "font-semibold" "text-zinc-50" "mb-4"]}
      (if (= :edit (:mode modal)) "列を編集" "列を追加")]
     [:form {:on {:submit [[:modal/submit-column]]}
             :class ["flex" "flex-col" "gap-3.5"]}
      [:div
       [:label {:class ["block" "text-xs" "text-zinc-400" "mb-1"]} "列名（1〜50文字・重複不可）"]
       [:input {:data-testid "input-col-name"
                :type "text"
                :value (:name fields)
                :placeholder "例: Review"
                :on {:input [[:modal/set-col-field :name :event/target-value]]}
                :class ui/input-cls}]]
      [:label {:class ["inline-flex" "items-center" "gap-2" "text-xs" "text-zinc-300" "cursor-pointer"]}
       [:input {:data-testid "input-col-done"
                :type "checkbox"
                :checked (boolean (:is-done fields))
                :on {:change [[:modal/set-col-field :is-done :event/target-checked]]}}]
       "完了列 (is-done) として扱う"]
      (ui/error-box "col-form-error" (:error modal))
      [:div {:class ["flex" "justify-end" "gap-2" "pt-1"]}
       [:button {:type "button"
                 :data-testid "btn-col-cancel"
                 :on {:click [[:modal/close]]}
                 :class ui/btn-secondary}
        "キャンセル"]
       [:button {:type "submit"
                 :data-testid "btn-col-submit"
                 :class ui/btn-primary}
        "保存"]]]]))

(defn- render-delete-column-modal [db-val modal]
  (let [col-id (:col-id modal)
        col (db/get-column db-val col-id)
        task-count (state/column-task-count db-val col-id)
        other-cols (remove #(= col-id (:id %)) (db/list-columns db-val))]
    (ui/confirm-dialog
     {:testid "delete-col-modal"
      :title (str "列「" (or (:name col) col-id) "」を削除")
      :body (if (pos? task-count)
              (str "この列には " task-count " 件のタスクがあります。移動先の列を選択してから削除してください。")
              "この空の列を削除します。")
      :extra (when (and (pos? task-count) (seq other-cols))
               [:div
                [:label {:class ["block" "text-xs" "text-zinc-400" "mb-1"]} "移動先の列（必須）"]
                (into [:select {:data-testid "select-migrate-col"
                                :value (or (:target-col-id modal) "")
                                :on {:change [[:modal/set-delete-col-target :event/target-value]]}
                                :class (conj ui/select-cls "w-full")}]
                      (mapv #(render-col-option (or (:target-col-id modal) "") %) other-cols))])
      :error-testid "delete-col-error"
      :error (:error modal)
      :cancel-testid "btn-cancel-delete-col"
      :confirm-testid "btn-confirm-delete-col"
      :confirm-label (if (pos? task-count) "移送して削除" "削除を確定")
      :on-confirm [:modal/confirm-delete-column]})))

(defn- render-delete-label-modal [db-val modal]
  (let [lid (:label-id modal)
        lbl (db/get-label db-val lid)
        usage (state/label-usage-count db-val lid)]
    (ui/confirm-dialog
     {:testid "delete-label-modal"
      :title (str "「" (or (:name lbl) lid) "」を削除しますか？")
      :body (str usage " 件のタスクおよびアクティブフィルタから解除されます。")
      :error-testid "delete-label-error"
      :error (:error modal)
      :cancel-testid "btn-cancel-delete-label"
      :confirm-testid "btn-confirm-delete-label"
      :confirm-label "削除確定"
      :on-confirm [:modal/confirm-delete-label]})))

(def ^:private modal-renderers
  {:task          render-task-modal
   :delete-task   render-delete-task-modal
   :column        render-column-modal
   :delete-column render-delete-column-modal
   :delete-label  render-delete-label-modal})

(defn render
  "Renders active modal hiccup (or nil) for the given state."
  [state]
  (when-let [modal (:modal state)]
    (when-let [render-fn (get modal-renderers (:type modal))]
      [:div {:class ["fixed" "inset-0" "z-50" "flex" "items-center" "justify-center"
                     "p-4" "bg-black/70" "backdrop-blur-sm"]}
       (render-fn (:db state) modal)])))
