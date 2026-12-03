# PokeLedger — Frontend Android

Le branchement aux **releases main v0.1.0** et les fonctionnalités encore simulées sont détaillés dans [backend-integration.md](docs/integration/backend-integration.md). Le build debug normal utilise Auth, le catalogue, l’inventaire et les classeurs réels. Les parcours de démonstration et la couverture demandent `-Ppokeledger.testMocks=true` (APK debug de test seulement).

Application Android de PokeLedger (Kotlin, Jetpack Compose). Fonctionnalités en place : inscription
(P2A26E1-65), connexion sécurisée avec session conservée (P2A26E1-68) et ajout de cartes du catalogue ou
saisies à la main (P2A26E1-22), gestion des objectifs et de la wishlist (P2A26E1-37), gestion des classeurs virtuels et association d'une
carte à plusieurs classeurs (P2A26E1-31 et P2A26E1-34), consultation de l'inventaire et des doubles (P2A26E1-28). Le partage réel/simulé actuel est indiqué en tête de ce document et dans le bilan d’intégration.
Depuis P2A26E1-143, les écrans suivent la maquette Évoli (`docs/maquettes/`) : après la connexion (ou
l'inscription, qui connecte aussitôt), une barre du bas mène à **Collection** (onglets Inventaire, Doubles et
Classeur : liste des classeurs, puis cartes d'un classeur triées ou placées à la main; grille d'une vignette par
carte : une ligne par extension, trois cartes en vue et les autres à faire glisser, le nom de l'extension ouvrant
toutes ses cartes; ou « Par carte » avec un tri (nom, rareté, quantité); recherche par nom ou n° Pokédex et filtres
Rareté, Finition, Quantité; l'onglet Doubles liste les possessions en double avec son résumé, « tirer pour
rafraîchir »),
**Catalogue** (toutes les cartes, recherche par nom, n° Pokédex ou n° de collection, filtres), **Scan**
(caméra et lecture du texte, voir « Scénarios du scan »), **Objectifs** (pourcentage, exemplaires acquis, cibles et manquants par objectif, cartes secrètes à part et cartes manquantes) et **Plus**
(profil consultable et modifiable, **Historique** de la collection, déconnexion). Toucher une carte ouvre la « Fiche de la carte » (possédées par finition,
édition de quantité et de finition, retrait confirmé, ajout à la collection). La session est gardée chiffrée sur l'appareil : rouvrir
l'application ne redemande pas la connexion.

Les mocks forment un seul serveur simulé, gardé sur l'appareil (voir « Serveur simulé commun » plus bas) :
le catalogue, l'inventaire et les objectifs partagent les mêmes cartes, et ajouter une carte recherchée fait
monter la progression de l'objectif.

Le détail du catalogue (ce qui reste des récits P2A26E1-13 et P2A26E1-77) est dans
[`docs/api/catalogue-contract.md`](docs/api/catalogue-contract.md); les routes et leurs écarts avec Core dans
[`docs/api/inventory.md`](docs/api/inventory.md), [`docs/api/history.md`](docs/api/history.md),
[`docs/api/goals-contract.md`](docs/api/goals-contract.md) et [`docs/api/binders-contract.md`](docs/api/binders-contract.md). Les routes proposées ne prouvent pas leur livraison : [backend-integration.md](docs/integration/backend-integration.md) précise les routes de main/v0.1.0 réellement branchées et les adaptations. Les mocks ne constituent pas un mode hors ligne de l'application finale.
Le profil (visibilité, message de contact), les amis et les échanges suivent [`docs/api/profile-contract.md`](docs/api/profile-contract.md) et [`docs/api/trades-contract.md`](docs/api/trades-contract.md); l'import CSV et les statistiques, [`docs/api/collection-tools-contract.md`](docs/api/collection-tools-contract.md). Les changements du plan du 13 novembre sont résumés à la fin de [backend-integration.md](docs/integration/backend-integration.md).
Le scan par caméra est réalisé (P2A26E1-19); la recherche de candidats est mesurée sur Galaxy, mais la durée complète photo/OCR/recherche reste à mesurer.

**Plus › Valeur de la collection** (P2A26E1-113) affiche les prix unitaires, leur source/date,
le total des prix connus et les exemplaires sans prix. Les montants sont **fictifs** tant que le
service de prix n'est pas livré; aucune source commerciale n'est confirmée.
`pokeledger.mock.valuation=true` garde cette simulation indépendante de l'inventaire réel.
Le [contrat d'estimation](docs/api/valuation-contract.md) décrit les données, les scénarios de panne
(`pokeledger.mock.valuationScenario`), les tests et la bascule vers la route Core proposée.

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
| `pokeledger.release.authBaseUrl` | `https://auth.pokeledger.trade/` | URL du service Auth en release, `https://` obligatoire (le build échoue sinon) |
| `pokeledger.release.coreBaseUrl` | `https://api.pokeledger.trade/` | URL du Core API en release, `https://` obligatoire |
| `pokeledger.mock.auth` | `false` | `true` : le service Auth est simulé. Pris en compte en debug seulement; le code du mock est compilé en release mais jamais utilisé |
| `pokeledger.mock.recovery` | `false` | `true` : le mot de passe oublié est simulé (code `123456`), indépendamment d'Auth. Réel : `POST /auth/forgot-password` et `/auth/reset-password` d'Auth v0.2.0 (envoi du courriel par SMTP) |
| `pokeledger.mock.catalog` | `false` | `true` : le catalogue (Core : cartes, fiche, extensions, Pokémon) est simulé. Même règle que `mock.auth` |
| `pokeledger.mock.scan` | `false` | `true` : les correspondances du scan sont classées sur le téléphone à partir du catalogue réel, au lieu de `GET /catalog/cards/match` |
| `pokeledger.mock.inventory` | `false` | `true` : l'inventaire (Core) est simulé, par compte, gardé sur l'appareil. Même règle que `mock.auth` |
| `pokeledger.mock.photos` | `false` | `true` : photos d'exemplaires et couverture gardées sur le téléphone, même avec l'inventaire réel |
| `pokeledger.mock.export` | `false` | `true` : l'export CSV est généré sur le téléphone après relecture de l'inventaire, au lieu de `GET /collection/export` |
| `pokeledger.mock.goals` | `false` | `true` : les objectifs et la wishlist (Core) sont simulés, par compte, gardés sur l'appareil; la quantité possédée et la progression sont lues dans l'inventaire. Même règle que `mock.auth` |
| `pokeledger.mock.history` | `false` | `true` : l'historique de collection (Core) est simulé, par compte, gardé sur l'appareil; l'inventaire simulé y écrit un événement à chaque ajout, retrait ou correction validé. Même règle que `mock.auth` |
| `pokeledger.mock.profile` | `false` | `true` : le profil, la recherche par pseudo, l'avatar et les classeurs d'amis sont simulés, avec Auth simulé ou réel. Voir [`docs/api/profile-contract.md`](docs/api/profile-contract.md) |
| `pokeledger.mock.trades` | `false` | `true` : amis, offres, propositions et contact (N3) sont simulés; avec l'inventaire réel, le stock réel est relu. Voir [`docs/api/trades-contract.md`](docs/api/trades-contract.md) |
| `pokeledger.mock.import` | `false` | `true` : import CSV et statistiques (N2) sont simulés; avec l'inventaire réel, l'import écrit par `POST /collection/items`. Voir [`docs/api/collection-tools-contract.md`](docs/api/collection-tools-contract.md) |
| `pokeledger.mock.valuation` | `false` | `true` : prix fictifs de la collection, avec inventaire réel ou simulé. Scénarios par `pokeledger.mock.valuationScenario`, voir le [contrat](docs/api/valuation-contract.md). Forcé à `false` en release |
| `pokeledger.mock.binders` | `false` | `true` : les classeurs virtuels (Core) sont simulés, par compte, gardés sur l'appareil; ils placent les possessions de l'inventaire simulé, dont ils suivent les retraits. Même règle que `mock.auth` |

Depuis l'intégration de Core et Auth **v0.2.0-preview** (19 novembre 2026), toutes les fonctionnalités sont branchées sur les vrais services en debug; chaque interrupteur peut encore être remis à `true` seul. Écarts restants : [`docs/integration/backend-integration.md`](docs/integration/backend-integration.md).

Le build vérifie toutes ces URL : elles doivent commencer par `http://` ou `https://` (`https://`
seulement en release) et finir par `/`, sinon Retrofit les refuserait au lancement de l'app. En debug,
une URL `http://` doit viser `10.0.2.2`, `localhost` ou `127.0.0.1`, les seuls hôtes vers lesquels Android
autorise le HTTP en clair : une IP du réseau local (`http://192.168.x.x`) fait échouer le build. Sur un
téléphone, utilisez `adb reverse` et `localhost`.

Les URL de release visent le serveur de production (OVH, infra v0.4.0, P2A26E1-219) :
`https://auth.pokeledger.trade/` et `https://api.pokeledger.trade/`. La tâche `checkReleaseUrls`
s'exécute avant l'empaquetage d'un APK ou d'un bundle release (`assembleRelease`, `bundleRelease`, et
donc aussi `build`) et refuse une URL sans `https://` ou restée sur le domaine réservé `.invalid`.
`check`, `lint`, les tests, la compilation release et toutes les tâches debug ne sont pas concernés.

Un build **debug** peut aussi parler au serveur de production : mettre ces deux URL dans
`local.properties` (`pokeledger.authBaseUrl=https://auth.pokeledger.trade/` et
`pokeledger.coreBaseUrl=https://api.pokeledger.trade/`). Ce sont des données réelles : utiliser un compte
de test.

### APK release signé (P2A26E1-221)

Un APK ou un bundle release est toujours signé : la tâche `checkReleaseSigning` arrête l'empaquetage s'il
manque un réglage. La clé et ses mots de passe ne sont **jamais** dans le dépôt (`*.jks` et
`local.properties` sont ignorés par Git). Chaque valeur vient de `local.properties` ou d'une variable
d'environnement :

| Propriété (`local.properties`) | Variable d'environnement | Rôle |
| --- | --- | --- |
| `pokeledger.release.storeFile` | `POKELEDGER_RELEASE_STORE_FILE` | Chemin du keystore (relatif à la racine du dépôt ou absolu) |
| `pokeledger.release.storePassword` | `POKELEDGER_RELEASE_STORE_PASSWORD` | Mot de passe du keystore |
| `pokeledger.release.keyAlias` | `POKELEDGER_RELEASE_KEY_ALIAS` | Alias de la clé |
| `pokeledger.release.keyPassword` | `POKELEDGER_RELEASE_KEY_PASSWORD` | Mot de passe de la clé |

Puis `./gradlew assembleRelease` produit `app/build/outputs/apk/release/app-release.apk`, signé, sans
aucun mock (tous les interrupteurs sont forcés à `false` en release). La même clé doit servir à toutes les
versions : un APK signé par une autre clé ne s'installe pas par-dessus.

- Le HTTP en clair n'est autorisé qu'en debug et seulement vers `10.0.2.2`, `localhost` et `127.0.0.1`.
  La release exige HTTPS et utilise toujours les vrais services, quels que soient les interrupteurs.
- Sur le téléphone réel, avec le backend sur le poste : `adb reverse tcp:3001 tcp:3001`, puis
  `pokeledger.authBaseUrl=http://localhost:3001/` dans `local.properties`.

### Serveur simulé commun

Les quatre mocks forment un seul serveur simulé (`data/common/mock/MockServer`), comme un vrai backend :
les comptes, les sessions, les possessions, les cartes personnelles et les objectifs sont gardés dans les
préférences privées de l'application debug (sauvegarde Android désactivée). Un compte créé reste
utilisable après un redémarrage, et la session sauvegardée y est toujours acceptée au renouvellement. Les
mocks Core répondent `401` sans session. Avec Auth simulé, ils vérifient le jeton dans le serveur simulé.
Avec `pokeledger.mock.auth=false`, ils utilisent l'identifiant du compte connecté par Auth réel : aucune
session simulée n'est nécessaire, aucun jeton réel n'est copié dans leur stockage. Les données simulées
restent séparées par compte et de celles des comptes Auth simulés. Au premier lancement,
`MockSeed` crée les comptes ci-dessous, et Ash démarre avec un inventaire et deux objectifs proches de la
maquette (« Famille Évoli » à 6 cartes sur 9, « Extension 151 »). Pour repartir de zéro : effacer les
données de l'application (Paramètres > Applications > PokeLedger > Stockage).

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
| Courriel ou username d'un compte existant | 409, déjà utilisé |
| Toute autre saisie valide | 201, compte créé, puis connexion automatique : l'application ouvre la Collection |

Connexion (identifiant = courriel ou nom d'utilisateur, sans tenir compte de la casse; mot de passe exact) :

| Saisie | Réponse simulée |
| --- | --- |
| `ash@pokeledger.test` ou `Ash_Ketchum`, mot de passe `Pikachu25` | 200, rôle `user` |
| `admin@pokeledger.test` ou `Professeur_Chen`, mot de passe `Bulbizarre1` | 200, rôle `admin` (l'onglet Plus affiche « Compte administrateur »); aucune donnée au départ |
| `expired@pokeledger.test`, mot de passe `Pikachu25` | 200, puis 401 au premier renouvellement : retour à la connexion avec le message de session expirée. Le renouvellement n'a lieu qu'à l'ouverture suivante de l'application, plus d'un jour après la connexion : pour le voir, mettre l'horloge du téléphone à J+1 et relancer |
| Courriels `offline@`, `servererror@`, `toomany@`, `empty@` `pokeledger.test` | Erreur réseau, 500, 429, 200 sans corps (erreur serveur) |
| Tout autre identifiant ou mot de passe | 401, identifiants refusés |

La déconnexion retire le token du mock : un renouvellement avec ce token répond ensuite 401.

### Mot de passe oublié (P2A26E1-132)

Depuis la connexion, demander un code avec le courriel du compte. Avec `pokeledger.mock.auth=true`,
aucun courriel ne part : entrer **`123456`**, puis le nouveau mot de passe et sa confirmation.
Le changement est gardé par le serveur simulé : se connecter ensuite avec le nouveau mot de passe,
même après redémarrage. Les données de collection ne changent pas; les anciennes sessions du compte
sont révoquées. La confirmation de demande reste neutre pour un courriel inconnu.

Code `000000` : expiration simulée; autre code : refus. Demandes espacées de 60 secondes,
expiration après 15 minutes, cinq essais au plus. Les courriels `offline@`, `servererror@`
et `toomany@` du domaine `pokeledger.test` simulent réseau, serveur et limitation; un courriel vide
ou un code mal formé reçoit `400 VALIDATION_FAILED`, comme avec Auth.
Le contrat et ses choix **proposés** au backend sont dans
[`docs/api/password-recovery-contract.md`](docs/api/password-recovery-contract.md).

### Profil, amis, échanges et Social (P2A26E1-71, N3)

L'onglet **Social** de la barre du bas regroupe :

- **Échanges** : offres visibles (recherche, « Ma wishlist »), « Mes offres » (« + Nouvelle offre » depuis une
  possession) et propositions reçues/envoyées. Aucun échange ne modifie l'inventaire.
- **Amis** : demandes reçues et envoyées, amis, retrait; le profil d'un ami montre ses classeurs en lecture seule
  (jamais son inventaire).
- **Rechercher** : recherche par **pseudo** (en entier ou en partie, jamais par nom affiché), avec photo, nom affiché
  et « Ajouter en ami ». Un profil privé apparaît, mais ne s'ouvre que pour ses amis.

**Mon profil** (depuis Social ou Plus) : photo de profil (galerie ou caméra, recadrage rond par gestes), pseudo unique
choisi à l'inscription (« Copier mon pseudo »), **nom affiché** modifiable (1 à 20 caractères), **visibilité** (privé
par défaut : amis seulement; ou public) et **message de contact** facultatif (500 caractères au plus), montré seulement
aux participants d'une proposition acceptée. La carte de compte de **Plus** affiche la photo. **Plus › Amis** ajoute
aussi un ami par pseudo exact.

Comptes de démonstration (`Pikachu25`) : `ondine@pokeledger.test` (public), `pierre@pokeledger.test` (privé, ami
d'Ash), `regis@pokeledger.test` (public, demande envoyée à Ash). Scénarios de panne du profil et règles détaillées :
[`docs/api/profile-contract.md`](docs/api/profile-contract.md), [`docs/api/trades-contract.md`](docs/api/trades-contract.md),
[`docs/api/social-contract.md`](docs/api/social-contract.md).

### Import, statistiques et langue (N2, A4)

Collection › Inventaire › « Importer » : aperçu du CSV (lignes reconnues, refusées et motifs, quantités avant/après)
puis confirmation; l'import ajoute des exemplaires, n'en retire jamais, et compte pour un seul événement d'historique.
**Plus › Statistiques** : exemplaires, cartes, cartes/finitions, doubles, par rareté et complétion par extension.
**Plus › Langue** : Système, Français ou English (sur le téléphone seulement). Contrat :
[`docs/api/collection-tools-contract.md`](docs/api/collection-tools-contract.md).

### Scénarios des mocks Catalogue et Inventaire

Avec `pokeledger.mock.catalog=true` et `pokeledger.mock.inventory=true`, les réponses suivent
[`docs/api/inventory.md`](docs/api/inventory.md) : chemins et filtres de `GET /cards` de Core, le reste proposé
par le frontend. L'inventaire d'un nouveau compte commence vide; ajouter deux fois la même carte dans la même
finition cumule les quantités.

L’export est accessible depuis **Collection › Inventaire**. Le [contrat d’export](docs/api/inventory-export-contract.md)
décrit le CSV, ses limites et les fichiers d’exemple.

| Saisie | Réponse simulée |
| --- | --- |
| Recherche (catalogue, ajout, objectifs) `offline` | Erreur réseau |
| Recherche `servererror` | 500, erreur serveur |
| Recherche `toomany` | 429, trop de tentatives |
| Recherche `unauthorized` | 401, session perdue |
| Ajout des cartes `Offline Test Card`, `ServerError Test Card`, `TooMany Test Card`, `Unauthorized Test Card` | Mêmes échecs que ci-dessus |
| Ajout de `Charizard ex` en `normal` | 400, finition non offerte (cette carte n'existe qu'en holo) |
| Filtre sur l'extension `Unsupported Set` | Proposée « (non prise en charge) », impossible à choisir; le serveur répond 403 |
| Recherche dans la Collection (Inventaire ou Doubles) `offline`, `servererror`, `toomany`, `unauthorized` | Mêmes échecs pour la liste et le résumé des doubles : état d'erreur avec « Réessayer » |
| Compte `admin@pokeledger.test` | Collection vide (Inventaire et Doubles) |
| Compte `ash@pokeledger.test`, onglet Doubles | 7 doubles sur 4 cartes; Eevee (1 normale + 1 holo) n'y est pas |
| Toute autre saisie valide | Succès, avec le total cumulé |

### Scénarios du scan (P2A26E1-19)

Avec `pokeledger.mock.catalog=true` ou `pokeledger.mock.scan=true`, `GET /catalog/cards/match` (voir [`docs/api/inventory.md`](docs/api/inventory.md))
répond sans réseau, d'après ce que l'OCR a lu. La **caméra et l'OCR sont toujours réels** : le mock ne remplace
que le serveur. Détail de la lecture et protocole de mesure : [`docs/prototypes/ocr-prototype.md`](docs/prototypes/ocr-prototype.md).
L'inventaire est celui du mock (`pokeledger.mock.inventory`); un scan n'y ajoute rien tant que la confirmation
n'a pas réussi.

| Ce que le scan lit (nom) | Réponse simulée |
| --- | --- |
| `Vaporeon`, `Jolteon`, `Flareon`, `Leafeon`, `Sylveon`, `Charizard ex`… | La carte de ce nom (le nom lu peut avoir des mots en trop ou en moins : `Charizard` trouve `Charizard ex`) |
| `Eevee`, `Umbreon`, `Glaceon` | Quelques candidats : toutes les impressions du nom (`Eevee` trouve aussi `Eevee ex`) |
| `Pikachu` | **12 candidats** : 10 au premier affichage, puis « Plus… » donne les 2 suivants |
| `Basic Water Energy` | La carte Énergie du catalogue simulé |
| Nom partiel et/ou numéro de collection (`133/165`) | Suggestions avec les éléments lisibles; nom + numéro complet en premier. Le numéro Pokédex et les attaques sont ignorés |
| Tout autre nom (`Missingno`) | Aucune correspondance : message, « Scanner une autre carte », ou recherche à la main préremplie avec le nom |
| `offline`, `servererror`, `toomany`, `unauthorized` | Erreur réseau, 500, 429, 401 (« Réessayer » reste possible) |

Sans caméra sous la main (émulateur), l'écran de scan se comporte comme un téléphone refusé : la recherche à la
main reste disponible. Sur l'émulateur, la caméra virtuelle peut afficher une image de carte; sinon, mesurer
sur le téléphone.

**Édition et retrait (P2A26E1-25)** : toucher une carte dans Collection ou Catalogue ouvre sa fiche.
« Modifier », à côté d'une finition possédée, préremplit la quantité et la finition; « Enregistrer »
envoie les deux champs ensemble. La quantité remplace le total de la source avant une éventuelle
fusion avec la finition cible (proposition à confirmer avec le backend).
« Retirer » demande confirmation pour tous les exemplaires de cette possession; annuler ne change rien.
Pour en conserver une partie, modifier la quantité. Les données restent sur le serveur simulé commun,
persistantes et séparées par compte. Une erreur conserve la saisie sans annoncer de succès.

L'ajout est limité aux cartes du catalogue. Les tests chargent des possessions historiques avec les noms ci-dessous pour vérifier l'édition et le retrait; aucun formulaire ne crée ces cartes :

| Nom | Résultat simulé |
| --- | --- |
| `inventory-offline` | Erreur réseau; possession inchangée |
| `inventory-servererror` | Erreur serveur; possession inchangée |
| `inventory-missing` | Retrait simulé sur un autre téléphone, puis `404`; possession obsolète retirée de la fiche |

Les mêmes noms valent pour la **photo d'un exemplaire** (P2A26E1-147, bouton « Photo » de la fiche) : erreur
réseau, erreur serveur, ou exemplaire retiré ailleurs. Une image de plus de 5 Mio qui ne peut pas être réduite,
ou un format que le téléphone ne sait pas lire, est refusé avant l'envoi; refuser la permission caméra laisse
la galerie. Sans ces noms, la photo est gardée par le mock (dossier privé `mock-photos` de l'application debug)
et remplace l'image de la carte dans la collection (fiche, vignettes, classeurs; le catalogue ne change pas).

Au retour de la fiche, la Collection relit les pages déjà chargées si une possession a changé (en gardant la position); sinon, « tirer pour rafraîchir » relit les changements faits sur un autre téléphone; les objectifs et cartes manquantes sont recalculés à
l'ouverture de leur onglet, sans supprimer les cibles recherchées. Les associations aux classeurs restent
une dépendance non implémentée. Les vérifications sur téléphone réel, la CI et la revue par un pair restent
à effectuer avant de déclarer le récit terminé.

### Scénarios du mock Objectifs

Avec `pokeledger.mock.goals=true`, les réponses suivent [`docs/api/goals-contract.md`](docs/api/goals-contract.md) (proposé par
le frontend : Core n'a pas encore ces routes). Les objectifs d'un nouveau compte commencent vides; la quantité
possédée et la progression suivent l'inventaire simulé, toutes finitions confondues : ajouter une carte
recherchée fait monter le pourcentage. Les règles décidées (RM-GOL-01 à 06, 09, 12) sont appliquées; les
règles « à écrire » (RM-GOL-07, 08) sont des propositions, RM-GOL-11 a une règle provisoire et RM-GOL-10
(cartes locales) n'est pas mise en œuvre : voir « Couverture des règles RM-GOL » dans `docs/api/goals-contract.md`.

| Saisie | Réponse simulée |
| --- | --- |
| Nom d'objectif `offline` (création ou modification) | Erreur réseau |
| Nom d'objectif `servererror` | 500, erreur serveur |
| Nom d'objectif `toomany` | 429, trop de requêtes |
| Nom d'objectif `unauthorized` | 401, session perdue |
| Nom vide ou de plus de 100 caractères, extension absente ou inconnue | 400, `name` / `setId` en erreur |
| Quantité cible 0, négative ou non entière, priorité inconnue, carte inconnue | 400, une erreur par carte (`targets[i].…`) |
| Même carte deux fois dans un objectif | 400, `DUPLICATE_CARD` : refusé, jamais fusionné |
| Objectif d'extension `151` (ou une autre extension prise en charge) | Les cartes du set de base sont ajoutées (une de chaque); les secrètes (par exemple `Charizard ex`, Special Illustration Rare) n'y sont pas, mais peuvent être ajoutées à la main |
| Objectif sans carte | Valide (objectif vide) |
| Modifier ou supprimer un objectif inconnu | 404, `GOAL_NOT_FOUND` |

Les états de **chargement**, **vide** et **erreur** de la liste sont couverts par les tests du ViewModel, de
l'écran et du dépôt (MockWebServer) : le mock ne peut pas échouer à la lecture, faute d'objectif nommé.

### Scénarios du mock Historique (P2A26E1-107)

Avec `pokeledger.mock.history=true`, les réponses suivent [`docs/api/history.md`](docs/api/history.md) (proposé par
le frontend : Core n'a pas encore de route d'historique). **Plus › Historique** liste les événements du compte,
du plus récent au plus ancien, par pages de 20 lues avec un curseur opaque : une page ne répète jamais une ligne,
même si un événement arrive entre deux lectures. « Tirer pour rafraîchir » relit depuis le plus récent. L'écran ne
propose aucune restauration (RM-HIS-06).

| Compte (mot de passe `Pikachu25`) | Réponse simulée |
| --- | --- |
| `ash@pokeledger.test` | 26 événements sur deux pages : **un seul** « Import » (214 exemplaires, 160 nouvelles cartes, 40 augmentées, 3 lignes non reconnues) puis 25 mouvements; deux partagent le même instant (ordre fixé par l'identifiant) |
| `admin@pokeledger.test` | Historique vide : message « Aucun événement » |
| `history-offline@pokeledger.test` | Erreur réseau, avec « Réessayer » |
| `history-servererror@pokeledger.test` | 500, erreur serveur |
| `history-toomany@pokeledger.test` | 429, trop de requêtes |
| Tout autre compte créé | Historique vide, qui se remplit à chaque ajout, retrait ou correction fait dans l'application |

Ce que l'inventaire simulé écrit : un ajout (nouvelle possession ou cumul) donne une **acquisition** de la quantité
ajoutée; un retrait, un **retrait** de `-quantité`; une quantité modifiée, une **correction** signée (rien si la
quantité ne change pas); un changement de finition, une **correction** qui nomme la finition quittée (et une seconde
pour la différence si la quantité change aussi). Une opération refusée (`400`, `404`) n'écrit aucun événement.
Aucun mock d'import : l'événement « Import » existe dans les données de démo seulement, l'import n'étant pas
un récit de cette tâche.

Tests ciblés (terminal) :

```bash
./gradlew testDebugUnitTest --tests "*History*"
```

### Scénarios du mock Classeurs

Avec `pokeledger.mock.binders=true`, les réponses suivent [`docs/api/binders-contract.md`](docs/api/binders-contract.md) (proposé
par le frontend : Core n'a pas de routes de classeurs sur `develop`, et celles de la branche
`feature/ajout-carte-cartable` contredisent les règles RM-BND). Le compte de démo Ash démarre avec
« Famille Évoli » (6 cartes, dans un ordre personnel qui n'est pas celui des numéros) et « À échanger » (vide);
tout autre compte commence sans classeur. Les classeurs placent les **possessions** de l'inventaire simulé, sans
jamais toucher à leur quantité, et suivent ses retraits.

| Saisie | Réponse simulée |
| --- | --- |
| Nom de classeur `offline` (création ou renommage) | Erreur réseau |
| Nom de classeur `servererror` | 500, erreur serveur |
| Nom de classeur `toomany` | 429, trop de requêtes |
| Nom de classeur `unauthorized` | 401, session perdue |
| Nom vide, ou de plus de 100 caractères | 400, `name` en erreur (`REQUIRED` / `TOO_LONG`) |
| Deux classeurs de même nom | Accepté |
| Placer une possession déjà dans le classeur | 409, `ALREADY_IN_BINDER` : refusé, jamais doublé |
| Placer une possession inconnue ou d'un autre compte | 404, `POSSESSION_NOT_FOUND`, rien ne change |
| Une même possession dans deux classeurs | Acceptée; la quantité reste celle de l'inventaire |
| Tri `number` ou `lineage` | Vue seulement : revenir à `custom` rend l'ordre enregistré, même après un redémarrage |
| `GET /binders?name=` | Les classeurs dont le nom contient le texte (recherche du sélecteur de la fiche, qui se recharge en tapant) |
| Tri `lineage` | Famille Évoli connue (`evolvesFrom` de `MockCatalogData`); les cartes sans donnée viennent après, par numéro, avec `coverage` |
| Ordre qui ne liste pas exactement les cartes du classeur | 409, `ORDER_MISMATCH` |
| Supprimer un classeur | Ses entrées partent, les possessions restent |
| Retirer une possession de l'inventaire (`DELETE /collection/items/{id}`) | Elle sort de tous les classeurs; les objectifs ne changent pas |
| Changer une finition vers une finition déjà possédée | Les possessions fusionnent; un classeur qui avait les deux n'en garde qu'une |
| Classeur inconnu | 404, `BINDER_NOT_FOUND` |

Les états de **chargement**, **vide** et **erreur** de la liste et d'un classeur, et les échecs de placement, de
retrait et de réordonnancement, sont couverts par les tests des ViewModels, des écrans et du dépôt
(MockWebServer) : le mock ne peut échouer que sur la création et le renommage, faute de classeur nommable.

### Brancher la vraie API

Le build debug normal utilise les API **main/v0.1.0** pour Auth, le catalogue, l’inventaire et les classeurs. Les adaptateurs `CoreV1*` conservent les modèles et le rendu des écrans; ne pas remplacer un adaptateur par un `Retrofit.create()` du contrat proposé.

Les routes non livrées gardent leurs mocks indépendants : récupération du mot de passe, correspondances du scan, objectifs, historique, photos/couverture et export. Le [bilan d’intégration](docs/integration/backend-integration.md) liste les interrupteurs et les adaptations temporaires; aucune suppression de mock n’est nécessaire pour utiliser les API déjà branchées.

Configurer `pokeledger.authBaseUrl` et `pokeledger.coreBaseUrl` dans `local.properties`. Sur téléphone, utiliser `localhost` avec `adb reverse` pour les ports correspondants. Aucun appel de catalogue ne part directement d’Android vers Cardex.

Pour les tests de parcours avec les comptes de démonstration, utiliser `-Ppokeledger.testMocks=true`. Pour tester le backend, construire normalement et créer un compte Auth réel; un compte du mock n’est pas un compte du serveur.

## Ouvrir le projet

1. Cloner le dépôt et l'ouvrir dans Android Studio (*File > Open*, dossier racine).
2. Laisser Android Studio synchroniser Gradle; il crée `local.properties` avec le chemin du SDK.
3. Lancer la configuration `app` sur l'émulateur Pixel 10 ou sur le téléphone.

## Commandes

Toutes les commandes s'exécutent à la racine du dépôt; la CI utilise exactement les mêmes.

| Objectif | Commande |
| --- | --- |
| Compiler l'APK debug | `./gradlew assembleDebug` |
| Tests unitaires et Compose (JVM, Robolectric) | `./gradlew -Ppokeledger.testMocks=true testDebugUnitTest` |
| Couverture (rapport HTML/XML) | `./gradlew -Ppokeledger.testMocks=true koverHtmlReportDebug koverXmlReportDebug` |
| Vérifier le seuil de couverture (95 % des lignes) | `./gradlew -Ppokeledger.testMocks=true koverVerifyDebug` |
| Récupération du mot de passe : 100 % des lignes par classe | `./gradlew :app:koverVerifyRecovery :app:koverLogRecovery` |
| Android Lint | `./gradlew lintDebug` |
| Style Kotlin (ktlint) | `./gradlew ktlintCheck` |
| Corriger le style automatiquement | `./gradlew ktlintFormat` |
| Analyse statique (detekt) | `./gradlew detekt` |
| Tests instrumentés (émulateur ou téléphone branché) | `./gradlew connectedDebugAndroidTest` |

Les rapports sont produits dans `app/build/reports/` (`tests/`, `kover/`, `lint-results-debug.html`,
`ktlint/`, `detekt/`).

La préparation de la revue Claude se vérifie avec `node --test scripts/prepare-review.test.mjs`
(Node 22 ou plus récent, sans dépendance supplémentaire). Le diff est réparti par fichiers en entrées
de 180 000 octets maximum, références complètes incluses. Les résultats sont réunis dans un commentaire;
un refus dans une partie impose le verdict final de refus. Les interactions entre parties ne sont pas
vérifiées globalement. Si les références ou un seul fichier dépassent le budget, la préparation échoue
explicitement au lieu de tronquer le contenu.

## Tests

- `app/src/test/` : tests JVM. Les tests d'interface Compose y tournent avec Robolectric, sans émulateur,
  ce qui permet de les exécuter dans la CI. Robolectric simule l'API 36
  (`app/src/test/resources/robolectric.properties`) parce qu'Espresso ne prend pas encore en charge
  l'API 37 sous Robolectric.
- `app/src/androidTest/` : tests instrumentés, exécutés sur un appareil réel ou un émulateur.

La couverture est mesurée avec [Kover](https://github.com/Kotlin/kotlinx-kover). Une couverture des lignes
inférieure à 95 % fait échouer `koverVerifyDebug` et bloque la pull request. Les classes générées
(`BuildConfig`, `ComposableSingletons`), les fonctions `@Preview` et le code qui exige une caméra ou ML Kit
(`CameraScannerKt`, `ScanRouteKt`, voir `docs/prototypes/ocr-prototype.md`) sont exclus du calcul.

Les classes de récupération (domaine, DTO, dépôt, mock, état, ViewModel, Compose et injection)
exigent **100 % des lignes par classe** avec `koverVerifyRecovery`, aussi appelé par `koverVerifyDebug`
en CI. Ce rapport ciblé reprend les exclusions existantes et ne remplace pas le rapport global :
la navigation partagée (`AppRoot`), exercée par les tests de parcours, reste dans le seuil global.

## Intégration continue

La CI est définie dans [`bitbucket-pipelines.yml`](bitbucket-pipelines.yml) (Bitbucket Pipelines, image
`eclipse-temurin:21-jdk`, SDK Android installé puis mis en cache).

| Étape | Commandes | Quand |
| --- | --- | --- |
| Build, tests, couverture et analyse statique | Un appel Gradle avec `-Ppokeledger.testMocks=true -Pkotlin.compiler.execution.strategy=in-process`, `assembleDebug lintDebug ktlintCheck detekt testDebugUnitTest koverXmlReportDebug koverHtmlReportDebug koverVerifyDebug --continue` | Chaque PR, puis chaque push sur `main` |
| Claude review | Commentaire de revue automatique sur la PR | Chaque PR |

Les rapports (tests, couverture, lint, ktlint, detekt) sont disponibles dans l'onglet *Artifacts* de chaque
étape. Pour bloquer la fusion quand une étape échoue, activer dans Bitbucket *Repository settings > Branch
restrictions* l'option *Minimum number of successful builds* sur `develop` et `main`.

Le profil de durée et les résultats XML des tests sont aussi conservés, même après échec. Le conteneur Android reste à 8 Go, avec un tas Gradle de 3 Go et deux workers; Kotlin compile dans ce processus. Les caches de dépendances, transformations, sorties Gradle, distribution et Robolectric sont séparés. Le délai maximal est de 30 minutes; aucun contrôle ni seuil de couverture n’est retiré. Voir [ci-performance.md](docs/quality/ci-performance.md) pour le diagnostic et les limites de validation. L’étape Claude review et ses scripts restent identiques.

## Standards de code

- [Guide de style Kotlin pour Android (Google)](https://developer.android.com/kotlin/style-guide), vérifié par
  ktlint (`ktlint_code_style = android_studio` dans [`.editorconfig`](.editorconfig)).
- Analyse statique : Android Lint et [detekt](https://detekt.dev/) (configuration dans
  [`config/detekt/detekt.yml`](config/detekt/detekt.yml)).
- Code et identifiants en anglais. Tous les textes visibles vont dans les ressources :
  `res/values/strings.xml` (français) et `res/values-en/strings.xml` (anglais). Les deux langues sont
  livrées (A4) : toute clé ajoutée doit exister dans les deux fichiers.
- Aucun secret dans le code ni dans les commits.

## Structure

Organisation **par couche**, puis par fonctionnalité dans chaque couche :

```
app/
  src/main/java/ca/cstjean/pokeledger/
    PokeLedgerApplication.kt  Application Hilt
    MainActivity.kt           Point d'entrée : AppRoot (connexion, ou écrans privés selon la session)
    domain/auth/              Modèles, règles de validation, interface AuthRepository
    domain/catalog/           Carte, extension, critères de recherche, interface CatalogRepository
    domain/inventory/         Possession, carte possédée (finitions regroupées), filtres, interface InventoryRepository
    domain/goals/             Objectif, progression, cartes manquantes, interface GoalRepository
    domain/binders/           Classeur, entrée, tris (numéro, lignée), règles du nom, interface BinderRepository
    domain/scan/              Lecture du texte OCR d'une carte (CardTextParser), sans dépendance Android
    domain/common/            Échecs de requête et page de résultats
    data/auth/                AuthRepositoryImpl : contrat API -> résultats du domaine
      remote/                 AuthApi (Retrofit) et DTO du contrat
      mock/                   Service Auth simulé (à supprimer quand l'API réelle est prête)
    data/catalog/, data/inventory/, data/goals/, data/binders/   Dépôts, même découpage : remote/ (Retrofit + DTO) et mock/
    data/common/              ApiCaller : trie les réponses de Core (succès, refus, échec); mock/ : serveur simulé commun
    di/                       Modules Hilt : réseau (Retrofit par service), interrupteur de mock par fonctionnalité
    ui/register/              Écran, ViewModel et état de l'inscription
    ui/catalogue/             Catalogue : recherche, filtres, pagination
    ui/inventory/             Collection : onglets Inventaire (en grille ou « Par extension ») et Doubles (filtres, tri), Classeur
    ui/card/                  Fiche de la carte : finition, classeurs, retrait de l'inventaire
    ui/goals/                 Objectifs : liste, progression, cartes manquantes, formulaire
    ui/binders/               Classeurs : liste, formulaire, un classeur (tris, placement par glisser), sélecteur de la fiche
    ui/more/                 Onglet Plus (profil, déconnexion)
    ui/addcard/               Choix dans le catalogue, finition et quantité
    ui/scan/                  Scan d'une carte : permission, caméra (CameraX), OCR (ML Kit), candidats
    ui/common/                Composants partagés (carte, finitions, champ, messages)
    ui/PrivateNavigation.kt   Barre du bas (MainTab) et écrans privés, sans bibliothèque de navigation
    ui/theme/                 Thèmes : palette par thème (Évoli par défaut), clair et sombre
  src/main/res/               Ressources (values = français, values-en = anglais, pas encore livré)
  src/debug/res/xml/          HTTP en clair vers les serveurs locaux, en debug seulement
  src/test/                   Tests JVM / Robolectric
  src/androidTest/            Tests instrumentés
config/detekt/                Configuration detekt
docs/api/                     Contrats API (exemples JSON repris par les mocks)
gradle/libs.versions.toml     Catalogue de versions
```
