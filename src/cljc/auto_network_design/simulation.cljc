#_{:heph-ignore {:forbidden-words ["println"]}}
(ns auto-network-design.simulation
  "Simulation de bout en bout d'un réseau (issue #2), posée sur le moteur à événements
  discrets d'auto-sim (`auto-sim.simulation-engine`).

  PREMIÈRE VERSION, volontairement réduite :
  * UN SEUL run, DÉTERMINISTE — pas d'aléa (la façade `auto-sim.alea` n'existe pas encore)
    et pas de réplications (chantier à part dans auto-sim). La demande vaut la prévision
    journalière, le délai de transport vaut la moyenne de la loi de l'arc.
  * Noyau d'événements : `:demande`, `:allocation`, `:expedition`, `:arrivee`.
    Pas encore de réapprovisionnement (#3), de ruptures (#5) ni d'aléas/reroutage (#6).
  * Indicateurs rendus au fil des contraintes : ici le TAUX DE SERVICE et le COÛT DE
    TRANSPORT. (Le coût de stock arrivera avec la dynamique de réappro, #3.)

  Le résultat et les logs sont portés par l'état, pour rester lisibles et testables sur
  JVM comme en JS."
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
  "Map [origine destination] -> {:cout <coût transport> :delai <délai déterministe>}.
  Le délai déterministe est la moyenne de la loi de l'arc, arrondie."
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
;; Événements (fermés sur le réseau)
;; --------------------------------------------------------------------------

(defn evenements
  "Construit la map des événements (type -> fn) pour ce `reseau`.
  Chaque fn a la signature d'auto-sim : `[event state future-events]` et renvoie
  `#::sim-engine{:state ... :future-events ...}`."
  [reseau]
  (let [servi-par (client->centre reseau)
        arcs (arcs-index reseau)]
    {;; Amorce : pose les stocks initiaux et les compteurs dans l'état.
     :init (fn [_event _state future-events]
             #::sim-engine{:state #:nd{:stocks (stocks-initiaux reseau)
                                       :demande-total 0
                                       :servie-total 0
                                       :cout-transport 0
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
     ;; Décision d'allocation : servir tout/partie selon le stock du centre, le reste non servi.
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
                                                     servie)))]
                     (cond-> #::sim-engine{:state state' :future-events future-events}
                       (pos? servie) (event-return/add-event {::sim-engine/type :expedition
                                                              ::sim-engine/date date
                                                              :nd/centre centre
                                                              :nd/client client
                                                              :nd/reference reference
                                                              :nd/quantite servie}))))
     ;; Départ d'expédition : coût de transport + délai déterministe, puis arrivée.
     :expedition (fn [{::sim-engine/keys [date]
                       :nd/keys [centre client reference quantite]}
                      state
                      future-events]
                   (let [{:keys [cout delai]} (get arcs [centre client] {:cout 0 :delai 0})
                         state' (-> state
                                    (update :nd/cout-transport (fnil + 0) cout)
                                    (journalise date
                                                (str "expédition " centre " -> " client "/"
                                                     reference " x" quantite " (coût " cout
                                                     ", délai " delai "j)")))]
                     (-> #::sim-engine{:state state' :future-events future-events}
                         (event-return/add-event {::sim-engine/type :arrivee
                                                  :nd/client client
                                                  :nd/reference reference
                                                  :nd/quantite quantite}
                                                 (+ date delai)))))
     ;; Arrivée chez le client : livraison faite (pas de dynamique aval en #2).
     :arrivee (fn [{::sim-engine/keys [date]
                    :nd/keys [client reference quantite]}
                   state
                   future-events]
                #::sim-engine{:state (journalise state
                                                 date
                                                 (str "arrivée " client "/" reference " x"
                                                      quantite))
                              :future-events future-events})}))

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
                          [::sim-engine/type [:init :demande :allocation :expedition :arrivee]]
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
  un résultat : le taux de service, le coût de transport et le journal.
  `nb-jours` est volontairement court par défaut, pour un premier run lisible."
  ([reseau] (executer reseau 14))
  ([reseau nb-jours]
   (let [response (sim-engine/scheduler (model reseau nb-jours))
         state (::sim-engine/state (sim-engine/extract-snapshot response))
         {:nd/keys [demande-total servie-total cout-transport journal]} state]
     #:nd{:taux-de-service (if (pos? demande-total) (/ (double servie-total) demande-total) 1.0)
          :demande-total demande-total
          :servie-total servie-total
          :cout-transport cout-transport
          :journal journal})))

(defn executer-exemple
  "Raccourci : exécute le réseau d'exemple sur `nb-jours` (14 par défaut)."
  ([] (executer-exemple 14))
  ([nb-jours] (executer exemple/reseau-exemple nb-jours)))
