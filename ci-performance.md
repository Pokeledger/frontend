# Contrôles Android — diagnostic du 13 novembre 2026

## État de référence

Le [pipeline Bitbucket 97](https://bitbucket.org/cstjean/pokeledger-frontend/pipelines/results/97), commit `80f438f`, échoue après **40 min 6 s**. Son étape Android dure 40 min 5 s, dont **7 min 39 s de préparation** et environ **29 minutes dans Gradle**. Le dernier travail visible est `compileDebugUnitTestKotlin`; le journal ne montre pas le lancement des tests. Il serait donc inexact d’attribuer ces 40 minutes à Robolectric. La revue Claude échoue séparément après 1 min 35 s; elle ne fait pas partie des changements demandés ici.

L’ancien réglage `-Dkotlin.compiler.execution.strategy=in-process` était une propriété système JVM. La [documentation Kotlin](https://kotlinlang.org/docs/compiler-execution-strategy.html) définit une propriété **Gradle**, désormais passée avec `-P`. Un compilateur séparé pouvait ajouter son tas à celui de Gradle; la pression mémoire est une hypothèse cohérente avec le blocage de compilation, pas une mesure de mémoire du runner distant.

## Changements

- Un seul appel Gradle conserve compilation APK, Lint, ktlint, detekt, tous les tests JVM, rapports XML/HTML Kover et vérifications globale à 90 % et récupération à 100 %. `--continue` conserve les autres résultats si un contrôle échoue, tout en faisant échouer l’étape.
- Le build de tests utilise explicitement tous les mocks, sans dépendance au téléphone ni à un serveur local. Le build debug normal reste configuré pour les services réels livrés.
- `-Pkotlin.compiler.execution.strategy=in-process` borne les compilations avec le tas Gradle de 3 Go. Deux workers et la JVM de test de 1 Go restent dans le conteneur de 8 Go. Les seuils, le nombre de tests et la fréquence de renouvellement des JVM de test restent conservés.
- Les caches Gradle sont séparés en dépendances Maven, transformations de Gradle 9.8.2, sorties de tâches et distribution; Robolectric possède aussi son cache Maven. Les [caches Bitbucket](https://support.atlassian.com/bitbucket-cloud/docs/cache-dependencies) de plus de 1 Go compressé ne sont pas sauvegardés : une seule archive de tout `~/.gradle/caches` était fragile. Les clés de dépendances et transformations suivent les fichiers de versions.
- La préparation répare une plateforme ou les build-tools manquants dans un cache partiel sans retélécharger les outils déjà présents. Les contrôles SHA-256 du wrapper et des outils SDK restent actifs.
- `--profile`, les résultats XML des tests et tous les rapports sont conservés comme artefacts, même après échec. Ils permettent de distinguer préparation, compilation, analyses et exécution des tests.
- Le maximum passe de 40 à **30 minutes**, sans augmenter la limite. Le temps réel du runner devra être constaté sur le pipeline de la PR; un cache froid et la capacité de la machine hôte restent des limites externes.

## Identité de Claude review

Avant toute modification CI, le bloc complet `step: &claude-review` a été enregistré. Une comparaison stricte après modification donne **identique**. Les trois fichiers référencés restent aussi identiques (SHA-256 des octets locaux) :

| Fichier | SHA-256 |
| --- | --- |
| `scripts/prepare-review.mjs` | `DC85B46A9C467AAC46A0770BCB396E768E17A3CABE6C610BFC50EE534E162F33` |
| `scripts/prepare-review.test.mjs` | `BD5C2686FCBEA20512D0F8BF64CF92B0C070859EC4A0B84446A9D6AA5C5FC163` |
| `.claude/review-instructions.md` | `A0FDEBBFF9E27A8CB45B8C43CC4B50CB48251B8187B4FEFFD92B4A413C4CCAF6` |

Les fins de ligne locales peuvent différer des blobs Git sans modification sémantique; la comparaison avant/après utilise les mêmes fichiers locaux. Les preuves ignorées sont sous `build/integration-evidence/claude-review-baseline.txt`, `claude-scripts-baseline.json` et `claude-identity-after-ci.json`.

## Validation

Le YAML a été chargé avec un parseur et ses deux étapes sont présentes. La suite locale complète avec le tas de 3 Go, deux workers et la stratégie Kotlin corrigée réussit en **4 min 35 s** : **1 251 tests, aucun échec ni test ignoré**, couverture **95,98 %**, récupération à **100 %**, Lint/ktlint/detekt verts. Le test HTTP réel a été activé avec les URL explicites de la pile isolée et la vérification Cardex.

Le profil donne **2 min 54,97 s** pour les tests; la compilation de leurs sources était à jour lors de cette suite. Cette exécution locale réutilise des sorties et des dépendances : elle ne prouve pas le temps d’une compilation froide sur le runner distant. Le journal est `build/integration-evidence/overnight-full-checks.log`, le bilan `overnight-full-result.json` et le profil `build/reports/profile/profile-2026-11-13-05-22-32.html`.

La compilation des sources de tests a ensuite été forcée seule, sans cache de sorties : **48 s**, succès, avec la ligne explicite `Finished executing kotlin compiler using IN_PROCESS strategy` dans `overnight-force-compilation.log`. La suite de tests n’a pas été répétée pour ce contrôle. Les dépendances et les autres tâches étaient déjà disponibles.

Une limite préexistante de Claude est également identifiée : les références complètes `AGENTS.md`, `README.md`, contrats et Markdown de `docs/` dépassent à elles seules les **180 000 octets** de `prepare-review.mjs`. Le script refuse de tronquer, donc cette étape peut échouer avant l’analyse, indépendamment des contrôles Android. Conformément à la demande de la PO, ni l’étape ni ses scripts ne sont modifiés pour contourner cette limite. La revue locale demandée reçoit les références et le diff complets, sans ce découpage. Aucun succès distant n’est présumé.

Après les corrections de la première revue : **1 252 tests, zéro échec, zéro test ignoré**, couverture **95,97 %**, récupération **100 %**, analyses vertes, en **4 min 16 s**. Journaux `overnight-final-checks.log`, `overnight-final-result.json` et profil `profile-2026-11-13-05-35-52.html` sous les dossiers de preuves indiqués. Le YAML et la syntaxe shell Linux du bloc de préparation sont valides. La comparaison finale du bloc Claude et des trois fichiers de référence donne encore **identiques** (`claude-final-identity.json`). Les revues statiques et leurs limites sont conservées dans [`review-evidence/`](review-evidence/).
