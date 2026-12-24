(ns auto-network-design.reseau
  "Cohérence d'un réseau décrit par sa data map (mots-clés namespacés, alias `nd`).

  Un ARC est une liaison possible (délai, coût) ; un APPROVISIONNEMENT est la règle qui
  dit quels centres servent un nœud (principal, puis secours dans l'ordre). Chaque source
  d'un approvisionnement doit donc avoir un arc vers le nœud servi.

  La forme de la data map est vérifiée d'abord (`auto-network-design.schema`), puis ce que ses
  éléments disent les uns des autres."
  (:require
   [auto-network-design.registres :as registres]
   [auto-network-design.schema    :as schema]))

(def ^:private citations
  "Où la data map cite un élément déclaré ailleurs : collection, clé, sorte d'élément attendue."
  [[:nd/references :nd/famille :famille]
   [:nd/arcs :nd/origine :centre]
   [:nd/arcs :nd/destination :centre-ou-client]
   [:nd/approvisionnements :nd/noeud-servi :centre-ou-client]
   [:nd/approvisionnements :nd/principal :centre]
   [:nd/approvisionnements :nd/secours :centre]
   [:nd/stocks :nd/centre :centre]
   [:nd/stocks :nd/reference :reference]
   [:nd/politiques :nd/centre :centre]
   [:nd/politiques :nd/reference :reference]
   [:nd/demande :nd/client :client]
   [:nd/demande :nd/reference :reference]])

(def ^:private identites
  "Ce qui distingue deux éléments d'une même collection."
  {:nd/references [:nd/id]
   :nd/arcs [:nd/origine :nd/destination]
   :nd/approvisionnements [:nd/noeud-servi]
   :nd/stocks [:nd/centre :nd/reference]
   :nd/politiques [:nd/centre :nd/reference]
   :nd/demande [:nd/client :nd/reference]})

(defn- elements-connus
  "Map sorte d'élément -> ensemble des identifiants déclarés."
  [{:nd/keys [familles references centres clients]}]
  (let [ids #(into #{} (map :nd/id) %)]
    {:famille (set familles)
     :reference (ids references)
     :centre (ids centres)
     :client (ids clients)
     :centre-ou-client (into (ids centres) (ids clients))}))

(defn- elements-inconnus
  "Une erreur par citation d'un élément qui n'est pas déclaré."
  [reseau]
  (let [connus (elements-connus reseau)]
    (for [[collection cle sorte] citations
          [indice element] (map-indexed vector (get reseau collection))
          :let [cite (get element cle)]
          id (if (sequential? cite) cite [cite])
          :when (not (contains? (get connus sorte) id))]
      #:nd{:erreur :element-inconnu
           :chemin [collection indice cle]
           :element id
           :attendu sorte})))

(defn- doublons
  "Une erreur par élément déclaré plusieurs fois : une seule des déclarations serait lue. Un centre et un client
  ne partagent pas non plus leur identifiant."
  [{:nd/keys [centres clients]
    :as reseau}]
  (for [[collection cles elements]
        (cons [:nd/noeuds [:nd/id] (concat centres clients)]
              (map (fn [[collection cles]] [collection cles (get reseau collection)]) identites))
        [identite nombre] (frequencies (map (apply juxt cles) elements))
        :when (< 1 nombre)]
    #:nd{:erreur :doublon
         :collection collection
         :element identite}))

(defn- sources-sans-arc
  "Une erreur par source (principal ou secours) sans arc vers le nœud qu'elle sert."
  [{:nd/keys [arcs approvisionnements]}]
  (let [liaisons (into #{} (map (juxt :nd/origine :nd/destination)) arcs)]
    (for [{:nd/keys [noeud-servi principal secours]} approvisionnements
          source (into [principal] secours)
          :when (not (contains? liaisons [source noeud-servi]))]
      #:nd{:erreur :approvisionnement-sans-arc
           :origine source
           :destination noeud-servi})))

(defn- clients-sans-approvisionnement
  "Une erreur par client qu'aucun approvisionnement ne sert."
  [{:nd/keys [clients approvisionnements]}]
  (let [servis (into #{} (map :nd/noeud-servi) approvisionnements)]
    (for [{:nd/keys [id]} clients
          :when (not (contains? servis id))]
      #:nd{:erreur :client-sans-approvisionnement
           :client id})))

(defn erreurs
  "Vecteur des erreurs de `reseau`, vide s'il est cohérent. Une data map mal formée ne rend que ses erreurs de
  forme : le reste ne peut pas être lu. Les lois et règles admises sont celles de `registres`."
  ([reseau] (erreurs reseau registres/defaut))
  ([reseau registres]
   (or (not-empty (schema/erreurs reseau registres))
       (into []
             (mapcat #(% reseau))
             [elements-inconnus doublons sources-sans-arc clients-sans-approvisionnement]))))

(defn valider
  "Renvoie `reseau` s'il est cohérent, sinon lève une `ex-info` portant `:nd/erreurs`."
  ([reseau] (valider reseau registres/defaut))
  ([reseau registres]
   (let [errs (erreurs reseau registres)]
     (if (seq errs)
       (throw (ex-info (str "Réseau incohérent : " (pr-str errs)) #:nd{:erreurs errs}))
       reseau))))
