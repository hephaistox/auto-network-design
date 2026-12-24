(ns auto-network-design.reseau-prop-test
  "Cohérence d'un réseau quelconque (REQ-NET-006)."
  (:require
   [auto-network-design.generateurs :as generateurs]
   [auto-network-design.reseau      :as sut]
   [clojure.test.check.clojure-test :refer [defspec]]
   [clojure.test.check.generators   :as gen]
   [clojure.test.check.properties   :as prop]))

(defn- refus
  "Les erreurs avec lesquelles `reseau` est refusé, `nil` s'il est accepté."
  [reseau]
  (try (sut/valider reseau)
       nil
       (catch #?(:clj clojure.lang.ExceptionInfo
                 :cljs ExceptionInfo)
         e
         (:nd/erreurs (ex-data e)))))

(defspec reseau-coherent-accepte-test
         100
         (prop/for-all [reseau generateurs/gen-reseau] (= reseau (sut/valider reseau))))

(defspec chaque-liaison-manquante-citee-test
         100
         (prop/for-all [[reseau retires]
                        (gen/let [reseau generateurs/gen-reseau
                                  garde? (gen/vector gen/boolean (count (:nd/arcs reseau)))]
                          (let [arcs (map vector (:nd/arcs reseau) garde?)]
                            [(assoc reseau :nd/arcs (mapv first (filter second arcs)))
                             (map first (remove second arcs))]))]
                       (= (set (map (fn [{:nd/keys [origine destination]}]
                                      #:nd{:erreur :approvisionnement-sans-arc
                                           :origine origine
                                           :destination destination})
                                    retires))
                          (set (refus reseau)))))

(defspec chaque-client-sans-approvisionnement-cite-test
         100
         (prop/for-all [[reseau oublies]
                        (gen/let [reseau generateurs/gen-reseau
                                  oublies (gen/set (gen/elements (map :nd/id
                                                                      (:nd/clients reseau))))]
                          [(update reseau
                                   :nd/approvisionnements
                                   (partial remove #(contains? oublies (:nd/noeud-servi %))))
                           oublies])]
                       (= (set (map (fn [client]
                                      #:nd{:erreur :client-sans-approvisionnement
                                           :client client})
                                    oublies))
                          (set (refus reseau)))))
