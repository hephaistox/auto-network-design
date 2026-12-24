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

(deftest forme-refusee-test
  (testing "une donnée mal formée est citée avec son chemin et ce qui était attendu"
    (is (= [#:nd{:erreur :donnee-mal-formee
                 :chemin [:nd/arcs 1 :nd/cout-transport]
                 :attendu "un nombre positif ou nul est attendu"}
            #:nd{:erreur :donnee-mal-formee
                 :chemin [:nd/demande 0 :nd/quantites 2]
                 :attendu "un nombre est attendu"}]
           (sort-by (comp str :nd/chemin)
                    (reseau/erreurs (-> exemple/reseau-exemple
                                        (assoc-in [:nd/arcs 1 :nd/cout-transport] -1)
                                        (assoc-in [:nd/demande 0 :nd/quantites 2] "12")))))))
  (testing "une loi inconnue est refusée en citant celles du registre"
    (is (= [":nd/loi doit nommer une entrée du registre : [:constante :normale]"]
           (map :nd/attendu
                (reseau/erreurs
                 (assoc-in exemple/reseau-exemple [:nd/arcs 0 :nd/delai :nd/loi] :inconnue))))))
  (testing "un centre et un client ne partagent pas leur identifiant"
    (is (some #(= [:doublon :nd/noeuds [:centre/paris]]
                  ((juxt :nd/erreur :nd/collection :nd/element) %))
              (reseau/erreurs
               (update exemple/reseau-exemple :nd/clients conj #:nd{:id :centre/paris}))))))
