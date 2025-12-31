(ns elin-nvim-notify.core
  (:require
   [clojure.core.async :as async]
   [elin.protocol.rpc :as e.p.rpc]))

(defn notify-open
  [host text & [opt]]
  (let [opt-text (str (when (false? (:timeout opt))
                        "timeout = false,"))
        lua-code (format "require('notify')('%s', 'info', {%s}).id" text opt-text)]
    (async/go
      (:result (async/<! (e.p.rpc/call-function host "luaeval" [lua-code]))))))

(defn notify-close
  [host notify-id]
  (let [lua-code (format "require('notify')('', 'info', {timeout = 1, replace = {id = %s}})" notify-id)]
    (e.p.rpc/notify-function host "luaeval" [lua-code])))
