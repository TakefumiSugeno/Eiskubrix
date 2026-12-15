(ns eiskubrix.shared.smoke)

(defn clamp-score
  "Clamps a finite numeric score into [0, 100]; normalizes -0 to 0; returns nil for non-finite inputs."
  [v]
  (when (and (number? v) (js/Number.isFinite v))
    (let [clamped (-> v (max 0) (min 100))]
      (if (zero? clamped) 0 clamped))))
