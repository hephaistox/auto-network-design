(ns auto-network-design.simulation-test
  (:require
   [auto-network-design.exemple    :as exemple]
   [auto-network-design.simulation :as simulation]
   [auto-sim                       :as-alias sim]
   #?(:clj [clojure.test :refer [deftest is testing]]
      :cljs [cljs.test :refer [deftest is testing]])))

(deftest executer-exemple-test
  (testing "la simulation d'exemple tourne et produit des indicateurs cohérents"
    (let [r (simulation/executer-exemple 30)]
      (is (map? r))
      (is (number? (:nd/taux-de-service r)))
      (is (<= 0.0 (:nd/taux-de-service r) 1.0))
      (is (pos? (:nd/demande-total r)))
      (is (<= (:nd/servie-total r) (:nd/demande-total r)))
      (is (>= (:nd/cout-transport r) 0))
      (is (seq (:nd/journal r)) "le journal n'est pas vide")))
  (testing "le run est déterministe : deux exécutions donnent les mêmes indicateurs"
    (is (= (dissoc (simulation/executer-exemple 20) :nd/journal)
           (dissoc (simulation/executer-exemple 20) :nd/journal)))))

(deftest reapprovisionnement-test
  (testing "sur un horizon assez long, le réapprovisionnement se déclenche"
    (let [r (simulation/executer-exemple 30)]
      (is (pos? (:nd/nb-reapprovisionnements r))
          "au moins un réappro déclenché quand le stock passe sous le point de commande")))
  (testing "le réapprovisionnement soutient le taux de service"
    ;; Sans réappro, le stock se vide ; avec réappro, on sert davantage sur la durée.
    (let [court (simulation/executer-exemple 5)
          long (simulation/executer-exemple 60)]
      (is (<= 0.0 (:nd/taux-de-service long) 1.0))
      (is (pos? (:nd/nb-reapprovisionnements long)))
      ;; au bout de 5 jours le stock initial suffit encore : service quasi complet
      (is (>= (:nd/taux-de-service court) (:nd/taux-de-service long))))))

(deftest demande-par-periode-test
  (testing "la simulation lit le vecteur de quantités, une par jour"
    (let [r (simulation/executer (assoc exemple/reseau-exemple
                                        :nd/demande
                                        [#:nd{:client :client/marseille
                                              :reference :ref/p1
                                              :quantites [5 0 12]}])
                                 3)]
      (is (= 17 (:nd/demande-total r)))
      (is (= [[0 "demande :client/marseille/:ref/p1 x5"]
              [1 "demande :client/marseille/:ref/p1 x0"]
              [2 "demande :client/marseille/:ref/p1 x12"]]
             (->> (:nd/journal r)
                  (map (juxt :nd/jour :nd/message))
                  (filter #(re-find #"^demande" (second %)))))))))

(deftest deroule-interrompu-test
  (testing "un déroulé refusé ou arrêté par le moteur n'a pas d'indicateurs : il est refusé"
    (doseq [[snapshot causes] [[nil nil]
                               [#::sim{:state {}
                                       :stopping-criteria [#::sim{:id
                                                                  ::sim/failed-event-execution}]}
                                [::sim/failed-event-execution]]]]
      (is (= [:refus causes]
             (try (simulation/resultat snapshot)
                  (catch #?(:clj clojure.lang.ExceptionInfo
                            :cljs ExceptionInfo)
                    e
                    [:refus (seq (map ::sim/id (::sim/stopping-criteria (ex-data e))))])))))))

(deftest memes-valeurs-sur-chaque-plateforme-test
  (testing "le réseau d'exemple donne les mêmes indicateurs sur la JVM et en JavaScript"
    (is (= [2518 1949 5600 12]
           ((juxt :nd/demande-total :nd/servie-total :nd/cout-transport :nd/nb-reapprovisionnements)
            (simulation/executer-exemple 60))))))

(deftest une-seule-commande-par-passage-sous-le-seuil-test
  (testing "deux demandes servies le même jour sous le seuil ne passent qu'une commande"
    (let [reseau (-> exemple/reseau-exemple
                     (update :nd/approvisionnements
                             (partial mapv
                                      #(if (= :client/rennes (:nd/noeud-servi %))
                                         (assoc % :nd/principal :centre/lyon)
                                         %)))
                     (update :nd/arcs
                             conj
                             #:nd{:origine :centre/lyon
                                  :destination :client/rennes
                                  :delai #:nd{:loi :constante
                                              :valeur 2}
                                  :cout-transport 50})
                     (assoc :nd/demande
                            [#:nd{:client :client/marseille
                                  :reference :ref/p1
                                  :quantites [100]}
                             #:nd{:client :client/rennes
                                  :reference :ref/p1
                                  :quantites [10]}]))]
      (is (= 1 (:nd/nb-reapprovisionnements (simulation/executer reseau 1)))))))
