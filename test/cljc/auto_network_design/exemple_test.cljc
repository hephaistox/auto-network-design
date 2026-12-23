(ns auto-network-design.exemple-test
  (:require
   [auto-network-design.exemple :as exemple]
   #?(:clj [clojure.test :refer [deftest is testing]]
      :cljs [cljs.test :refer [deftest is testing]])))

(deftest reseau-exemple-structure-test
  (testing "la data map d'exemple est une map aux clés attendues (mots-clés namespacés nd)"
    (let [m exemple/reseau-exemple]
      (is (map? m))
      (is (every? #(contains? m %)
                  [:nd/horizon-jours :nd/familles :nd/references :nd/centres :nd/clients
                   :nd/arcs :nd/approvisionnements :nd/stocks :nd/politiques :nd/demande]))))
  (testing "le réseau d'exemple a bien trois centres, deux clients, deux familles et trois références"
    (let [m exemple/reseau-exemple]
      (is (= 3 (count (:nd/centres m))))
      (is (= 2 (count (:nd/clients m))))
      (is (= 2 (count (:nd/familles m))))
      (is (= 3 (count (:nd/references m))))))
  (testing "le stock de sécurité se décline dans ses deux modes (quantité, couverture)"
    (let [modes (into #{}
                      (map #(get-in % [:nd/stock-de-securite :nd/mode]))
                      (:nd/politiques exemple/reseau-exemple))]
      (is (contains? modes :quantite))
      (is (contains? modes :couverture))))
  (testing "au moins un approvisionnement porte une route de secours"
    (is (some #(seq (:nd/secours %)) (:nd/approvisionnements exemple/reseau-exemple)))))
