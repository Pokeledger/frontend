# PokeLedger — Frontend Android

Application Android de PokeLedger (Kotlin, Jetpack Compose). Ce dépôt ne contient pour l'instant qu'un
projet de base sans fonctionnalité : un écran qui affiche le nom de l'application.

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
    MainActivity.kt        Point d'entrée, écran placeholder
    ui/theme/              Thème Material 3 (Évoli par défaut, à compléter avec RU23)
  src/main/res/            Ressources (values = anglais, values-fr = français)
  src/test/                Tests JVM / Robolectric
  src/androidTest/         Tests instrumentés
config/detekt/             Configuration detekt
gradle/libs.versions.toml  Catalogue de versions
```
