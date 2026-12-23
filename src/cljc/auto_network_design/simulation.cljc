#_{:heph-ignore {:forbidden-words ["println"]}}
(ns auto-network-design.simulation
  "Simulation de bout en bout d'un réseau, posée sur le moteur à événements discrets
  d'auto-sim (`auto-sim.simulation-engine`).

  VERSION issue #3, toujours DÉTERMINISTE (un seul run, pas d'aléa ni de réplications ;
  demande = prévision journalière, délai = moyenne de l'arc). Événements :
  `:init`, `:demande`, `:allocation`, `:reappro`, `:expedition`, `:arrivee`.

  Nouveautés #3 — le réapprovisionnement :
  * politique (s, Q) sur la POSITION de stock (on-hand + on-order) : quand elle passe
    sous le point de commande, on commande une quantité fixe Q ;
  * le point de commande est DÉRIVÉ : `s = demande_pendant_le_délai + stock_de_sécurité`,
    le stock de sécurité étant pris dans ses deux modes — `:quantite` (un plancher) ou
    `:couverture` (un nombre de jours de demande) ;
  * l'approvisionnement choisit la première source utilisable (principal, puis secours
    dans l'ordre) et puise dans SON stock (le reroutage sur blocage viendra en #6).

  Indicateurs rendus au fil des contraintes : TAUX DE SERVICE et COÛT DE TRANSPORT.
  (Le coût de stock et les ruptures arriveront ensuite.)

  NON compilé/testé ici (Maven bloqué) : validation par la CI / la LA."
  (:require
   [auto-network-design.exemple             :as exemple]
   [auto-sim.simulation-engine              :as sim-engine]
   [auto-sim.simulation-engine.event-return :as event-return]))

;; --------------------------------------------------------------------------
;; Index du réseau (lecture dans des clés namespacées `nd`)
;; --------------------------------------------------------------------------

(defn- arrondi
  "Arrondi portable JVM/JS vers l'entier le plus proche."
  [x]
  (long #?(:clj (Math/round (double x))
           :cljs (js/Math.round x))))

(defn- client->centre
  "Map client -> centre qui le sert (`:nd/servi-par`)."
  [reseau]
  (into {} (map (juxt :nd/id :nd/servi-par)) (:nd/clients reseau)))

(defn- arcs-index
  "Map [origine destination] -> {:cout <coût transport> :delai <délai déterministe>}."
  [reseau]
  (into {}
        (map (fn [{:nd/keys [origine destination cout-transport delai]}]
               [[origine destination] {:cout cout-transport :delai (arrondi (:nd/moyenne delai))}]))
        (:nd/arcs reseau)))

(defn- stocks-initiaux
  "Map [centre reference] -> quantité initiale en stock."
  [reseau]
  (into {}
        (map (fn [{:nd/keys [centre reference quantite]}] [[centre reference] quantite]))
        (:nd/stocks reseau)))

(defn- appro-index
  "Map noeud -> {:principal <centre> :secours [<centre> …]}."
  [reseau]
  (into {}
        (map (fn [{:nd/keys [noeud-servi principal secours]}]
               [noeud-servi {:principal principal :secours (vec secours)}]))
        (:nd/approvisionnements reseau)))

(defn- demande-journaliere-index
  "Map [centre reference] -> demande journalière agrégée des clients servis par ce centre
  pour cette référence (sert au calcul du point de commande)."
  [reseau servi-par]
  (reduce (fn [acc {:nd/keys [client reference prevision-journaliere]}]
            (let [centre (get servi-par client)]
              (update acc [centre reference] (fnil + 0) prevision-journaliere)))
          {}
          (:nd/demande reseau)))

(defn- stock-de-securite-quantite
  "Quantité de stock de sécurité, selon le mode : `:quantite` -> la valeur ; `:couverture`
  -> la valeur (jours) multipliée par la demande journalière `dj`."
  [{:nd/keys [mode valeur]} dj]
  (case mode
    :quantite valeur
    :couverture (* valeur dj)
    0))

(defn- points-de-commande
  "Map [centre reference] -> {:seuil s :quantite-commande Q :source-principale P :secours [...]}.
  Le point de commande est dérivé : s = demande_pendant_le_délai + stock_de_sécurité."
  [reseau servi-par arcs appro dj-index]
  (into {}
        (map (fn [{:nd/keys [centre reference quantite-commande stock-de-securite]}]
               (let [dj (get dj-index [centre reference] 0)
                     {:keys [principal secours]} (get appro centre)
                     delai-appro (get-in arcs [[principal centre] :delai] 0)
                     ss (stock-de-securite-quantite stock-de-securite dj)
                     seuil (+ (* dj delai-appro) ss)]
                 [[centre reference]
                  {:seuil seuil
                   :quantite-commande quantite-commande
                   :source-principale principal
                   :secours (vec secours)}])))
        (:nd/politiques reseau)))

;; --------------------------------------------------------------------------
;; Journal (logs lisibles, portés par l'état)
;; --------------------------------------------------------------------------

(defn- journalise
  [state date message]
  (update state :nd/journal (fnil conj []) {:nd/jour date :nd/message message}))

(defn imprimer-journal
  "Affiche le journal d'un résultat de simulation, une ligne par événement."
  [{:nd/keys [journal]}]
  (doseq [{:nd/keys [jour message]} journal] (println (str "[j" jour "] " message))))

;; --------------------------------------------------------------------------
;; Événements (fermés sur le réseau et ses index)
;; --------------------------------------------------------------------------

(defn- position-de-stock
  "On-hand + on-order pour [centre reference]."
  [state centre reference]
  (+ (get-in state [:nd/stocks [centre reference]] 0)
     (get-in state [:nd/en-commande [centre reference]] 0)))

(defn evenements
  "Construit la map des événements (type -> fn) pour ce `reseau`."
  [reseau]
  (let [servi-par (client->centre reseau)
        arcs (arcs-index reseau)
        appro (appro-index reseau)
        dj-index (demande-journaliere-index reseau servi-par)
        pdc (points-de-commande reseau servi-par arcs appro dj-index)]
    {;; Amorce : stocks initiaux, on-order et compteurs.
     :init (fn [_event _state future-events]
             #::sim-engine{:state #:nd{:stocks (stocks-initiaux reseau)
                                       :en-commande {}
                                       :demande-total 0
                                       :servie-total 0
                                       :cout-transport 0
                                       :nb-reapprovisionnements 0
                                       :journal []}
                           :future-events future-events})
     ;; Une demande (quantité agrégée à une date) déclenche la décision d'allocation.
     :demande (fn [{::sim-engine/keys [date]
                    :nd/keys [client reference quantite]}
                   state
                   future-events]
                (-> #::sim-engine{:state (journalise state
                                                     date
                                                     (str "demande " client "/" reference " x"
                                                          quantite))
                                  :future-events future-events}
                    (event-return/add-event {::sim-engine/type :allocation
                                             ::sim-engine/date date
                                             :nd/client client
                                             :nd/reference reference
                                             :nd/quantite quantite})))
     ;; Allocation : servir selon le stock du centre, puis contrôler le point de commande.
     :allocation (fn [{::sim-engine/keys [date]
                       :nd/keys [client reference quantite]}
                      state
                      future-events]
                   (let [centre (get servi-par client)
                         dispo (get-in state [:nd/stocks [centre reference]] 0)
                         servie (min quantite dispo)
                         state' (-> state
                                    (update-in [:nd/stocks [centre reference]] (fnil - 0) servie)
                                    (update :nd/demande-total (fnil + 0) quantite)
                                    (update :nd/servie-total (fnil + 0) servie)
                                    (journalise date
                                                (str "allocation " centre " -> " client "/"
                                                     reference " demandé " quantite " servi "
                                                     servie)))
                         sous-seuil? (and (contains? pdc [centre reference])
                                          (<= (position-de-stock state' centre reference)
                                              (get-in pdc [[centre reference] :seuil])))]
                     (cond-> #::sim-engine{:state state' :future-events future-events}
                       (pos? servie) (event-return/add-event {::sim-engine/type :expedition
                                                              ::sim-engine/date date
                                                              :nd/origine centre
                                                              :nd/destination client
                                                              :nd/vers-centre false
                                                              :nd/reference reference
                                                              :nd/quantite servie})
                       sous-seuil? (event-return/add-event {::sim-engine/type :reappro
                                                            ::sim-engine/date date
                                                            :nd/centre centre
                                                            :nd/reference reference}))))
     ;; Passage sous le point de commande : commander Q à la première source utilisable.
     :reappro (fn [{::sim-engine/keys [date]
                    :nd/keys [centre reference]}
                   state
                   future-events]
                (let [{:keys [quantite-commande source-principale secours]} (get pdc
                                                                                 [centre reference])
                      sources (into [source-principale] secours)
                      source (first (filter #(pos? (get-in state [:nd/stocks [% reference]] 0))
                                            sources))]
                  (if (nil? source)
                    #::sim-engine{:state (journalise state
                                                     date
                                                     (str "réappro IMPOSSIBLE " centre "/" reference
                                                          " (aucune source avec stock)"))
                                  :future-events future-events}
                    (let [dispo-source (get-in state [:nd/stocks [source reference]] 0)
                          q (min quantite-commande dispo-source)
                          state' (-> state
                                     (update-in [:nd/stocks [source reference]] - q)
                                     (update-in [:nd/en-commande [centre reference]] (fnil + 0) q)
                                     (update :nd/nb-reapprovisionnements (fnil inc 0))
                                     (journalise date
                                                 (str "réappro " source " -> " centre "/" reference
                                                      " x" q)))]
                      (-> #::sim-engine{:state state' :future-events future-events}
                          (event-return/add-event {::sim-engine/type :expedition
                                                   ::sim-engine/date date
                                                   :nd/origine source
                                                   :nd/destination centre
                                                   :nd/vers-centre true
                                                   :nd/reference reference
                                                   :nd/quantite q}))))))
     ;; Départ d'expédition : coût de transport + délai déterministe, puis arrivée.
     :expedition (fn [{::sim-engine/keys [date]
                       :nd/keys [origine destination vers-centre reference quantite]}
                      state
                      future-events]
                   (let [{:keys [cout delai]} (get arcs [origine destination] {:cout 0 :delai 0})
                         state' (-> state
                                    (update :nd/cout-transport (fnil + 0) cout)
                                    (journalise date
                                                (str "expédition " origine " -> " destination "/"
                                                     reference " x" quantite " (coût " cout
                                                     ", délai " delai "j)")))]
                     (-> #::sim-engine{:state state' :future-events future-events}
                         (event-return/add-event {::sim-engine/type :arrivee
                                                  :nd/destination destination
                                                  :nd/vers-centre vers-centre
                                                  :nd/reference reference
                                                  :nd/quantite quantite}
                                                 (+ date delai)))))
     ;; Arrivée : dans un centre, le stock remonte et l'on-order se solde ; chez un client, livré.
     :arrivee (fn [{::sim-engine/keys [date]
                    :nd/keys [destination vers-centre reference quantite]}
                   state
                   future-events]
                (let [state' (if vers-centre
                               (-> state
                                   (update-in [:nd/stocks [destination reference]] (fnil + 0)
                                              quantite)
                                   (update-in [:nd/en-commande [destination reference]] (fnil - 0)
                                              quantite)
                                   (journalise date
                                               (str "réappro reçu " destination "/" reference " x"
                                                    quantite)))
                               (journalise state
                                           date
                                           (str "arrivée " destination "/" reference " x"
                                                quantite)))]
                  #::sim-engine{:state state' :future-events future-events}))}))

;; --------------------------------------------------------------------------
;; Modèle et exécution
;; --------------------------------------------------------------------------

(defn- evenements-demande
  "Les événements `:demande` déterministes : la prévision journalière pour chaque
  (client, référence) de `:nd/demande`, chaque jour de l'horizon `nb-jours`."
  [reseau nb-jours]
  (vec (for [{:nd/keys [client reference prevision-journaliere]} (:nd/demande reseau)
             jour (range nb-jours)]
         {::sim-engine/type :demande
          ::sim-engine/date jour
          :nd/client client
          :nd/reference reference
          :nd/quantite prevision-journaliere})))

(defn model-data
  "Construit le `model-data` auto-sim : amorce `:init`, puis toutes les demandes."
  [reseau nb-jours]
  {::sim-engine/ordering [[::sim-engine/field ::sim-engine/date]
                          [::sim-engine/type
                           [:init :demande :allocation :reappro :expedition :arrivee]]
                          [::sim-engine/field :nd/client]
                          [::sim-engine/field :nd/reference]]
   ::sim-engine/future-events (into [{::sim-engine/type :init ::sim-engine/date 0}]
                                    (evenements-demande reseau nb-jours))
   ::sim-engine/stopping-criterias []})

(defn registries
  [reseau]
  (-> (sim-engine/registries)
      (update ::sim-engine/event merge (evenements reseau))))

(defn model
  [reseau nb-jours]
  (-> (model-data reseau nb-jours)
      ;; garde-fou : borne le nombre d'itérations (le run s'arrête de toute façon
      ;; quand il n'y a plus d'événement futur).
      (update ::sim-engine/stopping-criterias
              conj
              [::sim-engine/iteration-nth #::sim-engine{:n 1000000}])
      (sim-engine/build-model (registries reseau))))

(defn executer
  "Exécute une simulation déterministe (un run) de `reseau` sur `nb-jours`, et renvoie
  un résultat : taux de service, coût de transport, nombre de réapprovisionnements, journal."
  ([reseau] (executer reseau 30))
  ([reseau nb-jours]
   (let [response (sim-engine/scheduler (model reseau nb-jours))
         state (::sim-engine/state (sim-engine/extract-snapshot response))
         {:nd/keys [demande-total servie-total cout-transport nb-reapprovisionnements journal]}
         state]
     #:nd{:taux-de-service (if (pos? demande-total) (/ (double servie-total) demande-total) 1.0)
          :demande-total demande-total
          :servie-total servie-total
          :cout-transport cout-transport
          :nb-reapprovisionnements nb-reapprovisionnements
          :journal journal})))

(defn executer-exemple
  "Raccourci : exécute le réseau d'exemple sur `nb-jours` (30 par défaut)."
  ([] (executer-exemple 30))
  ([nb-jours] (executer exemple/reseau-exemple nb-jours)))
