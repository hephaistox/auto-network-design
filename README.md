# auto-network-design

La **verticale Network Design** de Hephaistox : une bibliothèque `cljc` (JVM + JS) qui
**évalue la robustesse d'un réseau de distribution donné sous un scénario donné**, en
rendant ses indicateurs **en distribution** sur N réplications.

C'est une *verticale* (un cas d'usage particularisé), pas un moteur : elle s'appuie sur
les moteurs **auto-sim** (simulation à événements discrets + réplications) et, en
transitif, **auto-opti** (aléa, lois, graines), via la façade `auto-sim.alea`. En v1,
elle ne dépend que d'auto-sim.

Le spécif complet (PRD, domaine, sysreq, archi) est dans `specs/`.

## Développement

```bash
bb clj-test          # tests Clojure (JVM)
bb cljs-node-test    # tests ClojureScript (Node)
bb format            # zprint
bb lint              # clj-kondo
bb bp                # before-push : format + lint + tests
```

## Point de départ

`src/cljc/auto_network_design/exemple.cljc` contient la **data map d'un petit réseau
d'exemple** (mots-clés namespacés `nd`), point de départ concret avant le schéma Malli
et les registres de construction.
