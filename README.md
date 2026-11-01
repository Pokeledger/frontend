# PokeLedger — Frontend Android

Application Android de PokeLedger (Kotlin, Jetpack Compose). L'application ouvre un **mock du catalogue**
basé uniquement sur `docs/Évoli.pdf` pour le visuel, en français et en anglais, en mode clair et sombre.

Le parcours du récit **P2A26E1-13** permet de parcourir les extensions, charger les cartes par pages,
filtrer par catégorie (Pokémon, Dresseur, Énergie, promos) et ouvrir une fiche. Le retour conserve les
pages chargées, la catégorie, les filtres et le défilement de la liste. Les six cartes de la maquette sont
complétées par trois exemples Dresseur/Énergie/promo. Les noms restent anglais; les autres données sont
illustratives et ne valident pas la couverture de Cardex.

La recherche par nom anglais et les filtres Rareté/Finition portent sur les **pages déjà chargées**;
l'écran le précise et permet de charger la suite. Le choix « Tous » retire un filtre; dans le filtre
Extension, il revient à la liste des extensions. Ces contrôles ne constituent pas la recherche serveur
du récit P2A26E1-16.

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
  `res/values/strings.xml` (anglais) et `res/values-fr/strings.xml` (français).
- Aucun secret dans le code ni dans les commits.

## Structure

```
app/
  src/main/java/ca/cstjean/pokeledger/
    MainActivity.kt        Point d'entrée du catalogue
    ui/catalogue/          Extensions, pagination, fiches, états et contrat mock injectable
    ui/theme/              Thème Material 3 (palette de la maquette Évoli)
  src/main/res/            Ressources (values = anglais, values-fr = français)
  src/test/                Tests JVM / Robolectric
  src/androidTest/         Tests instrumentés
config/detekt/             Configuration detekt
gradle/libs.versions.toml  Catalogue de versions
```
