(ns auto-network-design.generateurs
  "Des réseaux cohérents de forme quelconque, pour les tests par propriété."
  (:require
   [clojure.test.check.generators :as gen]))

(def references [:ref/a :ref/b])

(defn- gen-delai
  []
  (gen/fmap (fn [moyenne]
              #:nd{:loi :normale
                   :moyenne moyenne
                   :ecart-type 1})
            (gen/choose 0 9)))

(defn- gen-arc
  [origine destination]
  (gen/let [delai (gen-delai)
            cout (gen/choose 0 500)]
    #:nd{:origine origine
         :destination destination
         :delai delai
         :cout-transport cout}))

(defn- gen-approvisionnement
  "Qui sert `noeud`, parmi `centres` : un principal, puis des secours sans doublon."
  [centres noeud]
  (gen/let [ordre (gen/shuffle centres)
            nb-secours (gen/choose 0 (dec (count centres)))]
    #:nd{:noeud-servi noeud
         :principal (first ordre)
         :secours (vec (take nb-secours (rest ordre)))}))

(defn- noms [espace nb] (mapv #(keyword espace (str "n" %)) (range nb)))

(def gen-reseau
  "Un réseau cohérent : de 1 à 4 centres, dont le premier n'est pas approvisionné, et de 1 à 3
  clients ; un arc par source d'un approvisionnement, et une demande par client et par référence."
  (gen/let [centres (gen/fmap #(noms "centre" %) (gen/choose 1 4))
            clients (gen/fmap #(noms "client" %) (gen/choose 1 3))
            appros (apply gen/tuple
                          (concat (map #(gen-approvisionnement [(first centres)] %) (rest centres))
                                  (map #(gen-approvisionnement centres %) clients)))
            arcs (apply gen/tuple
                        (for [{:nd/keys [noeud-servi principal secours]} appros
                              source (into [principal] secours)]
                          (gen-arc source noeud-servi)))
            stocks (apply gen/tuple
                          (for [centre centres
                                reference references]
                            (gen/fmap (fn [quantite]
                                        #:nd{:centre centre
                                             :reference reference
                                             :quantite quantite})
                                      (gen/choose 0 300))))
            politiques (apply gen/tuple
                              (for [centre (rest centres)
                                    reference references]
                                (gen/fmap (fn [[seuil quantite]]
                                            #:nd{:centre centre
                                                 :reference reference
                                                 :regle :point-de-commande
                                                 :seuil seuil
                                                 :quantite-commande quantite})
                                          (gen/tuple (gen/choose 0 100) (gen/choose 1 200)))))
            demande (apply gen/tuple
                           (for [client clients
                                 reference references]
                             (gen/fmap (fn [quantites]
                                         #:nd{:client client
                                              :reference reference
                                              :quantites quantites})
                                       (gen/vector (gen/choose 0 50) 0 15))))]
    #:nd{:horizon-jours 15
         :familles [:famille/f]
         :references (mapv (fn [id]
                             #:nd{:id id
                                  :famille :famille/f})
                           references)
         :centres (mapv (fn [id] #:nd{:id id}) centres)
         :clients (mapv (fn [id] #:nd{:id id}) clients)
         :arcs arcs
         :approvisionnements appros
         :stocks stocks
         :politiques politiques
         :demande demande}))
