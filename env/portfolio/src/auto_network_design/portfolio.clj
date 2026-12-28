(ns auto-network-design.portfolio
  "Le catalogue des fonctionnalités (socle:REQ-BWB-001) : chacune de celles dont le résultat se voit, dans ses états
  significatifs.

      clojure -M:portfolio

  Écrit dans `target/portfolio` des pages statiques, qu'un navigateur ouvre sans serveur ni script, et `audit.json`, la
  liste des pages que `tools/audit.mjs` contrôle. Une loi ou une règle d'un registre qu'aucune page ne montre fait
  échouer, comme un réseau refusé pour une autre raison que celle annoncée. Il n'est pas livré.

  Les dessins viennent du portfolio d'auto-opti (`auto-opti.portfolio.svg`), recopié par `bb copy`."
  (:require
   [auto-network-design.exemple    :as exemple]
   [auto-network-design.registres  :as registres]
   [auto-network-design.reseau     :as reseau]
   [auto-network-design.simulation :as simulation]
   [auto-opti.portfolio.svg        :as svg]
   [clojure.java.io                :as io]
   [clojure.set                    :as set]
   [clojure.string                 :as str]))

(defn- tous-montres!
  "Lève une exception quand une entrée de `registre` n'est pas parmi les noms `montres`."
  [sorte registre montres]
  (when-let [absents (seq (set/difference (set (keys registre)) (set montres)))]
    (throw (ex-info (str sorte " absente du catalogue : " (str/join ", " (sort absents)))
                    {:absents absents}))))

;; ********************************************************************************
;; Réseaux
;; ********************************************************************************

(defn- profondeurs
  "Map centre -> sa colonne : 0 pour un centre que personne n'approvisionne, sinon une de plus que son centre principal."
  [{:nd/keys [centres approvisionnements]}]
  (let [principal (into {} (map (juxt :nd/noeud-servi :nd/principal)) approvisionnements)]
    (into {}
          (map (fn [{:nd/keys [id]}] [id (count (take-while some? (rest (iterate principal id))))]))
          centres)))

(defn- positions
  "Map nœud -> [x y] : les centres par colonne, d'amont en aval, les clients dans la dernière."
  [{:nd/keys [centres clients]
    :as donnees}]
  (let [profondeur (profondeurs donnees)
        colonnes (conj (mapv #(map :nd/id (val %))
                             (sort-by key (group-by (comp profondeur :nd/id) centres)))
                       (map :nd/id clients))
        pas (/ 270.0 (max 1 (dec (count colonnes))))]
    (into {}
          (for [[i colonne] (map-indexed vector colonnes)
                [j id] (map-indexed vector colonne)]
            [id
             [(+ 45 (* i pas))
              (if (next colonne) (+ 25 (* j (/ 170.0 (dec (count colonne))))) 110)]]))))

(defn- dessin-reseau
  "Les nœuds et les liaisons d'un réseau : trait plein pour un approvisionnement principal, tirets pour un secours."
  [titre
   {:nd/keys [centres clients arcs approvisionnements]
    :as donnees}]
  (let [position (positions donnees)
        principales (into #{} (map (juxt :nd/principal :nd/noeud-servi)) approvisionnements)
        liaisons (for [{:nd/keys [origine destination delai cout-transport]} arcs
                       :let [principale? (contains? principales [origine destination])
                             [x1 y1] (position origine)
                             [x2 y2] (position destination)
                             place (if (or principale? (= x1 x2)) 0.5 0.75)
                             duree ((get-in registres/defaut [:nd/lois (:nd/loi delai) :f]) delai)]]
                   {:trait [:line {:class (if principale? "line-1" "line-2 dash")
                                   :x1 x1
                                   :y1 y1
                                   :x2 x2
                                   :y2 y2}]
                    :texte [:text {:class "on-line"
                                   :x (+ x1 (* place (- x2 x1)))
                                   :y (+ 4 y1 (* place (- y2 y1)))
                                   :text-anchor "middle"}
                            (str (svg/number duree) " j, " (svg/number cout-transport))]})]
    [:svg {:viewBox "0 0 360 220"
           :role "img"
           :aria-label (str titre " : centres, clients et liaisons")}
     (map :trait liaisons)
     (for [[forme noeuds] [[:centre centres] [:client clients]]
           {:nd/keys [id region]} noeuds
           :let [[x y] (position id)]]
       [:g
        [:rect {:class "node"
                :x (- x 38)
                :y (- y 17)
                :width 76
                :height 34
                :rx (if (= :client forme) 17 3)}]
        [:text {:class "name"
                :x x
                :y (if region (- y 2) (+ y 4))
                :text-anchor "middle"}
         (name id)]
        (when region
          [:text {:x x
                  :y (+ y 11)
                  :text-anchor "middle"}
           (name region)])])
     (map :texte liaisons)]))

(defn- reseau-accepte
  [titre
   {:nd/keys [centres clients arcs references approvisionnements]
    :as donnees}]
  (reseau/valider donnees)
  (svg/state titre
             (dessin-reseau titre donnees)
             (apply svg/legend
                    ["line-1" "principal"]
                    (when (some (comp seq :nd/secours) approvisionnements)
                      [["line-2 dash" "secours"]]))
             ["centres" (count centres)]
             ["clients" (count clients)]
             ["liaisons" (count arcs)]
             ["références" (count references)]
             ["sur une liaison" "délai moyen, coût de transport"]))

(def ^:private reseau-direct
  "Un centre, un client, sans secours ni région."
  #:nd{:horizon-jours 30
       :familles [:famille/poudres]
       :references [#:nd{:id :ref/p1
                         :famille :famille/poudres}]
       :centres [#:nd{:id :centre/paris}]
       :clients [#:nd{:id :client/marseille}]
       :arcs [#:nd{:origine :centre/paris
                   :destination :client/marseille
                   :delai #:nd{:loi :constante
                               :valeur 2}
                   :cout-transport 160}]
       :approvisionnements [#:nd{:noeud-servi :client/marseille
                                 :principal :centre/paris
                                 :secours []}]
       :stocks [#:nd{:centre :centre/paris
                     :reference :ref/p1
                     :quantite 100}]
       :politiques []
       :demande [#:nd{:client :client/marseille
                      :reference :ref/p1
                      :quantites (vec (repeat 20 10))}]})

(def ^:private refus
  "Le titre, l'erreur attendue, et ce qui rend le réseau d'exemple incohérent."
  [["Donnée mal formée" :donnee-mal-formee #(assoc % :nd/horizon-jours "deux ans")]
   ["Élément jamais déclaré" :element-inconnu #(assoc-in % [:nd/stocks 0 :nd/centre] :centre/brest)]
   ["Élément déclaré deux fois" :doublon #(update % :nd/stocks conj (first (:nd/stocks %)))]
   ["Approvisionnement sans liaison"
    :approvisionnement-sans-arc
    #(update % :nd/arcs (partial filterv (comp not #{:client/rennes} :nd/destination)))]
   ["Client sans approvisionnement"
    :client-sans-approvisionnement
    #(update %
             :nd/approvisionnements
             (partial filterv (comp not #{:client/rennes} :nd/noeud-servi)))]])

(defn- reseau-refuse
  [[titre attendue casser]]
  (let [erreurs (reseau/erreurs (casser exemple/reseau-exemple))]
    (when-not (= #{attendue} (set (map :nd/erreur erreurs)))
      (throw (ex-info (str titre " : autre erreur que celle annoncée") {:erreurs erreurs})))
    (svg/state titre
               [:ul {:class "journal"}
                (for [erreur erreurs]
                  [:li
                   (str/join
                    ", "
                    (for [[cle v] erreur]
                      (str (name cle) " " (if (keyword? v) (subs (str v) 1) (pr-str v)))))])]
               nil
               ["erreurs" (count erreurs)])))

(defn- reseaux
  []
  [["Réseaux acceptés"
    [(reseau-accepte "Réseau d'exemple" exemple/reseau-exemple)
     (reseau-accepte "Un centre, un client" reseau-direct)]]
   ["Réseaux refusés avant de simuler" (map reseau-refuse refus)]])

;; ********************************************************************************
;; Simulations
;; ********************************************************************************

(defn- stocks-multiplies
  [donnees facteur]
  (update donnees :nd/stocks (partial mapv #(update % :nd/quantite * facteur))))

(def ^:private scenarios
  "Le titre, le réseau et le nombre de jours de demande simulés."
  [["Réseau d'exemple" exemple/reseau-exemple 37]
   ["Stocks dix fois plus grands" (stocks-multiplies exemple/reseau-exemple 10) 37]
   ["Aucun stock au départ" (stocks-multiplies exemple/reseau-exemple 0) 37]
   ["Stock épuisé, sans réapprovisionnement" reseau-direct 20]
   ["Aucun jour simulé" exemple/reseau-exemple 0]])

(defn- courbe
  "Un indicateur selon le nombre de jours de demande simulés."
  [indicateur legende echelle maximum]
  (fn [[titre donnees nb-jours]]
    (let [points (for [jour (range 1 (inc nb-jours))]
                   [jour (echelle (indicateur (simulation/executer donnees jour)))])
          {:nd/keys
           [taux-de-service demande-total servie-total cout-transport nb-reapprovisionnements]}
          (simulation/executer donnees nb-jours)]
      (svg/state titre
                 (when (seq points)
                   (svg/chart {:label (str titre " : " legende " selon le nombre de jours simulés")
                               :x-range [0 nb-jours]
                               :y-range [0 (or maximum (max 1 (reduce max (map second points))))]}
                              (fn [x y] (svg/line x y "line-1" points))))
                 (svg/legend ["line-1" (str legende ", par jours simulés")])
                 ["jours" nb-jours]
                 ["demandé" demande-total]
                 ["servi" servie-total]
                 ["taux de service" (str (svg/number (* 100 taux-de-service)) " %")]
                 ["coût de transport" cout-transport]
                 ["réapprovisionnements" nb-reapprovisionnements]))))

(defn- journal
  [[titre donnees nb-jours]]
  (let [lignes (:nd/journal (simulation/executer donnees nb-jours))
        montrees 12]
    (svg/state titre
               (when (seq lignes)
                 [:ul {:class "journal"}
                  (for [{:nd/keys [jour message]} (take montrees lignes)]
                    [:li (str "jour " jour " : " message)])])
               nil
               ["événements" (count lignes)]
               ["montrés" (min montrees (count lignes))])))

(defn- simulations
  []
  [["Taux de service"
    (map (courbe :nd/taux-de-service "taux de service, en %" #(* 100 %) 100) scenarios)]
   ["Coût de transport"
    (map (courbe :nd/cout-transport "coût de transport" identity nil) scenarios)]
   ["Journal du déroulé" (map journal scenarios)]])

;; ********************************************************************************
;; Lois et règles
;; ********************************************************************************

(def ^:private lois
  "Le nom de la loi, ses paramètres, et ce qui les résume."
  [[:constante [[#:nd{:valeur 0} "0 j"] [#:nd{:valeur 2} "2 j"] [#:nd{:valeur 5} "5 j"]]]
   [:normale
    [[#:nd{:moyenne 1
           :ecart-type 1}
      "1 ± 1 j"]
     [#:nd{:moyenne 3
           :ecart-type 1}
      "3 ± 1 j"]
     [#:nd{:moyenne 4
           :ecart-type 2}
      "4 ± 2 j"]]]])

(defn- loi
  [[nom cas]]
  (let [{:keys [doc f]} (get-in registres/defaut [:nd/lois nom])
        barres (for [[params texte] cas] [texte (f (assoc params :nd/loi nom))])]
    (svg/state
     (name nom)
     (svg/chart
      {:label (str "Délai retenu par la loi " (name nom) " pour plusieurs paramètres")
       :x-range [-0.5 (- (count barres) 0.5)]
       :y-range [0 6]
       :x-ticks (map-indexed (fn [i [texte]] [i texte]) barres)}
      (fn [x y]
        (map-indexed
         (fn [i [texte duree]]
           (svg/bar x y (- i 0.3) (+ i 0.3) duree (str texte " : " (svg/number duree) " jours")))
         barres)))
     (svg/legend ["fill-1" "délai moyen retenu, en jours"])
     ["loi" (str/replace doc "`" "")])))

(def ^:private registres-enrichis
  "Ceux de la bibliothèque, et une règle qu'un appelant ajoute."
  (assoc-in registres/defaut
   [:nd/regles :recompletement]
   {:doc "Ajoutée par l'appelant : complète la position jusqu'à `:nd/niveau`."
    :params-schema [:map [:nd/niveau registres/positif-ou-nul]]
    :f (fn [{:nd/keys [niveau]}] (fn [position] (max 0 (- niveau position))))}))

(def ^:private regles
  "Le titre, le nom de la règle et ses paramètres."
  [["Point de commande"
    :point-de-commande
    #:nd{:seuil 60
         :quantite-commande 100}]
   ["Point de commande, seuil nul"
    :point-de-commande
    #:nd{:seuil 0
         :quantite-commande 100}]
   ["Règle ajoutée par l'appelant" :recompletement #:nd{:niveau 120}]])

(defn- regle
  [[titre nom params]]
  (let [{:keys [doc f]} (get-in registres-enrichis [:nd/regles nom])
        a-commander (f (assoc params :nd/regle nom))]
    (svg/state titre
               (svg/chart {:label (str titre " : quantité commandée selon la position de stock")
                           :x-range [0 200]
                           :y-range [0 130]}
                          (fn [x y]
                            (svg/line x
                                      y
                                      "line-1"
                                      (mapcat (fn [position]
                                                (let [quantite (a-commander position)]
                                                  [[position quantite] [(inc position) quantite]]))
                                       (range 200)))))
               (svg/legend ["line-1" "quantité commandée, selon la position de stock"])
               ["règle" (str/replace doc "`" "")]
               ["paramètres"
                (str/join ", " (for [[cle v] params] (str (name cle) " " (svg/number v))))])))

(defn- lois-et-regles
  []
  (tous-montres! "Loi" (:nd/lois registres/defaut) (map first lois))
  (tous-montres! "Règle" (:nd/regles registres/defaut) (map second regles))
  [["Lois de délai" (map loi lois)] ["Règles de réapprovisionnement" (map regle regles)]])

;; ********************************************************************************
;; Pages
;; ********************************************************************************

(def pages
  "Le catalogue : chaque fichier, son titre et la fonction qui rend ses sections, `[titre états]`."
  [["reseaux.html" "Réseaux" reseaux]
   ["simulations.html" "Simulations" simulations]
   ["lois-et-regles.html" "Lois de délai et règles de réapprovisionnement" lois-et-regles]])

(def ^:private styles ["portfolio.css" "reseau.css"])

(defn- page
  [titre & corps]
  (str "<!DOCTYPE html>"
       (svg/html [:html {:lang "fr"}
                  [:head
                   [:meta {:charset "utf-8"}]
                   [:meta {:name "viewport"
                           :content "width=device-width,initial-scale=1"}]
                   [:title (str titre " — auto-network-design")]
                   (for [style styles]
                     [:link {:rel "stylesheet"
                             :href style}])]
                  [:body [:main [:h1 titre] corps]]])))

(defn- accueil
  []
  (page "Catalogue d'auto-network-design"
        [:ul
         (for [[fichier titre] pages]
           [:li
            [:a {:href fichier}
             titre]])]))

(defn- page-de-fonctionnalite
  [titre sections]
  (page titre
        [:p
         [:a {:href "index.html"}
          "Retour au catalogue"]]
        (for [[section etats] sections]
          [:section
           [:h2 section]
           [:div {:class "states"}
            etats]])))

(defn- audit
  "Ce que `tools/audit.mjs` contrôle : chaque page, sur un ordinateur et sur un téléphone."
  [dossier]
  (let [adresses (map #(str "\"/" (first %) "\"") pages)]
    (str "{\"baseUrl\": \"file://"
         (.getAbsolutePath (io/file dossier))
         "\", \"pages\": [\"/index.html\"], \"a11yPages\": ["
         (str/join ", " (cons "\"/index.html\"" adresses))
         "], \"a11yWidths\": [1366, 320], \"thresholds\": {\"usedCodePct\": 0}}\n")))

(defn -main
  "Écrit le catalogue dans `target/portfolio`."
  [& _]
  (let [dossier "target/portfolio"
        ecrire! (fn [fichier contenu] (spit (io/file dossier fichier) contenu))]
    (io/make-parents (io/file dossier "index.html"))
    (doseq [style styles] (ecrire! style (slurp (io/resource style))))
    (doseq [[fichier titre sections] pages]
      (ecrire! fichier (page-de-fonctionnalite titre (sections))))
    (ecrire! "index.html" (accueil))
    (ecrire! "audit.json" (audit dossier))
    (println (str (count pages) " pages dans " dossier))))
