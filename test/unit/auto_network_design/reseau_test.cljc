(ns auto-network-design.reseau-test
  (:require
   [auto-network-design.exemple    :as exemple]
   [auto-network-design.reseau     :as reseau]
   [auto-network-design.simulation :as simulation]
   #?(:clj [clojure.test :refer [deftest is testing]]
      :cljs [cljs.test :refer [deftest is testing]])))

(defn- sans-arc
  [r origine destination]
  (update r
          :nd/arcs
          (partial remove #(= [origine destination] ((juxt :nd/origine :nd/destination) %)))))

(deftest erreurs-test
  (testing "le réseau d'exemple est cohérent" (is (= [] (reseau/erreurs exemple/reseau-exemple))))
  (testing "un centre principal sans arc vers le nœud servi est signalé"
    (is (= [#:nd{:erreur :approvisionnement-sans-arc
                 :origine :centre/paris
                 :destination :centre/lyon}]
           (reseau/erreurs (sans-arc exemple/reseau-exemple :centre/paris :centre/lyon)))))
  (testing "un centre de secours sans arc vers le nœud servi est signalé"
    (is (= [#:nd{:erreur :approvisionnement-sans-arc
                 :origine :centre/lille
                 :destination :centre/lyon}]
           (reseau/erreurs (sans-arc exemple/reseau-exemple :centre/lille :centre/lyon)))))
  (testing "un client sans approvisionnement est signalé"
    (is (= [#:nd{:erreur :client-sans-approvisionnement
                 :client :client/rennes}]
           (reseau/erreurs (update exemple/reseau-exemple
                                   :nd/approvisionnements
                                   (partial remove #(= :client/rennes (:nd/noeud-servi %)))))))))

(deftest refus-avant-simulation-test
  (testing "un réseau incohérent est refusé avant toute simulation, avec ses erreurs"
    (is (= [#:nd{:erreur :approvisionnement-sans-arc
                 :origine :centre/lille
                 :destination :centre/lyon}]
           (try (simulation/executer (sans-arc exemple/reseau-exemple :centre/lille :centre/lyon) 5)
                nil
                (catch #?(:clj clojure.lang.ExceptionInfo
                          :cljs ExceptionInfo)
                  e
                  (:nd/erreurs (ex-data e))))))))
