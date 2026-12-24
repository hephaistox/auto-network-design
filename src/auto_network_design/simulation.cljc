#_{:heph-ignore {:forbidden-words ["println"]}}
(ns auto-network-design.simulation
  "Simulation de bout en bout d'un réseau, posée sur le moteur à événements discrets
  d'auto-sim (`auto-sim.engine.*` : `scheduler`, `event-queue`, `event-ordering`).

  Un événement est daté par `::sim/bucket`, le jour ; son exécution est
  `(f event-return event bucket)`, où `event-return` porte `::sim/state` et
  `::sim/future-events` ; `event-queue/plan` en planifie un autre. Le déroulé s'arrête de
  lui-même quand il n'y a plus d'événement futur.

  Le déroulé est DÉTERMINISTE : une seule réplication, sans aléa (demande = vecteur de
  quantités par jour, délai = moyenne de l'arc) :
  * événements `:demande`, `:allocation`, `:reappro`, `:expedition`, `:arrivee` ;
  * réapprovisionnement (s, Q) sur la position de stock, selon la règle de chaque politique
    (`:nd/regle`), source principale puis secours ;
  * indicateurs : taux de service, coût de transport, nombre de réapprovisionnements."
  (:require
   [auto-network-design.exemple    :as exemple]
   [auto-network-design.registres  :as registres]
   [auto-network-design.reseau     :as reseau]
   [auto-sim                       :as-alias sim]
   [auto-sim.engine.event-ordering :as ordering]
   [auto-sim.engine.event-queue    :as queue]
   [auto-sim.engine.scheduler      :as scheduler]
   [clojure.math                   :as math]))

;; --------------------------------------------------------------------------
;; Index du réseau (lecture dans des clés namespacées `nd`)
;; --------------------------------------------------------------------------

(defn- arcs-index
  "Map [origine destination] -> {:cout <coût transport> :delai <délai déterministe>}.
  Le délai est celui que rend la loi de l'arc, prise dans le registre `lois`, arrondi au jour."
  [reseau lois]
  (into {}
        (map (fn [{:nd/keys [origine destination cout-transport delai]}]
               [[origine destination]
                {:cout cout-transport
                 :delai (math/round ((get-in lois [(:nd/loi delai) :f]) delai))}]))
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
        (map (fn [{:nd/keys [noeud-servi principal secours]}] [noeud-servi {:principal principal
                                                                            :secours (vec
                                                                                      secours)}]))
        (:nd/approvisionnements reseau)))

(defn- politiques-index
  "Map [centre reference] -> {:a-commander f :source-principale P :secours [...]}, où `f` est la règle de la
  politique, prise dans le registre `regles` : position de stock -> quantité à commander."
  [reseau appro regles]
  (into {}
        (map (fn [{:nd/keys [centre reference regle]
                   :as politique}]
               (let [{:keys [principal secours]} (get appro centre)]
                 [[centre reference]
                  {:a-commander ((get-in regles [regle :f]) politique)
                   :source-principale principal
                   :secours (vec secours)}])))
        (:nd/politiques reseau)))

;; --------------------------------------------------------------------------
;; État et journal (logs lisibles, portés par l'état)
;; --------------------------------------------------------------------------

(defn- etat-initial
  [reseau]
  #:nd{:stocks (stocks-initiaux reseau)
       :en-commande {}
       :demande-total 0
       :servie-total 0
       :cout-transport 0
       :nb-reapprovisionnements 0
       :journal []})

(defn- journalise
  [state date message]
  (update state
          :nd/journal
          (fnil conj [])
          {:nd/jour date
           :nd/message message}))

(defn imprimer-journal
  "Affiche le journal d'un résultat de simulation, une ligne par événement."
  [{:nd/keys [journal]}]
  (doseq [{:nd/keys [jour message]} journal] (println (str "[j" jour "] " message))))

(defn- position-de-stock
  "On-hand + on-order pour [centre reference]."
  [state centre reference]
  (+ (get-in state [:nd/stocks [centre reference]] 0)
     (get-in state [:nd/en-commande [centre reference]] 0)))

(defn- planifier
  "Ajoute `event` (une map `::sim/type` + `::sim/bucket` + données `nd`) à la file des
  événements futurs de `event-return`."
  [event-return event]
  (update event-return ::sim/future-events queue/plan event))

;; --------------------------------------------------------------------------
;; Événements (fermés sur le réseau et ses index)
;; Signature auto-sim : (fn [event-return event bucket]) -> event-return
;; --------------------------------------------------------------------------

(defn evenements
  "Construit le `::sim/event-registry` (type -> exécution) pour ce `reseau`, dont les lois et
  les règles sont prises dans `registres`."
  [reseau registres]
  (let [arcs (arcs-index reseau (:nd/lois registres))
        appro (appro-index reseau)
        politiques (politiques-index reseau appro (:nd/regles registres))]
    {;; Une demande (quantité agrégée à une date) déclenche la décision d'allocation.
     :demande
     (fn [event-return {:nd/keys [client reference quantite]}
          bucket]
       (->
         event-return
         (update ::sim/state journalise bucket (str "demande " client "/" reference " x" quantite))
         (planifier #::sim{:type :allocation
                           :bucket bucket
                           :nd/client client
                           :nd/reference reference
                           :nd/quantite quantite})))
     ;; Allocation : servir selon le stock du centre principal du client (ses secours
     ;; servent quand une liaison est bloquée : à construire, #6), puis demander à la règle du
     ;; centre s'il faut commander.
     :allocation (fn [event-return {:nd/keys [client reference quantite]}
                      bucket]
                   (let [state (::sim/state event-return)
                         centre (get-in appro [client :principal])
                         dispo (get-in state [:nd/stocks [centre reference]] 0)
                         servie (min quantite dispo)
                         state' (-> state
                                    (update-in [:nd/stocks [centre reference]] (fnil - 0) servie)
                                    (update :nd/demande-total (fnil + 0) quantite)
                                    (update :nd/servie-total (fnil + 0) servie)
                                    (journalise bucket
                                                (str "allocation " centre
                                                     " -> " client
                                                     "/" reference
                                                     " demandé " quantite
                                                     " servi " servie)))
                         {:keys [a-commander]} (get politiques [centre reference])
                         commander? (and a-commander
                                         (pos? (a-commander
                                                (position-de-stock state' centre reference))))]
                     (cond-> (assoc event-return ::sim/state state')
                       (pos? servie) (planifier #::sim{:type :expedition
                                                       :bucket bucket
                                                       :nd/origine centre
                                                       :nd/destination client
                                                       :nd/vers-centre false
                                                       :nd/reference reference
                                                       :nd/quantite servie})
                       commander? (planifier #::sim{:type :reappro
                                                    :bucket bucket
                                                    :nd/centre centre
                                                    :nd/reference reference}))))
     ;; Réapprovisionnement : commander à la première source qui a du stock. La quantité est relue ici : une
     ;; commande déjà partie le même jour compte dans la position, et n'est pas passée deux fois.
     :reappro
     (fn [event-return {:nd/keys [centre reference]}
          bucket]
       (let [state (::sim/state event-return)
             {:keys [a-commander source-principale secours]} (get politiques [centre reference])
             quantite (a-commander (position-de-stock state centre reference))
             sources (into [source-principale] secours)
             source (first (filter #(pos? (get-in state [:nd/stocks [% reference]] 0)) sources))]
         (cond
           (not (pos? quantite)) event-return
           (nil? source)
           (update event-return
                   ::sim/state
                   journalise
                   bucket
                   (str "réappro IMPOSSIBLE " centre "/" reference " (aucune source avec stock)"))
           :else (let [dispo-source (get-in state [:nd/stocks [source reference]] 0)
                       q (min quantite dispo-source)
                       state' (-> state
                                  (update-in [:nd/stocks [source reference]] - q)
                                  (update-in [:nd/en-commande [centre reference]] (fnil + 0) q)
                                  (update :nd/nb-reapprovisionnements (fnil inc 0))
                                  (journalise
                                   bucket
                                   (str "réappro " source " -> " centre "/" reference " x" q)))]
                   (-> (assoc event-return ::sim/state state')
                       (planifier #::sim{:type :expedition
                                         :bucket bucket
                                         :nd/origine source
                                         :nd/destination centre
                                         :nd/vers-centre true
                                         :nd/reference reference
                                         :nd/quantite q}))))))
     ;; Départ d'expédition : coût de transport + délai déterministe, puis arrivée.
     :expedition (fn [event-return {:nd/keys [origine destination vers-centre reference quantite]}
                      bucket]
                   (let [{:keys [cout delai]} (get arcs [origine destination])]
                     (-> event-return
                         (update ::sim/state
                                 (fn [state]
                                   (-> state
                                       (update :nd/cout-transport (fnil + 0) cout)
                                       (journalise bucket
                                                   (str "expédition "
                                                        origine
                                                        " -> "
                                                        destination
                                                        "/"
                                                        reference
                                                        " x"
                                                        quantite
                                                        " (coût "
                                                        cout
                                                        ", délai "
                                                        delai
                                                        "j)")))))
                         (planifier #::sim{:type :arrivee
                                           :bucket (+ bucket delai)
                                           :nd/destination destination
                                           :nd/vers-centre vers-centre
                                           :nd/reference reference
                                           :nd/quantite quantite}))))
     ;; Arrivée : dans un centre, le stock remonte et l'on-order se solde ; chez un client, livré.
     :arrivee (fn [event-return {:nd/keys [destination vers-centre reference quantite]}
                   bucket]
                (update
                 event-return
                 ::sim/state
                 (fn [state]
                   (if vers-centre
                     (-> state
                         (update-in [:nd/stocks [destination reference]] (fnil + 0) quantite)
                         (update-in [:nd/en-commande [destination reference]] (fnil - 0) quantite)
                         (journalise bucket
                                     (str "réappro reçu " destination "/" reference " x" quantite)))
                     (journalise state
                                 bucket
                                 (str "arrivée " destination "/" reference " x" quantite))))))}))

;; --------------------------------------------------------------------------
;; Modèle et exécution
;; --------------------------------------------------------------------------

(defn- sorter
  "Tri des événements : par date (`::sim/bucket`), puis par type (ordre logique d'une
  journée), puis par client et par référence ; le numéro de séquence départage à la fin."
  []
  (ordering/sorter (ordering/fields ::sim/bucket)
                   (ordering/types [:demande :allocation :reappro :expedition :arrivee])
                   (ordering/fields :nd/client)
                   (ordering/fields :nd/reference)))

(defn modele
  "Construit le modèle auto-sim de `reseau` : un sorter et le registre d'exécutions.

  Les paramètres sont validés ici, une seule fois : des registres mal formés ou un réseau incohérent
  (`reseau/valider`) lèvent une `ex-info` qui cite chaque erreur. `registres` donne les lois de délai et les
  règles de réapprovisionnement, ceux de la bibliothèque par défaut (`registres/defaut`)."
  ([reseau] (modele reseau registres/defaut))
  ([reseau registres]
   (let [registres (registres/valider registres)]
     #::sim{:sorter (sorter)
            :event-registry (evenements (reseau/valider reseau registres) registres)})))

(defn- evenements-demande
  "Les événements `:demande` : un par quantité de `:nd/quantites`, pour chaque
  (client, référence) de `:nd/demande`, sur les `nb-jours` premiers jours (ou moins, si le
  vecteur est plus court)."
  [reseau nb-jours]
  (vec (for [{:nd/keys [client reference quantites]} (:nd/demande reseau)
             [jour quantite] (map-indexed vector (take nb-jours quantites))]
         #::sim{:type :demande
                :bucket jour
                :nd/client client
                :nd/reference reference
                :nd/quantite quantite})))

(defn resultat
  "Les indicateurs d'un déroulé terminé, `snapshot` : taux de service, demande totale et
  servie, coût de transport, nombre de réapprovisionnements, journal.
  Un déroulé que le moteur a refusé (`nil`) ou arrêté avant d'épuiser ses événements lève une
  `ex-info` portant `::sim/stopping-criteria` : ses indicateurs seraient faux."
  [snapshot]
  (let [causes (::sim/stopping-criteria snapshot)]
    (when-not (= [::sim/no-future-events] (map ::sim/id causes))
      (throw (ex-info (str "Déroulé interrompu : " (pr-str (map ::sim/id causes)))
                      #::sim{:stopping-criteria causes})))
    (let [{:nd/keys [demande-total servie-total cout-transport nb-reapprovisionnements journal]}
          (::sim/state snapshot)]
      #:nd{:taux-de-service (if (pos? demande-total) (/ (double servie-total) demande-total) 1.0)
           :demande-total demande-total
           :servie-total servie-total
           :cout-transport cout-transport
           :nb-reapprovisionnements nb-reapprovisionnements
           :journal journal})))

(defn executer
  "Exécute une simulation déterministe (une réplication) de `reseau` sur les `nb-jours`
  premiers jours de demande, 30 par défaut, et rend son `resultat`.
  Un réseau incohérent est refusé avant de simuler (voir `modele`, qui reçoit `registres`)."
  ([reseau] (executer reseau 30))
  ([reseau nb-jours] (executer reseau nb-jours registres/defaut))
  ([reseau nb-jours registres]
   (-> (modele reseau registres)
       (scheduler/initial-snapshot 0 (etat-initial reseau) (evenements-demande reseau nb-jours))
       scheduler/continue
       resultat)))

(defn executer-exemple
  "Raccourci : exécute le réseau d'exemple sur `nb-jours` (30 par défaut)."
  ([] (executer-exemple 30))
  ([nb-jours] (executer exemple/reseau-exemple nb-jours)))
