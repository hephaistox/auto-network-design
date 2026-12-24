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
                  [:nd/horizon-jours
                   :nd/familles
                   :nd/references
                   :nd/centres
                   :nd/clients
                   :nd/arcs
                   :nd/approvisionnements
                   :nd/stocks
                   :nd/politiques
                   :nd/demande]))))
  (testing
    "le réseau d'exemple a bien trois centres, deux clients, deux familles et trois références"
    (let [m exemple/reseau-exemple]
      (is (= 3 (count (:nd/centres m))))
      (is (= 2 (count (:nd/clients m))))
      (is (= 2 (count (:nd/familles m))))
      (is (= 3 (count (:nd/references m))))))
  (testing "chaque politique porte un seuil fixe et une quantité de commande"
    (is (every? #(and (:nd/seuil %) (:nd/quantite-commande %))
                (:nd/politiques exemple/reseau-exemple))))
  (testing "au moins un approvisionnement porte une route de secours"
    (is (some #(seq (:nd/secours %)) (:nd/approvisionnements exemple/reseau-exemple)))))

(deftest demande-exemple-test
  (testing "chaque demande donne une quantité par jour de l'horizon, positive ou nulle"
    (let [{:nd/keys [horizon-jours demande]} exemple/reseau-exemple]
      (doseq [{:nd/keys [client reference quantites]} demande]
        (is (= horizon-jours (count quantites)) (str client "/" reference))
        (is (every? nat-int? quantites) (str client "/" reference)))))
  (testing "la demande varie d'un jour à l'autre et d'un produit à l'autre"
    (let [series (map :nd/quantites (:nd/demande exemple/reseau-exemple))]
      (is (apply distinct? series))
      (is (every? #(< 1 (count (distinct %))) series)))))
