(ns eiskubrix.test-runner
  (:require [cljs.test :as t]
            ["fs" :as fs]
            ["path" :as path]
            [eiskubrix.smoke-test]
            [eiskubrix.shared-codec-test]
            [eiskubrix.shared-domain-test]
            [eiskubrix.main-storage-ipc-test]
            [eiskubrix.renderer-ui-test]))

(defonce results-atom (atom []))
(defonce current-var (atom nil))
(defonce current-issues (atom []))
(defonce current-start (atom 0))

(defn- escape-xml [s]
  (-> (str s)
      (.replace (js/RegExp. "[\\u0000-\\u0008\\u000B\\u000C\\u000E-\\u001F\\uFFFE\\uFFFF]" "g") "")
      (.replace (js/RegExp. "&" "g") "&amp;")
      (.replace (js/RegExp. "<" "g") "&lt;")
      (.replace (js/RegExp. ">" "g") "&gt;")
      (.replace (js/RegExp. "\"" "g") "&quot;")
      (.replace (js/RegExp. "'" "g") "&apos;")))

(defmethod t/report [::junit :begin-test-var] [m]
  (reset! current-var (:var m))
  (reset! current-issues [])
  (reset! current-start (.now js/Date)))

(defmethod t/report [::junit :pass] [_m]
  (t/inc-report-counter! :pass))

(defmethod t/report [::junit :fail] [m]
  (t/inc-report-counter! :fail)
  (let [msg (str (when (:message m) (str (:message m) ": "))
                 "expected " (pr-str (:expected m))
                 ", actual " (pr-str (:actual m)))]
    (swap! current-issues conj {:type :fail :message msg})
    (js/console.error "FAIL in" (str @current-var) "-" msg)))

(defmethod t/report [::junit :error] [m]
  (t/inc-report-counter! :error)
  (let [msg (str (when (:message m) (str (:message m) ": "))
                 (pr-str (:actual m)))]
    (swap! current-issues conj {:type :error :message msg})
    (js/console.error "ERROR in" (str @current-var) "-" msg)))

(defmethod t/report [::junit :end-test-var] [_m]
  (let [meta-map (meta @current-var)
        elapsed (/ (- (.now js/Date) @current-start) 1000.0)]
    (swap! results-atom conj
           {:classname (str (:ns meta-map))
            :name (str (:name meta-map))
            :time elapsed
            :issues @current-issues})))

(defn- write-junit-xml! [out-path cases]
  (let [total (count cases)
        failures (count (filter #(some (fn [i] (= :fail (:type i))) (:issues %)) cases))
        errors (count (filter #(some (fn [i] (= :error (:type i))) (:issues %)) cases))
        header (str "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                    "<testsuites>\n"
                    "  <testsuite name=\"eiskubrix-cljs\" tests=\"" total
                    "\" failures=\"" failures "\" errors=\"" errors "\" skipped=\"0\">\n")
        body (apply str
                    (for [{:keys [classname name time issues]} cases]
                      (if (empty? issues)
                        (str "    <testcase classname=\"" (escape-xml classname)
                             "\" name=\"" (escape-xml name)
                             "\" time=\"" (.toFixed time 4) "\"/>\n")
                        (str "    <testcase classname=\"" (escape-xml classname)
                             "\" name=\"" (escape-xml name)
                             "\" time=\"" (.toFixed time 4) "\">\n"
                             (apply str
                                    (for [issue issues]
                                      (let [tag (if (= :error (:type issue)) "error" "failure")]
                                        (str "      <" tag " message=\""
                                             (escape-xml (:message issue)) "\"/>\n"))))
                             "    </testcase>\n"))))
        footer "  </testsuite>\n</testsuites>\n"
        dir (path/dirname out-path)]
    (fs/mkdirSync dir #js {:recursive true})
    (fs/writeFileSync out-path (str header body footer) "utf8")))

(defmethod t/report [::junit :end-run-tests] [m]
  (let [cases @results-atom
        out-path (path/resolve "test/TestResults/cljs-junit.xml")]
    (write-junit-xml! out-path cases)
    (js/console.log (str "CLJS Tests: " (count cases) " tests, "
                         (:pass m) " assertions passed, "
                         (:fail m) " failed, " (:error m) " errors."))
    (when (or (zero? (count cases)) (not (t/successful? m)))
      (.exit js/process 1))))

(defn main [& _args]
  (reset! results-atom [])
  (let [env (assoc (t/empty-env) :reporter ::junit)]
    (t/run-tests env
                 'eiskubrix.smoke-test
                 'eiskubrix.shared-codec-test
                 'eiskubrix.shared-domain-test
                 'eiskubrix.main-storage-ipc-test
                 'eiskubrix.renderer-ui-test)))
