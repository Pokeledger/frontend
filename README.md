# PokeLedger — Frontend Android

Application Android de PokeLedger (Kotlin, Jetpack Compose). Fonctionnalités en place : inscription
(P2A26E1-65), connexion sécurisée avec session conservée (P2A26E1-68), ajout de cartes du catalogue ou
saisies à la main (P2A26E1-22) et scan d'une carte (P2A26E1-19), avec réponses simulées pour les services Auth
et Core.

## Prérequis

| Outil | Version |
| --- | --- |
| Android Studio | Version stable récente (prise en charge d'AGP 9.5) |
| JDK | 21 (le JBR fourni avec Android Studio convient) |
| Android SDK | Platform `android-37.0`, Build-Tools `37.0.0` |
| Gradle | 9.8.2, via le wrapper (`./gradlew`) — ne pas installer Gradle séparément |

Configuration de l'application :

| Paramètre | Valeur | Raison |
| --- | --- | --- |
| `applicationId` | `ca.cstjean.pokeledger` | |
| `minSdk` | 31 (Android 12) | Téléphones récents seulement (Q30), sans exclure les appareils de quelques années |
| `targetSdk` | 37 (Android 17) | Galaxy S25 Ultra de test sous Android 17 |
| `compileSdk` | 37 | Exigé par les bibliothèques AndroidX actuelles |

Les versions des dépendances sont centralisées dans [`gradle/libs.versions.toml`](gradle/libs.versions.toml).

## Services et réponses simulées

L'application parle à deux services du backend : **Auth** (comptes, jetons) et **Core** (métier). Leurs
adresses et les interrupteurs de mock se règlent dans [`gradle.properties`](gradle.properties). Pour un
réglage personnel, mettez la même clé dans `local.properties` (non versionné), qui a priorité.

| Propriété | Défaut | Rôle |
| --- | --- | --- |
| `pokeledger.authBaseUrl` | `http://10.0.2.2:3001/` | URL du service Auth en debug (`10.0.2.2` = machine hôte vue depuis l'émulateur) |
| `pokeledger.coreBaseUrl` | `http://10.0.2.2:3000/` | URL du Core API en debug (catalogue et inventaire) |
| `pokeledger.release.authBaseUrl` | `https://auth.pokeledger.invalid/` | URL du service Auth en release, `https://` obligatoire (le build échoue sinon) |
| `pokeledger.release.coreBaseUrl` | `https://api.pokeledger.invalid/` | URL du Core API en release, `https://` obligatoire |
| `pokeledger.mock.auth` | `true` | `true` : le service Auth est simulé. Pris en compte en debug seulement; le code du mock est compilé en release mais jamais utilisé |
| `pokeledger.mock.catalog` | `true` | `true` : la recherche et la vérification du catalogue (Core) sont simulées. Même règle que `mock.auth` |
| `pokeledger.mock.inventory` | `true` | `true` : l'inventaire (Core) est simulé, en mémoire, perdu à la fermeture de l'application. Même règle que `mock.auth` |

Le build vérifie toutes ces URL : elles doivent commencer par `http://` ou `https://` (`https://`
seulement en release) et finir par `/`, sinon Retrofit les refuserait au lancement de l'app. En debug,
une URL `http://` doit viser `10.0.2.2`, `localhost` ou `127.0.0.1`, les seuls hôtes vers lesquels Android
autorise le HTTP en clair : une IP du réseau local (`http://192.168.x.x`) fait échouer le build. Sur un
téléphone, utilisez `adb reverse` et `localhost`.

Aucun serveur n'est encore déployé : les URL de release utilisent le domaine réservé `.invalid`. La
tâche `checkReleaseUrls` s'exécute avant l'empaquetage d'un APK ou d'un bundle release
(`assembleRelease`, `bundleRelease`, et donc aussi `build`). Elle refuse de construire tant qu'une de ces
URL n'est pas remplacée par celle du serveur déployé. `check`, `lint`, les tests, la compilation release
et toutes les tâches debug ne sont pas concernés.

- Le HTTP en clair n'est autorisé qu'en debug et seulement vers `10.0.2.2`, `localhost` et `127.0.0.1`.
  La release exige HTTPS et utilise toujours les vrais services, quels que soient les interrupteurs.
- Sur le téléphone réel, avec le backend sur le poste : `adb reverse tcp:3001 tcp:3001`, puis
  `pokeledger.authBaseUrl=http://localhost:3001/` dans `local.properties`.

### Scénarios du mock Auth

Avec `pokeledger.mock.auth=true`, l'inscription et la connexion répondent au bout d'environ 800 ms, selon les valeurs saisies
(sans tenir compte de la casse) :

| Saisie | Réponse simulée |
| --- | --- |
| Courriel `taken@pokeledger.test` | 409, courriel déjà utilisé |
| Username `taken` | 409, username déjà pris |
| Courriel `offline@pokeledger.test` | Erreur réseau |
| Courriel `servererror@pokeledger.test` | 500, erreur serveur |
| Courriel `toomany@pokeledger.test` | 429, trop de tentatives |
| Courriel `empty@pokeledger.test` | 201 sans corps (traité comme une erreur serveur) |
| Toute autre saisie valide | 201, compte créé |

Comptes et sessions du mock vivent en mémoire : un compte créé par l'inscription peut se connecter jusqu'à la fin du processus.

Connexion (identifiant = courriel ou nom d'utilisateur, sans tenir compte de la casse; mot de passe exact) :

| Saisie | Réponse simulée |
| --- | --- |
| `ash@pokeledger.test` ou `Ash_Ketchum`, mot de passe `Pikachu25` | 200, rôle `user` |
| `admin@pokeledger.test` ou `Professeur_Chen`, mot de passe `Bulbizarre1` | 200, rôle `admin` (l'accueil affiche « Compte administrateur ») |
| `expired@pokeledger.test`, mot de passe `Pikachu25` | 200, puis 401 au premier renouvellement : retour à la connexion avec le message de session expirée. Le renouvellement n'a lieu qu'à l'ouverture suivante de l'application, plus d'un jour après la connexion : pour le voir, mettre l'horloge du téléphone à J+1 et relancer |
| Courriels `offline@`, `servererror@`, `toomany@`, `empty@` `pokeledger.test` | Erreur réseau, 500, 429, 200 sans corps (erreur serveur) |
| Tout autre identifiant ou mot de passe | 401, identifiants refusés |

La déconnexion retire le token du mock : un renouvellement avec ce token répond ensuite 401.

### Scénarios des mocks Catalogue et Inventaire

Avec `pokeledger.mock.catalog=true` et `pokeledger.mock.inventory=true`, les réponses suivent
[`docs/api/inventory.md`](docs/api/inventory.md) (proposé par le frontend : Core n'a pas encore ces routes).
L'inventaire commence vide; ajouter deux fois la même carte dans la même finition cumule les quantités.

| Saisie | Réponse simulée |
| --- | --- |
| Recherche ou nom vérifié `offline` | Erreur réseau |
| Recherche ou nom vérifié `servererror` | 500, erreur serveur |
| Recherche ou nom vérifié `toomany` | 429, trop de tentatives |
| Recherche ou nom vérifié `unauthorized` | 401, session perdue |
| Nom vérifié `unavailable` | Verdict `unavailable` : le catalogue ne répond pas (création refusée) |
| Nom vérifié égal à celui d'une carte du catalogue (par exemple `Eevee`) | Verdict `found` : la carte du catalogue est proposée |
| Tout autre nom vérifié | Verdict `absent` : la carte personnelle peut être créée |
| Ajout des cartes `Offline Test Card`, `ServerError Test Card`, `TooMany Test Card`, `Unauthorized Test Card` | Mêmes échecs que ci-dessus |
| Ajout de `Charizard ex` en `normal` | 400, finition non offerte (cette carte n'existe qu'en holo) |
| Toute autre saisie valide | Succès, avec le total cumulé |

### Scénarios du scan (P2A26E1-19)

Avec `pokeledger.mock.catalog=true`, `POST /catalog/match` (voir [`docs/api/inventory.md`](docs/api/inventory.md))
répond sans réseau, d'après ce que l'OCR a lu. La **caméra et l'OCR sont toujours réels** : le mock ne remplace
que le serveur. Détail de la lecture et protocole de mesure : [`docs/ocr-prototype.md`](docs/ocr-prototype.md).
L'inventaire est celui du mock (`pokeledger.mock.inventory`); un scan n'y ajoute rien tant que la confirmation
n'a pas réussi.

| Ce que le scan lit (nom) | Réponse simulée |
| --- | --- |
| `Eevee`, `Vaporeon`, `Jolteon`, `Flareon`, `Leafeon`, `Glaceon`, `Umbreon ex`, `Espeon ex`, `Charizard ex`… | Une carte (le nom lu peut avoir des mots en trop ou en moins : `Charizard` trouve `Charizard ex`) |
| `Pikachu` | **12 candidats** : 10 au premier affichage, puis « Plus… » donne les 2 suivants |
| `Basic Fire Energy` | La carte Énergie du catalogue simulé |
| Numéro Pokédex lu (`No. 133`) | Les cartes de ce numéro d'abord, même si le nom lu est différent |
| Tout autre nom (`Missingno`) | Aucune correspondance : message, « Scanner une autre carte », ou recherche à la main préremplie avec le nom |
| `offline`, `servererror`, `toomany`, `unauthorized` | Erreur réseau, 500, 429, 401 (« Réessayer » reste possible) |

Sans caméra sous la main (émulateur), l'écran de scan se comporte comme un téléphone refusé : la recherche à la
main reste disponible. Sur l'émulateur, la caméra virtuelle peut afficher une image de carte; sinon, mesurer
sur le téléphone.

### Brancher la vraie API

1. Mettre `pokeledger.mock.auth=false` (ou `mock.catalog` / `mock.inventory`; l'écrire dans
   `local.properties` pour un essai local). Les requêtes Core portent déjà le jeton de la connexion
   (intercepteur `BearerInterceptor`, P2A26E1-68).
2. Une fois le service déployé et le contrat validé, supprimer le mock de la fonctionnalité :
   le package `data/auth/mock/` (ou `data/catalog/mock/` et `data/inventory/mock/`), ses tests et le
   paramètre `mock` du module Hilt (`AuthModule.authApi`, `CollectionModule.catalogApi` / `inventoryApi`).

Le mock implémente la même interface Retrofit (`AuthApi`) avec les DTO du contrat
[`docs/api/auth.md`](docs/api/auth.md). Le dépôt, le ViewModel et l'écran sont donc
identiques avec le mock et avec la vraie API.

## Ouvrir le projet

1. Cloner le dépôt et l'ouvrir dans Android Studio (*File > Open*, dossier racine).
2. Laisser Android Studio synchroniser Gradle; il crée `local.properties` avec le chemin du SDK.
3. Lancer la configuration `app` sur l'émulateur Pixel 10 ou sur le téléphone.

## Commandes

Toutes les commandes s'exécutent à la racine du dépôt; la CI utilise exactement les mêmes.

| Objectif | Commande |
| --- | --- |
| Compiler l'APK debug | `./gradlew assembleDebug` |
| Tests unitaires et Compose (JVM, Robolectric) | `./gradlew testDebugUnitTest` |
| Couverture (rapport HTML/XML) | `./gradlew koverHtmlReportDebug koverXmlReportDebug` |
| Vérifier le seuil de couverture (90 % des lignes) | `./gradlew koverVerifyDebug` |
| Android Lint | `./gradlew lintDebug` |
| Style Kotlin (ktlint) | `./gradlew ktlintCheck` |
| Corriger le style automatiquement | `./gradlew ktlintFormat` |
| Analyse statique (detekt) | `./gradlew detekt` |
| Tests instrumentés (émulateur ou téléphone branché) | `./gradlew connectedDebugAndroidTest` |

Les rapports sont produits dans `app/build/reports/` (`tests/`, `kover/`, `lint-results-debug.html`,
`ktlint/`, `detekt/`).

## Tests

- `app/src/test/` : tests JVM. Les tests d'interface Compose y tournent avec Robolectric, sans émulateur,
  ce qui permet de les exécuter dans la CI. Robolectric simule l'API 36
  (`app/src/test/resources/robolectric.properties`) parce qu'Espresso ne prend pas encore en charge
  l'API 37 sous Robolectric.
- `app/src/androidTest/` : tests instrumentés, exécutés sur un appareil réel ou un émulateur.

La couverture est mesurée avec [Kover](https://github.com/Kotlin/kotlinx-kover). Une couverture des lignes
inférieure à 90 % fait échouer `koverVerifyDebug` et bloque la pull request. Les classes générées
(`BuildConfig`, `ComposableSingletons`), les fonctions `@Preview` et le code qui exige une caméra ou ML Kit
(`CameraScanner`, `ScanRoute`, voir `docs/ocr-prototype.md`) sont exclus du calcul.

## Intégration continue

La CI est définie dans [`bitbucket-pipelines.yml`](bitbucket-pipelines.yml) (Bitbucket Pipelines, image
`eclipse-temurin:21-jdk`, SDK Android installé puis mis en cache).

| Étape | Commandes | Quand |
| --- | --- | --- |
| Build | `./gradlew assembleDebug` | Chaque PR, puis après fusion dans `develop` et `main` |
| Tests et couverture | `./gradlew testDebugUnitTest koverXmlReportDebug koverHtmlReportDebug` puis `./gradlew koverVerifyDebug` | Idem |
| Analyse statique | `./gradlew lintDebug ktlintCheck detekt --continue` | Idem |
| Claude review | Commentaire de revue automatique sur la PR | Chaque PR |

Les rapports (tests, couverture, lint, ktlint, detekt) sont disponibles dans l'onglet *Artifacts* de chaque
étape. Pour bloquer la fusion quand une étape échoue, activer dans Bitbucket *Repository settings > Branch
restrictions* l'option *Minimum number of successful builds* sur `develop` et `main`.

## Standards de code

- [Guide de style Kotlin pour Android (Google)](https://developer.android.com/kotlin/style-guide), vérifié par
  ktlint (`ktlint_code_style = android_studio` dans [`.editorconfig`](.editorconfig)).
- Analyse statique : Android Lint et [detekt](https://detekt.dev/) (configuration dans
  [`config/detekt/detekt.yml`](config/detekt/detekt.yml)).
- Code et identifiants en anglais. Tous les textes visibles vont dans les ressources :
  `res/values/strings.xml` (français) et `res/values-en/strings.xml` (anglais). Seul le français est livré
  pour l'instant (`localeFilters`); les traductions anglaises doivent quand même rester complètes.
- Aucun secret dans le code ni dans les commits.

## Structure

Organisation **par couche**, puis par fonctionnalité dans chaque couche :

```
app/
  src/main/java/ca/cstjean/pokeledger/
    PokeLedgerApplication.kt  Application Hilt
    MainActivity.kt           Point d'entrée : AppRoot (connexion, ou écrans privés selon la session)
    domain/auth/              Modèles, règles de validation, interface AuthRepository
    domain/catalog/           Carte, finitions, règles de la carte personnelle, interface CatalogRepository
    domain/scan/              Lecture du texte OCR d'une carte (CardTextParser), sans dépendance Android
    domain/inventory/         Possession, règle de quantité, interface InventoryRepository
    domain/common/            Échecs de requête et page de résultats
    data/auth/                AuthRepositoryImpl : contrat API -> résultats du domaine
      remote/                 AuthApi (Retrofit) et DTO du contrat
      mock/                   Service Auth simulé (à supprimer quand l'API réelle est prête)
    data/catalog/, data/inventory/   Dépôts, même découpage : remote/ (Retrofit + DTO) et mock/
    data/common/              ApiCaller : trie les réponses de Core (succès, refus, échec); mock/ pour les erreurs simulées
    di/                       Modules Hilt : réseau (Retrofit par service), interrupteur de mock par fonctionnalité
    ui/register/              Écran, ViewModel et état de l'inscription
    ui/inventory/             Inventaire, changement de finition
    ui/addcard/               Choix de la carte, finition et quantité, carte hors catalogue
    ui/scan/                  Scan d'une carte : permission, caméra (CameraX), OCR (ML Kit), candidats
    ui/common/                Composants partagés (carte, finitions, champ, messages)
    ui/PrivateNavigation.kt   Navigation minimale entre l'accueil, l'inventaire et l'ajout (écrans privés)
    ui/theme/                 Thèmes : palette par thème (Évoli par défaut), clair et sombre
  src/main/res/               Ressources (values = français, values-en = anglais, pas encore livré)
  src/debug/res/xml/          HTTP en clair vers les serveurs locaux, en debug seulement
  src/test/                   Tests JVM / Robolectric
  src/androidTest/            Tests instrumentés
config/detekt/                Configuration detekt
docs/api/                     Contrats API (exemples JSON repris par les mocks)
gradle/libs.versions.toml     Catalogue de versions
```
