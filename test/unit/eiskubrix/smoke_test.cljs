(ns eiskubrix.smoke-test
  (:require [cljs.test :refer [deftest is testing]]
            [eiskubrix.shared.smoke :as smoke]))

(deftest clamp-score-boundary-test
  (testing "clamps finite numeric values into [0, 100] and normalizes -0"
    (is (= 0 (smoke/clamp-score -1)))
    (is (= 0 (smoke/clamp-score 0)))
    (is (js/Object.is 0 (smoke/clamp-score -0.0)))
    (is (= 50 (smoke/clamp-score 50)))
    (is (= 100 (smoke/clamp-score 100)))
    (is (= 100 (smoke/clamp-score 101))))
  (testing "returns nil for non-finite, nil, undefined, or non-numeric values"
    (is (nil? (smoke/clamp-score js/NaN)))
    (is (nil? (smoke/clamp-score js/Infinity)))
    (is (nil? (smoke/clamp-score (- js/Infinity))))
    (is (nil? (smoke/clamp-score nil)))
    (is (nil? (smoke/clamp-score js/undefined)))
    (is (nil? (smoke/clamp-score "50")))))
