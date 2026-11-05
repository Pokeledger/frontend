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
- Le dossier `docs/` est ignoré pour les nouveaux fichiers; ses fichiers déjà suivis (dont `docs/api/*.md`)
  restent versionnés et disponibles en CI. Le contrat frontend du catalogue est à la racine.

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
- Connexion par **courriel ou nom d'utilisateur** (contrat Auth). La collection est sur le compte et accessible depuis
  plusieurs téléphones; le rafraîchissement et la reconnexion récupèrent les données distantes, sans push temps
  réel. **Point ouvert** : la gestion des modifications simultanées (deux téléphones qui modifient la même
  donnée) n'est pas décidée avec le client; aucun comportement (par exemple « le dernier écrase ») ne doit être
  présenté comme une règle confirmée. Sans objet pour la connexion, à trancher avec les récits sur la collection.

## État actuel

**Mock du catalogue (P2A26E1-13)** : extensions paginées, cartes paginées, catégories, fiches et retour
conservant le contexte, états chargement/vide/erreur/sans connexion/refus, ressources EN/FR et palettes
de `docs/Évoli.pdf`. Recherche par nom et filtres rareté/finition limités aux pages chargées, explicitement
signalés dans l'écran. Les six cartes de la maquette sont complétées par trois exemples de catégories;
les données restent illustratives. Le contrat frontend injectable et les limites sont documentés dans
`catalogue-contract.md`; l'API backend réelle n'est pas encore disponible ni intégrée.
Les cartes affichent une miniature vectorielle générique locale dans la palette Évoli, également
visible dans la fiche; le scénario de données absentes conserve un remplacement textuel.
**Recherche du catalogue (P2A26E1-77)** : recherche serveur sur tout le catalogue par nom anglais, numéro
national du Pokédex ou numéro de collection, filtres Extension et Catégorie combinables, pagination remise
à la page 1 à chaque changement, anciennes réponses ignorées, états aucun résultat/erreur distincts. Mock
seulement; contrat et points à confirmer avec le backend (P2A26E1-17) dans `catalogue-contract.md`.
Le filtre Extension a une source complète dédiée (`extensionOptions`), indépendante des pages parcourues.
Les filtres locaux d'une extension restent disponibles avec leur portée affichée; changer d'extension
passe par Retour, sans sélecteur « Tous » dans cette vue. Les deux ViewModels ont une clé unique par
visite, conservée à la recréation de l'activité mais renouvelée depuis l'accueil et après une déconnexion.
Le sélecteur de scénarios est réservé au build debug. Les ressources françaises sont uniquement dans
`values/`, sans copie `values-fr/`.
Pas d'ajout à l'inventaire, de scan ni de vue des extensions de collection; les cercles du bas sont
décoratifs. Aucune dépendance réseau, caméra ou OCR. Les données locales servent uniquement au mock,
pas à un mode hors ligne.

- **Inscription** (P2A26E1-65) : écran, validation, états chargement/erreur/succès, en français (traductions
  anglaises prêtes dans `values-en/`, pas encore livrées). Le service
  Auth est simulé (`pokeledger.mock.auth=true`) tant que le backend n'est pas déployé.
- **Ajout de cartes** (P2A26E1-22) : choix d'une carte du catalogue (recherche par nom, pagination), ou
  carte hors catalogue (vérification `POST /catalog/verify`, puis création d'une carte personnelle), puis
  finition (normale, holo, reverse, selon la carte) et quantité (entier ≥ 1, sans plafond de 10 000). Un
  inventaire minimal affiche le résultat et permet de changer la finition. Thème Évoli seulement. Le
  catalogue et l'inventaire sont simulés (`pokeledger.mock.catalog`, `pokeledger.mock.inventory`) selon le
  contrat **proposé** `docs/api/inventory.md`, car Core n'a encore aucune route métier.
- **Objectifs et wishlist** (P2A26E1-37) : accueil → « Mes objectifs ». Liste (chargement, vide, erreur),
  création, modification et suppression avec confirmation, sans écriture locale : tout est relu depuis le
  serveur, et aucun succès n'est affiché avant la réponse `2xx` (une erreur garde la saisie). Wishlist et
  objectifs partagent une seule structure (`kind` : `wishlist`, `set` ou `custom`; RM-GOL-01). Chaque carte
  recherchée a une quantité cible entière ≥ 1 et une priorité Haute/Moyenne/Basse. Une carte non possédée est
  signalée « Non possédée » et ne crée aucune possession; la possession d'une carte qui vient d'être choisie
  est « vérifiée après l'enregistrement » (le serveur la lit). Un objectif d'extension se crée en choisissant
  l'extension, sans saisir les cartes une à une; les cartes secrètes y sont séparées, comptées à part et
  absentes de la progression du set de base (RM-GOL-09). Aucun pourcentage de complétion : RM-GOL-11 est
  ouverte et la progression est le récit P2A26E1-40. Le service est simulé (`pokeledger.mock.goals`) selon le
  contrat **proposé** [`goals-contract.md`](goals-contract.md), car Core n'a encore aucune route d'objectifs.
- **Connexion et session** (P2A26E1-68) : écran de connexion (courriel ou nom d'utilisateur), session conservée
  chiffrée et restaurée au lancement, renouvellement au plus une fois par jour, déconnexion, retour à la
  connexion quand le serveur refuse la session. Service Auth toujours simulé (`pokeledger.mock.auth=true`).
  Après « Compte créé », « Continuer » ouvre la connexion avec le courriel prérempli. L'accueil privé est
  un écran provisoire (salutation, déconnexion) d'où les boutons « Mon inventaire » et « Consulter le catalogue »
  ouvrent leurs écrans (`ui/PrivateNavigation.kt`, navigation minimale sans bibliothèque).
  Le retour système depuis la racine du catalogue ramène à l'accueil; depuis une fiche ou une extension,
  il conserve la navigation interne du catalogue.
- Le lien « Mot de passe oublié? » mène à un écran provisoire : la récupération est dans P2A26E1-130.
- Pas de caméra ni d'OCR pour l'instant. Les dépendances arrivent avec les récits qui en ont besoin.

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
| Langues | `values/` = français, seule langue livrée (`localeFilters` = fr). Les traductions anglaises sont tenues à jour dans `values-en/` mais exclues de l'APK. Pas de sélecteur de langue ni de `generateLocaleConfig` | L'app est en français quelle que soit la langue du téléphone. Les textes des bibliothèques (descriptions d'accessibilité de Compose et Material) restent en anglais sur un téléphone qui n'est pas en français, faute de locale d'application. La tâche de choix de la langue ajoutera `"en"` à `localeFilters` et le sélecteur |
| Backup | `allowBackup=false` et `data_extraction_rules.xml` excluant tout | Les données de session ne doivent pas quitter l'appareil (standards de sécurité) |
| Thème de fenêtre | `values/` clair et `values-night/` sombre | Pas de flash blanc au lancement en mode sombre |
| Architecture | Packages par couche (`domain/`, `data/`, `di/`, `ui/`), puis par fonctionnalité | Choix d'équipe (P2A26E1-65) |
| Services | Deux URL de base, `AUTH_BASE_URL` et `CORE_BASE_URL` (BuildConfig), un Retrofit par service. URL propres à chaque type de build, validées par le build (schéma, `/` final; `https://` en release). `checkReleaseUrls` bloque toute release vers les URL temporaires `.invalid` | Même découpage que le backend : Auth et Core sont deux déploiements |
| Injection / réseau | Hilt (KSP), Retrofit 3 + OkHttp 5 + kotlinx.serialization | Pile standard de Google; Hilt vérifie le graphe à la compilation |
| Mocks | Un interrupteur par fonctionnalité (`pokeledger.mock.<fonction>` → `BuildConfig.MOCK_<FONCTION>`), forcé à `false` en release. Le mock implémente l'interface Retrofit de la fonctionnalité, dans `data/<fonction>/mock/` | Le mock se retire fonction par fonction; il passe par le même dépôt et les mêmes DTO que l'API réelle, donc le contrat ne change pas |
| Carte hors catalogue | Le formulaire vérifie d'abord la carte auprès du catalogue (`found` : proposer la carte du catalogue; `absent` : créer la carte personnelle; `unavailable` : refuser, jamais « non répertoriée »). Aucun choix d'extension officielle, bandeau « non validée par Cardex » | RM-CAT-12 et RM-CAT-14. Aucune maquette ne dessine ce formulaire : il réutilise les composants d'Évoli (à valider avec l'UX) |
| Ajout cumulatif | `quantity` envoyée est un incrément; la réponse porte le total. L'écran garde la saisie en cas d'erreur et désactive le bouton pendant l'envoi. Pas de reprise automatique du client Core (`retryOnConnectionFailure(false)`) | RM-INV-06 : un POST rejoué après une réponse perdue ajouterait deux fois |
| Fusion de finitions | Changer la finition vers une finition déjà possédée additionne les quantités (proposition du mock) | RM-INV-08 est encore « à écrire » côté backend; à confirmer |
| Doublon dans un objectif | Une même carte n'apparaît qu'une fois dans un objectif : un doublon est **refusé** et nommé (`DUPLICATE_CARD`), jamais fusionné ni additionné; on augmente la quantité cible | RM-GOL-08 est « à écrire » côté backend : règle **proposée**, à confirmer. Aucun double comptage possible |
| Contrat des objectifs | `goals-contract.md` à la racine (le dossier `docs/` ignore les nouveaux fichiers), comme `catalogue-contract.md` | Le contrat reste versionné et disponible en CI |
| Contrats API | `docs/api/*.md`, proposés par le frontend tant que le backend ne les a pas publiés. Auth : `docs/api/auth.md`, publié par le backend (session opaque en base, pas de JWT) | Les DTO, les mocks et les tests en découlent |
| Mot de passe | L'application suit les règles du serveur : 8 à 128 points de code, aucune obligation de composition, émojis et caractères invisibles refusés. Émojis reconnus avec `android.icu` (`RegistrationRulesTest` tourne donc sous Robolectric) | NIST SP 800-63B-4; refuser plus que le serveur bloquerait des comptes valides, refuser moins enverrait des mots de passe rejetés |
| Session | Un seul token opaque (pas de JWT). Stocké dans `SharedPreferences` privées, en un enregistrement chiffré AES-256-GCM dont la clé est dans le Keystore Android (`EncryptedSessionStore`, `AesGcmSessionCipher`, `AndroidKeystoreKey`). Pas `androidx.security:security-crypto` : dépréciée. Un enregistrement illisible est effacé (nouvelle connexion). `SessionManager` (domain) est l'unique propriétaire de la session : restauration, renouvellement, déconnexion | Le Keystore ne permet pas d'exporter la clé; aucune dépendance de plus. Robolectric n'a pas de Keystore : `AesGcmSessionCipher` est testé avec une clé logicielle, `AndroidKeystoreKey` par `AndroidKeystoreKeyTest` (androidTest) et exclu de Kover |
| Expiration | Seul le serveur décide : un `401` avec token (renouvellement, ou plus tard Core) = session perdue, sans nouvel essai. Un `401` sur `/auth/login` = identifiants refusés. Réseau coupé = on garde le token. `expiresAt` et l'horloge du téléphone ne servent jamais à déconnecter (l'horloge espace seulement les renouvellements à 24 h). `refresh` et `logout` nomment leur session (`@Header`), pour qu'une réponse tardive ne touche pas une session plus récente | `docs/api/auth.md`, règles 2 à 7 |
| Navigation | Pas de bibliothèque de navigation : `AppRoot` choisit l'écran d'après `SessionState` (restauration, déconnecté, connecté). Les écrans privés ne sont dans aucune pile de retour : après la déconnexion, « retour » quitte l'application. Les formulaires publics ont un ViewModel par visite (clé), donc vides après une déconnexion | Aucun écran n'existe encore à part l'accueil; à remplacer par une navigation quand les écrans de la collection arriveront |
| Thèmes | `AppTheme` (enum) → `ThemePalette` clair/sombre → `ColorScheme`. Évoli seulement, couleurs des maquettes. `accent` remplit les boutons (`primary`); `accentText` (`secondary`) sert aux textes et marques de focus sur les fonds | Ajouter un thème Eeveelution = une entrée et deux palettes (P2A26E1-133). `ThemeTest` impose un contraste WCAG AA (4,5:1) à chaque couleur de texte sur chaque fond, pour tous les thèmes |
| Journalisation réseau | Aucun intercepteur de log | Les corps de requête contiennent des mots de passe |
| HTTP en clair | Interdit, sauf en debug vers `10.0.2.2`/`localhost`/`127.0.0.1` (`src/debug/res/xml`) | Le backend local tourne en HTTP |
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
- Couverture **Kover** : 90 % des lignes au minimum, bloquant (`koverVerifyDebug`); l'équipe vise le plus près
  possible de 100 % (100 % des lignes à P2A26E1-65). Les branches restantes sont celles que le compilateur
  Compose ajoute aux `@Composable` (masques `$changed`). Exclusions :
  `BuildConfig`, `ComposableSingletons*` et les fonctions `@Preview`.
- **Android Lint** (`abortOnError`, `checkDependencies`), **ktlint** 1.8 (`ktlint_code_style = android_studio`,
  soit le guide de style Kotlin de Google) et **detekt** 1.23.8 (`config/detekt/detekt.yml`, construit sur la
  configuration par défaut).
- detekt 1.23.8 est la dernière version stable (la 2.0 est en alpha). Il fonctionne avec Kotlin 2.4 et
  AGP 9.5 : vérifié en local, dans le conteneur CI et sur Bitbucket.
- Les fonctions `@Composable` en PascalCase sont autorisées dans ktlint et detekt.
- Les constantes Kotlin suivent `SCREAMING_SNAKE_CASE`. La cible JVM de detekt est explicitement 21,
  comme celle de l'application; son moteur 1.23.8 doit aussi s'exécuter sous le JDK 21.
- Kover exclut aussi le code généré par Hilt/Dagger (`*_Factory`, `Hilt_*`, `hilt_aggregated_deps`, etc.).
- Tests réseau avec **MockWebServer** (vraies requêtes HTTP vers un serveur local). Le mock Auth est testé
  à travers `AuthRepositoryImpl`, comme l'API réelle.
- Robolectric télécharge `android-all-instrumented` depuis Maven Central à la première exécution. Si Maven
  Central répond 429, le jar peut être placé dans `~/.m2/repository`, que Robolectric consulte d'abord.
- detekt 1.23.8 refuse `--jvm-target 25`. Si Android Studio génère `gradle/gradle-daemon-jvm.properties`
  avec `toolchainVersion=25`, `./gradlew detekt` échoue. Ne pas versionner ce fichier : le démon doit
  rester sur le JDK 21 du projet.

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
| #4 | `MockAuthApi` et les courriels de scénario sont compilés dans l'APK release | Risque accepté : le code est inerte, puisque `MOCK_AUTH` vaut `false` en release (constante, la branche du mock n'est jamais prise). Le déplacer dans `src/debug` obligerait à dupliquer le module Hilt d'Auth par type de build, ce qui va à l'encontre d'un mock qu'on retire en supprimant un seul package. R8, à activer avant la première release distribuée (voir #2), retirera ce code mort. À réévaluer si un mock contient un jour des données sensibles |
| #4 | `UProperty.EXTENDED_PICTOGRAPHIC` (`android.icu`) n'existe qu'à partir de l'API 29 : `hasBinaryProperty` planterait sur un appareil plus ancien | Sans objet : `minSdk` vaut 31, et Android Lint (`NewApi`, `abortOnError`) bloquerait le build sinon. Un émoji plus récent que l'ICU du téléphone passe la validation locale, mais le serveur le refuse (`INVALID_CHARACTERS`) et l'écran l'affiche sous le champ |
| #4 | Les marques combinantes (`Mn`, `Mc`, `Me`) et les caractères de format (`Cf`) refusés bloquent des mots de passe légitimes (voyelles arabes, ZWNJ persan, devanagari, thaï, accents en NFD), alors que le contrat accepte « les lettres de toutes écritures » | Non corrigé côté application : c'est la règle du serveur (`docs/api/auth.md`), et une application plus permissive enverrait des mots de passe que le serveur refuse. La contradiction du contrat est signalée au backend : soit il corrige la doc, soit il normalise en NFC et accepte ces marques, et l'application suivra |
| #4 | Une réponse `201` illisible (`SerializationException`) devient « erreur serveur, réessayez », alors que le compte existe : le nouvel essai donne « courriel déjà utilisé » | Risque accepté, comme la mort du processus pendant la requête : cas rare (serveur qui viole son propre contrat), et il n'y a pas encore d'écran de connexion vers lequel orienter. L'erreur reste compréhensible et le compte est bien créé. Depuis P2A26E1-68, « Continuer » mène à la connexion : l'utilisateur peut se connecter avec le compte créé |
| #4 | `retryOnConnectionFailure(false)` sur le client Auth désactive aussi la reprise d'OkHttp quand une connexion du pool a été fermée par le serveur : l'utilisateur verrait « Impossible de joindre le serveur » sans que rien ait été envoyé | Risque accepté : OkHttp vérifie la connexion avant un POST, la fenêtre est étroite, et l'utilisateur n'a qu'à réessayer. Le risque inverse (une inscription rejouée qui répond « courriel déjà utilisé » à son propre auteur) est pire. Régler `connectionPool` sous le keep-alive du serveur nous lierait à un réglage du backend inconnu. À revoir si le cas se produit en pratique |
| #4 | Si le processus meurt pendant la requête d'inscription, le serveur peut avoir créé le compte sans que l'app l'ait enregistré; un nouvel essai donne « courriel déjà utilisé » | Risque accepté : cas rare (mort du processus pendant la requête), et aucun correctif simple sans session. L'erreur reste compréhensible et le compte est bien créé : avec la connexion (P2A26E1-7), l'utilisateur pourra simplement se connecter |
