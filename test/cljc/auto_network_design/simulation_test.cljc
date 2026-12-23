(ns auto-network-design.simulation-test
  (:require
   [auto-network-design.simulation :as simulation]
   #?(:clj [clojure.test :refer [deftest is testing]]
      :cljs [cljs.test :refer [deftest is testing]])))

(deftest executer-exemple-test
  (testing "la simulation d'exemple tourne et produit des indicateurs cohérents"
    (let [r (simulation/executer-exemple 14)]
      (is (map? r))
      (is (number? (:nd/taux-de-service r)))
      (is (<= 0.0 (:nd/taux-de-service r) 1.0))
      (is (pos? (:nd/demande-total r)))
      (is (<= (:nd/servie-total r) (:nd/demande-total r)))
      (is (>= (:nd/cout-transport r) 0))
      (is (seq (:nd/journal r)) "le journal n'est pas vide")))
  (testing "le run est déterministe : deux exécutions donnent les mêmes indicateurs"
    (is (= (dissoc (simulation/executer-exemple 7) :nd/journal)
           (dissoc (simulation/executer-exemple 7) :nd/journal)))))
