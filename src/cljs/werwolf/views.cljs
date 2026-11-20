(ns werwolf.views
  "The UI. Every affordance is rendered from `:actions`, `:targets` and `:arity`,
   which the server computed with the engine's own legal-actions/legal-targets.

   That is not a shortcut, it is the design: this file contains no rule about who
   may do what. There is no `(when (= :night phase) ...)` deciding whether the
   Seherin may look at somebody — if the server offered `:seherin-inspect` with a
   list of targets, the buttons appear; if it did not, they cannot. Amor's pair is
   handled by reading `:arity` rather than by naming Amor, so the next
   two-target role needs no change here either.

   Three things this file is deliberately loud about, because a first playtest
   found all three:

   * **Who you are.** Your role, what it does, and your own card are the first
     thing on screen — not a line of small text in a sidebar.
   * **What clicking does.** Choosing a target is an explicit mode with a prompt
     and a cancel, not a small tick that appears somewhere.
   * **What just happened.** The Chronik is a column of its own, newest first,
     colour-coded by consequence. A log where a death and a reconnect look the
     same is a log nobody reads."
  (:require ["uqr" :refer [encode]]
            [clojure.string :as str]
            [re-frame.core :as rf]
            [reagent.core :as r]
            [werwolf.build-info :as build-info]
            [werwolf.engine.roles :as roles]
            [werwolf.events :as ev]
            [werwolf.i18n.core :as i18n]
            [werwolf.i18n.recap :as recap]
            [werwolf.proto :as proto]
            [werwolf.subs :as sub]))

;; --------------------------------------------------------------- language ---
;;
;; Each of these derefs the locale subscription, so a component that renders text
;; re-renders when the player switches language. That is the whole reason they
;; are functions rather than a value threaded down from `app`.

(defn- lc [] @(rf/subscribe [::sub/locale]))
(defn- t [k & args] (apply i18n/t (lc) k args))
(defn- phase-name [p] (i18n/phase-name (lc) p))
(defn- role-name [r] (i18n/role-name (lc) r))
(defn- role-desc [r] (i18n/role-desc (lc) r))
(defn- action-name [a] (i18n/action-name (lc) a))

;; ------------------------------------------------------------------ pieces ---

(defn- btn
  ([label on-click] (btn label on-click {}))
  ([label on-click {:keys [tone disabled? testid]}]
   [:button {:class (str "px-3 py-2 rounded-lg text-sm font-semibold transition "
                         "disabled:opacity-40 disabled:cursor-not-allowed "
                         (case tone
                           :danger "bg-rose-700 hover:bg-rose-600 text-white "
                           ;; On a red banner, where a red button would vanish.
                           :inverse "bg-white hover:bg-rose-50 text-rose-700 "
                           :ghost  "bg-slate-700 hover:bg-slate-600 text-slate-100 "
                           :armed  "bg-amber-500 hover:bg-amber-400 text-slate-900 ring-2 ring-amber-300 "
                           :quiet  "bg-transparent border border-slate-600 hover:bg-slate-800 text-slate-300 "
                           "bg-indigo-600 hover:bg-indigo-500 text-white "))
             :disabled (boolean disabled?)
             :data-testid testid
             :on-click on-click}
    label]))

(defn- field
  "A text input that is UNCONTROLLED: React is never given a `:value`, so it never
   writes one back into the element.

   That is the fix for the Android bug, and the third attempt at it. The reported
   symptom was typing `Greta`, accepting the keyboard's suggestion, and getting
   `GrGrGreta`.

   The mechanism, finally pinned down with a DevTools-Protocol test that drives a
   REAL composing region (`Input.imeSetComposition`) rather than dispatching
   synthetic CompositionEvents, which cannot reproduce it:

   Writing `node.value` while a composition is active COMMITS the composing text
   early. The next composition then starts after it and appends. So it does not
   matter whether the value React writes is stale or perfectly correct — the write
   itself is the bug. An earlier version of this component kept a synchronous local
   draft so the value would always match, and it still failed: the test produced
   `GGrGreGreta`.

   And the write is not even provoked by typing. `::ev/tick` re-renders the whole
   app every 500 ms to move the countdown, which is enough on its own to land a
   reconciliation in the middle of a word.

   So the DOM owns the text. app-db is fed one way, from `:on-change`, and stays
   the thing Enter and the send buttons read. The only writes back into the element
   are PROGRAMMATIC ones — `::ev/form-put` filling in a tapped room code, or
   clearing the chat box after a send — applied imperatively in
   `:component-did-update` when the generation counter moves. Comparing generations
   rather than values is what keeps ordinary typing from counting as a write: the
   value legitimately differs from app-db for a tick, which is where this started."
  [_k _placeholder & _opts]
  (let [node  (atom nil)
        ;; Plain atoms, not ratoms: these must not make the component reactive.
        ;; `:want` is recorded during render and applied after it.
        want  (atom {:gen nil :value ""})
        seen  (atom {:gen nil})]
    (r/create-class
     {:display-name "werwolf-field"

      :component-did-update
      (fn [_this _]
        (let [{:keys [gen value]} @want]
          (when (and @node (not= gen (:gen @seen)))
            (reset! seen {:gen gen})
            ;; Only reached for a programmatic write, so clobbering whatever is in
            ;; the element is the intent rather than a side effect.
            (set! (.-value @node) (or value "")))))

      :reagent-render
      (fn [k placeholder & [{:keys [on-enter maxlength testid disabled?]}]]
        (let [committed @(rf/subscribe [::sub/form-field k])
              gen       @(rf/subscribe [::sub/form-gen k])]
          (reset! want {:gen gen :value committed})
          ;; Seed `seen` on the first render so mounting is not mistaken for a
          ;; programmatic write on the next update.
          (when (nil? (:gen @seen)) (reset! seen {:gen gen}))
          [:input {:class "w-full px-3 py-2 rounded-lg bg-slate-800 border border-slate-700
                           focus:border-indigo-500 outline-none text-slate-100
                           disabled:opacity-50 disabled:cursor-not-allowed"
                   ;; :default-value, never :value — React applies it on mount and
                   ;; then leaves the element alone, which is the entire point.
                   :default-value committed
                   :ref (fn [el] (reset! node el))
                   :placeholder placeholder
                   :data-testid testid
                   :disabled (boolean disabled?)
                   :maxLength (or maxlength 24)
                   :on-change (fn [e] (rf/dispatch [::ev/form-set k (.. e -target -value)]))
                   :on-key-down #(when (and on-enter (= "Enter" (.-key %)))
                                   (rf/dispatch on-enter))}]))})))

(defn- pill [label tone]
  ;; Never wider than its card: a badge that spilt over read as broken
  ;; layout. It wraps between words instead.
  [:span {:class (str "inline-block max-w-full align-top [overflow-wrap:anywhere] px-1.5 py-0.5 rounded "
                      "text-[10px] font-bold uppercase tracking-wide "
                      (case tone
                        :dead    "bg-rose-950 text-rose-300 "
                        :absent  "bg-amber-950 text-amber-300 "
                        :host    "bg-violet-800 text-violet-100 "
                        :role    "bg-emerald-900 text-emerald-200 "
                        :votes   "bg-slate-600 text-slate-100 "
                        :lover   "bg-pink-900 text-pink-200 "
                        :mayor   "bg-amber-700 text-amber-50 "
                        :voice   "bg-sky-900 text-sky-200 "
                        :mine    "bg-amber-500 text-slate-900 "
                        "bg-slate-700 text-slate-200 "))}
   label])

(defn- language-switch
  "Switch language at any time, in or out of a game.

   Sent as a command once seated, so the locale is per-player game state on the
   server — it survives a reload, follows you to another device, and is what
   makes a mixed-locale room work: two people reading the same room in different
   languages, which is the entire reason the wire carries structured events
   instead of sentences."
  []
  (let [current (lc)]
    [:div {:class "flex gap-1"}
     (for [loc i18n/locales]
       ^{:key (str loc)}
       [:button {:class (str "px-2 py-1 rounded text-xs font-semibold transition "
                             (if (= loc current)
                               "bg-indigo-600 text-white "
                               "bg-slate-800 text-slate-400 hover:text-slate-100 "))
                 :on-click #(rf/dispatch [::ev/set-locale loc])}
        (i18n/locale-name loc)])]))

(defn- sound-switch
  "The phase chime, on or off. Beside the language because it is the same kind
   of thing — how this device presents the game, not part of it — and small,
   because it is set once and forgotten."
  []
  (let [on? @(rf/subscribe [::sub/sound-on?])
        ;; On, but silent until the page is tapped: said on the bell too, so
        ;; "on" is never a promise the phone does not keep.
        waiting? @(rf/subscribe [::sub/sound-waiting?])
        label (t (cond waiting? :sound/waiting on? :sound/turn-off :else :sound/turn-on))]
    [:button {:class "relative px-2 py-1 rounded text-xs bg-slate-800 hover:bg-slate-700 transition"
              :title label
              :aria-label label
              :aria-pressed (boolean on?)
              :data-testid "sound-switch"
              :on-click #(rf/dispatch [::ev/toggle-sound])}
     (if on? "🔔" "🔕")
     (when waiting?
       [:span {:class "absolute -top-0.5 -right-0.5 w-2 h-2 rounded-full bg-amber-400"
               :aria-hidden true}])]))

(defn- connection-banner []
  (let [status @(rf/subscribe [::sub/conn-status])]
    (when (not= :connected status)
      [:div {:class "bg-amber-900/80 text-amber-100 px-4 py-2 text-sm text-center"}
       (t (keyword "conn" (name status)))])))

(defn- update-banner
  "A deploy went by while this tab was open. Offered, not forced: see
   subs/update-available?."
  []
  (when @(rf/subscribe [::sub/update-available?])
    [:div {:class "bg-sky-900/80 text-sky-100 px-4 py-2 text-sm flex items-center justify-between gap-3"}
     [:span (t :update/available)]
     [:span {:class "flex items-center gap-2 shrink-0"}
      [:button {:class "px-3 py-1 rounded bg-sky-700 hover:bg-sky-600 text-sky-50"
                :on-click #(rf/dispatch [::ev/reload-app])}
       (t :update/reload)]
      [:button {:class "px-2 opacity-70 hover:opacity-100"
                :on-click #(rf/dispatch [::ev/dismiss-update])} "×"]]]))

(defn- error-banner []
  (when-let [code @(rf/subscribe [::sub/error])]
    [:div {:class "bg-rose-900/90 text-rose-50 px-4 py-2 text-sm flex justify-between"}
     [:span (t (keyword "error" (name code)))]
     [:button {:class "px-2 opacity-70 hover:opacity-100"
               :on-click #(rf/dispatch [::ev/dismiss-error])} "×"]]))

;; ----------------------------------------------------------------- landing ---

(defn- open-rooms
  "The lobbies you could walk into, so nobody has to read a code off someone
   else's phone. Only rooms with a free seat are listed — the server decides
   that, since a game in progress cannot be joined at all."
  []
  (let [rooms @(rf/subscribe [::sub/rooms])
        pending? @(rf/subscribe [::sub/seat-pending?])]
    [:div {:class "space-y-2"}
     [:div {:class "flex items-baseline justify-between"}
      [:span {:class "text-sm text-slate-400"} (t :landing/open-rooms)]
      [:button {:class "text-xs text-slate-500 hover:text-slate-200 underline"
                :on-click #(rf/dispatch [::ev/refresh-rooms])}
       (t :landing/refresh)]]
     (if (empty? rooms)
       [:p {:class "text-sm text-slate-600"} (t :landing/no-rooms)]
       [:div {:class "space-y-2"}
        (for [{:keys [room-id host players max-players locked?]} rooms]
          ^{:key room-id}
          [:button {:class "w-full flex items-center justify-between gap-3 px-3 py-3
                            rounded-lg bg-slate-800 border border-slate-700
                            hover:border-indigo-500 hover:bg-slate-700 transition text-left
                            disabled:opacity-40 disabled:cursor-not-allowed"
                    :disabled pending?
                    :on-click #(rf/dispatch [::ev/join-listed room-id locked?])}
           [:div {:class "min-w-0"}
            [:div {:class "flex items-center gap-2"}
             [:span {:class "font-mono text-lg tracking-[0.2em] text-indigo-300"} room-id]
             ;; Listed all the same: the lock keeps strangers out, and hiding
             ;; the room would mostly keep friends from finding it.
             (when locked?
               [:span {:title (t :landing/locked) :aria-label (t :landing/locked)
                       :data-testid "room-locked"}
                "🔒"])]
            (when host
              [:div {:class "text-xs text-slate-400 truncate"} host])]
           [:span {:class "shrink-0 text-xs text-slate-400"}
            (str players " / " max-players)]])])]))

(def ^:private guide-teams
  "The roles as a newcomer meets them: the pack, then the village. From the
   registry, so a new role turns up here without anybody remembering to add
   it, in the order the lobby's menu lists them."
  (let [ids (conj roles/special-ids roles/villager)]
    [[:werewolf (filterv #(= :werewolf (roles/team-of %)) ids)]
     [:village  (filterv #(= :village (roles/team-of %)) ids)]]))

(defn- how-to-play
  "For somebody who has never played: what the game is, how a round goes, who
   wins, and every card. Folded away, so the two fields the regulars came for
   stay at the top; the page's job is still getting people into a room."
  []
  [:details {:class "rounded-xl border border-slate-700 bg-slate-900/60 group"
             :data-testid "how-to-play"}
   [:summary {:class "cursor-pointer select-none px-4 py-3 font-semibold text-slate-200
                      list-none flex items-center justify-between"}
    [:span (str "📖 " (t :guide/title))]
    [:span {:class "text-slate-500 transition group-open:rotate-90" :aria-hidden true} "›"]]
   [:div {:class "px-4 pb-4 space-y-4 text-sm text-slate-300 leading-relaxed"}
    [:p (t :guide/intro)]
    (for [[k icon] [[:night "🌙"] [:day "☀️"] [:win "🏆"]]]
      ^{:key k}
      [:div
       [:h3 {:class "font-semibold text-slate-100"} (str icon " " (t (keyword "guide" (str (name k) "-title"))))]
       [:p (t (keyword "guide" (name k)))]])
    [:div {:class "space-y-3"}
     [:h3 {:class "font-semibold text-slate-100"} (str "🃏 " (t :guide/roles-title))]
     (for [[team ids] guide-teams]
       ^{:key (str team)}
       [:div {:class "space-y-2"}
        [:div {:class "text-xs uppercase tracking-wide text-slate-500"}
         (t (keyword "guide" (str "team-" (name team))))]
        [:ul {:class "space-y-2"}
         (for [r ids]
           ^{:key (str r)}
           [:li {:class "flex gap-2"}
            [:span {:class "text-lg leading-none shrink-0" :aria-hidden true} (i18n/icon-of r)]
            [:div
             [:span {:class "font-semibold text-slate-100"} (role-name r)]
             [:div {:class "text-slate-400"} (role-desc r)]]])]])
     [:div {:class "flex gap-2"}
      [:span {:class "text-lg leading-none shrink-0" :aria-hidden true} "🎖"]
      [:div
       [:span {:class "font-semibold text-slate-100"} (t :guide/mayor-title)]
       [:div {:class "text-slate-400"} (t :guide/mayor)]]]]
    [:p {:class "text-slate-400"} (t :guide/table)]]])

(declare qr-code invite-link)

(defn- notice-line
  "A word on arriving here, when there is one to say: you left the game."
  []
  (when-let [n @(rf/subscribe [::sub/notice])]
    [:div {:class "flex items-center justify-between gap-2 rounded-lg border border-slate-700
                   bg-slate-900/70 px-3 py-2 text-sm text-slate-300"
           :data-testid "notice"}
     [:span (t (keyword "notice" (name n)))]
     [:button {:class "px-1 text-slate-500 hover:text-slate-200" :aria-label "×"
               :on-click #(rf/dispatch [::ev/dismiss-notice])} "×"]]))

(defn landing []
  ;; Greyed out while a create or join is unanswered. The events already drop a
  ;; second tap; this is so the first one visibly took.
  (let [pending? @(rf/subscribe [::sub/seat-pending?])
        ask-password? @(rf/subscribe [::sub/join-password?])
        invited @(rf/subscribe [::sub/invited])
        not-open? (and invited @(rf/subscribe [::sub/rooms-loaded?])
                       (not-any? #(= invited (:room-id %)) @(rf/subscribe [::sub/rooms])))]
    (if invited
      ;; Arrived by a shared link: one name and one tap, the rest of the page
      ;; a tap further away for whoever wanted something else.
      [:div {:class "max-w-sm mx-auto mt-16 space-y-6" :data-testid "invited"}
       [:div {:class "flex justify-center"} [language-switch]]
       [:h1 {:class "text-3xl font-bold text-center"} (t :app/title)]
       [:p {:class "text-center text-slate-300"}
        (t :landing/invited) " "
        [:span {:class "font-mono tracking-widest text-indigo-300"} invited]]
       ;; Before anybody types a name: a room that is not open — running
       ;; already, or gone — said so only after the tap. Still joinable by
       ;; hand, since the list can lag behind a room just opened.
       (when not-open?
         [:p {:class "text-center text-sm text-amber-300" :data-testid "invite-not-open"}
          (t :landing/invite-not-open)])
       [:div {:class "space-y-3"}
        [field :name (t :landing/name) {:on-enter [::ev/join-room]}]
        (when ask-password?
          [field :join-password (t :landing/join-password)
           {:on-enter [::ev/join-room] :maxlength 64 :testid "join-password"}])
        [:button {:class "w-full px-4 py-3 rounded-xl text-base font-bold bg-indigo-600 hover:bg-indigo-500 text-white
                          disabled:opacity-40"
                  :disabled pending?
                  :on-click #(rf/dispatch [::ev/join-room])}
         ;; Having been told it is not open, the tap is an attempt — and the
         ;; refusal that may follow reads as its answer, not as news.
         (t (if not-open? :landing/join-anyway :landing/join))]]
       [:button {:class "w-full text-sm text-slate-500 hover:text-slate-200 underline"
                 :on-click #(rf/dispatch [::ev/dismiss-invite])}
        (t :landing/not-invited)]
       ;; To pass the invitation on to whoever sits next to you.
       [:div {:class "flex justify-center"} [qr-code (invite-link invited)]]
       [how-to-play]]
    [:div {:class "max-w-sm mx-auto mt-16 space-y-8"}
     [:div {:class "flex justify-center"} [language-switch]]
     [:h1 {:class "text-3xl font-bold text-center"} (t :app/title)]
     [notice-line]
     [:div {:class "space-y-3"}
      [field :name (t :landing/name)]
      ;; A plain text field, not type=password. The word is read out at the
      ;; table like the room code, so hiding it from the person typing protects
      ;; nothing and turns a typo on a phone keyboard into a mystery.
      [field :room-password (t :landing/password)
       {:maxlength 64 :testid "create-password" :on-enter [::ev/create-room]}]
      [btn (t :landing/create) #(rf/dispatch [::ev/create-room]) {:disabled? pending?}]]
     [:div {:class "text-center text-slate-500 text-sm"} (t :landing/or)]
     ;; The list first, the code field under it: typing a code is now the
     ;; fallback for a room the list cannot show, not the normal way in.
     [open-rooms]
     [:div {:class "space-y-3"}
      [field :code (t :landing/code) {:on-enter [::ev/join-room] :maxlength 4}]
      ;; Only once a room has turned out to want one — tapped as locked in the
      ;; list, or refused for the want of it — so the ordinary join stays two
      ;; fields long.
      (when ask-password?
        [field :join-password (t :landing/join-password)
         {:on-enter [::ev/join-room] :maxlength 64 :testid "join-password"}])
      [btn (t :landing/join) #(rf/dispatch [::ev/join-room])
       {:tone :ghost :disabled? pending?}]]
     [how-to-play]
     ;; Which build is running: the first question when a friend reports a bug.
     [:div {:class "text-center text-xs text-slate-600" :data-testid "app-version"}
      (let [{:keys [version commit]} @(rf/subscribe [::sub/build])]
        (str "v" (or version build-info/version) (when commit (str " · " commit))))]])))

;; ---------------------------------------------------------------- targeting ---
;;
;; A pending action lives in the form map as {:action a :picks [ids]}. Arity
;; comes from the view, so this code never mentions a role by name.

(defn- pending [] @(rf/subscribe [::sub/pending]))

(defn- arm! [action]
  (rf/dispatch [::ev/form-set :pending {:action action :picks []}]))

(defn- disarm! []
  (rf/dispatch [::ev/form-set :pending nil]))

(def ^:private confirm-first
  "Moves that cost somebody their life and cannot be taken back: they wait
   for a second tap after the pick. One mis-tap on a crowded board used to
   poison the wrong player. The day's vote is not here — it can be changed
   until everybody has voted. The pack's vote can be changed too, until the
   wolves agree, and stays here all the same: the tap that completes the
   agreement ends the turn on the spot, with no second chance for anybody."
  #{:hexe-poison :jaeger-shoot :weisser-kill :werewolf-vote})

(defn- fire! [action picks]
  (rf/dispatch (if (= 2 (count picks))
                 [::ev/act-pair action (first picks) (second picks)]
                 [::ev/act action (first picks)]))
  (disarm!))

(defn- tap-action
  "The move a tap on a card makes when nothing is armed: the one move on offer
   that needs a player, if there is exactly one. The day's vote, the
   Seherin's look, the pack's choice — each used to be a button to arm first
   and a card to tap second, and the button was the step people missed.
   Read from what the server offered, so it names no role: with two such
   moves, the Hexe's potions, a tap could mean either and does nothing."
  []
  (let [targets @(rf/subscribe [::sub/targets])
        aimed (filter #(seq (get targets %)) (sub/player-moves @(rf/subscribe [::sub/actions])))]
    (when (= 1 (count aimed)) (first aimed))))

(defn- pick!
  "Add a target to `action`, and fire once enough are chosen.

   For a two-target action the command carries :a and :b, which is the shape the
   engine has always wanted — it was the wire schema that lacked them, and
   because that schema is closed, Amor was not degraded but unplayable."
  [action id]
  (let [{armed :action :keys [picks confirm?]} (pending)
        arity (get @(rf/subscribe [::sub/arity]) action 1)
        ;; Tapping another card while asked to confirm is choosing again, and
        ;; so is a tap for a move other than the armed one.
        picks' (conj (if (or confirm? (not= armed action)) [] (vec picks)) id)]
    (cond
      (< (count picks') arity)
      (rf/dispatch [::ev/form-set :pending {:action action :picks picks'}])

      (confirm-first action)
      (rf/dispatch [::ev/form-set :pending {:action action :picks picks' :confirm? true}])

      :else (fire! action picks'))))

(defn- confirm-pick
  "The second tap for a move that kills, inside the card that holds the moves.
   Red, and it names the player, so what is about to happen is read before it
   happens.

   It used to be a bar across the top of the page, while every card on the
   board still glowed orange. A Jäger who tapped Fritz saw the board asking
   again, tapped Dora to answer it, and his time ran out on the second
   question: the answer to the first had been a scroll away."
  []
  (let [{:keys [action picks]} (pending)
        players @(rf/subscribe [::sub/players])]
    [:div {:class "rounded-lg bg-rose-600 text-white px-3 py-3 space-y-2 shadow-lg"
           :data-testid "confirm-pick"}
     [:div {:class "font-bold"}
      (t :target/confirm (action-name action) (get-in players [(first picks) :name]))]
     [:div {:class "flex flex-wrap gap-2"}
      [btn (t :target/yes) #(fire! action picks) {:tone :inverse :testid "confirm-yes"}]
      [btn (t :target/repick) #(rf/dispatch [::ev/form-set :pending {:action action :picks []}])
       {:tone :ghost}]]]))

(defn- target-prompt
  "The mode indicator while a move waits for its player. Without this, arming an
   action was invisible and the player was left wondering why the board had
   stopped responding. Sticky under the top bar, not behind it. The second tap
   of a killing move is not here but in the move's own card: `confirm-pick`."
  []
  (when-let [{:keys [action picks confirm?]} (pending)]
    (let [arity (get @(rf/subscribe [::sub/arity]) action 1)]
      (when-not confirm?
      [:div {:class "sticky top-16 z-20 flex items-center justify-between gap-3
                     rounded-lg bg-amber-500 text-slate-900 px-4 py-3 shadow-lg"}
       [:div
        [:div {:class "font-bold"} (action-name action)]
        [:div {:class "text-xs"}
         (cond
           (and (= 2 arity) (= 1 (count picks))) (t :target/chosen-one)
           (= 2 arity) (t :target/pick-two)
           :else (t :target/pick-one))
         " — " (t :target/hint)]]
       [btn (t :target/cancel) disarm! {:tone :quiet}]]))))

(defn- narrator-waits
  "Who the game is still waiting on, by name and card, and a way past them.

   The Spielleiter used to learn that the Seherin had not looked yet only from
   the silence, and the override that ends her turn sat in a closed console under
   the board. Now the names are on the stage, with the skip right beside them:
   the role being called at night, the phase by day.

   Two taps while somebody is still owed — skipping a player who is about to act
   takes their move away — and one when nobody is.

   In a paced room an empty list is his cue, and it says so. It read \"Niemand
   muss gerade etwas tun.\" above a grey button while the whole table sat
   waiting for him to close the vote or call the next role."
  []
  (let [owing   @(rf/subscribe [::sub/owing])
        paced?  @(rf/subscribe [::sub/paced?])
        players @(rf/subscribe [::sub/players])
        known   @(rf/subscribe [::sub/known-roles])
        actions @(rf/subscribe [::sub/actions])
        cursor  @(rf/subscribe [::sub/night-cursor])
        view    @(rf/subscribe [::sub/view])
        form    @(rf/subscribe [::sub/form])
        armed   (:skip-confirm form)
        ;; Held from a tap until the view that answers it, or a refusal,
        ;; arrives (events: handle-server), and for a few seconds at most:
        ;; the button takes the NEXT step once the first has landed, so a
        ;; double tap on "Amor rufen" called her and then ended her turn.
        sent    (:step-sent form)
        held?   (boolean (and sent (< (- @(rf/subscribe [::sub/now]) sent) 4000)))
        ;; Keyed on where the table is, so a confirm left armed cannot fire on
        ;; the next role or phase.
        here    [(:phase view) (:night view) cursor]
        skip    (cond (and cursor (contains? actions :gm/skip-role)) :gm/skip-role
                      (contains? actions :advance-phase)              :advance-phase)
        ;; What his button does right now, as the server says it: in a room
        ;; without a clock the night's calls, the morning and the closing of
        ;; the ballot are his, and the button names each. Anything else is
        ;; the override, worded as it always was.
        step    @(rf/subscribe [::sub/next-step])
        ;; The step it is pressed for goes along, so the server refuses it
        ;; once that step has passed (commands :advance-phase); the skip names
        ;; its role for the same reason.
        fire!   (fn []
                  (rf/dispatch (if (= :gm/skip-role skip)
                                 [::ev/act-with :gm/skip-role {:role cursor}]
                                 [::ev/act-with :advance-phase (select-keys step [:step :role])]))
                  (rf/dispatch [::ev/form-set :skip-confirm nil])
                  (rf/dispatch [::ev/form-set :step-sent (.getTime (js/Date.))]))
        label   (case (:step step)
                  :call       (t :narrator/call (str (i18n/icon-of (:role step)) " " (role-name (:role step))))
                  :morning    (t :narrator/morning)
                  :close-vote (t :narrator/close-vote)
                  (if (= :gm/skip-role skip)
                    (t :narrator/skip-role (str (i18n/icon-of cursor) " " (role-name cursor)))
                    (t (if (seq owing) :narrator/advance :narrator/advance-free))))
        ;; Nobody owed and his button names a step of his own: the table is
        ;; waiting for him. Only where he paces it; with a clock the clock
        ;; takes the step, and his button is a shortcut, not a cue.
        cue?    (and paced? (empty? owing) (some? (:step step)) (not= :end-turn (:step step)))]
    [:div {:class "mt-2 space-y-2"}
     (if (seq owing)
       [:div {:class "flex flex-wrap items-center gap-1.5 text-sm" :data-testid "owing"}
        [:span {:class "opacity-80"} (str (t :narrator/owing) ":")]
        (for [pid owing]
          ^{:key pid}
          [:span {:class "rounded-md bg-amber-500/90 text-slate-900 px-2 py-0.5 font-semibold"}
           (str (some-> (get known pid) i18n/icon-of (str " "))
                (get-in players [pid :name] (str "#" pid)))])]
       (if cue?
         [:div {:class "text-sm font-semibold text-violet-50" :data-testid "narrator-cue"}
          (t :narrator/cue)]
         [:div {:class "text-sm opacity-80"} (t :narrator/owing-none)]))
     (when skip
       (if (and (seq owing) (= here armed))
         [:div {:class "flex flex-wrap gap-2"}
          [btn (t :narrator/really (count owing)) fire! {:tone :danger :disabled? held?}]
          [btn (t :narrator/keep-waiting) #(rf/dispatch [::ev/form-set :skip-confirm nil])
           {:tone :ghost}]]
         ;; Drawn as the page's main button when it is his cue, quiet when
         ;; it is the override.
         [btn label (if (seq owing) #(rf/dispatch [::ev/form-set :skip-confirm here]) fire!)
          {:tone (when-not cue? :quiet) :testid "narrator-skip" :disabled? held?}]))]))

(defn- wolf-votes
  "Where the pack stands tonight: a row per victim, its count first and its
   wolves after it, most votes on top — read the way the day's ballot is, so
   the leader is the first thing the eye finds. For the pack on the Jetzt card
   and for the Spielleiter in his night notes; see `sub/wolf-ballot`."
  []
  (when-let [rows @(rf/subscribe [::sub/wolf-ballot])]
    [:div {:class "space-y-1.5" :data-testid "wolf-votes"}
     [:div {:class "text-xs font-bold uppercase tracking-wide text-rose-300"}
      (str "🐺 " (t :narrator/wolf-votes))]
     [:ul {:class "space-y-1"}
      (for [{:keys [id name voters mine?]} rows]
        ^{:key id}
        [:li {:class "flex items-baseline gap-2 text-sm"}
         [:span {:class "shrink-0 min-w-6 rounded-md bg-rose-900/80 px-1.5 text-center font-mono font-bold text-rose-50"}
          (count voters)]
         [:span {:class "shrink-0 font-semibold text-rose-50"} name]
         [:span {:class "min-w-0 text-rose-200/80"} (str "← " (str/join ", " voters))]
         (when mine? [pill (t :badge/your-vote) :mine])])]]))

(declare action-bar)

(defn- now-card
  "Jetzt: one card, straight under the stage, answering 'is the game waiting
   for ME?' and holding the buttons that answer it. The banner that said
   \"Du bist dran\" and the frame with the moves used to be two boxes a role
   card apart, and the eye had to travel from the question to the answer.

   The most common complaint from the playtest was not knowing whose turn it was.
   Everything needed was already on the client — the moves on offer,
   `:night-cursor`, `:awaiting-reaction` — and none of it was rendered: the phase header said
   \"Nacht\" and left every player to guess whether that meant them.

   Three states, in order of who is being waited on:

   * You owe a reaction. The whole table is stopped on you, so this is red.
   * You have something you may do. Green, and it says so in words rather than
     leaving you to infer it from a button being enabled.
   * You are waiting. Say what for — the role being called, or the names still
     to answer — because unexplained silence is what players read as a bug.

   Deliberately says nothing at :game-over and in the lobby: there is no turn to
   take, and a banner that is always present is a banner nobody reads."
  []
  (let [phase    @(rf/subscribe [::sub/phase])
        turn     @(rf/subscribe [::sub/turn])
        narrator? (= :narrating turn)
        waiting  @(rf/subscribe [::sub/waiting-for])
        me       @(rf/subscribe [::sub/me-view])
        plan     @(rf/subscribe [::sub/night-plan])
        awaits   @(rf/subscribe [::sub/awaits-narrator])
        view     @(rf/subscribe [::sub/view])
        deal-problem (:deal-problem @(rf/subscribe [::sub/narrator-info]))]
    (when turn
      (let [[tone headline detail]
            (case turn
              ;; Tell the Spielleiter what the table is doing. Who he is
              ;; waiting on is drawn below the headline, by `narrator-waits`,
              ;; with the way past them.
              :narrating
              ["border-violet-500 bg-violet-950/50 text-violet-100"
               (t :turn/narrating)
               (when (= :setup phase)
                 ;; Instead of the hint, not under it: the button the hint
                 ;; points at is not there until the deal is fixed.
                 (if deal-problem
                   [:span {:class "text-amber-300 font-semibold" :data-testid "deal-problem"}
                    (str "⚠ " (t :setup/problem (i18n/deck-problem-text (lc) deal-problem nil nil)))]
                   (t :setup/hint)))]

              :reaction
              ["border-rose-500 bg-rose-950/60 text-rose-100"
               (t :turn/yours) (t :turn/urgent)]

              :yours
              ["border-emerald-500 bg-emerald-950/50 text-emerald-100 ring-4 ring-emerald-500/20"
               (t :turn/yours) (t :turn/hint)]

              ;; Asleep: what the night is doing and what comes next, which is
              ;; all a sleeping player can use.
              :asleep
              ["border-indigo-800 bg-indigo-950/40 text-indigo-100"
               (str "😴 " (t :turn/asleep))
               (when-let [r (sub/next-up plan)]
                 (t :turn/asleep-next (role-name r)))]

              ;; Everybody has answered and the day waits for the Spielleiter's
              ;; word. Under a row of ticks, "Warte auf die anderen…" named
              ;; nobody, because nobody but him was left; and the vote is
              ;; still open to change until he closes it.
              (if awaits
                (let [sl (get-in view [:players (:narrator view) :name])
                      vote? (= :close-vote awaits)]
                  ["border-violet-700 bg-violet-950/40 text-violet-100"
                   (t (if vote? :turn/all-voted :turn/all-ready))
                   (str (t (if vote? :turn/narrator-closes :turn/narrator-nightfall) sl)
                        (when (and vote? (:alive? me)) (str " " (t :turn/may-change))))])

              ;; :voted and :waiting. Voted, and free to change it until
              ;; everybody has: not what the table is waiting for any more,
              ;; so not green.
              ["border-slate-700 bg-slate-900/60 text-slate-400"
               ;; After a verdict nobody is waiting on anybody: the table is
               ;; reading the card it turned over, and the night comes next.
               (t (if (= :day-resolve phase) :turn/nightfall :game/waiting))
               (cond
                 ;; Not the role being called at night: the stage shows that as a
                 ;; chip directly above. Naming the players still to act would leak
                 ;; which roles are alive, which is why ::waiting-for skips night.
                 (= :setup phase) (t :setup/waiting)
                 (seq waiting) (str (t :badge/waiting-for) ": " (str/join ", " waiting))
                 ;; A wolf whose ballot is in: the tally below says where
                 ;; the pack stands, this says why the night has not moved
                 ;; on and that his vote is still his to change.
                 (and (= :voted turn) (= :night phase)) (t :turn/pack-hint)
                 ;; A dead player is not being waited on and never will be, so do
                 ;; not imply their input is pending.
                 (false? (:alive? me)) (t :game/dead-hint))]))]
        [:section {:class (str "rounded-xl border-2 px-4 py-3 space-y-2 " tone)
                   :data-testid "now"}
         [:div
          [:div {:class "font-bold"} headline]
          (when detail [:div {:class "text-sm opacity-90"} detail])]
         ;; The chimes are this card's voice when nobody is looking. A
         ;; reloaded page has none until it is touched, and nothing said so.
         (when @(rf/subscribe [::sub/sound-waiting?])
           [:div {:class "text-xs opacity-80" :data-testid "sound-waiting"}
            (str "🔔 " (t :sound/tap-to-hear))])
         (when (and narrator? (not= :setup phase)) [narrator-waits])
         ;; The pack's tally where a wolf is looking. It sat only in the
         ;; night notes under the Mitspieler tab, which on a phone is not
         ;; where anybody deciding with the pack is.
         (when-not narrator? [wolf-votes])
         [action-bar]]))))

(defn- voice-panel
  "Join the call, and mute yourself.

   Absent entirely when the server carries no audio, because a text-only server is
   a supported configuration and a disabled button would invite people to keep
   tapping it.

   Muting is local and voluntary — it is your own microphone, not a rule. The
   server enforces nothing about who may speak, so this button is the honest
   extent of it: it says what it does and does not pretend to be a game
   mechanic."
  []
  (when @(rf/subscribe [::sub/audio-available?])
    (let [state  @(rf/subscribe [::sub/audio-state])
          muted? @(rf/subscribe [::sub/audio-muted?])
          ;; The engine never offers an action with no legal target; the same
          ;; honesty applies here. Outside a secure context there is no
          ;; microphone to open, so say that instead of showing a button whose
          ;; only outcome is an error.
          secure? (and (exists? js/isSecureContext) js/isSecureContext)
          players @(rf/subscribe [::sub/players])
          in-call (sort (keep #(get-in players [% :name]) @(rf/subscribe [::sub/in-voice])))]
      [:div {:class "rounded-xl border border-slate-700 bg-slate-900/80 px-4 py-3
                     flex flex-wrap items-center gap-3"}
       [:span {:class "text-sm font-bold uppercase tracking-wide text-slate-400"}
        (t :voice/title)]
       (case (if secure? state :insecure)
         :insecure [:span {:class "text-sm text-amber-400/90"}
                    (t :error/insecure-context)]
         :idle    [btn (t :voice/join) #(rf/dispatch [::ev/join-audio])]
         :joining [:span {:class "text-sm text-slate-400"} (t :voice/joining)]
         :joined  [:<>
                   [btn (if muted? (str "🔇 " (t :voice/unmute))
                                   (str "🎙 " (t :voice/mute)))
                    #(rf/dispatch [::ev/toggle-mute])
                    {:tone (if muted? :quiet :armed)}]
                   [btn (t :voice/leave) #(rf/dispatch [::ev/leave-audio]) {:tone :quiet}]]
         nil)
       (when (= :joined state)
         [:span {:class "text-xs text-slate-500"} (t :voice/everyone-hears)])
       ;; Who is already there, so joining is an answer to "are the others in
       ;; the call?" rather than a leap.
       [:div {:class "basis-full text-sm" :data-testid "in-call"}
        (if (seq in-call)
          [:<> [:span {:class "text-slate-400"} (str (t :voice/in-call-list) ": ")]
           [:span {:class "text-sky-200"} (str/join ", " in-call)]]
          [:span {:class "text-slate-500"} (t :voice/nobody-in-call)])]])))

;; ------------------------------------------------------------- player cards ---

(defn- card-controls
  "The seat's own buttons, for whoever holds the host's powers. Both are drawn
   from what the server offered for THIS seat, so a card nobody may act on has
   none:

   * in the lobby, handing the host's seat over — the Spielleitung, in a
     narrated room — to this player. Two clicks: the first one is not undoable
     by the person who made it, since it is no longer theirs to undo;
   * in the lobby, removing this player. Two clicks as well: the first one
     already writes a line in the Chronik and sends somebody back to the start,
     and 'sorry, wrong card' undoes neither. Arming one of the two disarms the
     other, so there is never more than one red button on the board;
   * in :setup, the Spielleiter's card select. Every change is silent and
     immediate, which is what makes a select the right control: arranging a deal
     is a dozen small corrections, not one decision."
  [id]
  (let [targets @(rf/subscribe [::sub/targets])
        choices @(rf/subscribe [::sub/choices])
        phase   @(rf/subscribe [::sub/phase])
        known   @(rf/subscribe [::sub/known-roles])
        narrated? @(rf/subscribe [::sub/narrated?])
        gm      @(rf/subscribe [::sub/gm])
        transfer? (some #{id} (get targets :gm/transfer-host))
        kick?     (some #{id} (get targets :gm/kick))
        assign?   (and (= :setup phase) (some #{id} (get targets :gm/reassign-role)))
        confirming? (= id (:confirm-transfer gm))
        confirming-kick? (= id (:confirm-kick gm))]
    (when (or transfer? kick? assign?)
      [:div {:class "mt-2 flex flex-wrap gap-2"
             ;; A control inside a card must not count as clicking the card,
             ;; which in targeting mode would pick the seat.
             :on-click #(.stopPropagation %)}
       ;; Behind ⋯ in the lobby: two full-width buttons on every card made a
       ;; table of thirteen a long scroll of "Zum Spielleiter machen" and
       ;; "Entfernen". Open while one of them is armed, so a confirm in
       ;; flight never disappears.
       (when (and (or transfer? kick?)
                  (not (or (= id (:card-menu gm)) confirming? confirming-kick?)))
         [:button {:class "h-7 px-2 rounded-md border border-slate-600 text-slate-300 text-sm leading-none hover:bg-slate-700"
                   :aria-label (t :lobby/seat-menu)
                   :data-testid (str "card-menu-" id)
                   :on-click #(rf/dispatch [::ev/form-set :gm (assoc gm :card-menu id)])}
          "⋯"])
       (when (and transfer? (or (= id (:card-menu gm)) confirming? confirming-kick?))
         [btn (if confirming?
                (t :gm/confirm)
                (t (if narrated? :lobby/make-narrator :lobby/make-host)))
          (if confirming?
            #(do (rf/dispatch [::ev/act :gm/transfer-host id])
                 (rf/dispatch [::ev/form-set :gm (dissoc gm :confirm-transfer)]))
            #(rf/dispatch [::ev/form-set :gm (-> gm (dissoc :confirm-kick)
                                                 (assoc :confirm-transfer id))]))
          {:tone (if confirming? :danger :quiet)
           :testid (str "make-host-" id)}])
       (when (and kick? (or (= id (:card-menu gm)) confirming? confirming-kick?))
         [btn (t (if confirming-kick? :kick/confirm :kick/button))
          (if confirming-kick?
            #(do (rf/dispatch [::ev/act :gm/kick id])
                 (rf/dispatch [::ev/form-set :gm (dissoc gm :confirm-kick)]))
            #(rf/dispatch [::ev/form-set :gm (-> gm (dissoc :confirm-transfer)
                                                 (assoc :confirm-kick id))]))
          {:tone (if confirming-kick? :danger :quiet)
           :testid (str "kick-" id)}])
       (when assign?
         [:select {:class "w-full max-w-full px-2 py-1.5 rounded-lg bg-slate-800 border border-violet-600
                           text-sm text-slate-100 outline-none focus:border-violet-400"
                   :data-testid (str "assign-" id)
                   :value (some-> (get known id) name)
                   :on-change #(rf/dispatch [::ev/act-with :gm/reassign-role
                                             {:target id
                                              :role (keyword (.. % -target -value))}])}
          (for [r (get choices :gm/reassign-role)]
            ^{:key (str r)}
            [:option {:value (name r)} (str (i18n/icon-of r) " " (role-name r))])])])))

(defn- sprite
  "A pixel sprite from art/sprites.edn, drawn by `bb sprites`. Decoration
   only: the name or the role it shows is always written next to it."
  [id class]
  [:img {:src (str "/img/sprites/" (name id) ".svg") :alt "" :aria-hidden true
         :draggable false :class class}])

(defn- avatar
  "Who sits in this seat, as far as this player may know: the Spielleiter,
   the grave once they are dead, the card when it is known to them, and a
   figure in shadow otherwise. The office of Bürgermeister changes no card,
   so it is a badge on whatever the seat shows."
  [{:keys [sl? alive? role mayor? talking? dim?]}]
  [:div {:class (str "relative w-8 h-12 shrink-0 rounded-md "
                     (when talking? "ring-2 ring-emerald-400 ")
                     (when dim? "opacity-50 "))}
   [sprite (cond sl? :spielleiter
                 (not alive?) :grab
                 role role
                 :else :unbekannt)
    "w-8 h-12"]
   (when mayor?
     [sprite :amtskette "absolute -top-1 -right-2 w-4 h-4"])])

(defn- initial
  "The first letter of a name, for the round badge on a player's card. The
   first code point rather than the first char, so a name starting with an
   emoji shows the emoji and not half of it."
  [pname]
  (let [s (str/trim (str pname))]
    (if (seq s)
      (str/upper-case (.. js/Array (from s) (at 0)))
      "?")))

(defn- player-card
  "One seat, rendered large enough to actually read at a glance."
  [{:keys [id alive? left? bot?] pname :name :as seat}]
  (let [;; A bot has no socket, so the wire says it is not connected — which
        ;; is true, and is not what "abwesend" means. Nobody is coming back to
        ;; that seat because nobody left it; the card stays in full colour.
        connected? (if bot? true (:connected? seat))
        me @(rf/subscribe [::sub/me-view])
        view @(rf/subscribe [::sub/view])
        narrator-info @(rf/subscribe [::sub/narrator-info])
        known @(rf/subscribe [::sub/known-roles])
        votes @(rf/subscribe [::sub/votes])
        {armed :action :keys [picks confirm?]} (pending)
        ;; Nothing armed: a tap still makes the one move that wants a player.
        ;; Such a card invites the tap, but the board is not put into a mode —
        ;; the others are not dimmed, nothing has been chosen yet.
        implicit (when-not armed (tap-action))
        action  (or armed implicit)
        targets (when action (set (get @(rf/subscribe [::sub/targets]) action)))
        selectable? (and targets (contains? targets id) (not (some #{id} picks)))
        picked? (boolean (some #{id} picks))
        me? (= id (:id me))
        ;; The Spielleiter's seat. Drawn first and dashed — see `player-grid` —
        ;; so it reads as what it is, not as one more player who happens to be
        ;; alive.
        sl? (= id (:narrator view))
        role (get known id)
        ;; The server's count, the bar's: the Bürgermeister's vote twice, a
        ;; departed voter's not at all. Counting `:votes` here, one each,
        ;; put a different number on the card than in the bar beneath it.
        n-votes (get-in view [:ballot :on id] 0)
        ;; Safe to show because everyone shares one media room and nobody is
        ;; muted by the server — so who is talking reveals nothing. It would NOT
        ;; be safe under the plan's permission table, where the wolves' absence
        ;; from the main room identifies them. See werwolf.media.
        in-voice @(rf/subscribe [::sub/in-voice])
        talking? (sub/speaking? @(rf/subscribe [::sub/speaking]) id)
        lobby?   (= :lobby (:phase view))
        ballot?  (and (= :discussion (:phase view)) (:trial? view))
        ;; Each "done" mark only in the phase it answers. The sets outlive their
        ;; phase in the view, so a card at the end of a day read "Fertig · Hat
        ;; gewählt · Hat gewählt" — three stale ticks saying nothing about now.
        done?    (cond
                   (and ballot? (contains? (:votes view) id)) (t :badge/decided)
                   (and (= :discussion (:phase view)) (not (:trial? view))
                        (contains? (set (:ready view)) id))   (t :badge/ready))]
    [:div {:class (str "rounded-xl border-2 p-3 transition select-none "
                       (cond
                         picked?      "border-amber-400 bg-amber-500/20 "
                         ;; Asked to confirm: the question is in the moves'
                         ;; card. Another card may still be tapped to choose
                         ;; again, but none of them calls for it.
                         (and selectable? (or implicit confirm?))
                         (str (if me? "border-indigo-500 " "border-slate-600 ")
                              "bg-slate-800 cursor-pointer hover:border-amber-400 hover:bg-slate-700 ")
                         selectable?  "border-amber-400 bg-slate-800 cursor-pointer hover:bg-slate-700 "
                         (not alive?) "border-slate-800 bg-slate-900/70 opacity-60 "
                         sl?          "border-dashed border-violet-700 bg-violet-950/30 "
                         me?          "border-indigo-500 bg-slate-800 "
                         :else        "border-slate-700 bg-slate-800/50 ")
                       (when (and armed targets (not selectable?) (not picked?)) "opacity-40 "))
           ;; The second and last test hook. A browser test picking a target has
           ;; to click a specific seat, and nothing on the card identifies one
           ;; uniquely — two players may share a name.
           ;; Reveals nothing: seat ids are public and already in every view.
           :data-testid (str "seat-" id)
           :on-click (when selectable? #(pick! action id))}
     [:div {:class "flex items-start gap-2"}
      ;; The player's initial. It carries the speaking ring, because it is the
      ;; one element on the card whose position never moves as pills wrap.
      ;; Not the seat number, which it used to be: 0, 1, 2 is the server's
      ;; bookkeeping, and on the table it read like a ranking or a turn order.
      ;;
      ;; The ✓ sits on its rim rather than in the badge row, once this player
      ;; has answered what the phase asks. Words for it made every card a row
      ;; of tags.
      [:div {:class "relative shrink-0"}
       (if lobby?
         [:div {:class (str "w-8 h-8 rounded-full grid place-items-center font-bold "
                            (if alive? "bg-slate-700 text-slate-100" "bg-slate-800 text-slate-500")
                            (when (and alive? (false? connected?)) " opacity-50")
                            (when talking? " ring-2 ring-emerald-400 "))
                :aria-hidden true}
          (initial pname)]
         [avatar {:sl? sl? :alive? alive? :role role :mayor? (= id (:mayor view))
                  :talking? talking? :dim? (and alive? (false? connected?))}])
       (when done?
         [:span {:class "absolute -bottom-1 -right-1 w-4 h-4 rounded-full bg-emerald-600
                         text-white text-[10px] leading-none grid place-items-center"
                 :title done? :data-testid (str "done-" id)}
          "✓" [:span {:class "sr-only"} done?]])]
      [:div {:class "min-w-0 flex-1"}
       ;; Wraps, between words and with hyphens, never mid-syllable: "anywhere"
       ;; broke "Hohenzoller|n"; truncating cut "Wilhelmine…" in half.
       [:div {:class (str "font-semibold leading-tight break-words hyphens-auto "
                          (cond (not alive?)         "line-through text-slate-500"
                                (false? connected?) "text-slate-400"))}
        pname
        ;; Away: greyed out and said in a word. A 📴 on the initial's rim read
        ;; as an unexplained orange square. Unlike the dead, the name is not
        ;; struck through and the card keeps its colour: they may be back.
        (when (false? connected?)
          ;; A line of its own, so it never splits the name or itself:
          ;; "Wilhelmine a|bwesend".
          [:span {:class "block text-xs font-normal text-slate-500"
                  :data-testid (str "absent-" id)}
           (t (if left? :game/left :game/absent))])]]]
      ;; Only what a glance at the card cannot already tell. No "du" (the
      ;; border says it) and no "tot" (the grey card and the struck name do).
      ;; A row of its own under the initial, the whole card wide: beside it, in
      ;; half a phone's width, "👑 BÜRGERMEISTER" ran out of the card.
      [:div {:class "flex flex-wrap gap-1 mt-2 empty:hidden"}
        (cond
          sl?  [pill (t :narrator/title) :host]
          ;; A host who plays has a seat like anyone's and no say in the game,
          ;; only the room's switches — which matter in the lobby alone.
          (and lobby? (= id (:host view))) [pill (t :badge/host) :host])
        ;; The office is public by design — the entire point of it is that the
        ;; table knows whose vote counts twice.
        (when (= id (:mayor view)) [pill (str "👑 " (t :badge/mayor)) :mayor])
        (when (contains? in-voice id)
          [:span {:title (t :voice/in-call)} [pill "🎧" :voice]])
        ;; Not while the Spielleiter's select for this seat is showing it:
        ;; the badge and the select said the same thing one above the other.
        (when (and role (not (and (= :setup (:phase view))
                                  (some #{id} (get @(rf/subscribe [::sub/targets]) :gm/reassign-role)))))
          [pill (str (i18n/icon-of role) " " (role-name role)) :role])
        ;; His own lover, or — for the Spielleiter, whose notes name both — either.
        (when (or (= id (:lover me)) (some #{id} (:lovers narrator-info)))
          [:span {:title (t :badge/lover)} [pill "♥" :lover]])
        ;; Only while the ballot is open. The votes stay in the state until the
        ;; next day begins, so the condemned carried "3 Stimmen" through the
        ;; whole night after.
        (when (and ballot? (pos? n-votes))
          [pill (str n-votes " " (t (if (= 1 n-votes) :badge/vote :badge/votes))) :votes])
        ;; Where your own vote went, since a tap is now all it takes to cast
        ;; or move it.
        (when (and ballot? (= id (get votes (:id me))))
          [pill (t :badge/your-vote) :mine])]
      [card-controls id]]))

(declare tab-state)

(defn- player-grid
  "The table, the Spielleiter included. He has a seat but no card, no vote and
   no life to lose, so his card comes first and is marked as his, rather than
   sitting among the others as one more suspect.

   He used to leave the board once the cards were dealt. But he is still in the
   voice call, still talking, and his speaking ring lives on this card: without
   it the table heard a voice with no seat to put it to."
  []
  (let [view @(rf/subscribe [::sub/view])
        narrator (:narrator view)
        asleep? @(rf/subscribe [::sub/asleep?])
        grid [:div {:class "grid grid-cols-2 gap-2"}
              (for [[id p] (sort-by (fn [[id]] [(if (= id narrator) 0 1) id]) (:players view))]
                ^{:key id} [player-card (assoc p :id id)])]]
    ;; Folded while you sleep: a whole board nobody may touch is noise at
    ;; night. One tap opens it, for whoever wants to brood over it anyway —
    ;; except on a phone's Mitspieler tab, where going to the tab was that tap.
    (if (and asleep? (not= :table (:tab (tab-state))))
      [:details {:class "group" :data-testid "board-folded"}
       [:summary {:class "cursor-pointer select-none text-sm text-slate-400 hover:text-slate-200 py-1"}
        (t :board/show (count (:players view)))]
       [:div {:class "mt-2"} grid]]
      grid)))

;; ------------------------------------------------------------------ actions ---

(def ^:private declines
  "The 'no' answers, drawn quieter. The same set orders them last — see
   `sub/declines`."
  sub/declines)

(defn- action-bar
  "Your moves, inside the Jetzt card. Without a frame of its own: the card
   around it already says whether the table is waiting on you."
  []
  (let [actions @(rf/subscribe [::sub/actions])
        targets @(rf/subscribe [::sub/targets])
        arity   @(rf/subscribe [::sub/arity])
        choices @(rf/subscribe [::sub/choices])
        players @(rf/subscribe [::sub/players])
        armed (:action (pending))
        confirm? (:confirm? (pending))
        needs-target? (fn [a] (seq (get targets a)))
        ;; The one player a move can go to, when there is only one: the Hexe's
        ;; healing potion on the wolves' victim. Named on the button, so the
        ;; move is one tap instead of "Heiltrank benutzen …" and then finding
        ;; the right card. Not for the moves that kill — those keep their
        ;; second tap — and not for a pair.
        only    (fn [a] (let [ts (get targets a)]
                          (when (and (= 1 (count ts)) (= 1 (get arity a 1))
                                     (not (confirm-first a)))
                            (first ts))))
        ;; GM powers have their own console below and :claim-host a banner of
        ;; its own; see `sub/player-moves`, which the turn banner reads too.
        plain (sub/player-moves actions)
        narrator? @(rf/subscribe [::sub/narrator?])
        voted?  @(rf/subscribe [::sub/voted?])
        view    @(rf/subscribe [::sub/view])]
    (cond
      ;; The Spielleiter's work is in his console; "nothing to do" under it
      ;; would be false.
      (and (empty? plain) narrator?) nil

      ;; Nothing to do: the card's headline already says what the table is
      ;; waiting for, and a grey "nothing to do" under it would be a shrug.
      (empty? plain) nil

      :else
      [:div {:class "space-y-2" :data-testid "my-task"}
       ;; The Hexe's decision starts from the wolves' choice. It used to sit in
       ;; the night notes under the whole board, or show only as the card
       ;; lit up after "Heiltrank benutzen"; it belongs here, read first.
       (when (contains? actions :hexe-pass)
         (let [{:keys [pending-deaths healed poisoned]} @(rf/subscribe [::sub/night-info])
               victims (keep #(when (= :werwolf (:cause %)) (:player %)) pending-deaths)
               me (:id @(rf/subscribe [::sub/me-view]))]
           [:div {:class "text-sm font-semibold text-rose-200 space-y-1" :data-testid "hexe-victim"}
            [:div
             (cond
               ;; Saved: say so, rather than that nobody was chosen.
               (some? healed)
               [:span {:class "text-emerald-200"}
                (if (= healed me) (t :hexe/healed-you) (t :hexe/healed (get-in players [healed :name])))]
               (= [me] victims) (t :hexe/victim-you)
               (seq victims) (t :hexe/victim (str/join ", " (map #(get-in players [% :name]) victims)))
               ;; Not "the wolves chose nobody": they may have, and the
               ;; Beschützer stood in front of them. What she knows is only
               ;; that nobody is dying of them.
               :else (t :hexe/no-victim))]
            ;; Her poison, said back to her like her heal.
            (when (some? poisoned)
              [:div {:data-testid "hexe-poisoned"} (t :hexe/poisoned (get-in players [poisoned :name]))])]))
       ;; Cast, and still open to change: the buttons stay, but this is no
       ;; longer what the table is waiting for.
       (when voted?
         [:div {:class "text-xs font-bold uppercase tracking-wide text-slate-300"}
          (let [target (sub/own-vote view)]
            (str "🗳 " (if target
                         (t :vote/yours (get-in view [:players target :name]))
                         (t :vote/yours-abstained))))])
       (when (and (not armed) (tap-action))
         [:div {:class "text-sm opacity-90" :data-testid "tap-hint"}
          (str "👆 " (t :target/tap))])
       (when confirm? [confirm-pick])
       [:div {:class (str "flex flex-wrap gap-2" (when confirm? " hidden"))}
       (for [a plain
             :let [one (only a)
                   cs  (when-not (needs-target? a) (seq (get choices a)))]]
         ^{:key (str a)}
         (cond
           ;; A move that names a thing rather than a player — the Dieb's two
           ;; cards from the middle — is one button per thing it may name. A
           ;; single "Karte nehmen" sent no card at all and was refused, and
           ;; the cards themselves were shown nowhere.
           cs
           [:<>
            (for [c cs]
              ^{:key (str c)}
              [btn (t :target/direct (action-name a) (str (i18n/icon-of c) " " (role-name c)))
               #(rf/dispatch [::ev/act-with a {(get proto/choice-key a :choice) c}])
               {:tone :primary :testid (str "choice-" (name a) "-" (name c))}])]

           one
           [btn (t :target/direct (action-name a) (get-in players [one :name]))
            #(rf/dispatch [::ev/act a one])
            {:tone :primary :testid (str "direct-" (name a))}]

           :else
           ;; The ellipsis marks the buttons that do NOT act yet — they arm a
           ;; choice and wait for a player to be picked. Without it an immediate
           ;; "I'm done" and a two-step "Accuse…" looked identical, so a tap that
           ;; only changed the board's mode read as a tap that did nothing.
           ;; The Hexe's "no potion" after she has just used one is "Fertig",
           ;; either one: after the poison it still offered "Keinen Trank".
           [btn (str (if (and (= :hexe-pass a)
                              (let [{:keys [healed poisoned]} @(rf/subscribe [::sub/night-info])]
                                (or (some? healed) (some? poisoned))))
                       (t :hexe/done)
                       (action-name a))
                     (when (needs-target? a) " …"))
            (if (needs-target? a)
              #(if (= armed a) (disarm!) (arm! a))
              #(rf/dispatch [::ev/act a]))
            {:tone (cond (= armed a) :armed
                         (declines a) :quiet
                         :else :primary)}]))]])))

;; ---------------------------------------------------------------- GM console ---
;;
;; Deliberately NOT the action bar. GM powers were rendered as more buttons in
;; the same row as "I'm done" and "Accuse", which was wrong twice over: it put
;; a kill switch a thumb's width from an ordinary move, and it assumed every
;; affordance points at a player. Two of these do not — `:gm/set-phase` and
;; `:gm/skip-role` name a phase and a role — so arming them dropped the host
;; into pick-a-player mode with no card to click. Both controls appeared to
;; exist and neither worked.
;;
;; So: a console of its own, closed by default, with a select for whatever kind
;; of thing each override actually names.

(def ^:private gm-confirm-first
  "Overrides that take two clicks.

   Not the irreversible ones — none of these are, the GM can revive and reassign
   back. The ones whose FIRST click is already public: both write a line the
   whole table reads, and 'sorry, wrong player' is not a thing the Chronik can
   unsay."
  #{:gm/force-kill :gm/reassign-role})

(defn- gm-select
  "A dropdown of options, rendering each through `label`. Values cross the DOM
   as strings, so `parse` puts them back into the type the protocol wants."
  [{:keys [value options label parse on-change]}]
  [:select {:class "px-2 py-1.5 rounded-lg bg-slate-800 border border-slate-600
                    text-sm text-slate-100 outline-none focus:border-violet-500"
            :value (str value)
            :on-change #(on-change (parse (.. % -target -value)))}
   (for [o options]
     ^{:key (str o)} [:option {:value (str o)} (label o)])])

(defn- gm-row
  "One override: its selects, then its button.

   The selects are built from `:targets` and `:choices` as the server sent them,
   so this function knows that an override may name a seat and/or a word, and
   nothing at all about which overrides exist."
  [action]
  (let [gm @(rf/subscribe [::sub/gm])
        players @(rf/subscribe [::sub/players])
        targets (get @(rf/subscribe [::sub/targets]) action)
        choices (get @(rf/subscribe [::sub/choices]) action)
        ;; Falls back to the first option so the button is never a no-op: an
        ;; untouched select still reads as its visible value.
        target (or (get-in gm [:target action]) (first targets))
        choice (or (get-in gm [:choice action]) (first choices))
        confirming? (= action (:confirm gm))
        ;; The step "Phase weiter" is pressed for, as on the stage's button,
        ;; so a double tap here cannot take the next one too. Nil for a host
        ;; who plays: his console has no steps of the Spielleiter's to name.
        step (when (= :advance-phase action)
               (select-keys @(rf/subscribe [::sub/next-step]) [:step :role]))
        ;; Not `set!` — that is a special form in ClojureScript, and shadowing
        ;; it fails to compile rather than merely reading badly.
        put! (fn [path v] (rf/dispatch [::ev/form-set :gm (assoc-in gm path v)]))
        fire! (fn []
                (rf/dispatch [::ev/act-with action
                              (cond-> (or step {})
                                (seq targets) (assoc :target target)
                                (seq choices) (assoc (proto/choice-key action) choice))])
                (put! [:confirm] nil))]
    [:div {:class "flex flex-wrap items-center gap-2"}
     ;; Each select says what it asks for: two bare dropdowns side by side —
     ;; a name and a role — left the reader to work out which was which.
     (when (seq targets)
       [:label {:class "flex items-center gap-1.5 text-xs text-violet-300"}
        (t :gm/who)
       [gm-select {:value target
                   :options targets
                   :parse js/parseInt
                   :label #(or (get-in players [% :name]) (str "#" %))
                   :on-change #(put! [:target action] %)}]])
     (when (seq choices)
       [:label {:class "flex items-center gap-1.5 text-xs text-violet-300"}
        (t (if (= :gm/set-phase action) :gm/which-phase :gm/which-role))
       [gm-select {:value (some-> choice name)
                   :options (map name choices)
                   :parse keyword
                   :label #(let [k (keyword %)]
                             (if (= :gm/set-phase action) (phase-name k) (role-name k)))
                   :on-change #(put! [:choice action] %)}]])
     [btn (cond
            confirming? (t :gm/confirm)
            ;; A switch says which way it will flip, not merely that it is one.
            (= :gm/toggle-timer action)
            (t (if @(rf/subscribe [::sub/timer?]) :gm/timer-off :gm/timer-on))
            :else (action-name action))
      (if (and (gm-confirm-first action) (not confirming?))
        #(put! [:confirm] action)
        fire!)
      {:tone (cond confirming? :danger
                   (gm-confirm-first action) :quiet
                   :else :ghost)}]]))

(defn gm-panel
  "The narrator's console. Renders only for whoever holds the GM powers, because
   it is built from `:actions` and nobody else is offered any."
  []
  (let [actions @(rf/subscribe [::sub/actions])
        gm @(rf/subscribe [::sub/gm])
        narrator? @(rf/subscribe [::sub/narrator?])
        phase @(rf/subscribe [::sub/phase])
        ;; Open by default for the Spielleiter: for him this console is the
        ;; game, not an escape hatch. Closed for a playing host, as before.
        open? (if (contains? gm :open?) (boolean (:open? gm)) narrator?)
        rows (sort-by str (filter #(and (or (= "gm" (namespace %)) (= :advance-phase %))
                                        ;; During setup the cards carry a select
                                        ;; each; a second, two-click way to do
                                        ;; the same thing is clutter.
                                        (not (and (= :setup phase)
                                                  (= :gm/reassign-role %))))
                                  actions))]
    (when (seq rows)
      [:div {:class "rounded-xl border border-violet-800/60 bg-violet-950/20 overflow-hidden"}
       [:button {:class "w-full px-4 py-2 bg-violet-900/40 flex items-center justify-between
                         text-left hover:bg-violet-900/60 transition"
                 :on-click #(rf/dispatch [::ev/form-set :gm (assoc gm :open? (not open?)
                                                                   :confirm nil)])}
        [:span {:class "text-sm font-bold uppercase tracking-wide text-violet-200"}
         (str "🛠 " (t :gm/panel))]
        [:span {:class "text-xs text-violet-300"} (t (if open? :gm/close :gm/open))]]
       (when open?
         [:div {:class "p-4 space-y-3"}
          ;; Said out loud, because a host who thinks an override is private
          ;; will use it as though it were.
          [:p {:class "text-xs text-violet-300/80"} (t :gm/panel-hint)]
          (for [a rows]
            ^{:key (str a)} [gm-row a])])])))

;; -------------------------------------------------------------------- panels ---

(defn me-panel
  "Who you are, first thing on screen. The single biggest gap in the first
   playtest: a role name in small text on the right tells a new player nothing
   about what they are supposed to do."
  []
  (let [me @(rf/subscribe [::sub/me-view])
        players @(rf/subscribe [::sub/players])
        phase @(rf/subscribe [::sub/phase])
        mayor (:mayor @(rf/subscribe [::sub/view]))
        role (:role me)]
    (if (:narrator? me)
      ;; No card to show, so say what the seat IS. Same place and weight as a
      ;; role card: "who am I in this game" is still the first question.
      [:div {:class "rounded-xl p-4 border-2 border-violet-700 bg-violet-950/40"}
       [:div {:class "flex items-center gap-3"}
        [sprite :spielleiter "w-16 h-24 shrink-0"]
        [:div {:class "min-w-0"}
         [:div {:class "text-xs uppercase tracking-wide text-slate-400"} (t :game/your-role)]
         [:div {:data-testid "my-role"
                :class "text-2xl font-bold leading-tight"} (t :narrator/title)]]]
       [:p {:class "text-sm text-slate-300 mt-2"} (t :narrator/desc)]]
    [:div {:class (str "rounded-xl p-4 border-2 "
                       (if (:alive? me)
                         "border-emerald-700 bg-emerald-950/40"
                         "border-rose-800 bg-rose-950/30"))}
     [:div {:class "flex items-center gap-3"}
      [:div {:class "relative shrink-0"}
       [sprite (if (:alive? me) (or role :unbekannt) :grab) "w-16 h-24"]
       (when (= (:id me) mayor)
         [sprite :amtskette "absolute -top-1 -right-3 w-6 h-6"])]
      [:div {:class "min-w-0"}
       [:div {:class "text-xs uppercase tracking-wide text-slate-400"} (t :game/your-role)]
       ;; The one test hook in the client. A browser test has to learn which role
       ;; it was dealt in order to drive the game at all, and finding it by DOM
       ;; position would break on the next layout change. Reading it here is not
       ;; a redaction hole: this is the player's OWN role, which is the one thing
       ;; their view is guaranteed to contain.
       [:div {:data-testid "my-role"
              :class "text-2xl font-bold leading-tight"} (role-name role)]]
      (when-not (:alive? me)
        [:div {:class "ml-auto"} [pill (t :game/dead) :dead]])]
     [:p {:class "text-sm text-slate-300 mt-2"} (role-desc role)]
     ;; The Spielleiter may still change it, and a card that silently becomes a
     ;; different card would look like a bug.
     (when (= :setup phase)
       [:p {:class "text-xs text-violet-300/90 mt-1"} (t :setup/your-card)])

     (when (:lover me)
       [:div {:class "mt-2 text-sm"}
        [:span {:class "text-slate-400"} (str (t :game/in-love) " ")]
        [:span {:class "text-pink-300 font-semibold"}
         (get-in players [(:lover me) :name])]])

     (when-let [r (:resources me)]
       [:div {:class "mt-3 flex gap-2"}
        (for [[k label] [[:heiltrank (t :game/heiltrank)] [:gifttrank (t :game/gifttrank)]]
              :when (contains? r k)]
          ^{:key (str k)}
          [:span {:class (str "px-2 py-1 rounded text-xs font-semibold "
                              (if (pos? (get r k))
                                "bg-sky-900 text-sky-200"
                                "bg-slate-800 text-slate-600 line-through"))}
           label])])

     (when (seq (:knows me))
       [:div {:class "mt-3 text-sm"}
        [:div {:class "text-xs uppercase tracking-wide text-slate-400"} (t :game/knows)]
        [:div {:class "flex flex-wrap gap-1 mt-1"}
         (for [[pid role] (sort-by key (:knows me))]
           ^{:key pid}
           [pill (str (get-in players [pid :name]) " · "
                      (i18n/icon-of role) " " (role-name role))
            :role])]])])))

(defn narrator-panel
  "The Spielleiter's notes on the night: whom the pack is leaning towards, who
   is dying, whom the Beschützer stood in front of — and, all game long, who is
   in love and which two cards lie in the middle for the Dieb.

   Renders only what the server built, and it builds it for the narrator alone
   (see view/night-view), so this needs no check of its own."
  []
  (let [info @(rf/subscribe [::sub/night-info])
        notes @(rf/subscribe [::sub/narrator-info])
        players @(rf/subscribe [::sub/players])
        nm #(or (get-in players [% :name]) (str "#" %))
        ;; The pack's votes are drawn by `wolf-votes`, the block the wolves
        ;; read too, rather than as one more line here. His alone: the pack
        ;; is sent the same votes and reads them on its Jetzt card, and with a
        ;; second copy here a wide screen showed every wolf the tally twice.
        wolves? (and @(rf/subscribe [::sub/narrator?])
                     (some? @(rf/subscribe [::sub/wolf-ballot])))
        rows (cond-> []
               (contains? info :pending-deaths)
               (conj [(t :narrator/dying)
                      (if (seq (:pending-deaths info))
                        (str/join ", " (map (comp nm :player) (:pending-deaths info)))
                        (t :narrator/nobody))])
               (contains? info :protected)
               (conj [(t :narrator/protected) (nm (:protected info))])
               (seq (:lovers notes))
               (conj [(t :narrator/lovers) (str/join " ♥ " (map nm (:lovers notes)))])
               (seq (:centre notes))
               (conj [(t :narrator/centre)
                      (str/join ", " (map #(str (i18n/icon-of %) " " (role-name %))
                                          (:centre notes)))]))]
    (when (or wolves? (seq rows))
      [:div {:class "rounded-xl border border-violet-800/60 bg-violet-950/20 px-4 py-3 space-y-1"}
       [:div {:class "text-sm font-bold uppercase tracking-wide text-violet-200"}
        (str "📜 " (t :narrator/night))]
       (when wolves? [:div {:class "py-1"} [wolf-votes]])
       (for [[label text] rows]
         ^{:key label}
         [:div {:class "text-sm"}
          [:span {:class "text-violet-300/80"} (str label ": ")]
          [:span {:class "text-slate-100"} text]])])))

(defn- log-icon [tone]
  (case tone
    :death "☠" :verdict "⚖" :calm "🕊" :reveal "👁" :night "🌙" :day "☀"
    :vote "🗳" :gm "🛠" "·"))

(defn- log-classes [tone]
  (case tone
    :death   "text-rose-300 font-semibold "
    :verdict "text-amber-300 font-semibold "
    :calm    "text-sky-200 font-semibold "
    :reveal  "text-emerald-300 "
    :night   "text-indigo-300 "
    :day     "text-sky-300 "
    :vote    "text-slate-200 "
    :gm      "text-violet-300 "
    :muted   "text-slate-500 "
    "text-slate-300 "))

(defn log-panel
  "The Chronik. Newest first, colour-coded by consequence, and given a column of
   its own — it is the only record of what the night did.

   Filtered to consequences by default. Every ready/pass/vote is in the log for
   auditability, and showing all of them by default buried the one line that
   said somebody died."
  []
  (let [log @(rf/subscribe [::sub/log])
        players @(rf/subscribe [::sub/players])
        show-all? @(rf/subscribe [::sub/show-all-log?])
        ;; Its own tab on a phone is a place you went to read it, not a fold.
        open? (or @(rf/subscribe [::sub/chronik-open?]) (= :log (:tab (tab-state))))
        rows (i18n/chronicle (lc) players log {:show-all? show-all?})
        hidden (count (remove #(i18n/loud? (i18n/log-tone %)) log))]
    [:div {:class "rounded-xl border border-slate-700 bg-slate-900/80 overflow-hidden"}
     [:div {:class "px-4 py-2 bg-slate-800 flex items-center justify-between gap-2"}
      ;; The fold. Its label always contains the word Chronik, open or shut, so
      ;; nobody has to guess what the bar is.
      [:button {:class "text-sm font-bold uppercase tracking-wide text-left hover:text-white"
                :aria-expanded open?
                :on-click #(rf/dispatch [::ev/toggle-chronik])}
       (str (if open? "▾ " "▸ ")
            (if open? (t :game/log) (t :log/open (count rows))))]
      (when (and open? (or show-all? (pos? hidden)))
        [:button {:class "text-xs text-slate-400 hover:text-slate-100 underline"
                  :on-click #(rf/dispatch [::ev/toggle-log])}
         (if show-all?
           (t :log/show-less)
           (str "+" hidden " " (t :log/hidden)))])]
     (when open?
      [:div {:class "max-h-[28rem] overflow-y-auto divide-y divide-slate-800"}
      (for [[i {:keys [text tone]}] (map-indexed vector rows)]
        ^{:key i}
        [:div {:class (str "px-4 py-2 text-sm flex gap-2 "
                           (when (zero? i) "bg-slate-800/60 ")
                           (log-classes tone))}
         [:span {:class "shrink-0 opacity-60"} (log-icon tone)]
         [:span text]])])]))

(defn- winner-line
  "Who won, in a sentence. Shared by the stage and nothing else on purpose — the
   game-over panel used to carry its own copy, which forgot the Weißer Werwolf
   and congratulated the village on his solo win."
  [winner]
  (t (case winner
       :werewolf        :log/win-werewolf
       :lovers          :log/win-lovers
       :weisser-werwolf :log/win-weisser
       :log/win-village)))

(def ^:private phase-icon
  {:setup "🃏" :night "🌙" :day-reveal "🌅" :election "🎖" :discussion "💬"
   :day-resolve "⚖" :reaction "⚡" :game-over "🏆"})

(defn- stage-classes
  "The stage takes the room's light, a shade stronger. Literal class strings,
   because Tailwind only generates what it can find spelled out in a .cljs file."
  [phase ambience]
  (cond
    (= :reaction phase)   "border-rose-700/70 bg-rose-950/40"
    (= :night ambience)   "border-indigo-700/70 bg-indigo-950/50"
    (= :day ambience)     "border-amber-700/50 bg-amber-950/25"
    (= :end ambience)     "border-amber-500/70 bg-amber-900/30"
    :else                 "border-slate-700 bg-slate-900/70"))

(defn- round-strip
  "Where in the day-night cycle the table is. Icons only on a phone, except the
   current step, which is the one anybody is looking for; every label from `sm`
   up. Screen readers get every name either way."
  []
  (when-let [steps @(rf/subscribe [::sub/round-steps])]
    ;; Wraps rather than squeezing: at a column's width "Morgen ·
    ;; unterbrochen" pushed its neighbours over the connectors.
    [:ol {:class "flex flex-wrap items-center gap-1" :aria-label (t :stage/progress)}
     (for [{:keys [step state interrupted?]} steps]
       ^{:key (str step)}
       [:li {:class "flex items-center gap-1 shrink-0"
             :aria-current (when (= :current state) "step")}
        [:span {:class (str "flex items-center gap-1 rounded-full px-2 py-1 text-xs whitespace-nowrap "
                            (case state
                              :current (if interrupted?
                                         "bg-rose-600 text-white font-bold ring-2 ring-rose-300/60 "
                                         "bg-slate-100 text-slate-900 font-bold ")
                              :done    "text-slate-500 "
                              "text-slate-400 bg-slate-800/60 "))}
         [:span {:aria-hidden true} (phase-icon step)]
         [:span {:class (if (= :current state) "" "sr-only sm:not-sr-only")}
          (t (keyword "step" (name step)))
          (when interrupted? (str " · " (t :stage/interrupted)))]]
        ;; The connector, except after the last step.
        (when-not (= step (:step (peek steps)))
          [:span {:aria-hidden true
                  :class (str "h-px w-2 sm:w-4 shrink-0 "
                              (if (= :done state) "bg-slate-500" "bg-slate-700"))}])])]))

(defn- host-absent-banner
  "The host has been gone past his grace period, said where everybody looks.

   Without it the table sees only its consequences — a clock that came on by
   itself, a button offering somebody's seat — and neither explains itself. The
   button is drawn from `:actions` like every other: the server offers the seat
   only where taking it reveals nothing, and only to who is still here."
  []
  (when-let [{:keys [name clock? claim?]} @(rf/subscribe [::sub/host-absence])]
    [:div {:class "rounded-xl border-2 border-amber-600/70 bg-amber-950/40 px-4 py-3 space-y-2"
           :data-testid "host-absent"}
     [:div {:class "font-semibold text-amber-200"} (str "⚠ " (t :absence/title name))]
     [:p {:class "text-sm text-amber-100/80"}
      (t (if clock? :absence/clock-hint :absence/claim-hint))]
     (when claim?
       [btn (action-name :claim-host) #(rf/dispatch [::ev/act :claim-host])
        {:testid "claim-host"}])]))

(defn- latest-news
  "The last thing that mattered, so folding the Chronik hides nothing anyone
   needs. Rendered through the Chronik's own sentences, so it can never say it
   differently."
  []
  (when-let [entries @(rf/subscribe [::sub/latest-news])]
    (let [players @(rf/subscribe [::sub/players])
          rows (i18n/chronicle (lc) players entries {:show-all? false})]
      (when (seq rows)
        [:div {:class "text-sm flex gap-2 items-baseline"}
         [:span {:class "shrink-0 text-xs uppercase tracking-wide text-slate-400"}
          (t :stage/latest)]
         [:span {:class "text-slate-100"}
          (str/join " · " (map :text (reverse rows)))]]))))

(defn- night-strip
  "The night as the narrator would run it: every role it calls tonight, in
   order. Only the role used to be shown, so nobody could tell how far the
   night had come or that the Hexe was still to wake.

   Whoever may watch the night move sees the one being called lit up and the
   finished ones ticked: the Spielleiter, and the whole table in a room without
   one. A player in a narrated room gets the list alone. The progress was
   public for everyone once, and with bots at the table it told everyone which
   seats were human: a bot answers a second and a half after its role is called,
   a person takes longer, and the strip showed how long each role stayed lit.
   Who gets which is the server's decision, and a plan without states is the
   list, see view/night-plan."
  []
  (let [plan      @(rf/subscribe [::sub/night-plan])
        narrator? @(rf/subscribe [::sub/narrator?])
        progress? @(rf/subscribe [::sub/night-progress?])]
    [:div {:class "space-y-1" :data-testid "night-strip"}
     ;; The Spielleiter reads it as his cue, everybody else as news.
     [:div {:class "text-xs text-slate-400"}
      (t (cond narrator? :stage/call-label
               progress? :stage/called-label
               :else     :stage/roster-label))]
     [:ol {:class "flex flex-wrap items-center gap-1.5"}
      (if progress?
        (for [{:keys [role state]} plan]
          ^{:key (str role)}
          [:li {:class (str "inline-flex items-center gap-1 rounded-lg px-2.5 py-1 text-sm "
                            (case state
                              :current "bg-indigo-900/80 border border-indigo-500 text-indigo-50 font-semibold"
                              :done    "text-slate-500 line-through decoration-slate-600"
                              "text-slate-300 border border-slate-700"))
                :aria-current (when (= :current state) "step")
                :data-state (name state)}
           (when (= :done state) [:span {:aria-hidden true} "✓"])
           [:span {:aria-hidden true} (i18n/icon-of role)]
           (role-name role)])
        (for [{:keys [role]} plan]
          ^{:key (str role)}
          [:li {:class "inline-flex items-center gap-1 rounded-lg px-2.5 py-1 text-sm text-slate-300 border border-slate-700"}
           [:span {:aria-hidden true} (i18n/icon-of role)]
           (role-name role)]))]]))

(defn phase-stage
  "Where are we, what is happening, and what just happened — one panel, first on
   every screen.

   It replaced a bare phase name in the corner. A first-time player read 'Anklage'
   and learned nothing from it, and nothing on screen said it would be followed by
   a vote; the Spielleiter narrates that out loud, but only to people who were
   listening. So the stage says it in a sentence, shows the whole cycle with this
   step lit, and lists the roles the night calls. Who holds one is never on it;
   which one is being called only where the server says so, see `night-strip`.

   The turn banner lives at its foot rather than in a box of its own, because
   'what is happening' and 'is it me' are read in the same glance.

   The phase's name, the clock and the room code are in the `top-bar` above:
   they are wanted from anywhere on the page, the explanation only here."
  []
  (let [phase @(rf/subscribe [::sub/phase])
        view @(rf/subscribe [::sub/view])
        plan @(rf/subscribe [::sub/night-plan])
        narrator? @(rf/subscribe [::sub/narrator?])
        ambience @(rf/subscribe [::sub/ambience])]
    [:section {:class (str "rounded-2xl border-2 p-4 space-y-3 transition-colors duration-700 "
                           (stage-classes phase ambience))}
     ;; Off the board, so named here: everybody should know who is calling
     ;; the night. Next to his name, so "who is calling the night" and
     ;; "nobody is" are read in one glance.
     (when-let [n (:narrator view)]
       [:div {:class "flex flex-wrap items-center gap-1.5"}
        [pill (t :lobby/narrator-is (get-in view [:players n :name])) :host]
        (when (:host-absent? view) [pill (t :game/absent) :absent])])

     [:p {:class "text-sm sm:text-base text-slate-200"}
      (if (= :game-over phase)
        [:span {:class "text-xl font-bold text-amber-300"} (winner-line (:winner view))]
        ;; The first day has no trial — see phases/trial-day? — and says so,
        ;; or the table waits for an accusation step that never comes.
        (cond
          ;; Where the Spielleiter paces the day, his word ends it, not the
          ;; last ballot or the last "fertig": the stage said otherwise and
          ;; the table waited for an end that had already come.
          (and (= :discussion phase) (:trial? view))
          (t (if (:paced? view) :explain/trial-paced :explain/trial) (:votes-needed view))
          ;; Which last move the table waits for: the dead player's card is
          ;; public by now, so naming the Jäger or the Bürgermeister tells
          ;; nobody anything new.
          (= :reaction phase)
          (t (case (:reaction-type view)
               :reaction/jaeger-shot       :explain/reaction-jaeger
               :reaction/mayor-succession  :explain/reaction-mayor
               :explain/reaction))
          (= :discussion phase)
          (t (if (:paced? view) :explain/first-discussion-paced :explain/first-discussion))
          ;; The Spielleiter has no card to look at; his part of the deal is
          ;; checking it and opening the night.
          (and (= :setup phase) narrator?) (t :explain/setup-narrator)
          ;; And the verdict is his to announce, and the night his to call.
          (and (= :day-resolve phase) narrator?) (t :explain/day-resolve-narrator)
          :else (t (keyword "explain" (name (or phase :setup))))))]

     [host-absent-banner]

     (when (and (= :night phase) (seq plan))
       [night-strip])

     [:div {:class "overflow-x-auto -mx-1 px-1"} [round-strip]]

     ;; Not while the morning or the verdict card is open: it tells the same
     ;; news, larger, and the two read as the page repeating itself.
     ;; At the end too: under "Das Dorf gewinnt", the line that decided it —
     ;; "Ida wurde vom Dorf gerichtet".
     (when-not (or @(rf/subscribe [::sub/dawn-news]) @(rf/subscribe [::sub/verdict-news]))
       [latest-news])]))

;; -------------------------------------------------------------------- chat ---

(defn- chat-line
  "One message: its channel in a word, its sender, its text."
  [m]
  ;; A long word or a link breaks rather than running off the panel.
  [:div {:class "[overflow-wrap:anywhere]"}
   ;; The channel in a word, not only a colour: a wolves' whisper and a
   ;; public line differed in hue alone.
   (when-let [k (case (:channel m) :wolves :chat/tag-wolves :dead :chat/tag-dead
                                   :narrator :chat/tag-narrator nil)]
     [:span {:class (str "mr-1 rounded px-1 text-[10px] font-bold uppercase tracking-wide "
                         (case (:channel m)
                           :wolves   "bg-rose-950 text-rose-300"
                           :dead     "bg-slate-800 text-slate-400"
                           "bg-violet-950 text-violet-300"))}
      (t k)])
   [:span {:class (case (:channel m)
                    :wolves   "text-rose-400 font-semibold"
                    :dead     "text-slate-500 font-semibold"
                    :narrator "text-violet-300 font-semibold"
                    "text-indigo-300 font-semibold")}
    (:name m) ": "]
   [:span {:class (when (= :dead (:channel m)) "text-slate-500")} (:text m)]])

(defn- chat-log
  "The messages, following the newest as it comes while the reader is at the
   bottom. The list never scrolled by itself, so the newest accusation landed
   below the edge of a full panel for everybody who was not scrolling it.

   Whoever has scrolled up to read back stays where they are, until they send
   something themselves. Opening the phone's Gespräch tab always starts at the
   end: the panel is hidden on the other tabs, and a hidden list cannot be
   scrolled, so whatever came meanwhile was waiting below the edge."
  [_msgs _tab _me]
  (let [node    (atom nil)
        stuck?  (atom true)
        to-end! #(when-let [n @node] (set! (.-scrollTop n) (.-scrollHeight n)))]
    (r/create-class
     {:display-name "chat-log"
      :component-did-mount (fn [_] (to-end!))
      :component-did-update
      (fn [this [_ _ old-tab]]
        (let [[_ msgs tab me] (r/argv this)]
          (when (or @stuck?
                    (and (= :chat tab) (not= :chat old-tab))
                    (= (:from (peek msgs)) me))
            (reset! stuck? true)
            (to-end!))))
      :reagent-render
      (fn [msgs _tab _me]
        ;; A test hook: the one scrolling element here, which a browser test
        ;; has to read the scroll position of, and it has no role or text.
        [:div {:class "flex-1 overflow-y-auto px-4 py-2 space-y-1 text-sm"
               :data-testid "chat-log"
               :ref #(reset! node %)
               :on-scroll (fn [e]
                            (let [n (.-currentTarget e)]
                              (reset! stuck? (< (- (.-scrollHeight n) (.-scrollTop n) (.-clientHeight n))
                                                40))))}
         (for [[i m] (map-indexed vector msgs)]
           ^{:key i} [chat-line m])])})))

(defn chat-panel []
  (let [msgs @(rf/subscribe [::sub/chat])
        actions @(rf/subscribe [::sub/actions])
        me @(rf/subscribe [::sub/me-view])
        phase @(rf/subscribe [::sub/phase])
        allowed? (contains? actions :chat)
        ;; Mirrors `room/chat-audience`, which is what actually routes — this
        ;; only labels it, and it labels the Spielleiter first because he stands
        ;; outside both of the other channels.
        channel (cond (and (:narrator? me) (not= :lobby phase)) :narrator
                      (false? (:alive? me)) :dead
                      (= :night phase) :wolves)]
    [:div {:class "flex flex-col h-[65dvh] lg:h-80 rounded-xl border border-slate-700 bg-slate-900/80 overflow-hidden"}
     [:div {:class "px-4 py-2 bg-slate-800 text-sm font-bold uppercase tracking-wide"}
      (t :game/chat)]
     [chat-log msgs (:tab (tab-state)) (:id me)]
     [:div {:class "border-t border-slate-700 p-2 space-y-1"}
      (when (and allowed? channel)
        ;; The label is derived from the same state the server routes on, so it
        ;; cannot promise the wrong audience.
        [:div {:class (case channel
                        :wolves   "text-xs text-rose-400"
                        :narrator "text-xs text-violet-300"
                        "text-xs text-slate-500")}
         (t (case channel
              :wolves   :game/wolves-channel
              :narrator :game/narrator-channel
              :game/dead-channel))])
      [:div {:class "flex gap-2"}
       [:div {:class "flex-1"}
        ;; Closed when there is nobody you may talk to — the wolves' turn for
        ;; everyone else, the Weißer Werwolf's own: typing a line only to be
        ;; told "Jetzt darfst du nicht sprechen" was the old way to learn it.
        [field :text (if allowed? (t :game/chat-hint) (t :game/chat-closed))
         {:on-enter [::ev/send-chat] :maxlength 500 :disabled? (not allowed?)}]]
       [btn "→" #(rf/dispatch [::ev/send-chat]) {:disabled? (not allowed?)}]]]]))

;; -------------------------------------------------------------------- lobby ---

(defn- leave-button
  "Two taps, like the GM's public overrides, and for a reason of the same kind:
   the first tap is already final. Leaving gives up the seat and hangs up the
   call, and on a phone this button sits a thumb away from 'start' — a seat
   lost by brushing it means asking the table for the code again.

   Inline rather than `js/confirm`: a browser dialog on a phone is a modal in
   the wrong typeface that looks like the page broke."
  []
  (let [armed? @(rf/subscribe [::sub/leave-armed?])
        phase (:phase @(rf/subscribe [::sub/view]))]
    (if armed?
      [:<>
       [btn (t :lobby/leave-confirm) #(rf/dispatch [::ev/leave]) {:tone :danger}]
       [btn (t :lobby/leave-cancel) #(rf/dispatch [::ev/form-set :leave nil]) {:tone :ghost}]]
      [btn (t :lobby/leave) #(rf/dispatch [::ev/form-set :leave phase]) {:tone :quiet}])))

;; -------------------------------------------------------------------- bar ---

(defn- clock [secs]
  (str (quot secs 60) ":" (when (< (mod secs 60) 10) "0") (mod secs 60)))

(def ^:private chip
  "inline-flex items-center gap-1 rounded-full border px-2.5 py-1 text-xs whitespace-nowrap ")

(defn- role-chip
  "Who you are, always in sight, however far down the page you are. The card
   itself, with what it does, is `me-panel`; this only has to remind."
  []
  (let [me @(rf/subscribe [::sub/me-view])
        role (:role me)]
    (cond
      (:narrator? me)
      [:span {:class (str chip "border-violet-700 bg-violet-950/60 text-violet-100")
              :title (t :narrator/title)}
       [:span {:aria-hidden true} "📜"]
       [:span {:class "sr-only sm:not-sr-only"} (t :narrator/title)]]
      role
      [:span {:class (str chip (if (:alive? me)
                                 "border-emerald-700 bg-emerald-950/60 text-emerald-100"
                                 "border-rose-900 bg-rose-950/40 text-rose-200 line-through"))
              :data-testid "role-chip"
              :title (role-name role)}
       ;; The icon alone on a phone: the name beside it squeezed the phase's
       ;; title to "Bürgermeister…". The card says the name in full.
       [:span {:aria-hidden true} (i18n/icon-of role)]
       [:span {:class "sr-only sm:not-sr-only"} (role-name role)]])))

(defn- bar-clock
  "The phase's time, in the corner where a clock is looked for. A paused clock
   says so: frozen digits read as a broken client."
  []
  (let [paused? (:paused? @(rf/subscribe [::sub/view]))
        secs @(rf/subscribe [::sub/seconds-left])]
    (cond
      paused? [:span {:class (str chip "border-amber-700 text-amber-300 font-semibold")}
               (str "⏸ " (t :game/paused))]
      secs [:span {:class (str chip "font-mono tabular-nums "
                               (if (< secs 11)
                                 "border-rose-600 text-rose-300"
                                 "border-slate-700 text-slate-200"))
                   :data-testid "clock"}
            (clock secs)])))

(defn- voice-quick
  "The call, from the bar, on a phone: one tap to join, then one to mute. The
   whole panel, with who is in the call, is further down; on a wide screen it
   is always in view, so this is not drawn there."
  []
  (when (and @(rf/subscribe [::sub/audio-available?])
             (exists? js/isSecureContext) js/isSecureContext)
    (let [state  @(rf/subscribe [::sub/audio-state])
          muted? @(rf/subscribe [::sub/audio-muted?])
          b (fn [label icon on-click tone]
              [:button {:class (str "lg:hidden h-8 w-8 grid place-items-center rounded-full border text-base "
                                    tone)
                        :title label :aria-label label :on-click on-click}
               icon])]
      (case state
        :idle    [b (t :voice/join) "🎧" #(rf/dispatch [::ev/join-audio])
                  "border-slate-600 bg-slate-800"]
        :joining [b (t :voice/joining) "…" nil "border-slate-700 opacity-60"]
        :joined  [b (t (if muted? :voice/unmute :voice/mute)) (if muted? "🔇" "🎙")
                  #(rf/dispatch [::ev/toggle-mute])
                  (if muted? "border-slate-600 bg-slate-800" "border-amber-400 bg-amber-500/20")]
        nil))))

(defn- version-line []
  [:div {:class "text-xs text-slate-600" :data-testid "app-version"}
   (let [{:keys [version commit]} @(rf/subscribe [::sub/build])]
     (str "v" (or version build-info/version) (when commit (str " · " commit))))])

(defn- top-bar
  "The one line that is always there: where the table is, who you are, how
   long is left. Everything that used to sit in the stage's corner — the room
   code, the language, the chime, the way out — went with it, so the stage can
   be about the game.

   A wide screen has room for the switches; a phone gets them behind ⋯.
   `title` is the bar's heading, `sub` the small line under it, `code` the
   room code where the screen has no bigger place for it, `leave?` whether
   this screen offers a way out at all."
  [{:keys [icon title sub code leave?]} & right]
  (let [view @(rf/subscribe [::sub/view])
        ;; Open for this room and this moment only: a menu left open is shut
        ;; by the next phase, rather than covering the night that begins.
        here [(:room-id @(rf/subscribe [::sub/me])) (:phase view) (:night view)]
        open? (= here (:menu @(rf/subscribe [::sub/form])))
        close! #(rf/dispatch [::ev/form-set :menu nil])
        switches (fn [] [:<> [language-switch] [sound-switch]])]
    [:<>
     ;; A tap anywhere else closes it, as a menu does.
     (when open?
       [:div {:class "fixed inset-0 z-20 lg:hidden" :aria-hidden true :on-click close!}])
     [:header {:class "sticky top-0 z-30 -mx-4 sm:-mx-6 -mt-4 sm:-mt-6 mb-4 px-4 sm:px-6 py-2
                      border-b border-slate-800 bg-slate-950/85 backdrop-blur
                      flex items-center gap-3"
              :data-testid "top-bar"}
     [:div {:class "flex items-center gap-2 min-w-0 flex-1"}
      [:span {:class "text-2xl leading-none" :aria-hidden true} icon]
      [:div {:class "min-w-0"}
       ;; Wraps and hyphenates rather than truncating: "Rollenverga…" and
       ;; "Berat…" were what a phone showed of the one word that says where
       ;; the game is.
       [:h2 {:class "text-base sm:text-lg font-bold leading-tight hyphens-auto [overflow-wrap:anywhere]"} title]
       (when sub [:div {:class "text-xs text-slate-400 truncate"} sub])]]
     (into [:div {:class "flex items-center gap-1.5 shrink-0"}] right)
     [:div {:class "hidden lg:flex items-center gap-1.5 shrink-0"}
      (when code [:span {:class (str chip "border-slate-700 text-slate-300")}
                  (t :bar/room) [:span {:class "font-mono tracking-widest"} code]])
      [switches]
      (when leave? [leave-button])]
     [:div {:class "relative lg:hidden"}
      [:button {:class (str "h-8 w-8 grid place-items-center rounded-full border text-lg leading-none "
                            (if open? "border-indigo-400 bg-indigo-950" "border-slate-600 bg-slate-800"))
                :aria-label (t :bar/menu) :aria-expanded open?
                :data-testid "bar-menu"
                :on-click (if open? close! #(rf/dispatch [::ev/form-set :menu here]))}
       "⋯"]
      (when open?
        [:div {:class "absolute right-0 top-full mt-2 w-64 rounded-xl border border-slate-700
                       bg-slate-900 shadow-2xl p-3 space-y-3"}
         (when code
           [:div {:class "text-sm text-slate-400"}
            (str (t :bar/room) " ") [:span {:class "font-mono tracking-widest text-slate-100"} code]])
         [:div {:class "flex flex-wrap items-center gap-2"} [switches]]
         (when leave? [:div {:class "flex flex-wrap gap-2"} [leave-button]])
         [version-line]])]]]))

(defn- table-settings
  "How this table will play: with a Spielleiter or without, with a clock or
   without, with a password or open. Everybody reads it — joining a game whose
   host will not be playing is worth knowing before the cards are dealt — and
   only the host gets the switches, because only the host is offered the
   actions. One line each, the value in a word: the sentences that explained
   every setting made this the longest thing in the lobby."
  []
  (let [actions   @(rf/subscribe [::sub/actions])
        narrated? @(rf/subscribe [::sub/narrated?])
        timer?    @(rf/subscribe [::sub/timer?])
        narrator? @(rf/subscribe [::sub/narrator?])
        host?     @(rf/subscribe [::sub/host?])
        locked?   @(rf/subscribe [::sub/locked?])
        players   @(rf/subscribe [::sub/players])
        row (fn [label value switch & [hint]]
              [:div {:class "py-2 space-y-1"}
               [:div {:class "flex flex-wrap items-center justify-between gap-2"}
                [:div {:class "min-w-0"}
                 [:span {:class "text-slate-400"} (str label " · ")]
                 [:span {:class "font-semibold text-slate-100"} value]]
                switch]
               ;; A sentence, or a row of choices under the label.
               (cond (string? hint) [:p {:class "text-xs text-slate-400"} hint]
                     hint hint)])]
    [:div {:class "rounded-xl border border-slate-700 bg-slate-900/60 px-3 py-1 divide-y divide-slate-800 text-sm"
           :data-testid "table-settings"}
     ;; Said to the Spielleiter in so many words — including the one who just
     ;; inherited the seat because the previous host walked out.
     (when narrator?
       [:div {:class "py-2 font-semibold text-violet-100" :data-testid "you-narrate"}
        (str "📜 " (t :lobby/you-narrate))])
     [row (t :lobby/mode)
      (t (if narrated? :lobby/mode-short-narrated :lobby/mode-short-players))
      (when (contains? actions :gm/toggle-narrated)
        [btn (t (if narrated? :lobby/play-along :lobby/narrate))
         #(rf/dispatch [::ev/act :gm/toggle-narrated])
         {:tone :quiet :testid "toggle-narrated"}])
      ;; The one setting that changes who plays, so the one that says what it
      ;; means.
      (t (if narrated? :lobby/mode-narrated :lobby/mode-players))]
     [row (t :lobby/timer)
      (t (if timer? :lobby/timer-short-on :lobby/timer-short-off))
      (when (contains? actions :gm/toggle-timer)
        [btn (t (if timer? :lobby/timer-switch-off :lobby/timer-switch-on))
         #(rf/dispatch [::ev/act :gm/toggle-timer])
         {:tone :quiet :testid "toggle-timer"}])]
     ;; The two clocks that set the pace, while there is a clock: without one
     ;; the Spielleiter paces the table and a length would mean nothing. One
     ;; tap per step rather than a number to type on a phone.
     (when timer?
       (let [durations @(rf/subscribe [::sub/durations])
             steps     @(rf/subscribe [::sub/duration-steps])
             set?      (contains? actions :gm/set-duration)]
         (for [phase [:discussion :night]
               :let [secs (get durations phase)]
               :when secs]
           ^{:key (str phase)}
           [row (t (keyword "duration" (name phase)))
            (i18n/duration-text (lc) secs)
            nil
            (when set?
              [:div {:class "flex flex-wrap gap-1.5"}
               (for [n (get steps phase)]
                 ^{:key n}
                 [btn (i18n/duration-text (lc) n)
                  #(rf/dispatch [::ev/act-with :gm/set-duration {:phase phase :secs n}])
                  {:tone (if (= n secs) :primary :quiet)}])])])))
     ;; The rule variants. Everybody reads the value, since a table should know
     ;; before the deal whether the wolves eat on the first night; the hint is
     ;; for the one who decides, or the lobby grows four sentences longer for
     ;; everyone. The values come from the server spelled out, so nothing here
     ;; knows a default.
     (let [rules     @(rf/subscribe [::sub/rules])
           switch?   (contains? actions :gm/set-rule)]
       (for [r [:mayor? :first-night-kill? :first-day-trial? :reveal-to-dead?]
             :let [on? (get rules r)]
             :when (some? on?)]
         ^{:key (str r)}
         [row (t (i18n/rule-key r))
          (t (if on? :rule/on :rule/off))
          (when switch?
            [btn (t (if on? :rule/switch-off :rule/switch-on))
             #(rf/dispatch [::ev/act-with :gm/set-rule {:rule r :on? (not on?)}])
             {:tone :quiet :testid (str "rule-" (name (i18n/rule-key r)))}])
          (when switch? (t (i18n/rule-key r "-hint")))]))
     ;; Seats the server plays, so one person can test a whole game alone.
     ;; The button is drawn from `:actions` like the switches above: the
     ;; server offers it to the host while the table has room, and to nobody
     ;; else. Removing a bot is the seat's own menu, like any seat.
     [row (t :lobby/bots)
      (str (count (filter :bot? (vals players))))
      (when (contains? actions :gm/add-bot)
        [btn (action-name :gm/add-bot)
         #(rf/dispatch [::ev/act :gm/add-bot])
         {:tone :quiet :testid "add-bot"}])
      (t :lobby/bots-hint)]
     ;; The lock. Everybody reads whether there is one; only the host gets the
     ;; box, and the server checks that again, since the host is the one thing
     ;; here that is not an engine action the view could offer.
     [row (t :lobby/password)
      (if locked? (str "🔒 " (t :lobby/password-short-on)) (t :lobby/password-short-off))
      (when (and host? locked?)
        [btn (t :lobby/password-clear) #(rf/dispatch [::ev/clear-password])
         {:tone :quiet :testid "clear-password"}])]
     (when host?
       [:div {:class "py-2 flex gap-2"}
        [:div {:class "flex-1 min-w-0"}
         [field :lobby-password (t :lobby/password-new)
          {:maxlength 64 :testid "lobby-password" :on-enter [::ev/set-password]}]]
        [btn (t (if locked? :lobby/password-change :lobby/password-set))
         #(rf/dispatch [::ev/set-password])
         {:tone :quiet :testid "set-password"}]])]))

(defn- deck-chips
  "A composition as a row of cards: icon, name, and a count when there is more
   than one. Wraps rather than scrolls — a phone at 360px fits three or four to
   a line, and a deck that runs off the side is a deck somebody misreads."
  [entries testid]
  [:div {:class "flex flex-wrap gap-1.5" :data-testid testid}
   (for [[role n] entries]
     ^{:key (str role)}
     [:span {:class "inline-flex items-center gap-1 rounded-full bg-slate-800 border border-slate-700
                     px-2 py-0.5 text-xs text-slate-200"
             :data-role (name role) :data-count n}
      [:span {:aria-hidden true} (i18n/icon-of role)]
      [:span (role-name role)]
      (when (> n 1) [:span {:class "font-bold text-slate-100"} (str "×" n)])])])

(defn- deck-stepper
  "One special in the host's deck: what it is, what it does, and how many.

   The description is small text under the name rather than behind a tap. The
   host choosing between the Beschützer and the Hexe is exactly the person who
   needs to read both, and a tooltip does not exist on a phone."
  [{:keys [role n can-add? can-remove?]} limit]
  [:div {:class "flex items-center gap-2 py-1.5" :data-testid (str "deck-row-" (name role))}
   [:span {:class "text-xl w-7 shrink-0 text-center" :aria-hidden true} (i18n/icon-of role)]
   [:div {:class "min-w-0 flex-1"}
    [:div {:class (str "font-semibold " (if (pos? n) "text-slate-100" "text-slate-400"))}
     (role-name role)]
    [:div {:class "text-xs text-slate-400 leading-snug"} (role-desc role)]]
   [:div {:class "flex items-center shrink-0"}
    [:button {:class "h-9 w-9 rounded-l-lg bg-slate-700 hover:bg-slate-600 text-lg font-bold
                      disabled:opacity-30 disabled:cursor-not-allowed"
              :disabled (not can-remove?)
              :aria-label (t :deck/less (role-name role))
              :data-testid (str "deck-minus-" (name role))
              :on-click #(rf/dispatch [::ev/deck-step role -1 limit])}
     "−"]
    [:span {:class "h-9 w-8 flex items-center justify-center bg-slate-800 tabular-nums font-bold"
            :data-testid (str "deck-count-" (name role))}
     n]
    [:button {:class "h-9 w-9 rounded-r-lg bg-slate-700 hover:bg-slate-600 text-lg font-bold
                      disabled:opacity-30 disabled:cursor-not-allowed"
              :disabled (not can-add?)
              :aria-label (t :deck/more (role-name role))
              :data-testid (str "deck-plus-" (name role))
              :on-click #(rf/dispatch [::ev/deck-step role 1 limit])}
     "+"]]])

(defn- deck-problem-line [{:keys [problem specials table]}]
  (when problem
    [:p {:class "text-sm font-semibold text-amber-300" :data-testid "deck-problem"}
     (str "⚠ " (i18n/deck-problem-text (lc) problem specials table))]))

(defn- roles-panel
  "Which roles are in the game. Everyone reads it — at a real table the deck is
   said out loud before anybody looks at a card — and the host gets the switch
   and the steppers, because only the host is offered `:gm/set-deck`.

   Every tap sends the whole deck and the server answers with the next view.
   The one thing shown ahead of that answer is the count under the host's
   thumb — see `events/deck-step-fx` for why. A deck the table cannot play is still a deck the
   host may hold on the way to one it can, so the steppers never refuse for
   THAT reason — the server's `:deck-problem` says what is missing instead."
  []
  (let [actions @(rf/subscribe [::sub/actions])
        view    @(rf/subscribe [::sub/view])
        {:keys [custom? rows dealt fill centre villager] :as panel}
        @(rf/subscribe [::sub/deck-panel])
        edit?   (contains? actions :gm/set-deck)
        seg     (fn [label on? testid on-click]
                  [:button {:class (str "px-3 py-1.5 text-xs font-semibold transition "
                                        (if on?
                                          "bg-violet-600 text-white "
                                          "bg-slate-800 text-slate-300 hover:bg-slate-700 "))
                            :aria-pressed on?
                            :data-testid testid
                            :on-click (when-not on? on-click)}
                   label])]
    [:div {:class "rounded-xl border border-violet-800/60 bg-violet-950/20 p-3 space-y-3 text-sm"
           :data-testid "deck-panel"}
     [:div {:class "flex flex-wrap items-center justify-between gap-2"}
      [:span {:class "font-semibold text-violet-200"} (str "🃏 " (t :deck/title))]
      (if edit?
        [:div {:class "flex rounded-lg overflow-hidden border border-slate-600"}
         [seg (t :deck/auto) (not custom?) "deck-auto"
          #(rf/dispatch [::ev/deck-auto])]
         [seg (t :deck/custom) custom? "deck-custom"
          #(rf/dispatch [::ev/act-with :gm/set-deck
                         {:deck (sub/deck-from-preview (:deck-preview view))}])]]
        [:span {:class "text-xs text-slate-400"} (t (if custom? :deck/custom :deck/auto))])]
     [:p {:class "text-xs text-slate-400"}
      ;; To the Spielleiter himself, in the second person: "Der Spielleiter
      ;; hat die Rollen gewählt" read oddly to the one who had.
      (t (cond (and custom? edit?) :deck/custom-hint-own
               custom?             :deck/custom-hint
               :else               :deck/auto-hint))]
     (if (and edit? custom?)
       [:div
        [:div {:class "divide-y divide-slate-800"}
         (for [row rows]
           ^{:key (str (:role row))}
           [deck-stepper row (:max row)])]
        ;; The filler is a consequence, not a choice — so it has no steppers,
        ;; and says what it does instead. Not when the specials take every
        ;; seat: 'Dorfbewohner ×0 fill the remaining seats' names a card nobody
        ;; gets, for seats that do not exist.
        (when (pos? fill)
          [:div {:class "flex items-center gap-2 pt-2 border-t border-slate-800"
                 :data-testid "deck-fill"}
           [:span {:class "text-xl w-7 shrink-0 text-center" :aria-hidden true}
            (i18n/icon-of villager)]
           [:span {:class "flex-1 min-w-0 text-slate-300"}
            (str (role-name villager) " ×" fill " · " (t :deck/fill))]])]
       [deck-chips dealt "deck-dealt"])
     (when (seq centre)
       [:div {:class "space-y-1"}
        [:div {:class "text-xs uppercase tracking-wide text-slate-400"} (t :deck/centre)]
        [deck-chips centre "deck-centre"]])
     [deck-problem-line panel]]))

(defn- deck-strip
  "The composition during the game, in one line. What was SHUFFLED, not what
   anybody holds now — the server builds it from the deck for exactly that
   reason, so neither the Dieb's swap nor the Spielleiter's setup changes show."
  []
  (let [{:keys [dealt centre]} @(rf/subscribe [::sub/deck-panel])]
    (when (seq dealt)
      [:div {:class "text-xs text-slate-400 leading-relaxed" :data-testid "deck-strip"}
       [:span {:class "uppercase tracking-wide"} (str "🃏 " (t :deck/in-game) ": ")]
       [:span {:class "text-slate-300"} (i18n/deck-summary (lc) (into {} dealt))]
       (when (seq centre)
         [:span (str " · " (t :deck/centre) ": "
                     (i18n/deck-summary (lc) (into {} centre)))])])))

(defn- invite-link [code]
  (str (.-origin js/location) "/?join=" code))

(def ^:private qr-path
  "The dark modules of a QR code for `text`, as one SVG path in module units.
   Memoized: the lobby re-renders on every view, the link never changes."
  (memoize
   (fn [text]
     (let [rows (.-data (encode text #js {:ecc "M" :border 2}))
           n (alength rows)]
       {:n n
        :d (str/join (for [y (range n)
                           :let [row (aget rows y)]
                           x (range n)
                           :when (aget row x)]
                       (str "M" x " " y "h1v1h-1z")))}))))

(defn- qr-code
  "The invitation link as a QR code, for the people at the same table: they
   point their camera at the host's screen instead of typing a code. Drawn
   here from the matrix `uqr` computes rather than through its SVG string,
   and dark on white whatever the theme, because that is what a camera reads."
  [text]
  (let [{:keys [n d]} (qr-path text)]
    [:svg {:class "w-24 h-24 shrink-0 rounded-lg bg-white"
           :viewBox (str "0 0 " n " " n)
           :shape-rendering "crispEdges"
           :role "img"
           :aria-label (t :lobby/qr)
           :data-testid "invite-qr"}
     [:path {:fill "#0f172a" :d d}]]))

(defn- share!
  "The phone's own share sheet where there is one — WhatsApp, Signal, a text —
   and the clipboard where there is not. A link rather than the code alone:
   it opens the start page with the code already filled in."
  [code]
  (let [url (invite-link code)]
    (if (exists? js/navigator.share)
      (-> (.share js/navigator #js {:title (t :app/title) :text (t :lobby/invite-text code) :url url})
          (.catch (fn [_] nil)))
      (some-> js/navigator.clipboard
              (.writeText url)
              (.then #(rf/dispatch [::ev/form-set :copied code]))
              (.catch (fn [_] nil))))))

(defn- invite-card
  "The room code, large, and the way to hand it out. Next to each other,
   because the two are handed out together."
  []
  (let [code (:room-id @(rf/subscribe [::sub/me]))
        view @(rf/subscribe [::sub/view])
        copied? (= code (:copied @(rf/subscribe [::sub/form])))]
    [:section {:class "rounded-xl border border-slate-700 bg-slate-900/60 p-4 flex flex-wrap items-center gap-4"
               :data-testid "invite"}
     [qr-code (invite-link code)]
     [:div {:class "flex-1 min-w-0 space-y-2"}
      [:div {:class "text-xs uppercase tracking-wide text-slate-400"} (t :lobby/share)]
      [:div {:class "font-mono text-4xl tracking-[0.3em] text-indigo-300"} code]
      (when (:locked? view)
        [:div {:class "text-xs text-slate-400" :data-testid "lobby-locked"}
         (str "🔒 " (t :landing/locked))])
      [btn (if copied? (str "✓ " (t :lobby/link-copied)) (str "🔗 " (t :lobby/share-link)))
       #(share! code) {:tone :ghost :testid "share-link"}]]]))

(defn- guest-card
  "What a guest is waiting for, and on whom. The host sees the switches and
   the start button; everybody else saw the same lobby without them and was
   left to guess whether anything was expected of them."
  []
  (let [host? @(rf/subscribe [::sub/host?])
        view  @(rf/subscribe [::sub/view])
        host  (get-in view [:players (:host view) :name])]
    (when (and (not host?) host)
      [:section {:class "rounded-xl border-2 border-emerald-700 bg-emerald-950/40 px-4 py-3"
                 :data-testid "guest-card"}
       [:div {:class "font-bold text-emerald-100"} (t :lobby/you-are-in)]
       [:div {:class "text-sm text-emerald-100/80"} (t :lobby/host-starts host)]])))

(defn- start-dock
  "The start, or why there is none yet. Pinned to the foot of a phone's
   screen like the moves are in the game, so the host never has to scroll
   past the deck to find it."
  []
  (let [view    @(rf/subscribe [::sub/view])
        actions @(rf/subscribe [::sub/actions])
        host?   @(rf/subscribe [::sub/host?])
        ;; The people who will be dealt a card. The Spielleiter is in the room
        ;; but not at the table, and the server counts the same way when it
        ;; decides whether the game may start.
        table (count (remove #(= % (:narrator view)) (keys (:players view))))]
    [:div {:class "space-y-1 max-lg:-mx-4 max-lg:px-4 max-lg:py-3
                   max-lg:bg-slate-950/95 max-lg:backdrop-blur max-lg:border-t max-lg:border-slate-800"
           :style {:padding-bottom "max(0.75rem, env(safe-area-inset-bottom))"}}
     (cond
       (contains? actions :start-game)
       [:button {:class "w-full px-4 py-3 rounded-xl text-base font-bold bg-indigo-600 hover:bg-indigo-500 text-white"
                 :on-click #(rf/dispatch [::ev/act :start-game])}
        (t :lobby/start)]

       ;; The deck, not the head count, is what stops this table. Saying
       ;; "waiting for more players" here would send the host to wait for
       ;; people when what he has to do is take a role out. The reason itself
       ;; is said once, at the foot of the Rollen panel, right under the
       ;; steppers that caused it and fix it.
       (and host? (:deck-problem view))
       [:p {:class "text-sm text-amber-300 text-center"} (t :lobby/fix-deck)]

       :else
       [:p {:class "text-sm text-slate-400 text-center"}
        (if host? (t :lobby/need-more) (t :game/waiting))])
     ;; The host may start under the recommended size, so say so rather than
     ;; letting a start button next to "3 / 5" look like a bug. Derived from
     ;; the offer, not from a rule of its own: if the server did not offer
     ;; :start-game, the table is below the deck's floor and there is nothing
     ;; to recommend.
     (when (and (contains? actions :start-game)
                (< table (:min-players view 5)))
       [:p {:class "text-xs text-amber-400/90 text-center"}
        (t :lobby/below-recommended (:min-players view))])]))

(defn lobby []
  ;; The same frame as the game: the bar on top, one column on a phone, three
  ;; on a wide screen — the table on the left, the invitation, the settings
  ;; and the start in the middle, the call and the talk on the right — so
  ;; starting the game changes what is in the columns, not where things are.
  ;;
  ;; The call comes second on a phone, straight under the code: the lobby is
  ;; where a call gets joined in practice — everyone is arriving, nobody is
  ;; mid-decision, and sorting out microphones before the deal beats doing it
  ;; during the first night.
  (let [view @(rf/subscribe [::sub/view])
        table (count (remove #(= % (:narrator view)) (keys (:players view))))]
    [:div
     [top-bar {:icon "🚪" :title (t :lobby/title) :leave? true}]
     [:div {:class "flex flex-col gap-4 lg:grid lg:items-start lg:gap-5
                    lg:grid-cols-[minmax(0,1fr)_minmax(0,1.4fr)_minmax(0,1fr)]"}
      [:div {:class "contents lg:flex lg:flex-col lg:gap-3"}
       ;; The count against the CEILING, with the recommendation beside it. It
       ;; was "2 / 5", the minimum in the place where a maximum goes, and was
       ;; read as a five-player cap on an eighteen-seat table.
       [:div {:class "max-lg:order-4 text-sm text-slate-400"}
        (t :lobby/count table (:max-players view 18) (:min-players view 5))]
       [:div {:class "max-lg:order-4"} [player-grid]]]
      [:div {:class "contents lg:flex lg:flex-col lg:gap-4"}
       [:div {:class "max-lg:order-1"} [invite-card]]
       [:div {:class "max-lg:order-3 empty:hidden"} [guest-card]]
       [:div {:class "max-lg:order-3 empty:hidden"} [host-absent-banner]]
       [:div {:class "max-lg:order-5"} [table-settings]]
       [:div {:class "max-lg:order-6"} [roles-panel]]
       ;; Sticky on the flex item itself: inside a wrapper of its own height
       ;; it would have nowhere to stick.
       [:div {:class "max-lg:order-last max-lg:sticky max-lg:bottom-0 max-lg:z-20"} [start-dock]]]
      [:div {:class "contents lg:flex lg:flex-col lg:gap-4"}
       [:div {:class "max-lg:order-2 empty:hidden"} [voice-panel]]
       [:div {:class "max-lg:order-7"} [chat-panel]]]]]))

;; --------------------------------------------------------------------- game ---

(defn- recap-cast
  "Who was who: one row per player, icon and card first, fate underneath. One
   column on purpose — at 390px a table of name, role and fate side by side
   wraps every cell, and a list reads top to bottom like the cards being turned."
  [players roster]
  (let [loc (lc)]
    [:ul {:class "divide-y divide-slate-800"}
     (for [{:keys [id role alive?] :as p} roster]
       ^{:key id}
       [:li {:class "py-1.5 flex items-start gap-2 text-sm" :data-testid "recap-player"}
        [:span {:class "text-xl leading-none shrink-0 pt-0.5" :aria-hidden true} (i18n/icon-of role)]
        [:div {:class "min-w-0 flex-1"}
         [:div {:class "flex flex-wrap items-baseline gap-x-2"}
          [:span {:class "font-semibold text-slate-100 break-words"}
           (or (get-in players [id :name]) (str "#" id))]
          [:span {:class "text-slate-300"} (role-name role)]
          (for [tag (recap/cast-tags loc p)]
            ^{:key tag} [:span {:class "text-xs text-slate-400"} tag])]
         [:div {:class (if alive? "text-xs text-emerald-300/90" "text-xs text-rose-300/90")}
          (str (if alive? "✓ " "† ") (recap/fate-text loc p))]]])]))

(defn- recap-round
  "One night or day, folded. Native <details> rather than app state: it needs no
   event, survives every re-render, and a screen reader already knows what it is."
  [players round]
  (let [loc (lc)
        rows (recap/round-lines loc players round)]
    [:details {:class "rounded-lg border border-slate-800 bg-slate-950/40"
               :data-testid "recap-round"}
     [:summary {:class "cursor-pointer select-none px-3 py-2 text-sm font-semibold text-slate-200"}
      (str (recap/round-icon round) " " (recap/round-title loc round))]
     [:ul {:class "px-3 pb-2 space-y-1.5"}
      (for [[i {:keys [icon tone text votes]}] (map-indexed vector rows)]
        ^{:key i}
        [:li {:class (str "text-sm flex gap-2 " (log-classes tone))}
         [:span {:class "shrink-0" :aria-hidden true} icon]
         [:div {:class "min-w-0 break-words"}
          [:div text]
          (when votes [:div {:class "text-xs text-slate-400 font-normal"} votes])]])]]))

(defn- recap-panel
  "The Rückblick: every card turned over and every night told, once the game is
   decided. Rendered only from what the server sent as facts — `:recap` arrives
   with the view at :game-over and never before (see room/with-recap) — through
   the reader's own dictionary. Nothing here knows a rule of the game."
  []
  (let [view @(rf/subscribe [::sub/view])
        {:keys [rounds] roster :players} (:recap view)]
    (when (and (= :game-over (:phase view)) (seq roster))
      [:section {:class "rounded-xl border border-slate-700 bg-slate-900/80 p-3 sm:p-4 space-y-3"
                 :data-testid "recap"}
       [:div
        [:h3 {:class "text-sm font-bold uppercase tracking-wide text-amber-200"}
         (str "📜 " (t :recap/title))]
        [:p {:class "text-xs text-slate-400 mt-0.5"} (t :recap/hint)]]
       [:div
        [:div {:class "text-xs uppercase tracking-wide text-slate-400"} (t :recap/cast)]
        [recap-cast (:players view) roster]]
       (when (seq rounds)
         [:div {:class "space-y-2"}
          (for [[i round] (map-indexed vector rounds)]
            ^{:key i} [recap-round (:players view) round])])])))

(defn- table-record
  "How the table has fared since it sat down: from the second game of a room
   on, who won how often and which cards they held."
  []
  (when-let [{:keys [games rows]} @(rf/subscribe [::sub/table-record])]
    [:div {:class "rounded-lg border border-slate-700 bg-slate-900/60 p-3 space-y-2"
           :data-testid "table-record"}
     [:div {:class "text-sm font-bold text-slate-200"} (str "🏆 " (t :record/title games))]
     [:ul {:class "divide-y divide-slate-800"}
      (for [{:keys [id name played won roles]} rows]
        ^{:key id}
        [:li {:class "py-1.5 flex items-center justify-between gap-3 text-sm"}
         [:div {:class "min-w-0"}
          [:div {:class "font-semibold truncate"} name]
          [:div {:class "text-xs text-slate-400"}
           (str/join " · " (for [[r n] roles]
                             (str (i18n/icon-of r) " " (role-name r) (when (> n 1) (str " ×" n)))))]]
         [:div {:class "shrink-0 text-right"}
          [:div {:class "font-mono"} (str won " / " played)]
          [:div {:class "text-xs text-slate-500"} (t :record/won)]]])]]))

(defn- game-over-panel
  "The end of the game, and the way out of it.

   There was no way out: at :game-over the engine offered no actions, so the
   final screen was a board nobody could leave except by closing the tab. The
   button is rendered from `:actions` like everything else — the engine now
   offers :leave once the game is decided."
  []
  (let [view @(rf/subscribe [::sub/view])
        actions @(rf/subscribe [::sub/actions])]
    (when (= :game-over (:phase view))
      [:div {:class "rounded-xl border-2 border-amber-600 bg-amber-950/30 p-4 space-y-3"}
       ;; Who won is the stage's headline now, one screen-height up; saying it
       ;; twice made the end of the game read like a stutter.
       ;; Every role is public now — view-for reveals them all once the game is
       ;; decided — so the table can finally read who everyone was.
       ;; The host's rematch: everyone stays seated and the cards are dealt
       ;; again. The others are told it is coming, so leaving is not the only
       ;; thing the screen seems to offer them.
       (if (contains? actions :play-again)
         [btn (t :action/play-again) #(rf/dispatch [::ev/act :play-again])
          {:testid "play-again"}]
         [:p {:class "text-sm text-amber-100/80"} (t :game/play-again-wait)])
       ;; One tap, unlike the lobby's `leave-button`. Nothing is in progress
       ;; to lose any more, and this is the move the screen exists to offer —
       ;; asking 'really?' of the only way forward is friction, not safety.
       (when (contains? actions :leave)
         [btn (t :game/leave-room) #(rf/dispatch [::ev/leave])
          {:tone (if (contains? actions :play-again) :quiet :primary)}])
       [table-record]
       ;; Below the way out rather than above it: the story is for reading at
       ;; leisure, the button for the people who already want the next round.
       [recap-panel]])))

(defn- news-card
  "A moment told once and large: what it did, in the Chronik's own sentences,
   and the card each of its dead held. The morning and the verdict both read
   this way; `footer` is whatever the moment asks of the reader."
  [{:keys [entries icon title testid]} & footer]
  (let [players @(rf/subscribe [::sub/players])
        rows    (i18n/chronicle (lc) players entries {:show-all? false})
        ;; Read off the entries, not the rows: "Das Dorf richtet Anna" tells
        ;; her death for the line that would have, and the card came out in
        ;; the colour of a quiet night.
        death?  (some #(= :player/died (:type %)) entries)]
    (when (seq rows)
      (into
       [:section {:class (str "rounded-xl border-2 p-4 space-y-3 text-center "
                              (if death? "border-rose-700 bg-rose-950/40" "border-sky-800 bg-sky-950/30"))
                  :data-testid testid}
        [:div {:class "text-3xl" :aria-hidden true} icon]
        [:h3 {:class "text-xs font-bold uppercase tracking-wide text-slate-300"} title]
        (for [[i {:keys [text]}] (map-indexed vector (reverse rows))]
          ^{:key i}
          [:p {:class (str "text-lg font-semibold " (if death? "text-rose-100" "text-sky-100"))} text])
        ;; The card each of them held, which a death turns over for everybody.
        ;; A card of its own rather than a word after the name: whose it was
        ;; is the one thing the table wants to read off this.
        (when-let [dead (seq (filter #(and (= :player/died (:type %)) (:role %)) entries))]
          [:div {:class "flex flex-wrap justify-center gap-2"}
           (for [{:keys [player role]} dead]
             ^{:key player}
             [:span {:class "rounded-lg border border-rose-800/70 bg-rose-950/60 px-3 py-1.5 text-rose-100"}
              (str (get-in players [player :name]) ": ")
              [:span {:class "font-semibold"} (str (i18n/icon-of role) " " (role-name role))]])])]
       footer))))

(defn- dawn-card
  "The morning, told once and large: who did not survive the night and what
   they were, or that the night was quiet. A line under the stage was easy to
   read past while everybody started talking. Gone with \"Schließen\", and for
   good that day; the stage's \"Zuletzt\" line keeps saying it."
  []
  (when-let [entries @(rf/subscribe [::sub/dawn-news])]
    (let [id (sub/dawn-id @(rf/subscribe [::sub/view]))]
      [news-card {:entries entries :icon "🌅" :title (t :dawn/title) :testid "dawn"}
       [btn (t :dawn/ok) #(rf/dispatch [::ev/dawn-seen id]) {:tone :ghost :testid "dawn-ok"}]])))

(defn- verdict-card
  "Whom the village condemned and what he was, before the night falls.

   The night used to fall in the same instant as the verdict: the card the
   lynch turned over went into the Chronik while the screen was already dark,
   and the table asked to see it first. The server now holds the day on it
   (phases/verdict-held?), and this is what the table looks at meanwhile. No
   button: the night ends it for everybody at once, on the clock or on the
   Spielleiter's word."
  []
  (when-let [entries @(rf/subscribe [::sub/verdict-news])]
    [news-card {:entries entries :icon "⚖️" :title (t :verdict/title) :testid "verdict"}]))

(defn- tab-state
  "Which tab a phone shows, and how much chat is unread. The tab is per room,
   like the menu: a new room starts on Jetzt."
  []
  (let [form @(rf/subscribe [::sub/form])
        me   @(rf/subscribe [::sub/me])
        room (:room-id me)
        tab  (if (= room (:tab-room form)) (:tab form :now) :now)
        msgs @(rf/subscribe [::sub/chat])
        seen @(rf/subscribe [::sub/chat-seen])]
    {:tab tab
     :unread (if (= :chat tab) 0 (sub/unread-chat msgs seen (:player-id me)))
     :go! (fn [k]
            ;; Leaving or entering the chat marks it read; what arrives while
            ;; it is open is read as it arrives.
            (when (or (= :chat k) (= :chat tab))
              (rf/dispatch [::ev/chat-seen (:at (peek msgs))]))
            (rf/dispatch [::ev/form-set :tab-room room])
            (rf/dispatch [::ev/form-set :tab k])
            (js/window.scrollTo 0 0))}))

(defn- tab-bar
  "A phone's four places: what to do now, the table, the talk and the story.
   They used to be one column, nine player cards long, with the chat and the
   Chronik at the bottom of it. Not on a wide screen, which shows them side
   by side."
  []
  (let [{:keys [tab unread go!]} (tab-state)
        my-turn? @(rf/subscribe [::sub/my-turn?])
        item (fn [k icon label badge]
               [:button {:class (str "relative flex flex-col items-center gap-0.5 py-2 text-[11px] "
                                     (if (= k tab) "text-indigo-300 font-semibold" "text-slate-400"))
                         :aria-current (when (= k tab) "page")
                         :data-testid (str "tab-" (name k))
                         :on-click #(go! k)}
                [:span {:class "text-lg leading-none" :aria-hidden true} icon]
                label
                badge])]
    [:nav {:class "fixed inset-x-0 bottom-0 z-40 lg:hidden grid grid-cols-4
                   border-t border-slate-800 bg-slate-950/95 backdrop-blur"
           :style {:padding-bottom "env(safe-area-inset-bottom)"}}
     [item :now "👉" (t :tab/now)
      (when (and my-turn? (not= :now tab))
        [:span {:class "absolute top-1.5 right-[30%] w-2.5 h-2.5 rounded-full bg-emerald-400"}])]
     [item :table "👥" (t :tab/table) nil]
     [item :chat "💬" (t :game/chat)
      (when (pos? unread)
        [:span {:class "absolute top-1 right-[22%] min-w-4 h-4 px-1 rounded-full bg-rose-600
                        text-white text-[10px] leading-4 text-center"
                :data-testid "chat-unread"}
         (if (> unread 9) "9+" unread)])]
     [item :log "📜" (t :game/log) nil]]))

(defn- turn-dock
  "\"Du bist dran\", above the tabs, while it is true and the phone is showing
   something else: whoever is reading the chat still learns it, and one tap
   takes them back to Jetzt."
  []
  (let [my-turn? @(rf/subscribe [::sub/my-turn?])
        secs     @(rf/subscribe [::sub/seconds-left])
        {:keys [tab go!]} (tab-state)]
    (when (and my-turn? (not= :now tab))
      [:button {:class "fixed inset-x-0 bottom-14 z-40 lg:hidden flex items-center justify-between gap-3
                        px-4 py-3 bg-emerald-600 text-white font-bold text-left
                        border-t-2 border-emerald-300"
                :data-testid "turn-dock"
                :on-click #(go! :now)}
       [:span (str "👉 " (t :turn/yours))]
       (when secs [:span {:class "font-mono"} (clock secs)])])))

(defn- ballot-panel
  "The day's vote at a glance: a bar for everybody with votes, filling towards
   the majority it takes, so the table sees who is close and how close. The
   card badges said \"3 Stimmen\" and left the reader to know the threshold.

   The threshold names what it is a majority of, and the row the
   Bürgermeister's ballot lies on says so in words. In a playtest three of
   five living players voted for the same man, it took four, and nothing on
   screen said why; a bare crown beside a name read as \"he is the mayor\"."
  []
  (when-let [{:keys [needed total mayor rows abstained]} @(rf/subscribe [::sub/ballot])]
    [:section {:class "rounded-xl border border-amber-800/60 bg-amber-950/20 p-3 space-y-2"
               :data-testid "ballot"}
     [:div {:class "flex items-baseline justify-between gap-2"}
      [:h3 {:class "text-sm font-bold text-amber-200"} (str "⚖️ " (t :ballot/title))]
      [:span {:class "text-xs text-amber-200/80"} (t :ballot/needed needed total)]]
     (if (empty? rows)
       [:p {:class "text-sm text-slate-400"} (t :ballot/none)]
       [:ul {:class "space-y-1.5"}
        (for [{:keys [id name count mayor?]} rows
              :let [enough? (>= count needed)]]
          ^{:key id}
          [:li {:data-testid (str "ballot-" id)}
           [:div {:class "flex justify-between gap-2 text-sm"}
            [:span {:class "flex min-w-0 items-baseline gap-1.5"}
             [:span {:class "truncate"} name]
             (when mayor?
               [:span {:class "shrink-0 rounded bg-amber-900/60 px-1.5 text-xs text-amber-200"
                       :title (t :ballot/mayor)}
                (t :ballot/mayor-mark mayor)
                [:span {:class "sr-only"} (str ", " (t :ballot/mayor))]])]
            [:span {:class (str "font-mono " (if enough? "text-rose-300" "text-slate-300"))}
             (str count " / " needed)]]
           [:div {:class "h-2 rounded-full bg-slate-800 overflow-hidden"}
            [:div {:class (str "h-full rounded-full " (if enough? "bg-rose-500" "bg-amber-500"))
                   :style {:width (str (min 100 (* 100 (/ count needed))) "%")}}]]])])
     (when (pos? abstained)
       [:p {:class "text-xs text-slate-400"} (t :ballot/abstained abstained)])]))

(defn game []
  ;; A phone shows one of four tabs, a wide screen three columns: the table on
  ;; the left, what is happening and what you do in the middle, the story and
  ;; the talk on the right. One tree serves both: below `lg` the column
  ;; wrappers are display:contents, so every panel is a direct item of one
  ;; flex column and carries its own tab and `max-lg:order`; from `lg` up the
  ;; wrappers are real columns and the tab classes do nothing.
  ;;
  ;; It used to be one column on a phone, nine player cards long, with the
  ;; chat and the Chronik a few screens down — the one record of what the
  ;; night did was the last thing you could reach.
  ;;
  ;; The board is on Jetzt as well while a tap on it is a move, since picking
  ;; a player is what the card above it is asking for.
  ;;
  ;; `empty:hidden` is load-bearing: several panels render nothing most of
  ;; the time, and an empty flex item still takes a gap.
  (let [phase    @(rf/subscribe [::sub/phase])
        view     @(rf/subscribe [::sub/view])
        actions  @(rf/subscribe [::sub/actions])
        {:keys [tab]} (tab-state)
        picking? (boolean (or (pending) (tap-action)))
        on (fn [tabs order]
             (str "empty:hidden " order " " (when-not (contains? tabs tab) "max-lg:hidden")))]
  ;; Room at the foot for the tabs, and for the turn dock above them when it
  ;; shows, so neither covers the last thing on the page.
  [:div {:class (if (and @(rf/subscribe [::sub/my-turn?]) (not= :now tab)) "pb-36 lg:pb-0" "pb-20 lg:pb-0")}
   ;; The way out of a game under way lives in the bar, as far from the moves
   ;; as the screen allows, and two taps like the lobby's. Not at the end,
   ;; where the game-over panel has its own one-tap way out.
   [top-bar {:icon   (phase-icon phase "🃏")
             :title  (phase-name phase)
             :sub    (when (pos? (:night view 0)) (t :stage/round (:night view)))
             :code   (:room-id @(rf/subscribe [::sub/me]))
             :leave? (and (contains? actions :leave) (not= :game-over phase))}
    [role-chip] [bar-clock] [voice-quick]]
   [target-prompt]
   [:div {:class "mt-4 flex flex-col gap-4 lg:grid lg:items-start lg:gap-5
                  lg:grid-cols-[minmax(0,1fr)_minmax(0,1.4fr)_minmax(0,1fr)]"}
    [:div {:class "contents lg:flex lg:flex-col lg:gap-4"}
     [:div {:class (on #{:now} "max-lg:order-6")} [me-panel]]
     [:div {:class (on #{:table} "max-lg:order-7")} [voice-panel]]
     [:div {:class (on (if picking? #{:now :table} #{:table}) "max-lg:order-5")} [player-grid]]
     ;; Under the board: the table reads it when it is reasoning about who
     ;; could be what, which is when it is looking at the board anyway.
     [:div {:class (on #{:table} "max-lg:order-8")} [deck-strip]]
     ;; His notes before his switches: the Spielleiter reads the night far
     ;; more often than he overrides it.
     [:div {:class (on #{:table} "max-lg:order-9")} [narrator-panel]]
     [:div {:class (on #{:table} "max-lg:order-9")} [gm-panel]]]
    [:div {:class "contents lg:flex lg:flex-col lg:gap-4"}
     [:div {:class (on #{:now} "max-lg:order-1")} [dawn-card]]
     [:div {:class (on #{:now} "max-lg:order-1")} [verdict-card]]
     [:div {:class (on #{:now} "max-lg:order-2")} [phase-stage]]
     [:div {:class (on #{:now} "max-lg:order-3")} [now-card]]
     ;; Straight under the moves during the vote: it is what everybody is
     ;; watching.
     [:div {:class (on #{:now} "max-lg:order-4")} [ballot-panel]]
     ;; Under the stage, whose headline says who won.
     [:div {:class (on #{:now} "max-lg:order-4")} [game-over-panel]]]
    [:div {:class "contents lg:flex lg:flex-col lg:gap-4"}
     [:div {:class (on #{:log} "max-lg:order-10")} [log-panel]]
     [:div {:class (on #{:chat} "max-lg:order-10")} [chat-panel]]]]
   [turn-dock]
   [tab-bar]]))

;; ---------------------------------------------------------------------- app ---

(def ^:private room-light
  "The room's light per ambience: a base colour and a glow from above. Night is a
   deep blue, the day a warmer dusk — still dark, because the text is light and
   the game is played in dim rooms — and the end is gold. Inline styles rather
   than classes so the colours can fade into each other."
  {:neutral {:base "#0f172a" :glow "rgba(100,116,139,0.10)"}
   :night   {:base "#070b1f" :glow "rgba(99,102,241,0.22)"}
   :day     {:base "#1b1a22" :glow "rgba(251,191,36,0.14)"}
   :end     {:base "#17130b" :glow "rgba(245,158,11,0.24)"}})

(defn- room-glow
  "One glow layer per light, cross-faded on opacity: a background-image cannot be
   transitioned, an opacity can."
  [current]
  [:div {:class "pointer-events-none fixed inset-0" :aria-hidden true}
   (for [[k {:keys [glow]}] room-light]
     ^{:key (str k)}
     [:div {:class "absolute inset-0"
            :style {:background-image (str "radial-gradient(ellipse 120% 60% at 50% -10%, "
                                           glow ", transparent 70%)")
                    :opacity (if (= k current) 1 0)
                    :transition "opacity 1.2s ease"}}])])

(defn app []
  (let [screen @(rf/subscribe [::sub/screen])
        phase @(rf/subscribe [::sub/phase])
        light (if (= :room screen) @(rf/subscribe [::sub/ambience]) :neutral)]
    [:div {:class "relative min-h-screen text-slate-100 font-sans"
           :style {:background-color (get-in room-light [light :base])
                   :transition "background-color 1.2s ease"}}
     [room-glow light]
     [connection-banner]
     [update-banner]
     [error-banner]
     [:div {:class "relative max-w-6xl mx-auto p-4 sm:p-6"}
      (case screen
        :landing [landing]
        :room (if (or (nil? phase) (= :lobby phase)) [lobby] [game])
        [landing])]]))
