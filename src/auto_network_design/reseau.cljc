(ns auto-network-design.reseau
  "Cohérence d'un réseau décrit par sa data map (mots-clés namespacés, alias `nd`).

  Un ARC est une liaison possible (délai, coût) ; un APPROVISIONNEMENT est la règle qui
  dit quels centres servent un nœud (principal, puis secours dans l'ordre). Chaque source
  d'un approvisionnement doit donc avoir un arc vers le nœud servi.

  Le schéma Malli complet est à construire (issue #4).")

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
  "Vecteur des incohérences de `reseau`, vide s'il est cohérent."
  [reseau]
  (into (vec (sources-sans-arc reseau)) (clients-sans-approvisionnement reseau)))

(defn valider
  "Renvoie `reseau` s'il est cohérent, sinon lève une `ex-info` portant `:nd/erreurs`."
  [reseau]
  (let [errs (erreurs reseau)]
    (if (seq errs)
      (throw (ex-info (str "Réseau incohérent : " (pr-str errs)) #:nd{:erreurs errs}))
      reseau)))
