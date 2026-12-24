(ns auto-network-design.registres
  "Les comportements variables d'un réseau, rangés par nom dans des registres que l'appelant enrichit
  (REQ-NFR-002) : les lois de délai (`:nd/lois`) et les règles de réapprovisionnement (`:nd/regles`).

  Une entrée décrit un comportement :
  * `:doc` : ce qu'il fait ;
  * `:params-schema` : le schéma Malli de ses paramètres, une `[:map …]` ; tout autre paramètre est refusé ;
  * `:f` : sa fabrique, appelée une fois, à la construction du modèle, avec la map qui le nomme.

  Pour ajouter une loi, sans toucher à la bibliothèque :
  `(assoc-in registres/defaut [:nd/lois :ma-loi] {:doc … :params-schema … :f …})`."
  (:require
   [auto-core.schema :as core-schema]))

(def positif-ou-nul
  "Schéma d'un nombre positif ou nul."
  [:and
   [:fn {:error/message "un nombre est attendu"}
    number?]
   [:fn {:error/message "un nombre positif ou nul est attendu"}
    #(or (not (number? %)) (<= 0 %))]])

(def strictement-positif
  "Schéma d'un nombre strictement positif."
  [:and
   [:fn {:error/message "un nombre est attendu"}
    number?]
   [:fn {:error/message "un nombre strictement positif est attendu"}
    #(or (not (number? %)) (< 0 %))]])

(def lois
  "Les lois de délai d'un arc, choisies par `:nd/loi`. La fabrique reçoit le `:nd/delai` de l'arc et rend
  son délai moyen, en jours."
  {:constante {:doc "Toujours le même délai, `:nd/valeur`."
               :params-schema [:map [:nd/valeur positif-ou-nul]]
               :f :nd/valeur}
   :normale {:doc "Loi normale, de moyenne `:nd/moyenne` et d'écart-type `:nd/ecart-type`."
             :params-schema [:map [:nd/moyenne positif-ou-nul] [:nd/ecart-type positif-ou-nul]]
             :f :nd/moyenne}})

(def regles
  "Les règles de réapprovisionnement d'un (centre, référence), choisies par `:nd/regle`. La fabrique reçoit la
  politique et rend une fonction de la position de stock (en stock + en commande) vers la quantité à commander,
  0 pour ne rien commander."
  {:point-de-commande
   {:doc
    "Commande la quantité fixe `:nd/quantite-commande` quand la position ne dépasse pas `:nd/seuil`."
    :params-schema [:map [:nd/seuil positif-ou-nul] [:nd/quantite-commande strictement-positif]]
    :f (fn [{:nd/keys [seuil quantite-commande]}]
         (fn [position] (if (<= position seuil) quantite-commande 0)))}})

(def defaut
  "Les registres fournis par la bibliothèque."
  #:nd{:lois lois
       :regles regles})

(def ^:private registre-schema
  [:map-of
   :keyword
   [:map {:closed true}
    [:doc :string]
    [:params-schema
     [:fn {:error/message "un schéma Malli est attendu"}
      core-schema/validate]]
    [:f
     [:fn {:error/message "une fonction est attendue"}
      ifn?]]]])

(def ^:private registres-schema
  [:map {:closed true}
   [:nd/lois registre-schema]
   [:nd/regles registre-schema]])

(defn valider
  "Rend `registres` s'ils sont bien formés, sinon lève une `ex-info` qui dit ce qui était attendu."
  [registres]
  (core-schema/validated registres-schema registres "Registres mal formés"))
