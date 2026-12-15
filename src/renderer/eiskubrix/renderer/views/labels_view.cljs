(ns eiskubrix.renderer.views.labels-view
  "Replicant hiccup view for label management."
  (:require [eiskubrix.renderer.state :as state]
            [eiskubrix.renderer.views.ui :as ui]
            [eiskubrix.shared.db :as db]
            [eiskubrix.shared.schema :as schema]))

(defn- render-label-item [db-val lbl]
  (let [lid (:id lbl)
        usage (state/label-usage-count db-val lid)]
    [:div {:key lid
           :data-testid (str "label-item-" lid)
           :class ["flex" "items-center" "justify-between" "gap-3"
                   "px-3" "py-2" "rounded-xl" "bg-white/5" "border" "border-white/10"]}
     [:div {:class ["flex" "items-center" "gap-2.5" "min-w-0"]}
      [:span {:class ["w-2.5" "h-2.5" "rounded-full" "shrink-0"]
              :style {:background-color (:color lbl)}}]
      [:span {:class ["text-xs" "font-medium" "text-zinc-100" "truncate"]} (:name lbl)]
      [:span {:class ["text-[11px]" "font-mono" "text-zinc-400"]} (:color lbl)]
      [:span {:class ["text-[11px]" "font-mono" "text-zinc-500"]} (str usage " tasks")]]
     [:div {:class ["flex" "items-center" "gap-1.5"]}
      [:button {:type "button"
                :data-testid (str "btn-label-edit-" lid)
                :on {:click [[:label-form/edit lid]]}
                :class ["px-2.5" "py-1" "rounded-md" "text-xs" "bg-white/5"
                        "border" "border-white/10" "text-zinc-200" "hover:bg-white/10" "cursor-pointer"]}
       "編集"]
      [:button {:type "button"
                :data-testid (str "btn-label-delete-" lid)
                :on {:click [[:modal/open-delete-label lid]]}
                :class ["px-2.5" "py-1" "rounded-md" "text-xs" "bg-rose-500/15"
                        "border" "border-rose-500/35" "text-rose-200" "hover:bg-rose-500/25" "cursor-pointer"]}
       "削除"]]]))

(defn render
  "Renders the label management view hiccup for the given state."
  [state]
  (let [db-val (:db state)
        labels (db/list-labels db-val)
        form (:label-form state)
        editing? (= :edit (:mode form))
        picker-val (if (schema/valid-hex-color? (:color form)) (:color form) "#38bdf8")]
    [:section {:data-testid "labels-view" :class ["flex" "flex-col" "gap-4"]}
     [:div {:class ["flex" "items-center" "justify-between" "gap-3"]}
      [:h2 {:class ["text-lg" "font-semibold" "tracking-tight" "text-zinc-50"]} "ラベル管理"]
      [:button {:type "button"
                :on {:click [[:nav/set-view :list]]}
                :class ui/btn-secondary}
       "← 戻る"]]

     [:div {:class ["max-w-2xl" "w-full" "mx-auto" "p-6" "rounded-2xl"
                    "bg-zinc-900/75" "border" "border-white/10" "shadow-2xl" "flex" "flex-col" "gap-5"]}
      [:form {:on {:submit [[:label-form/submit]]}
              :class ["flex" "flex-col" "gap-3" "pb-4" "border-b" "border-white/10"]}
       [:h3 {:class ["text-sm" "font-semibold" "text-zinc-100"]}
        (if editing? "ラベルを編集" "新しいラベルを追加")]
       [:div {:class ["flex" "items-center" "gap-2" "flex-wrap"]}
        [:input {:data-testid "input-label-name"
                 :type "text"
                 :value (:name form)
                 :placeholder "ラベル名 (1〜30文字)"
                 :on {:input [[:label-form/set-field :name :event/target-value]]}
                 :class ["flex-1" "min-w-[180px]" "bg-obsidian/80" "text-zinc-100"
                         "border" "border-white/10" "rounded-lg" "px-3" "py-1.5" "text-xs"
                         "focus:outline-none" "focus:border-cyan-400/60"]}]
        [:input {:type "color"
                 :aria-label "カラーピッカー"
                 :value picker-val
                 :on {:input [[:label-form/set-field :color :event/target-value]]}
                 :class ["w-9" "h-8" "rounded-md" "bg-transparent" "border" "border-white/10" "cursor-pointer"]}]
        [:input {:data-testid "input-label-color"
                 :type "text"
                 :value (:color form)
                 :placeholder "#RRGGBB"
                 :on {:input [[:label-form/set-field :color :event/target-value]]}
                 :class ["w-24" "bg-obsidian/80" "text-zinc-100" "font-mono"
                         "border" "border-white/10" "rounded-lg" "px-2.5" "py-1.5" "text-xs"
                         "focus:outline-none" "focus:border-cyan-400/60"]}]
        [:button {:type "submit"
                  :data-testid "btn-label-submit"
                  :class ui/btn-primary}
         (if editing? "更新" "作成")]
        (when editing?
          [:button {:type "button"
                    :data-testid "btn-label-cancel"
                    :on {:click [[:label-form/cancel]]}
                    :class ui/btn-secondary}
           "キャンセル"])]
       (ui/error-box "label-form-error" (:error form))
       [:div {:class ["text-[11px]" "text-zinc-500"]}
        "名称は重複不可（1〜30文字）、色は #RRGGBB 形式で指定できます。"]]

      (if (empty? labels)
        [:div {:data-testid "labels-zero-state"
               :class ["py-6" "text-center" "flex" "flex-col" "gap-1.5"]}
         [:div {:class ["text-sm" "font-medium" "text-zinc-200"]} "色付きラベルでタスクを分類"]
         [:p {:class ["text-xs" "text-zinc-400"]}
          "まだラベルはありません。上のフォームから名称とカラーを指定して作成できます。"]]
        (into [:div {:class ["flex" "flex-col" "gap-2"]}
               [:h4 {:class ["text-xs" "font-semibold" "text-zinc-400" "uppercase" "tracking-wider"]}
                (str "登録済みラベル (" (count labels) ")")]]
              (mapv #(render-label-item db-val %) labels)))]]))
