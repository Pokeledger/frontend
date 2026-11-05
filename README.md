# PokeLedger — Frontend Android

Application Android de PokeLedger (Kotlin, Jetpack Compose). Fonctionnalités en place : inscription
(P2A26E1-65), connexion sécurisée avec session conservée (P2A26E1-68) et ajout de cartes du catalogue ou
saisies à la main (P2A26E1-22), gestion des objectifs et de la wishlist (P2A26E1-37), avec réponses
simulées pour les services Auth et Core.
Le **mock du catalogue** (P2A26E1-13), basé sur `docs/Évoli.pdf` pour le visuel, est accessible après
connexion depuis « Consulter le catalogue » sur l'accueil. Le retour système depuis la liste des
extensions ramène à l'accueil; dans le catalogue, il revient d'abord à l'écran précédent.

Le parcours du récit **P2A26E1-13** permet de parcourir les extensions, charger les cartes par pages,
filtrer par catégorie (Pokémon, Dresseur, Énergie, promos) et ouvrir une fiche. Le retour conserve les
pages chargées, la catégorie, les filtres et le défilement de la liste. Les six cartes de la maquette sont
complétées par trois exemples Dresseur/Énergie/promo. Les noms restent anglais; les autres données sont
illustratives et ne valident pas la couverture de Cardex.

La recherche par nom anglais et les filtres Rareté/Finition portent sur les **pages déjà chargées**;
l'écran le précise et permet de charger la suite. Le choix « Tous » retire un filtre; dans le filtre
Extension, il revient à la liste des extensions. Ces contrôles ne constituent pas la recherche serveur
du récit P2A26E1-16.

La **recherche du catalogue** (P2A26E1-77), au-dessus des extensions, porte sur tout le catalogue : par nom
anglais, numéro national du Pokédex ou numéro de collection, combinée aux filtres Extension et Catégorie.
Chaque changement de critère repart de la première page; « Réinitialiser la recherche » revient aux
extensions. Elle utilise le même mock et les mêmes scénarios; voir
[`catalogue-contract.md`](catalogue-contract.md).

Le sélecteur **Scénario mock** permet de vérifier succès, vide, erreur, absence de connexion, accès
refusé et données absentes. Les erreurs simulées échouent une fois par requête puis permettent de
réessayer; une erreur de pagination conserve les pages précédentes. Une extension non prise en charge
est signalée et désactivée. Les cartes affichent une miniature vectorielle illustrative locale dans la
liste et la fiche, sans téléchargement ni reproduction des vraies cartes. Le scénario « Données absentes »
affiche le remplacement textuel.

**L'API réelle n'est pas intégrée** : son contrat backend n'est pas encore fourni.
[`catalogue-contract.md`](catalogue-contract.md) décrit le contrat frontend injectable, les
données de test et les preuves à joindre au récit. Aucun code backend n'est modifié.
Ce mock ne contacte aucun serveur et ne constitue pas un mode hors ligne de l'application finale.
Il n'inclut ni ajout à l'inventaire, ni scan, ni vue des extensions de collection. Les cercles de la barre
inférieure sont décoratifs et ne naviguent vers aucune autre fonctionnalité.
## Prérequis

| Outil | Version |
| --- | --- |
| Android Studio | Version stable récente (prise en charge d'AGP 9.5) |
| JDK | 21 (le JBR fourni avec Android Studio convient) |
| Android SDK | Platform `android-37.0`, Build-Tools `37.0.0` |
| Gradle | 9.8.2, via le wrapper (`./gradlew`) — ne pas installer Gradle séparément |

Utiliser un **JDK 21 complet** contenant `bin/jlink`, et non un JRE (notamment celui de l'extension Java
de VS Code). Dans les réglages de l'IDE, sélectionner ce JDK pour Gradle; les critères du daemon
doivent également cibler Java 21.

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
| `pokeledger.mock.goals` | `true` | `true` : les objectifs et la wishlist (Core) sont simulés, en mémoire, perdus à la fermeture de l'application; la quantité possédée est lue dans l'inventaire. Même règle que `mock.auth` |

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

### Scénarios du mock Objectifs

Avec `pokeledger.mock.goals=true`, les réponses suivent [`goals-contract.md`](goals-contract.md) (proposé par
le frontend : Core n'a pas encore ces routes). Les objectifs commencent vides; la quantité possédée suit
l'inventaire (mock ou réel), toutes finitions confondues. Les règles décidées (RM-GOL-01 à 06, 09, 12) sont
appliquées; les règles « à écrire » (RM-GOL-07, 08) sont des propositions, RM-GOL-11 est ouverte et RM-GOL-10
(cartes locales) n'est pas mise en œuvre : voir « Couverture des règles RM-GOL » dans `goals-contract.md`.

| Saisie | Réponse simulée |
| --- | --- |
| Nom d'objectif `offline` (création ou modification) | Erreur réseau |
| Nom d'objectif `servererror` | 500, erreur serveur |
| Nom d'objectif `toomany` | 429, trop de requêtes |
| Nom d'objectif `unauthorized` | 401, session perdue |
| Nom vide ou de plus de 100 caractères, extension absente ou inconnue | 400, `name` / `setId` en erreur |
| Quantité cible 0, négative ou non entière, priorité inconnue, carte inconnue | 400, une erreur par carte (`targets[i].…`) |
| Même carte deux fois dans un objectif | 400, `DUPLICATE_CARD` : refusé, jamais fusionné |
| Objectif d'extension `151` (ou `Prismatic Evolutions`) | Les cartes du set de base sont ajoutées (une de chaque); les secrètes (par exemple `Charizard ex`, Special Illustration Rare) n'y sont pas, mais peuvent être ajoutées à la main |
| Objectif sans carte | Valide (objectif vide) |
| Modifier ou supprimer un objectif inconnu | 404, `GOAL_NOT_FOUND` |

Les états de **chargement**, **vide** et **erreur** de la liste sont couverts par les tests du ViewModel, de
l'écran et du dépôt (MockWebServer) : le mock ne peut pas échouer à la lecture, faute d'objectif nommé.

### Brancher la vraie API

1. Mettre `pokeledger.mock.auth=false` (ou `mock.catalog` / `mock.inventory` / `mock.goals`; l'écrire dans
   `local.properties` pour un essai local). Les requêtes Core portent déjà le jeton de la connexion
   (intercepteur `BearerInterceptor`, P2A26E1-68).
2. Une fois le service déployé et le contrat validé, supprimer le mock de la fonctionnalité :
   le package `data/auth/mock/` (ou `data/catalog/mock/`, `data/inventory/mock/` et `data/goals/mock/`), ses tests et le
   paramètre `mock` du module Hilt (`AuthModule.authApi`, `CollectionModule.catalogApi` / `inventoryApi`, `GoalsModule.goalsApi`).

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
(`BuildConfig`, `ComposableSingletons`) et les fonctions `@Preview` sont exclues du calcul.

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
    domain/inventory/         Possession, règle de quantité, interface InventoryRepository
    domain/common/            Échecs de requête et page de résultats
    data/auth/                AuthRepositoryImpl : contrat API -> résultats du domaine
      remote/                 AuthApi (Retrofit) et DTO du contrat
      mock/                   Service Auth simulé (à supprimer quand l'API réelle est prête)
    data/catalog/, data/inventory/   Dépôts, même découpage : remote/ (Retrofit + DTO) et mock/
    data/common/              ApiCaller : trie les réponses de Core (succès, refus, échec); mock/ pour les erreurs simulées
    di/                       Modules Hilt : réseau (Retrofit par service), interrupteur de mock par fonctionnalité
    ui/register/              Écran, ViewModel et état de l'inscription
    ui/catalogue/             Extensions, pagination, fiches, états et contrat mock injectable
    ui/inventory/             Inventaire, changement de finition
    ui/addcard/               Choix de la carte, finition et quantité, carte hors catalogue
    ui/common/                Composants partagés (carte, finitions, champ, messages)
    ui/PrivateNavigation.kt   Navigation minimale entre l'accueil, le catalogue, l'inventaire et l'ajout
    ui/theme/                 Thèmes : palette par thème (Évoli par défaut), clair et sombre
  src/main/res/               Ressources (values = français, values-en = anglais, pas encore livré)
  src/debug/res/xml/          HTTP en clair vers les serveurs locaux, en debug seulement
  src/test/                   Tests JVM / Robolectric
  src/androidTest/            Tests instrumentés
config/detekt/                Configuration detekt
docs/api/                     Contrats API (exemples JSON repris par les mocks)
gradle/libs.versions.toml     Catalogue de versions
```
