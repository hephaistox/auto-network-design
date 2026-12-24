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

;; --------------------------------------------------------------------------
;; Forme et citations (REQ-NET-001, REQ-NET-003)
;; --------------------------------------------------------------------------

(defn- chemins-de-maps
  "Le chemin de chaque map de `donnee`, elle comprise."
  [donnee]
  (letfn [(chemins [chemin x]
            (cond
              (map? x) (cons chemin (mapcat (fn [[cle v]] (chemins (conj chemin cle) v)) x))
              (vector? x) (mapcat (fn [indice v] (chemins (conj chemin indice) v)) (range) x)))]
    (chemins [] donnee)))

(defn- modifier [donnee chemin f] (if (seq chemin) (update-in donnee chemin f) (f donnee)))

(def ^:private gen-reseau-et-map
  (gen/let [reseau generateurs/gen-reseau
            chemin (gen/elements (chemins-de-maps reseau))]
    [reseau chemin]))

(defspec cle-inconnue-refusee-partout-test
         100
         (prop/for-all [[reseau chemin] gen-reseau-et-map]
                       (= [[:donnee-mal-formee (conj chemin :nd/intruse)]]
                          (map (juxt :nd/erreur :nd/chemin)
                               (refus (modifier reseau chemin #(assoc % :nd/intruse 1)))))))

(defspec cle-absente-refusee-partout-test
         100
         (prop/for-all [[reseau chemin cle]
                        (gen/let [[reseau chemin] gen-reseau-et-map
                                  cle (gen/elements (keys (get-in reseau chemin)))]
                          [reseau chemin cle])]
                       (= [[:donnee-mal-formee (conj chemin cle)]]
                          (map (juxt :nd/erreur :nd/chemin)
                               (refus (modifier reseau chemin #(dissoc % cle)))))))

(def ^:private citations
  [[:nd/references :nd/famille]
   [:nd/arcs :nd/origine]
   [:nd/arcs :nd/destination]
   [:nd/approvisionnements :nd/noeud-servi]
   [:nd/approvisionnements :nd/principal]
   [:nd/stocks :nd/centre]
   [:nd/stocks :nd/reference]
   [:nd/politiques :nd/centre]
   [:nd/politiques :nd/reference]
   [:nd/demande :nd/client]
   [:nd/demande :nd/reference]])

(defspec chaque-element-inconnu-cite-test
         100
         (prop/for-all [[reseau chemin]
                        (gen/let [reseau generateurs/gen-reseau
                                  [collection cle]
                                  (gen/elements (filter #(seq (get reseau (first %))) citations))
                                  indice (gen/choose 0 (dec (count (get reseau collection))))]
                          [reseau [collection indice cle]])]
                       (= [[chemin :inconnu/x]]
                          (->> (refus (assoc-in reseau chemin :inconnu/x))
                               (filter #(= :element-inconnu (:nd/erreur %)))
                               (map (juxt :nd/chemin :nd/element))))))

(defspec chaque-doublon-cite-test
         100
         (prop/for-all [[reseau collection element]
                        (gen/let [reseau generateurs/gen-reseau
                                  collection (gen/elements (filter #(seq (get reseau %))
                                                                   [:nd/references
                                                                    :nd/arcs
                                                                    :nd/approvisionnements
                                                                    :nd/stocks
                                                                    :nd/politiques
                                                                    :nd/demande]))
                                  element (gen/elements (get reseau collection))]
                          [reseau collection element])]
                       (= [[:doublon collection]]
                          (distinct (map (juxt :nd/erreur :nd/collection)
                                         (refus (update reseau collection conj element)))))))
