(ns auto-network-design.simulation-prop-test
  "Ce que le déroulé d'un réseau quelconque respecte toujours."
  (:require
   [auto-network-design.generateurs :as generateurs]
   [auto-network-design.simulation  :as sut]
   [auto-sim                        :as-alias sim]
   [auto-sim.engine.event-queue     :as queue]
   [clojure.test.check.clojure-test :refer [defspec]]
   [clojure.test.check.generators   :as gen]
   [clojure.test.check.properties   :as prop]))

(def ^:private gen-stocks
  "Le stock de chaque centre possible, pour chaque référence."
  (let [cles (for [centre [:centre/n0 :centre/n1 :centre/n2 :centre/n3]
                   reference generateurs/references]
               [centre reference])]
    (gen/fmap #(zipmap cles %) (gen/vector (gen/choose 0 60) (count cles)))))

(defn- execution
  "Exécute l'événement `event` de `reseau` depuis les stocks `stocks`, et rend l'état et les
  événements planifiés."
  [reseau stocks event]
  (let [{::sim/keys [sorter event-registry]} (sut/modele reseau)
        {::sim/keys [state future-events]} ((get event-registry (::sim/type event))
                                            #::sim{:state #:nd{:stocks stocks}
                                                   :future-events (queue/queue sorter [])}
                                            event
                                            0)]
    {:state state
     :planifies (vec (queue/events future-events))}))

(defspec resultat-rejouable-test
         50
         (prop/for-all [reseau generateurs/gen-reseau nb-jours (gen/choose 0 15)]
                       (= (sut/executer reseau nb-jours) (sut/executer reseau nb-jours))))

(defspec demande-et-service-bornes-test
         100
         (prop/for-all
          [reseau generateurs/gen-reseau nb-jours (gen/choose 0 15)]
          (let [{:nd/keys [demande-total servie-total taux-de-service cout-transport]}
                (sut/executer reseau nb-jours)]
            (and (= demande-total
                    (reduce + (mapcat #(take nb-jours (:nd/quantites %)) (:nd/demande reseau))))
                 (<= 0 servie-total demande-total)
                 ;; Rien n'est fabriqué : ce qui est servi sort du stock initial.
                 (<= servie-total (reduce + (map :nd/quantite (:nd/stocks reseau))))
                 (<= 0.0 taux-de-service 1.0)
                 (<= 0 cout-transport)))))

(defspec allocation-dans-la-limite-du-stock-test
         100
         (prop/for-all
          [reseau
           generateurs/gen-reseau
           stocks
           gen-stocks
           quantite
           (gen/choose 0 100)
           reference
           (gen/elements generateurs/references)]
          (let [client (:nd/id (first (:nd/clients reseau)))
                centre (some #(when (= client (:nd/noeud-servi %)) (:nd/principal %))
                             (:nd/approvisionnements reseau))
                dispo (get stocks [centre reference])
                {:keys [state planifies]} (execution reseau
                                                     stocks
                                                     #::sim{:type :allocation
                                                            :nd/client client
                                                            :nd/reference reference
                                                            :nd/quantite quantite})
                expedie
                (reduce + (keep #(when (= :expedition (::sim/type %)) (:nd/quantite %)) planifies))]
            (and (= expedie (min quantite dispo) (:nd/servie-total state))
                 (= (- dispo expedie) (get-in state [:nd/stocks [centre reference]]))))))

(defspec reappro-depuis-la-premiere-source-avec-stock-test
         100
         (prop/for-all
          [[reseau politique]
           (gen/let [reseau (gen/such-that (comp seq :nd/politiques) generateurs/gen-reseau 50)
                     politique (gen/elements (:nd/politiques reseau))]
             [reseau politique])
           stocks
           gen-stocks]
          (let [{:nd/keys [centre reference seuil quantite-commande]} politique
                {:nd/keys [principal secours]} (first (filter #(= centre (:nd/noeud-servi %))
                                                              (:nd/approvisionnements reseau)))
                source (first (filter #(pos? (get stocks [% reference]))
                                      (into [principal] secours)))
                {:keys [state planifies]} (execution reseau
                                                     stocks
                                                     #::sim{:type :reappro
                                                            :nd/centre centre
                                                            :nd/reference reference})]
            (if (or (nil? source) (< seuil (get stocks [centre reference])))
              (and (empty? planifies) (= stocks (:nd/stocks state)))
              (let [envoye (min quantite-commande (get stocks [source reference]))]
                (and (= [[:expedition source centre envoye]]
                        (map (juxt ::sim/type :nd/origine :nd/destination :nd/quantite) planifies))
                     (= (update stocks [source reference] - envoye) (:nd/stocks state))
                     (= envoye (get-in state [:nd/en-commande [centre reference]]))))))))
