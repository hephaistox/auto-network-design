(ns auto-network-design.exemple
  "Un petit réseau de distribution D'EXEMPLE, sous forme de data map à mots-clés
  namespacés (alias `nd`). Portable JVM/JS : une simple donnée, dont la forme est
  décrite par `auto-network-design.schema`.")

;; Mise en forme gardée à la main : `bb format` mettrait une quantité par ligne.
;!zprint {:format :skip}
(def reseau-exemple
  "Data map d'un réseau simple : un hub (Paris), deux centres régionaux (Lyon, Lille),
  deux clients, deux familles et trois références, avec stocks initiaux, politiques de
  réapprovisionnement (point de commande), approvisionnements (principal + secours),
  demande (une quantité par jour, 21 par ligne ; le jour 0 est un lundi) et horizon.
  Une loi de délai (`:nd/loi`) et une règle de réapprovisionnement (`:nd/regle`) sont nommées dans les
  registres (`auto-network-design.registres`)."
  #:nd{:horizon-jours 730
       :familles [:famille/poudres :famille/agregats]
       :references [#:nd{:id :ref/p1 :famille :famille/poudres}
                    #:nd{:id :ref/p2 :famille :famille/poudres}
                    #:nd{:id :ref/a1 :famille :famille/agregats}]
       :centres [#:nd{:id :centre/paris :region :ile-de-france}
                 #:nd{:id :centre/lyon :region :sud-est}
                 #:nd{:id :centre/lille :region :nord}]
       :clients [#:nd{:id :client/marseille :region :sud-est}
                 #:nd{:id :client/rennes :region :ouest}]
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
                   :cout-transport 160}
              ;; liaison de SECOURS : Lille peut réapprovisionner Lyon si Paris ne le peut pas
              #:nd{:origine :centre/lille
                   :destination :centre/lyon
                   :delai #:nd{:loi :normale :moyenne 4 :ecart-type 1}
                   :cout-transport 130}]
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
       ;; Règle :point-de-commande : seuil FIXE (:nd/seuil) + quantité fixe. Le stock de sécurité (modes
       ;; quantité / couverture) n'est pas encore codé : il sera ajouté — données ET
       ;; traitement — dans une issue dédiée, pour que la data map reste alignée sur le code.
       :politiques [#:nd{:centre :centre/lyon
                         :reference :ref/p1
                         :regle :point-de-commande
                         :seuil 120
                         :quantite-commande 200}
                    #:nd{:centre :centre/lyon
                         :reference :ref/a1
                         :regle :point-de-commande
                         :seuil 60
                         :quantite-commande 100}
                    #:nd{:centre :centre/lille
                         :reference :ref/p1
                         :regle :point-de-commande
                         :seuil 90
                         :quantite-commande 150}]
       :demande [#:nd{:client :client/marseille
                      :reference :ref/p1
                      :quantites [18 17 17 22 19  7  5 20 14 24 18 19  7  5 22 18 21 15 14  7  5
                                  27 15 18 23 17 10  4 21 18 18 20 15  8  6 21 17 22 22 24  8  7
                                  25 19 20 17 18  8  6 24 20 16 22 24 10  5 25 26 22 22 22  9  6
                                  23 23 23 21 22  8  5 18 22 18 21 22 10  6 23 17 22 21 18 10  5
                                  26 24 25 19 27 10  6 26 22 21 28 32 10  6 18 24 18 29 26 14  6
                                  31 31 21 23 29 12  8 28 25 31 22 29  9  8 31 29 22 30 29 13  8
                                  33 31 32 19 25 12  8 26 25 26 32 30  9  6 33 22 29 22 30 11  7
                                  32 28 22 30 16 17  8 25 27 40 23 34 16  8 38 32 31 28 33 14 10
                                  34 26 26 39 47 13  8 44 32 33 25 30 14  8 27 34 39 31 32 15  9
                                  33 29 29 32 35 12  7 36 30 34 25 41 10  8 33 33 30 23 32 11  9
                                  35 30 29 23 20 10  8 28 29 29 28 26 12  6 36 18 27 26 32 14  9
                                  43 23 31 26 27 14  8 25 32 33 29 34 10  9 25 21 26 25 23 13  8
                                  31 33 28 31 33 10  7 30 25 21 26 34 17  8 30 21 24 23 25 13  7
                                  27 16 29 27 26  9  8 21 24 27 21 27  9  6 26 25 18 20 27 10  8
                                  27 21 24 22 20  7  6 22 22 23 19 21 10  5 21 24 23 24 25 10  4
                                  26 23 21 17 26 10  6 22 21 17 18 22  6  6 23 20 20 17 20  9  5
                                  23 19 20 18 19  7  5 16 17 17 15 21  7  4 27 13 18 16 15  7  6
                                  19 17 15 20 23  8  4 16 19 15 17 19  7  4 22 22 20 14 21  9  5
                                  21 15 19 16 21  8  5 20 15 23 19 23 11  6 17 17 20 15 21  7  6
                                  22 21 21 19 24 10  5 24 27 17 14 19  8  6 23 23 22 17 21  9  5
                                  25 21 22 19 18  7  6 19 23 17 21 25 11  6 21 25 22 17 20 12  7
                                  19 22 22 21 30 11  5 23 29 22 24 21 10  5 29 26 23 22 26 13  6
                                  31 25 25 23 25 11  9 22 32 25 23 28 14  6 20 24 27 30 29 14  8
                                  32 25 28 26 24 14  6 21 24 24 24 23 12  8 30 28 28 30 31 11  6
                                  32 24 34 26 27 14  6 31 31 34 27 33 14 10 25 23 34 32 37 16  7
                                  14 27 24 31 28 11  9 30 29 20 25 28 14  8 30 32 36 22 42 14  9
                                  29 25 24 23 39 15  7 32 36 36 25 31 13  9 29 26 32 27 34 12  9
                                  32 31 30 41 31 16  8 28 27 30 38 27 13  9 33 27 29 33 38 14 10
                                  34 29 30 28 28 14  6 26 29 29 25 30 12  7 35 31 28 27 40 14  7
                                  30 28 26 24 27 15  9 24 26 29 20 27 12  8 29 27 27 26 27  9  9
                                  21 17 27 26 20 13  6 34 21 26 22 26 11  6 32 24 26 19 22 11  7
                                  27 19 26 25 23 11  6 29 31 27 24 25  9  7 22 22 19 24 26  9  6
                                  22 18 21 22 19  8  6 23 23 18 19 21 10  6 20 16 20 17 20  7  6
                                  21 21 22 20 23 10  6 22 14 17 18 17  9  5 21 17 19 15 17  8  4
                                  14 16 17 24 23  9  4 20 16 21 15 17  7  5 19 16]}
                 #:nd{:client :client/marseille
                      :reference :ref/a1
                      :quantites [15 10 11  9 10  1  0 10  6 12 10 15  1  0 20  0 16  8 11  2  0
                                   8 16 22  9 11  2  0 14 13 15 17 15  2  0 14  9 14  7 24  1  0
                                  21 12  7  5 22  2  0 13 15 15 18 13  2  0 27 12 13 22  9  2  0
                                  14 13 47  6 16  2  0 13 15 22  7 43  3  0 19 17 10 16 19  2  0
                                  25 29  5 15  7  3  0 20  6 14 11 44  3  0 14 14 11 14 20  1  0
                                   3 29 51 11 12  4  0 28 12 19 16 15  3  0 17 17 17 12 16  2  0
                                  23 14 14 15  8  3  0 16 15 10  7 15  3  0 19  5 21 13  8  3  0
                                  19  7 20 16 15  3  0 69 10  9  9 12  2  0 18 13 45  9 14  2  0
                                  19 11 19 12 14  3  0 19 34  8  9 11  1  0  6  8  8  7  9  2  0
                                  10 12 17  8 12  2  0  9  8 12  8 23  2  0 15  7 10  5 11  2  0
                                  11  8  5 10  7  1  0  9  6  7  4  9  1  0  8  4  7  6 15  1  0
                                  11  5  7  5  8  1  0  6  6  5  6  5  1  0 11  4  3  8  6  1  0
                                   8  6  7  7  4  0  0  6  3  5  4  9  1  0  5  6  6  5  5  4  0
                                  10  3  5  6  4  2  0  7  2  5 11  6  1  0  9  5  6  6 20  1  0
                                   9  3  6  4  7  1  0  7  8  5  3  6  1  0  6  6  5 14  8  1  0
                                   9  4  4  4  8  1  0  9  5 10  8  7  1  0 10  2  7  4  4  1  0
                                   8  4  9  4 28  1  0 14  6 11 25  9  2  0 10  7 10  5 10  2  0
                                  15 11 14 11 12  2  0 17 17 20 25  5  2  0 13  3 13 11  9  2  0
                                   8 10  5  7 13  1  0 10 13 10  8  5  2  0 17 11  9  9  7  2  0
                                   8 10  6  9 13  2  0 24 17 18  8 14  2  0 13 12 19 10 16  2  0
                                  16  9 13  8 38  3  0 30 11 16  9 17  2  0 15  8  8 11 15  2  0
                                  17 13 19  9 19  2  0 11 10 10  5 11  3  0 25  7 25 11 13  3  0
                                  20 13 17 13 15  1  0 23 14 18 17  9  3  0 49 10 19 15 11  2  0
                                  19 13 23 13 57  4  0 15 13 17  4 11  4  0 18 17 14 11 10  3  0
                                  17 11 20 12 17  1  0 20  8  9  7 11  2  0 19 11 17  9 13  2  0
                                  16  6 13 13 13  2  0 14 15 11 12  5  1  0 16 11 11  7 10  1  0
                                  12 36 12  8 11  1  0 13 12 10  5 11  1  0 18  7  7  9  9  2  0
                                   9  8 10  4 12  4  0 14  6  3  8 11  2  0  5  8  9 15  7  1  0
                                  12  6  4  5  7  1  0  5  5 10  4  8  2  0 12  4  5  6  7  1  0
                                   8  6  8  5  6  1  0  6 14  8  6  7  1  0  5  4  6  4  6  1  0
                                   6  5  6  7  8  1  0  7  5  6  5  5  1  0 10  6  6  3  4  1  0
                                   9  4  2  9  5  1  0  5  6  8  5  8  2  0  4  3  6  5  6  1  0
                                   5  9  8 11  8  2  0  9  5  8  4  7  1  0  9  6  4  5  6  1  0
                                  10  7  9  5  5  1  0 10 10  3  7 15  1  0 13  4  9  4  7  1  0
                                  15  8  5  7 11  1  0 14 11 11 15  4  1  0 19  9]}
                 #:nd{:client :client/rennes
                      :reference :ref/p1
                      :quantites [20 24 24 16 25  8  4 18 22 30 18 15  7  2 19 16 24 19 21  5  5
                                  23 20 15 20 21  9  4 19 13 20 21 16  8  3 13 17 19 25 17  8  2
                                  18 20 21 18 20  7  4 16 18 20 23 21  5  2 14 17 21 15 18  6  4
                                  18 16 17 17 27  8  4  9 15 21 17 17  6  4 18 20 19 18 20  8  4
                                  15 16 24 13 14  6  3 14 20 18 13 26  7  3 18 18 19 16 21  6  4
                                  12 21 17 18 17  7  3 17 17  7 18 19  5  3 15 19 18 17 27  6  2
                                  13 21 19 17 14  8  3 12 17 17 15 18  4  3 14 16 11 22 21  4  3
                                  18 17 15 16 17  6  3 13 16 18 16 18  4  2 13 17 17 15 17  5  3
                                  14 17 22 18  9  5  3 15  7 13 17 16  5  3 13 14 18 13 17  8  2
                                  13 15 12 17 15  5  2 15 18 15 15 20  4  3 15 11  9 18 18  5  4
                                  14  9 17 16 18  4  2 13 16 15 12 12  6  3 15 17 14 19 21  5  3
                                  15 15 18 14 16  6  3 14 10 18 16 25  6  3 17 17 17 17 16  5  3
                                  18 19 21 16 17  5  3 15 15 14 15 12  7  4 19 19 20 14 15  6  4
                                  15 18 11 22 18  8  2 14 19 19 14 18  6  3 19 16 19 21 19  6  3
                                  17 17 23 19 24  6  3 17 14 16 16 21  7  3 21 18 16 17 25  5  4
                                  19 22 22 19 15  8  4 21 21 16 15 27  7  3 19 21 18 18 19  9  3
                                  17 15 22 23 19  9  5 20 19 23 21 18  6  4 16 21 32 25 21  8  5
                                  11 16 24 20 28  7  4 20 26 24 23 19  7  4 21 21 25 17 21  8  3
                                  14 21 16 25 25  7  5 19 30 26 19 22  7  4 19 26 18 26 29  9  5
                                  20 17 29 18 26  8  4 15 17 30 22 19  7  4 16 25 27 17 17  7  4
                                  19 25 23 24 29  6  4 22 19 24 18 25  6  3 15 20 22 14 28  6  4
                                  18 18 18 17 17  5  3 17 29 15 25 22  8  4 16 18 26 27 21  7  4
                                  16 22 22 16 18  7  3 13 19 27 22 32  6  3 20 21 16 16 25  6  5
                                  22 22 28 20 22  8  4 20 21 16 17 19  4  3 17 17 17 14 23  4  3
                                  15 14 23 16 16  6  3 12 22 21 13 18  7  3 15 20 13 13 24  6  3
                                  15 23 16 19 18  6  2 17 17 23 16 17  9  4 18 22 21 27 26  6  2
                                  16 21 19 14 17  5  3 14 16 20 21 18  7  3 19 15 22 18 17  7  3
                                  17 15 14 22 16  6  3 18 15 17 17 25  5  3 13 15 14 21 23  5  3
                                  21 20 20 20 23  5  3 19 17 14 16 20  6  3 18 23 23 22 23  7  3
                                  16 19 23 20 22  7  1 16 18 21 15 22  7  4 23 14 22 10 24  8  2
                                  18 16 23 22 28  9  3 18 27 23 19 17  6  3 19 16 17 15 22  8  4
                                  16 24 19 16 22  8  3 13 21 21 20 29  9  4 14 24 23 26 20  8  3
                                  15 17 27 21 21  8  5 21 24 29 19 27  8  4 17 24 30 22 22  8  5
                                  26 21 21 30 25 10  4 17 21 24 23 25  9  5 16 30 27 18 26  7  5
                                  12 13 27 23 25 11  4 21 17 27 28 34  5  6 22 31]}]})
