(ns auto-network-design.exemple
  "Un petit réseau de distribution D'EXEMPLE, sous forme de data map à mots-clés
  namespacés (alias `nd`). Point de départ concret (issue #1) avant le schéma Malli
  et les registres de construction (issue #4). Portable JVM/JS : une simple donnée.")

(def reseau-exemple
  "Data map d'un réseau simple : un hub (Paris), deux centres régionaux (Lyon, Lille),
  deux clients, deux familles et trois références, avec stocks initiaux, politiques de
  réapprovisionnement (point de commande), approvisionnements (principal + secours),
  modèle de demande (prévision + loi d'erreur) et horizon. Les lois sont décrites de
  façon lisible pour l'instant ; leur forme définitive sera figée par le schéma Malli."
  #:nd{:horizon-jours 730
       :familles [:famille/poudres :famille/agregats]
       :references [#:nd{:id :ref/p1 :famille :famille/poudres}
                    #:nd{:id :ref/p2 :famille :famille/poudres}
                    #:nd{:id :ref/a1 :famille :famille/agregats}]
       :centres [#:nd{:id :centre/paris :region :ile-de-france}
                 #:nd{:id :centre/lyon :region :sud-est}
                 #:nd{:id :centre/lille :region :nord}]
       :clients [#:nd{:id :client/marseille :region :sud-est :servi-par :centre/lyon}
                 #:nd{:id :client/rennes :region :ouest :servi-par :centre/lille}]
       :arcs [#:nd{:origine :centre/paris
                   :destination :centre/lyon
                   :delai #:nd{:loi :normale :moyenne 3 :ecart-type 1}
                   :cout-transport 100}
              #:nd{:origine :centre/paris
                   :destination :centre/lille
                   :delai #:nd{:loi :normale :moyenne 2 :ecart-type 1}
                   :cout-transport 80}
              #:nd{:origine :centre/lyon
                   :destination :client/marseille
                   :delai #:nd{:loi :normale :moyenne 1 :ecart-type 1}
                   :cout-transport 30}
              #:nd{:origine :centre/lille
                   :destination :client/rennes
                   :delai #:nd{:loi :normale :moyenne 2 :ecart-type 1}
                   :cout-transport 40}
              ;; liaison de SECOURS : Paris peut servir Marseille en direct (plus long, plus cher)
              #:nd{:origine :centre/paris
                   :destination :client/marseille
                   :delai #:nd{:loi :normale :moyenne 4 :ecart-type 1}
                   :cout-transport 160}]
       :approvisionnements [#:nd{:noeud-servi :centre/lyon
                                 :principal :centre/paris
                                 :secours [:centre/lille]}
                            #:nd{:noeud-servi :centre/lille
                                 :principal :centre/paris
                                 :secours []}
                            #:nd{:noeud-servi :client/marseille
                                 :principal :centre/lyon
                                 :secours [:centre/paris]}
                            #:nd{:noeud-servi :client/rennes
                                 :principal :centre/lille
                                 :secours []}]
       :stocks [#:nd{:centre :centre/paris :reference :ref/p1 :quantite 1000}
                #:nd{:centre :centre/paris :reference :ref/p2 :quantite 800}
                #:nd{:centre :centre/paris :reference :ref/a1 :quantite 600}
                #:nd{:centre :centre/lyon :reference :ref/p1 :quantite 200}
                #:nd{:centre :centre/lyon :reference :ref/a1 :quantite 120}
                #:nd{:centre :centre/lille :reference :ref/p1 :quantite 150}]
       ;; Point de commande FIXE (:nd/seuil) + quantité fixe. Le stock de sécurité (modes
       ;; quantité / couverture) n'est pas encore codé : il sera ajouté — données ET
       ;; traitement — dans une issue dédiée, pour que la data map reste alignée sur le code.
       :politiques [#:nd{:centre :centre/lyon
                         :reference :ref/p1
                         :seuil 120
                         :quantite-commande 200}
                    #:nd{:centre :centre/lyon
                         :reference :ref/a1
                         :seuil 60
                         :quantite-commande 100}
                    #:nd{:centre :centre/lille
                         :reference :ref/p1
                         :seuil 90
                         :quantite-commande 150}]
       :demande [#:nd{:client :client/marseille
                      :reference :ref/p1
                      :prevision-journaliere 20
                      :loi-erreur #:nd{:loi :normale :moyenne 0 :ecart-type 5}}
                 #:nd{:client :client/marseille
                      :reference :ref/a1
                      :prevision-journaliere 8
                      :loi-erreur #:nd{:loi :normale :moyenne 0 :ecart-type 3}}
                 #:nd{:client :client/rennes
                      :reference :ref/p1
                      :prevision-journaliere 15
                      :loi-erreur #:nd{:loi :normale :moyenne 0 :ecart-type 4}}]})
