(ns auto-network-design.simulation-test
  (:require
   [auto-network-design.simulation :as simulation]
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
