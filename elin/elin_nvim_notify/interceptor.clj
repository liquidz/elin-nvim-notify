(ns elin-nvim-notify.interceptor
  (:require
   [elin-nvim-notify.core :as core]
   [clojure.core.async :as async]
   [elin.constant.interceptor :as e.c.interceptor]
   [elin.constant.nrepl :as e.c.nrepl]
   [elin.util.id :as e.u.id]
   [elin.util.nrepl :as e.u.nrepl]
   [exoscale.interceptor :as ix]))

(def progress
  "Interceptor to show progress popup on nREPL request."
  (let [target-ops #{e.c.nrepl/eval-op
                     e.c.nrepl/load-file-op
                     e.c.nrepl/test-var-query-op
                     e.c.nrepl/reload-op
                     e.c.nrepl/reload-all-op
                     e.c.nrepl/info-op}
        channel-store (atom {})]
    {:kind e.c.interceptor/nrepl
     :enter (-> (fn [{:as ctx :component/keys [host] :keys [request]}]
                  (let [timeout-ch (async/timeout 300)
                        result-ch (async/promise-chan)
                        ctx (if (contains? (:request ctx) :id)
                              ctx
                              (assoc-in ctx [:request :id] (e.u.id/next-id)))
                        id (get-in ctx [:request :id])]
                    (swap! channel-store assoc id {:result-ch result-ch
                                                   :timeouted false})

                    (async/go
                      (async/<! timeout-ch))
                    (async/go
                      (let [[_ ch] (async/alts! [timeout-ch result-ch])]
                        (if (= timeout-ch ch)
                          (let [text (e.u.nrepl/progress-text (:op request))
                                notify-id (async/<! (core/notify-open host text {:timeout false}))]
                            (swap! channel-store update id #(assoc %
                                                                   :timeouted true
                                                                   :notify-id notify-id)))
                          (async/close! timeout-ch))))

                    ctx))
                (ix/when #(contains? target-ops (get-in % [:request :op]))))
     :leave (-> (fn [{:component/keys [host] :keys [response]}]
                  (when-let [id (:id (e.u.nrepl/merge-messages response))]
                    (let [{:keys [result-ch timeouted notify-id]} (get @channel-store id)]
                      (async/put! result-ch true)
                      (when timeouted
                        (core/notify-close host notify-id)))
                    (swap! channel-store dissoc id)))
                (ix/when #(contains? target-ops (get-in % [:request :op])))
                (ix/discard))}))
