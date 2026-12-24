(ns auto-network-design.schema
  "Le schéma Malli, précis et FERMÉ, de la data map qui décrit un réseau (REQ-NET-001) : une clé absente,
  inconnue ou mal typée est refusée.

  Les clés sont codées en dur. Seuls les paramètres d'une loi de délai et d'une règle de réapprovisionnement
  viennent des registres (`auto-network-design.registres`)."
  (:require
   [auto-core.schema              :as core-schema]
   [auto-network-design.registres :as registres]))

(defn- choix
  "Schéma d'une map dont la clé `cle` nomme une entrée de `registre` : les `communs`, plus les paramètres de
  cette entrée, et rien d'autre."
  [cle registre communs]
  (into [:multi {:dispatch cle
                 :error/message
                 (str cle " doit nommer une entrée du registre : " (vec (sort (keys registre))))}]
        (map (fn [[nom {:keys [params-schema]}]]
               [nom
                [:merge (into [:map [cle [:= nom]]] communs) params-schema [:map {:closed true}]]]))
        registre))

(defn- suite
  "Schéma d'une suite, vecteur ou séquence, d'éléments de ce `schema`."
  [schema]
  [:sequential {:error/message "une suite est attendue"}
   schema])

(defn reseau
  "Le schéma de la data map d'un réseau, pour ces `registres`."
  [{:nd/keys [lois regles]}]
  [:map {:closed true}
   [:nd/horizon-jours pos-int?]
   [:nd/familles (suite :keyword)]
   [:nd/references
    (suite [:map {:closed true}
            [:nd/id :keyword]
            [:nd/famille :keyword]])]
   [:nd/centres
    (suite [:map {:closed true}
            [:nd/id :keyword]
            [:nd/region {:optional true}
             :keyword]])]
   [:nd/clients
    (suite [:map {:closed true}
            [:nd/id :keyword]
            [:nd/region {:optional true}
             :keyword]])]
   [:nd/arcs
    (suite [:map {:closed true}
            [:nd/origine :keyword]
            [:nd/destination :keyword]
            [:nd/delai (choix :nd/loi lois [])]
            [:nd/cout-transport registres/positif-ou-nul]])]
   [:nd/approvisionnements
    (suite [:map {:closed true}
            [:nd/noeud-servi :keyword]
            [:nd/principal :keyword]
            [:nd/secours (suite :keyword)]])]
   [:nd/stocks
    (suite [:map {:closed true}
            [:nd/centre :keyword]
            [:nd/reference :keyword]
            [:nd/quantite registres/positif-ou-nul]])]
   [:nd/politiques
    (suite (choix :nd/regle regles [[:nd/centre :keyword] [:nd/reference :keyword]]))]
   [:nd/demande
    (suite [:map {:closed true}
            [:nd/client :keyword]
            [:nd/reference :keyword]
            [:nd/quantites (suite registres/positif-ou-nul)]])]])

(defn- a-plat
  "Les messages de l'arbre d'erreurs `arbre` de Malli, chacun avec son chemin dans la donnée."
  [chemin arbre]
  (cond
    (nil? arbre) nil
    (string? arbre) [[chemin arbre]]
    (map? arbre) (mapcat (fn [[cle sous-arbre]]
                           (a-plat (if (= :malli/error cle) chemin (conj chemin cle)) sous-arbre))
                  arbre)
    (some string? arbre) (mapcat #(a-plat chemin %) arbre)
    :else (mapcat (fn [indice sous-arbre] (a-plat (conj chemin indice) sous-arbre)) (range) arbre)))

(defn erreurs
  "Une erreur par écart de `donnees` au schéma : le chemin de la valeur refusée et ce qui était attendu. Vide si
  `donnees` suit le schéma."
  [donnees registres]
  (mapv (fn [[chemin attendu]]
          #:nd{:erreur :donnee-mal-formee
               :chemin chemin
               :attendu attendu})
        (a-plat [] (:error (core-schema/validate-data-humanize (reseau registres) donnees)))))
