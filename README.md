# auto-network-design

[![Commit validation](https://github.com/hephaistox/auto-network-design/actions/workflows/commit_validation.yml/badge.svg)](https://github.com/hephaistox/auto-network-design/actions/workflows/commit_validation.yml)
[![Vulnerabilities](https://github.com/hephaistox/auto-network-design/actions/workflows/vulnerabilities.yml/badge.svg)](https://github.com/hephaistox/auto-network-design/actions/workflows/vulnerabilities.yml)
[![Dependencies up to date](https://github.com/hephaistox/auto-network-design/actions/workflows/deps_check.yml/badge.svg)](https://github.com/hephaistox/auto-network-design/actions/workflows/deps_check.yml)
[![Dependencies](https://github.com/hephaistox/auto-network-design/actions/workflows/dependencies.yml/badge.svg)](https://github.com/hephaistox/auto-network-design/actions/workflows/dependencies.yml)
[![Documentation](https://github.com/hephaistox/auto-network-design/actions/workflows/docs.yml/badge.svg)](https://github.com/hephaistox/auto-network-design/actions/workflows/docs.yml)
[![Release](https://github.com/hephaistox/auto-network-design/actions/workflows/release.yml/badge.svg)](https://github.com/hephaistox/auto-network-design/actions/workflows/release.yml)

[![Documentation](https://img.shields.io/badge/documentation-blue.svg)](https://github.com/hephaistox/auto-network-design/tree/main/specs)
[![Wiki Hephaistox](https://img.shields.io/badge/wiki-hephaistox-blue.svg)](https://github.com/hephaistox/hephaistox/wiki)
[![Discussions](https://img.shields.io/badge/discussions-blue.svg)](https://github.com/hephaistox/hephaistox/discussions)

La **verticale Network Design** de Hephaistox : une bibliothèque `cljc` (JVM + JS) qui
**évalue la robustesse d'un réseau de distribution donné sous un scénario donné**, en
rendant ses indicateurs **en distribution** sur N réplications.

C'est une *verticale* (un cas d'usage particularisé), pas un moteur : elle s'appuie sur
les moteurs **auto-sim** (simulation à événements discrets + réplications) et, en
transitif, **auto-opti** (aléa, lois, graines), via la façade `auto-sim.alea`. En v1,
elle ne dépend que d'auto-sim.

La spécification complète (PRD, domaine, sysreq, archi) est dans `specs/`.

## Dossiers

- `src/` : le code livré ;
- `test/unit/` : les tests par l'exemple, `test/prop/` : les tests par propriété, sur des réseaux générés ;
- `specs/` : les modèles Specy et le registre de conformité au socle.

## Développement

Les commandes ont le même nom dans chaque projet de l'organisation (`bb tasks` les liste) :

```bash
bb local                  # essai à la main : un REPL
bb bp                     # tests rapides : bb format, bb lint, bb test
bb prop-test              # tests par propriété, sur la JVM ; bb cljs-node-test les lance aussi sous Node.js
bb gha                    # tous les contrôles, exactement ce que lance « Commit validation » : un nouveau s'y ajoute
bb la -m "…"              # livre : un seul commit, bb bp, contrôles de GitHub sur une branche, puis main avance dessus
bb prod 1.2.3             # pose une version sur le commit de main, une fois essayé
```

`specs/socle.edn` classe chaque règle du [socle](https://github.com/hephaistox/auto-socle) : tenue, ou en écart avec son issue.

## Point de départ

`src/auto_network_design/exemple.cljc` contient la **data map d'un petit réseau
d'exemple** (mots-clés namespacés `nd`). `schema.cljc` en décrit la forme exacte : une clé
absente, inconnue ou mal typée est refusée. `registres.cljc` range les lois de délai et les
règles de réapprovisionnement, que l'appelant enrichit et passe à `simulation/executer`.
