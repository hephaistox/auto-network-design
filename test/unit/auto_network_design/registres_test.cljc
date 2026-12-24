(ns auto-network-design.registres-test
  (:require
   [auto-network-design.exemple    :as exemple]
   [auto-network-design.registres  :as registres]
   [auto-network-design.reseau     :as reseau]
   [auto-network-design.simulation :as simulation]
   #?(:clj [clojure.test :refer [deftest is testing]]
      :cljs [cljs.test :refer [deftest is testing]])))

(def ^:private indicateurs (juxt :nd/servie-total :nd/cout-transport :nd/nb-reapprovisionnements))

(deftest registre-enrichi-test
  (testing "une loi ajoutée par l'appelant sert comme celles de la bibliothèque"
    (let [enrichis (assoc-in registres/defaut
                    [:nd/lois :triangulaire]
                    {:doc "Loi triangulaire."
                     :params-schema [:map [:nd/mini :int] [:nd/mode :int] [:nd/maxi :int]]
                     :f (fn [{:nd/keys [mini mode maxi]}] (/ (+ mini mode maxi) 3))})
          triangulaire (assoc-in exemple/reseau-exemple
                        [:nd/arcs 0 :nd/delai]
                        #:nd{:loi :triangulaire
                             :mini 1
                             :mode 3
                             :maxi 5})]
      (is (= (indicateurs (simulation/executer-exemple 60))
             (indicateurs (simulation/executer triangulaire 60 enrichis))))
      (is (= [[:donnee-mal-formee [:nd/arcs 0 :nd/delai]]]
             (map (juxt :nd/erreur (comp #(vec (take 3 %)) :nd/chemin))
                  (reseau/erreurs triangulaire)))
          "elle est inconnue des registres par défaut")))
  (testing "une règle ajoutée par l'appelant décide des commandes"
    (let [enrichis (assoc-in registres/defaut
                    [:nd/regles :jamais]
                    {:doc "Ne commande jamais."
                     :params-schema [:map]
                     :f (fn [_] (constantly 0))})
          jamais (update exemple/reseau-exemple
                         :nd/politiques
                         (partial mapv
                                  #(-> (select-keys % [:nd/centre :nd/reference])
                                       (assoc :nd/regle :jamais))))]
      (is (= 0 (:nd/nb-reapprovisionnements (simulation/executer jamais 60 enrichis)))))))

(deftest registres-mal-formes-test
  (testing "une entrée sans fabrique est refusée à la construction"
    (is (= {:nd/lois {:normale {:f ["missing required key"]}}}
           (try (simulation/modele exemple/reseau-exemple
                                   (update-in registres/defaut [:nd/lois :normale] dissoc :f))
                (catch #?(:clj clojure.lang.ExceptionInfo
                          :cljs ExceptionInfo)
                  e
                  (:error (ex-data e))))))))
