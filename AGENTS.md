# AGENTS.md — Frontend Android PokeLedger

Contexte et décisions à connaître avant de modifier ce dépôt, que l'on soit humain ou agent IA.
Le [README](README.md) décrit les commandes; ce fichier explique **pourquoi** le projet est ainsi.
Mettre à jour ce fichier dans la même PR qu'une décision qui le contredit.

## Projet

- **PokeLedger** : application Android pour inventorier une collection de cartes Pokémon (scan caméra + OCR,
  inventaire, classeurs virtuels, objectifs/wishlist, historique, statistiques, import/export).
- Cours 420-5B6-ST (A26), équipe 1, client M. Leduc. Sprint 0 : semaine du 30 octobre 2026; 5 sprints
  d'une semaine ensuite, le sprint 5 étant réservé à la stabilisation.
- Deux dépôts Bitbucket (projet `P2A26E1`) : ce dépôt (frontend Android) et le backend NestJS/TypeScript
  (PostgreSQL + Prisma, API REST). Le frontend ne parle qu'au backend; c'est le backend qui interroge
  l'API de catalogue Cardex.
- Backlog Jira : `P2A26E1`. Les estimations Jira sont des **heures de codage**, pas des points.
- Propriétaires de produit : Ariane De Guise (frontend), Malaika Chloe Nguedia Tcheugueu (backend).
- Documents de référence : cahier des charges et dossier de démarrage dans `docs/`, réponses du client à
  la rencontre initiale hors dépôt.
- Le dossier `docs/` reste local et est ignoré par Git; le contrat frontend versionné est à la racine.

### Exigences qui touchent le frontend

- Interface en **français et en anglais** (EN01). Cartes physiques prises en charge : anglais seulement.
- Scan d'une carte à la fois avec **CameraX + ML Kit Text Recognition** (modèle latin); recherche de
  correspondances en moins de 5 s; au plus 10 candidats au premier affichage, puis accès aux suivants;
  confirmation explicite et choix de la finition avant l'ajout. La recherche manuelle reste toujours disponible.
- Finitions : normale, holo, reverse. Les doubles se comptent par carte **et** par finition
  (1 normale + 1 holo = aucun double; 2 holo = 1 double).
- Données privées sur le serveur distant; pas de mode hors ligne, pas de synchronisation en temps réel.
- Thème par défaut : Évoli. Les 9 thèmes Eeveelutions (RU23) sont optionnels; Aquali doit être plus foncé
  et bien distinct de Givrali.
- Volume visé : environ 10 000 cartes par compte, 100 à 200 utilisateurs.

## État actuel

**Mock du catalogue (P2A26E1-13)** : extensions paginées, cartes paginées, catégories, fiches et retour
conservant le contexte, états chargement/vide/erreur/sans connexion/refus, ressources EN/FR et palettes
de `docs/Évoli.pdf`. Recherche par nom et filtres rareté/finition limités aux pages chargées, explicitement
signalés dans l'écran. Les six cartes de la maquette sont complétées par trois exemples de catégories;
les données restent illustratives. Le contrat frontend injectable et les limites sont documentés dans
`catalogue-contract.md`; l'API backend réelle n'est pas encore disponible ni intégrée.
Les cartes affichent une miniature vectorielle générique locale dans la palette Évoli, également
visible dans la fiche; le scénario de données absentes conserve un remplacement textuel.
Pas d'ajout à l'inventaire, de scan ni de vue des extensions de collection; les cercles du bas sont
décoratifs. Aucune dépendance réseau, caméra ou OCR. Les données locales servent uniquement au mock,
pas à un mode hors ligne.

## Décisions techniques

| Sujet | Décision | Raison |
| --- | --- | --- |
| Langage / UI | Kotlin, Jetpack Compose, Material 3 | Choix d'équipe (dossier de démarrage) |
| Package | `ca.cstjean.pokeledger` | Domaine du cégep (workspace Bitbucket `cstjean`) |
| `minSdk` | 31 (Android 12) | Le client veut des SDK récents, sans support legacy (Q30). 31 n'exclut pas les téléphones de quelques années |
| `targetSdk` | 37 (Android 17) | Le Galaxy S25 Ultra de test et de démo est passé à Android 17 (le dossier de démarrage dit encore Android 16) |
| `compileSdk` | 37 | Exigé par les bibliothèques AndroidX actuelles (core 1.19, Compose 1.12) |
| Build | AGP 9.5 (Kotlin intégré, pas de plugin `kotlin-android`), Kotlin 2.4, Gradle 9.8.2 | Dernières versions stables en novembre 2026 |
| JDK | 21 | LTS, fourni avec Android Studio |
| Versions | Toutes dans `gradle/libs.versions.toml` | Builds reproductibles |
| Langues | `values/` = anglais (`unqualifiedResLocale=en`), `values-fr/` = français, `localeFilters` en/fr, `generateLocaleConfig` | EN01, et choix de la langue par application dans les réglages Android |
| Backup | `allowBackup=false` et `data_extraction_rules.xml` excluant tout | Les données de session ne doivent pas quitter l'appareil (standards de sécurité) |
| Thème de fenêtre | `values/` clair et `values-night/` sombre | Pas de flash blanc au lancement en mode sombre |
| Fins de ligne | `.gitattributes` : `gradlew` en LF, `*.bat` en CRLF, le reste normalisé | Un clone Windows avec `core.autocrlf=true` ne doit pas casser `gradlew` lancé depuis WSL ni `gradlew.bat` |

### Tests et qualité

- Tests JVM dans `app/src/test`, y compris les tests d'interface Compose, grâce à **Robolectric**. Ils tournent
  dans la CI sans émulateur.
- Robolectric est fixé à l'**API 36** (`app/src/test/resources/robolectric.properties`) : sous l'API 37,
  Espresso plante (`NoSuchMethodException` dans `InputManagerEventInjectionStrategy`). Remonter à 37 quand
  Espresso le prendra en charge.
- `--add-exports=java.base/jdk.internal.access=ALL-UNNAMED` est **nécessaire** sur les tests unitaires : sans
  cet argument, Robolectric échoue avec `IllegalAccessException` sur `jdk.internal.access.SharedSecrets`
  (vérifié).
- Tests instrumentés dans `app/src/androidTest`, sur un appareil ou un émulateur. Ils ne tournent pas en CI.
- Les règles de test Compose utilisent les API `junit4.v2` (les API v1 sont dépréciées).
- Couverture **Kover** : 90 % des lignes au minimum, bloquant (`koverVerifyDebug`). Exclusions :
  `BuildConfig`, `ComposableSingletons*` et les fonctions `@Preview`.
- **Android Lint** (`abortOnError`, `checkDependencies`), **ktlint** 1.8 (`ktlint_code_style = android_studio`,
  soit le guide de style Kotlin de Google) et **detekt** 1.23.8 (`config/detekt/detekt.yml`, construit sur la
  configuration par défaut).
- detekt 1.23.8 est la dernière version stable (la 2.0 est en alpha). Il fonctionne avec Kotlin 2.4 et
  AGP 9.5 : vérifié en local, dans le conteneur CI et sur Bitbucket.
- Les fonctions `@Composable` en PascalCase sont autorisées dans ktlint et detekt.
- Les constantes Kotlin suivent `SCREAMING_SNAKE_CASE`. La cible JVM de detekt est explicitement 21,
  comme celle de l'application; son moteur 1.23.8 doit aussi s'exécuter sous le JDK 21.

### Intégration continue (branche `ci/android-pipelines`)

Consignée ici pour ne pas créer de conflit entre les deux branches.

- Outil : **Bitbucket Pipelines** (`bitbucket-pipelines.yml`), image `eclipse-temurin:21-jdk`.
- Sur chaque PR, 4 étapes en parallèle : **Build** (`assembleDebug`), **Tests et couverture**
  (`testDebugUnitTest`, rapports Kover, puis `koverVerifyDebug`), **Analyse statique**
  (`lintDebug ktlintCheck detekt --continue`) et **Claude review**.
- Les 3 étapes Android sont relancées après fusion dans `develop` et `main` (le dossier demande la CI « après
  chaque fusion »).
- SDK Android installé avec `sdkmanager` à la première exécution, puis mis en cache (`android-sdk`), en même
  temps que le cache `gradle`. `sdkmanager` est déprécié au profit de la CLI `android`, mais fonctionne encore.
  Garder les paquets installés alignés sur `compileSdk`.
- `GRADLE_OPTS` limite le tas Gradle à 2 Go en CI : le conteneur de 4 Go ne peut pas contenir le tas de 4 Go
  de `gradle.properties` plus les JVM de test.
- Intégrité vérifiée : distribution Gradle (`distributionSha256Sum`), `gradle-wrapper.jar` (comparé à la
  somme publiée par Gradle) et zip `commandlinetools` (SHA-256 fixe).
- Rapports en artefacts avec `capture-on: always`, pour les avoir aussi quand une étape échoue.
- Un pipeline = **un seul statut de build** dans la PR, quel que soit le nombre d'étapes. Le merge check
  Bitbucket « Minimum number of successful builds » doit donc valoir **1**.
- La clé personnalisée `definitions.android-setup` (ancre YAML) est acceptée par Bitbucket : le pipeline réussit.

## Processus

- Git flow : `develop` pour l'intégration, `main` pour la production taguée. Branches de travail :
  `feature/*`, `base/*`, `ci/*`, etc.
- Chaque PR doit avoir : une CI verte, **une approbation d'un pair** et une **revue d'agent IA**
  (l'étape « Claude review » publie un commentaire; il doit être lu et résolu).
- Définition de terminé : critères d'acceptation vérifiés avec preuve dans Jira, tests et analyse au terminal
  et en CI, parcours vérifié sur le téléphone réel dans les deux langues, documentation mise à jour dans la
  même PR.
- Code et identifiants en anglais; tous les textes visibles vont dans les ressources EN/FR. Aucun secret dans
  le code.
- Android Studio sous Windows avec un dépôt dans WSL (`\\wsl.localhost\...`) affiche un avertissement de
  permissions et Gradle y est lent. Il vaut mieux cloner le dépôt côté Windows.

## Décisions de revue de PR non appliquées

Remarques de revue examinées et volontairement **non corrigées**, avec la raison. À réévaluer si le contexte
change.

| PR | Remarque | Décision |
| --- | --- | --- |
| #2, #3 | detekt 1.23.8 serait incompatible avec Kotlin 2.4 / AGP 9.5 | Faux en pratique : `./gradlew detekt` passe en local, en conteneur et sur Bitbucket. On reste sur la dernière version stable; passer à detekt 2.x quand elle sera stable |
| #2 | L'argument `--add-exports` sur les tests serait peut-être inutile | Nécessaire, vérifié (voir « Tests et qualité ») |
| #2 | R8 (`isMinifyEnabled`) désactivé en release | Reporté : un placeholder n'a rien à protéger, et R8 demande des règles ProGuard pour Retrofit, la sérialisation, etc. À activer avant la première release distribuée, au plus tard au sprint 5, et à vérifier sur le téléphone |
| #2 | Le README de la base annonce une CI qui n'est pas dans la PR | Normal : PR empilées. La CI arrive avec la PR #3, fusionnée juste après |
| #3 | Les étapes Gradle exécutent le code de la PR et ont accès aux variables sécurisées du dépôt (`BITBUCKET_REVIEW_TOKEN`, clé de la review Claude) | Risque accepté : seuls les membres de l'équipe, qui ont déjà l'accès en écriture, ouvrent des PR, et Bitbucket ne lance pas les pipelines des forks. Le jeton n'a que le droit de commenter les PR. À corriger (variables de déploiement réservées à l'étape de review, ou dépôt séparé) si des contributeurs externes arrivent ou si un secret plus sensible est ajouté |
| #3 | Les caches `gradle` et `android-sdk` sont partagés entre les PR et les pipelines `develop`/`main`; une PR pourrait y déposer des binaires modifiés | Risque accepté, pour la même raison que les secrets : seuls les membres de l'équipe ouvrent des PR. Les retirer doublerait la durée des pipelines. Un cache Bitbucket n'est créé que s'il n'existe pas déjà, ce qui limite la fenêtre. En cas de doute, vider les caches dans *Pipelines > Caches*. À réévaluer avec les secrets si l'équipe s'élargit |
| #3 | La clé `definitions.android-setup` ne serait pas acceptée par le schéma Bitbucket | Faux en pratique : le pipeline est validé et réussit sur Bitbucket |
