# Contrôles Android — diagnostic du 13 novembre 2026

> Les mesures ci-dessous sont historiques. La section finale décrit les corrections de revue et la nouvelle validation locale; les anciens nombres de tests et de couverture ne décrivent pas la branche actuelle.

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

Après les corrections de la première revue : **1 252 tests, zéro échec, zéro test ignoré**, couverture **95,97 %**, récupération **100 %**, analyses vertes, en **4 min 16 s**. Journaux `overnight-final-checks.log`, `overnight-final-result.json` et profil `profile-2026-11-13-05-35-52.html` sous les dossiers de preuves indiqués. Le YAML et la syntaxe shell Linux du bloc de préparation sont valides. La comparaison finale du bloc Claude et des trois fichiers de référence donne encore **identiques** (`claude-final-identity.json`). Les revues statiques et leurs limites sont conservées dans [`docs/quality/reviews/`](reviews/).


## Corrections de revue et validation finale du 13 novembre 2026

L'ajout hors catalogue est supprimé : formulaire, état et actions, validation, DTO et routes de vérification/création, mocks et tests propres à cette ancienne fonctionnalité. Les anciennes possessions restent consultables, éditables, exportables et retirables; les tests les chargent directement comme données historiques. Leur ajout par le formulaire ou par CSV est refusé.

Les quatre autres constats sont corrigés : les pages Échanges ont des ViewModels distincts par session; la recherche manuelle issue du scan réinitialise le champ et tous les filtres; l'import vérifie le cumul de chaque possession en 64 bits et garde aussi ses totaux en 64 bits; les requêtes au fournisseur de documents et la lecture du fichier passent sur `Dispatchers.IO`. Les tests de parcours vérifient notamment Ash → déconnexion → administrateur dans « Nouvelle offre », le scan après des filtres Pokédex/extension/finition, les lignes répétées à la limite entière et les totaux de plusieurs possessions. Le déplacement de la lecture CSV hors du thread principal est vérifié dans le code; aucun fournisseur cloud réel n'a été essayé.

### Couverture et coût de la CI

- Seuil global **90 → 95 %**; récupération **100 % par classe** conservée; aucune exclusion ajoutée.
- Mesure finale : **15 785 lignes couvertes / 16 597**, soit **95,1075 %**. Avant les corrections, la branche était à **86,36 %** et échouait au seuil de 90 %. Les nouveaux scénarios couvrent les parcours Échanges/Amis/Profil, les statistiques et les refus d'import. Les tests de création hors catalogue disparaissent avec la fonctionnalité.
- Deux JVM de tests au maximum, chacune limitée à **1 Go**, avec renouvellement après 50 classes. Gradle garde 3 Go, deux workers, les caches existants et une seule invocation Android. La limite distante reste **30 minutes**.
- Le budget de préparation de la revue passe de **180 000 à 420 000 octets**. Les références seules dépassaient l'ancien budget. Le découpage du diff de branche a été vérifié localement avec 20 références et environ 944 ko de diff : **8 parties**, références complètes répétées et chaque fichier de diff présent exactement une fois. Les limites de taille continuent à refuser explicitement les entrées trop grandes; aucune troncature. Les **5 tests Node** passent. Aucun appel au service Claude ou à Bitbucket n'a été effectué.

### Résultats exécutés et limites

`assembleDebug`, `lintDebug`, `ktlintCheck`, `detekt`, `testDebugUnitTest`, `koverXmlReportDebug`, `koverHtmlReportDebug`, `koverVerifyDebug` et sa dépendance `koverVerifyRecovery` passent. **1 289 tests recensés : 1 288 réussis, zéro échec, un ignoré** (`CoreV1LiveIntegrationTest`, faute d'URL explicites de pile réelle). Le YAML se charge correctement et les **729 clés traduisibles FR/EN** correspondent.

L'invocation Android finale dure **5 min 44,85 s**, dont **2 min 26,58 s** pour les tests, avec des dépendances et plusieurs sorties déjà en cache. Detekt a été exécuté séparément avec le JDK 17 déjà installé (46 s, configuration recalculée); le JBR Android Studio local est en **25.0.4**, incompatible avec le moteur de Detekt. Le build et les tests utilisent ce JBR 25; la CI reste en **JDK 21**. Cette validation ne reproduit donc pas exactement le Java du runner. Aucun JDK ni aucune dépendance n'a été installé pour la contourner. Le temps du runner distant, un build à cache froid, les services réels et les parcours sur appareil restent non vérifiés; aucun gain de durée distant n'est affirmé.

Preuves locales : `build/local-ci-review.log`, `build/local-detekt.log`, `build/local-ci-review-result.json`, `build/reports/profile/profile-2026-11-13-23-51-31.html`, `app/build/reports/tests/testDebugUnitTest/index.html`, `app/build/reports/kover/reportDebug.xml` et `app/build/reports/kover/htmlDebug/index.html`. Les deux régressions corrigées pendant la validation ont aussi passé séparément (`build/local-regressions.log`), puis dans la suite finale complète.


## Scan, photos, classeurs et propositions — 15 novembre 2026

La suite finale inclut le scan limité au nom/numéro de collection, le classement sur les deux clés et
le vrai dénominateur lorsqu'il est fiable, la suppression du faux `printedTotal` de Core, le recadrage
confirmé des photos, la grille de placement à trois colonnes et les cartes proposées depuis les classeurs.
Les scénarios existants de glissement ont été adaptés aux colonnes. Les nouveaux tests vérifient aussi
les pixels et dimensions du recadrage, l'annulation sans envoi, les possessions en retour privées,
le stock devenu insuffisant et le refus d'un succès lorsque le serveur ignore `offeredItems`.

**1 305 tests : 1 304 réussis, aucun échec, un ignoré** (intégration réelle sans URL explicites).
Couverture finale : **16088 / 16884 lignes, soit 95.2855 %**; seuil global 95 % et récupération
100 % conservés, sans nouvelle exclusion. `assembleDebug`, `lintDebug`, `ktlintCheck`, les tests et
les rapports/vérifications Kover passent dans une invocation de **3 min 56 s**. Detekt passe séparément.
Les cinq tests Node de préparation de revue passent; les **740 clés traduisibles FR/EN** correspondent.
Les preuves locales sont `build/local-ci-review.log`, `build/local-detekt.log`,
`build/local-ci-review-result.json` et `build/reports/profile/profile-2026-11-15-00-17-04.html`.

Java local : JBR 25.0.4 pour Android et les tests, JDK 17 pour Detekt; la CI utilise toujours JDK 21.
Aucune installation ni exécution distante n'a été faite. Aucun parcours sur appareil réel n'est attesté.
L'égalité réelle des cadrages et le temps OCR restent à vérifier sur le Galaxy selon le protocole mis à jour.
Les champs supplémentaires des propositions et le vrai total imprimé restent des besoins backend,
explicités dans les contrats; leur prise en charge par le serveur n'est pas présumée.

## Revue Claude en parallèle (17 novembre 2026)

Les pipelines rouges récents de PR vers `develop` venaient de l'étape **Claude review**, pas des contrôles Android.

- [Pipeline 104](https://bitbucket.org/cstjean/pokeledger-frontend/pipelines/results/104) : contrôles verts (1 310 tests), revue arrêtée par la limite de 30 minutes (« Exceeded build time limit of 30 minutes »).
- [Pipeline 96](https://bitbucket.org/cstjean/pokeledger-frontend/pipelines/results/96) : revue arrêtée après 27 s par `prepare-review.mjs` (« Les documents de référence dépassent le budget de revue »). Le budget relevé à 420 000 octets dans `4eea53b` règle ce cas : les documents envoyés pèsent aujourd'hui 316 226 octets.

Cause du délai : chaque partie du diff répète tous les documents de référence et les parties étaient revues **l'une après l'autre**. Une grande PR additionnait donc plusieurs revues de plusieurs minutes.

Changement : `scripts/review-parts.sh` revoit les parties **trois à la fois au maximum**, ce qui reste prudent face aux limites de débit. Il écrit pour chaque partie la revue, la sortie d'erreur et le code de sortie de `claude`, et journalise chaque partie terminée (« Partie part-0002 terminée (code 0, 95 s) ») : après un dépassement de délai, le journal montre les parties déjà revues. L'étape vérifie ensuite ces résultats dans l'ordre, avec exactement les mêmes règles qu'avant : un échec de `claude` ou un verdict absent ou invalide fait échouer l'étape, un refus dans une partie donne le verdict global « refuser », et le commentaire combiné garde le même format. La consigne, le modèle, le budget, la limite de 30 minutes et le retrait de `BITBUCKET_REVIEW_TOKEN` pour `claude` restent inchangés.

Vérification locale dans WSL, avec un faux `claude` (aucun appel réel) :

- six parties de 2 s revues en 4 s, codes de sortie conservés par partie, jeton absent de l'environnement de `claude`;
- le bloc du YAML exécuté de bout en bout : tout accepté (sortie 0, verdict « accepter »), une partie refusée (sortie 0, verdict « refuser »), `claude` en échec sur une partie (sortie 1, « La revue Claude a échoué (code 7) »);
- le YAML se charge sans erreur.

Le temps réel sur le runner reste à constater sur le pipeline de la PR. Une PR dont le diff demande plus de trois fois 30 minutes de revue dépasserait encore la limite.
