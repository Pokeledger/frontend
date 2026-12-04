# Intégration Android — backend v0.3.3 (serveur de production)

## Intégration v0.3.3 et serveur de production — 3 décembre 2026 (P2A26E1-221)

Le serveur OVH (infra **v0.4.0**) sert Auth **v0.3.1**, Core **v0.3.3**, catalog-sync **v0.3.2** et admin
**v0.3.2** (fichier `DEPLOYED_VERSIONS` du serveur, 3 décembre 2026, 11 h 48 UTC), en HTTPS seulement :
`https://auth.pokeledger.trade/` et `https://api.pokeledger.trade/`.

| Retour client (rencontres 4 et 5) | Backend | Changement Android |
| --- | --- | --- |
| Un export de plus de 10 000 lignes ne se réimportait pas | Core P2A26E1-215 : 100 000 lignes et 32 Mio, `413 IMPORT_TOO_LARGE` au-delà | `ImportLimits` passe à 100 000 lignes et 32 Mio; les lignes sont comptées sur les octets (plus de copie du fichier en texte); message FR/EN qui donne les deux limites; mock et tests alignés |
| Deux ajouts simultanés au même classeur : le second était perdu (`409 REVISION_CONFLICT`) | Core P2A26E1-216 : l'ajout ne compare plus la révision; les deux cartes sont gardées | Plus de `Conflict` pour l'ajout; les classeurs de la carte sont relus après chaque ajout, même en échec; mock aligné |
| APK de production | Infra P2A26E1-218/219 : serveur OVH en HTTPS | URL de release vers le serveur de production; APK release signé obligatoirement (`checkReleaseSigning`, clé hors dépôt); mocks forcés à `false` en release (inchangé) |

### Vérifications sur le serveur de production — 3 décembre 2026

Requêtes HTTPS sur `api.pokeledger.trade` et `auth.pokeledger.trade`, avec deux comptes de test jetables
(supprimés ensuite par `DELETE /auth/account`; Core purge leurs données dans la minute). Caddy n'impose aucune
limite de taille de corps (Caddyfile du serveur lu le 3 décembre).

| Vérification | Résultat |
| --- | --- |
| Aperçu d'un CSV de **100 001** lignes (2,35 Mo) | `413 IMPORT_TOO_LARGE`, « CSV must contain at most 100000 data rows », en 1,1 s |
| Aperçu d'un CSV de **100 000** lignes (2,35 Mo, colonnes de l'export de Core) | `201` en 12,2 s : 100 000 lignes valides, 100 000 exemplaires à ajouter |
| Confirmation de cet aperçu | `200` en 3,5 s : 100 000 exemplaires ajoutés, 7 292 possessions créées |
| Export après l'import | `200` en 0,6 s : 7 292 lignes, 100 000 exemplaires (les lignes d'une même carte et finition sont fusionnées) |
| Deux ajouts simultanés de cartes différentes au même classeur, tous deux depuis la révision 0 | Les deux `201` (révisions 1 et 2); le classeur relu contient les deux possessions, révision 2 |
| Renommage depuis la révision 0 périmée | `409 REVISION_CONFLICT` (inchangé pour `PUT`) |

Un export réel de 100 000 **possessions** n'est pas possible sur la prod : le catalogue compte environ 21 000
cartes et au plus trois finitions par carte. Le fichier de 100 000 lignes répète donc des cartes, ce qui exerce
la même limite de lignes et le même volume d'envoi. Les durées restent sous les délais de l'app (lecture 45 s,
appel 60 s).

### APK release sur l'émulateur — 3 décembre 2026

`assembleRelease` (commit `9dc3bef`) : APK signé (schéma v2, certificat `CN=PokeLedger`, SHA-256
`ce6c811f…57498`), `AUTH_BASE_URL=https://auth.pokeledger.trade/`, `CORE_BASE_URL=https://api.pokeledger.trade/`,
les 14 interrupteurs `MOCK_*` à `false` (BuildConfig release). Installé sur l'émulateur Medium Phone API 36
(Android 16). Le S25 garde son build debug : l'APK release, signé par une autre clé, ne s'installe pas
par-dessus sans désinstaller, ce qui n'a pas été fait. **Le critère « téléphone réel » reste à vérifier.**

| Parcours (compte de test sur la prod, supprimé ensuite) | Résultat |
| --- | --- |
| Connexion | Inventaire de la prod affiché |
| Import de `import-100001.csv` (anglais, puis français) | Refus avant l'envoi : « The file is over the limit of 100,000 lines or 32 MiB. Split it into several files. » / « Le fichier dépasse la limite de 100 000 lignes ou de 32 Mio. Divisez-le en plusieurs fichiers. » |
| Import de `import-100000.csv` | Aperçu en moins de 25 s (fichier choisi, lu, envoyé, 100 000 lignes affichées) : 100 000 lignes reconnues, 0 refusée; confirmation en moins de 7 s : 100 000 exemplaires ajoutés, 7 289 cartes créées, 3 augmentées |
| Export depuis l'app puis réimport (aperçu seulement) | `pokeledger-inventory.csv` de 7 292 lignes; l'aperçu les reconnaît toutes, 0 refusée |
| Ajouts simultanés : le sélecteur lit le classeur (révision 2), un « autre téléphone » (API) y ajoute Quaxly (révision 3), puis l'app ajoute Alakazam avec la révision 2 périmée | Ajout accepté; le classeur contient Fuecoco, Sprigatito, Quaxly et Alakazam (révision 4); la fiche, relue, affiche le classeur; onglet Classeur : « 4 cartes » |
| Compte supprimé pendant que l'app est ouverte | Retour à la connexion avec « Votre session a expiré ou n'est plus valide » |

Non vérifiés sur l'APK release : scan (caméra de l'émulateur), mot de passe oublié (pas d'envoi de courriel vers
une adresse de test depuis la prod). L'émulateur sans fenêtre (`qemu-system-x86_64-headless`) s'est arrêté une
fois pendant les essais (plantage de qemu dans le journal Windows, pas de l'app); relancé, la session et la langue
choisie étaient conservées.

## Intégration v0.3.1 — 25 novembre 2026

Core et infra passent au tag **`v0.3.1`** (Auth et catalog-sync restent en `v0.3.0`, aucune nouvelle release).

| Écart v0.3.0 | Livré par v0.3.1 | Changement Android |
| --- | --- | --- |
| 2. `photoUrl` absolue construite avec `CORE_PUBLIC_URL` | Core P2A26E1-207 : chemin relatif sans `/` initial (`collection/items/{id}/photo?v=…`); infra retire `CORE_PUBLIC_URL` | `PrivatePhotoInterceptor.onCore` ne réécrit plus d'URL absolue d'un autre hôte : il résout seulement un chemin relatif sur l'URL Core de l'app (photos personnelles et photos des classeurs d'amis). Une URL absolue hors Core reste telle quelle et n'est acceptée que si elle est en `https://` (jamais de session envoyée ailleurs) |
| 1. `printedTotal` toujours `null` | **Non corrigé** : Core P2A26E1-208 garde `printedTotal: null` « tant qu'aucune source fiable n'est disponible » et retire le total de l'extension du classement du scan | Android calcule le total imprimé lui-même (voir plus bas). Les filtres qui forçaient `printedTotal = null` (`withoutUnreliablePrintedTotal`, `trustPrintedTotal`, copie des extensions) sont retirés : Core ne renvoie plus de faux total, et un vrai total qu'il renverrait un jour serait affiché tel quel |
| — | Core P2A26E1-210 : `429 TOO_MANY_REQUESTS` (+ `Retry-After`) au-delà de 30 vérifications Cardex par minute et par compte (ajout d'une carte absente de la base, ajout local, recherche précise) | Aucun : `ApiCaller` traduit déjà tout `429` en `RequestFailure.TOO_MANY_REQUESTS` (« Trop de requêtes, réessayez plus tard ») |
| — | Core : recherche précise (`setId` + `name` + `number`, page 1, sans résultat) vérifiée chez Cardex; panne = `503` | Aucun : `503` est déjà une erreur serveur réessayable |

### Total imprimé calculé par l'app

Core ne donne pas le total imprimé (le « 165 » de « 133/165 »). L'app le compte une fois par extension
(`PrintedTotalRepositoryImpl`, `domain/catalog/PrintedTotalRepository.kt`), avec la recherche du catalogue de Core, qui répond un
`total` même pour une carte par page :

- total imprimé = cartes de l'extension avec `secret=false`, moins celles des raretés de voûte brillante
  `Shiny Rare` et `Shiny Ultra Rare` (numérotées après le total imprimé mais non marquées secrètes par catalog-sync);
- seulement pour une carte du catalogue d'une extension qui n'est pas une extension de promos, dont le numéro est
  composé de chiffres seulement et ne porte pas déjà de total (`TG05`, `SV12`, `SWSH001` restent tels quels);
- trois petites lectures par extension, trois extensions à la fois au plus, gardées pour la durée de l'app; un
  échec n'est pas gardé (nouvel essai à la prochaine carte), un compte nul n'est pas un total;
- l'affichage (`printedCollectorNumber`, utilisé par `CardSummary` et `cardReference`) montre « 133 » puis « 133/165 »
  dès que le total est connu.

Vérification sur le catalogue réel de la pile, contre le total imprimé connu de 20 extensions (Base, Jungle, Evolving
Skies, Fusion Strike, Brilliant Stars, Lost Origin, Silver Tempest, Crown Zenith, Scarlet & Violet, Paldea Evolved,
Obsidian Flames, 151, Paradox Rift, Paldean Fates, Temporal Forces, Twilight Masquerade, Shrouded Fable, Stellar Crown,
Surging Sparks, Prismatic Evolutions) : **20 sur 20** avec la règle ci-dessus (Paldean Fates donnait 223 au lieu de 91
sans le retrait des raretés de voûte). Limite connue : la règle dépend de la classification des raretés secrètes de
catalog-sync (`secret-rarities.ts`); une extension dont une rareté hors liste est numérotée après le total imprimé
afficherait un total trop grand. La demande backend reste : stocker un vrai total imprimé depuis une source vérifiée et
le renvoyer dans `printedTotal`, ce qui rendra ce calcul inutile.

### Vérifications v0.3.1 du 25 novembre 2026

- **Pile `pokeledger-frontend-v030` mise à jour sur place** : Core reconstruit depuis l'archive du tag `v0.3.1`,
  `docker-compose.yml` de l'infra `v0.3.1` (plus de `CORE_PUBLIC_URL`, retiré aussi du `.env` de la pile); Auth et
  catalog-sync restent en `v0.3.0`. Aucune migration dans Core v0.3.1.
- **Tests réels** contre cette pile : `CoreV1LiveIntegrationTest`, `CoreV02LiveContractsTest` (la `photoUrl` d'une photo
  envoyée est le chemin relatif `collection/items/{id}/photo?v=…`, résolu sur l'URL Core de l'app) et
  `CoreV03LiveContractsTest` (en plus : `printedTotal` `null` renvoyé par Core, et total imprimé de « 151 » compté par
  l'app = 165) : **3 tests, 0 ignoré, 0 échec**.
- **Suite JVM en mode CI** (`testDebugUnitTest koverVerifyDebug lintDebug ktlintCheck detekt -Ppokeledger.testMocks=true`) :
  **1 475 tests, 0 échec, 3 ignorés** (les tests réels sans URL); Kover, Android Lint, ktlint et detekt réussis.
- **Parcours sur téléphone** (Galaxy S9 SM-G960W en USB, Android 10 / API 29, pile v0.3.1 par `adb reverse`) : l'APK
  officiel ne s'installe pas (`minSdk` 31). Test fait avec un APK debug construit localement en `minSdk 29`, **non
  commité** (Android Lint ne signale aucun `NewApi` à ce niveau). Réussis : inscription, connexion, déconnexion et
  reconnexion; catalogue (totaux imprimés comptés : McDonald's 2024 13/15, Jungle 51/64, Team Rocket 55/82, Legendary
  Collection 74/110, McDonald's 2023 6/15); ajout, modification (correction), retrait; photo depuis la galerie (chemin
  relatif affiché); doubles; classeur créé, carte ajoutée (« Déjà dans ce classeur »), tri Lignée, carte retirée;
  objectif d'extension (1 sur 64); historique (badge « Scannée » sur l'acquisition marquée par l'API, absent sur l'ajout
  manuel; correction, retrait, import); statistiques; valeur; export puis import CSV avec aperçu; profil public et
  message de contact; demande d'ami reçue et acceptée; offre publiée, proposition reçue, acceptée puis « Terminée »;
  thème Noctali sombre et langue (EN puis FR) enregistrés sur Core et rétablis à la reconnexion; caméra du scan
  (lecture lancée, « Aucun texte lisible » sans carte); mot de passe oublié (réponse neutre); suppression du compte
  refusée avec un mauvais mot de passe puis acceptée (connexion ensuite refusée par Auth, purge Core faite).
- **Non vérifié sur téléphone** : reconnaissance d'une vraie carte au scan (il faut une carte physique devant la
  caméra), fin de la réinitialisation du mot de passe (aucun SMTP dans la pile), classeurs d'un ami (le second compte
  n'en avait pas).
- **Constats du parcours** : (1) l'historique (« Jungle · n° 51 ») et la valeur (« Eevee · Jungle · 51 ») n'affichent pas
  le total imprimé, contrairement aux autres écrans; (2) une rareté « None » (texte brut du fournisseur) est affichée
  pour le Pikachu McDonald's 2023; (3) une proposition reçue d'un ami propose encore « Ajouter en ami »; (4) sur le S9,
  après la fenêtre Samsung Pass de la connexion, la barre de navigation est restée à la hauteur du clavier jusqu'au
  redémarrage de l'app (Android 10, hors versions prises en charge; non reproduit sur Android 12+); (5) sur cet
  écran, « Appliquer le thème » n'est visible qu'après défilement.
- **Constats 1 à 3 corrigés** (même branche) : l'historique et la valeur, qui n'ont que le nom d'extension, résolvent
  l'extension par son nom exact (`GET /sets?name=`, une seule correspondance exacte, sinon numéro seul) et affichent le
  total compté (« Jungle · n° 51/64 »); « None » du fournisseur est une rareté inconnue (fiche, résumé, statistiques où
  elle rejoint la ligne « Rareté inconnue »); « Ajouter en ami » lit d'abord le lien (comme le profil public) et
  affiche « Ami », « Demande reçue » ou « Demande envoyée » le cas échéant. Vérifié sur le Galaxy S25 (APK officiel,
  `minSdk` 31), en lecture seule sur le compte déjà connecté : « Prismatic Evolutions · No. 75/131 », valeur
  « Mysterious Treasures · 69/123 », Pikachu McDonald's 2023 en rareté « Unknown », offre d'un compte à demande
  reçue en « Request received ». CI locale : 1 480 tests, 0 échec, 3 ignorés (tests réels sans URL).
- **Constats 4 et 5 corrigés** : la connexion et l'inscription ferment le clavier et retirent le focus avant
  d'envoyer le formulaire (`closeKeyboardThen`), pour que l'écran suivant ne reste pas réduit au-dessus d'un clavier
  encore ouvert pendant la proposition de Samsung Pass; « Appliquer le thème » et le message d'échec sont épinglés sous
  la grille, hors du défilement (vérifié sur le S25, test Robolectric en 360 × 640 dp). Le constat 4 n'a été vu que sur
  le S9 (Android 10) : la correction n'y est **pas encore revérifiée**, ce téléphone n'étant plus branché. CI locale :
  1 482 tests, 0 échec, 3 ignorés.

### Mot de passe oublié avec Mailpit — 26 novembre 2026

La pile de test n'avait aucun envoi de courriel : `AUTH_MAIL_TRANSPORT` vide, Auth journalisait
`MailNotConfiguredError (NOT_CONFIGURED)` et rien ne partait, malgré la réponse neutre. Ajout local (hors dépôts) d'un
`docker-compose.override.yml` dans le dossier d'infra de la pile : un conteneur Mailpit (SMTP `1025`, interface
http://localhost:8025, liés à `127.0.0.1`) et, pour Auth, `AUTH_MAIL_TRANSPORT=smtp`, `AUTH_SMTP_HOST=mailpit`,
`AUTH_SMTP_PORT=1025`, `AUTH_SMTP_SECURITY=none`, comme le README d'Auth `v0.3.0` le prévoit en développement.
Vérifié par l'API avec un compte jetable : `forgot-password` répond `202` pour le compte et pour une adresse
inconnue (un seul courriel reçu, « Votre code de récupération PokeLedger », code valable 15 minutes et à usage
unique); `reset-password` avec le code `204`; connexion refusée (`401`) avec l'ancien mot de passe, acceptée (`200`)
avec le nouveau; code réutilisé refusé (`400`). Le parcours dans l'app sur téléphone reste à faire.

### Limite connue : prix inconnus — 26 novembre 2026

Beaucoup de lignes de « Valeur de la collection » affichent « prix inconnu ». L'app n'est pas en cause : elle affiche
ce que `GET /collection/valuation` renvoie, et une carte reçoit son prix dès que `catalog.card_prices` en a un, sans
changement Android. Core `v0.3.2` et catalog-sync `v0.3.1` (26 novembre) ne changent aucune route ni aucun format
lu par l'app. Les causes sont côté backend :

1. **Les prix ne sont chargés que par une synchro `full`.** La synchro lit chaque carte en détail
   (`iterateDetailedCardsBySet`, puis `findCard`) et écrit le prix `market` TCGplayer de chaque finition. La synchro
   quotidienne est `incremental` (`catalog-scheduler.ts`) et saute toute extension dont le total est déjà enregistré
   (`catalog-sync.service.ts`), même si ses prix n'ont jamais été chargés. Sur la pile de test, le seul `full` (13
   novembre) avait fini en `partial` : 193 cartes du catalogue sur 21 435 avaient un prix, et 0 possession sur 44.
   Preuve : le code de synchro `v0.3.0`, lancé en `full` sur la seule extension `me6`, la fait passer de 0 à 20 cartes
   avec prix sur 141, et ses possessions de 0 à 7 sur 25. Un `full` de tout le catalogue, lancé le 26 novembre comme
   le fait Core pour `POST /admin/catalog/sync` (`enqueueManualCatalogSync`), finit en `completed` en 57 minutes
   (200 extensions, 0 échec) : **9 011 cartes sur 21 435 ont un prix** (42 %, contre 193), et 8 des 44 cartes
   catalogue possédées (9 possessions sur 84). Avec catalog-sync `v0.3.0` déployé sur un catalogue déjà
   synchronisé, il faut lancer une fois `POST /admin/catalog/sync` avec `{"mode":"full"}`; avec `v0.3.1`, la
   première synchro `incremental` après sa migration relit toutes les fiches (voir le point 2).
2. **En `v0.3.0`, les prix n'étaient plus actualisés** : la synchro `incremental` sautait les extensions dont le
   nombre de cartes n'avait pas changé, et Core ne demande une vérification que pour une carte absente de sa base.
   **Corrigé par catalog-sync `v0.3.1`** (P2A26E1-212, 26 novembre) : l'`incremental` compare l'empreinte de chaque
   carte de la liste (dont `tcgplayerLowPrice` et `pricesUpdatedAt`) à `catalog.cards.list_fingerprint` et relit en
   détail les cartes nouvelles ou modifiées, donc leurs prix `market`. Une mise à jour des prix chez Cardex est ainsi
   reprise par la synchro quotidienne. La piste « Core demande l'actualisation des cartes possédées » (P2A26E1-211) a
   été abandonnée : la vue `collection.owned_cards` de Core `v0.3.2` est créée puis supprimée (aucun changement d'API
   pour l'app). **Vérifié le 26 novembre sur la pile de test** mise à jour en catalog-sync `v0.3.1` et Core `v0.3.2`
   (migrations `card_list_fingerprint`, puis vue créée et supprimée; Core répond `200` sur `/health/live`) :
   - première `incremental` après la migration : `completed` en 1 h 08, 21 421 fiches relues, empreintes écrites
     pour toutes les cartes, prix inchangés (9 011 cartes, 9 possessions sur 84);
   - deuxième `incremental` : `completed` en 49 s, 199 extensions sautées, aucune fiche relue;
   - changement simulé sur une carte possédée (`me6-6` : empreinte faussée et prix supprimé) : la `incremental`
     suivante (`completed`, 51 s) ne relit que cette carte (`cardsRefetched` 1, 198 extensions sautées) et réécrit son
     prix (`normal` 0,08 USD, daté du 22 novembre). Un vrai changement de prix chez Cardex n'a pas été observé
     pendant le test (aucun publié dans l'intervalle).
3. **Cardex ne fournit pas de prix utilisable pour une grande partie des cartes** (limite désormais inscrite dans les
   CHANGELOG de Core `v0.3.2` et catalog-sync `v0.3.1` : 11 810 cartes sur 21 421 sans prix TCGplayer, 57 extensions
   sans aucun prix; une seconde source, TCGdex, a été évaluée et n'est pas retenue). Relevé sur les 44 cartes catalogue
   possédées de la pile : 10 ont un prix et une date; 8 ont un prix `market` mais `pricesUpdatedAt: null` (par exemple
   toute l'extension « 151 » `sv3pt5`, `swsh7`, `dp2`), que catalog-sync écarte volontairement (« jamais daté au
   jugé »); 24 n'ont aucun prix TCGplayer (beaucoup de `me6` et de `base2`); 2 sont des cartes de test absentes de
   Cardex. Même après un `full`, ces 34 cartes restent en « prix inconnu », ce qui est l'affichage honnête attendu.
   Accepter un prix sans date de référence serait une décision de catalog-sync, contraire à sa règle actuelle.



## Historique — backend v0.3.0

### Intégration v0.3.0 — 25 novembre 2026

Branche `claude/sync-releases-features-522157`, basée sur `develop` (`e9070d6`). Les services sont pris aux
releases du 25 novembre : Auth, Core, catalog-sync et infra au tag **`v0.3.0`**, admin au tag `v0.3.1` (hors
périmètre de l'app). En debug, tous les interrupteurs `pokeledger.mock.*` restent à `false`. Les mocks ne servent
plus qu'aux tests (`-Ppokeledger.testMocks=true`) et suivent les mêmes contrats.

| Écart v0.2.0 (liste plus bas) | Corrigé par | Changement Android |
| --- | --- | --- |
| 1. Écritures de classeurs sans `expectedRevision`, réponses v0.1.0 | Core P2A26E1-187 | `CoreV1BindersApi` envoie la révision à `PUT /binders/{id}`, `POST /binders/{id}/items` (corps) et `DELETE /binders/{id}/items/{itemId}?expectedRevision=`, avec l'en-tête v2. Les relectures avant écriture sont supprimées : Core compare la révision dans la transaction. `addItem`/`removeItem` renvoient le détail du classeur. Lier la même possession deux fois : Core renvoie le classeur inchangé, Android en fait `409 ALREADY_IN_BINDER` sans autre requête |
| 1. (suite) `cover: false` dans le détail v2 | Core P2A26E1-189 | Aucun (la valeur est lue) |
| 9. `GET /binders?cardId=` incomplet | Core P2A26E1-188 | Une seule lecture, plus de fusion |
| 10. Tri Lignée (boucle Évoli) | Core P2A26E1-190 | Aucun (tri serveur) |
| 5. SMTP absent de l'infra | Infra P2A26E1-194 | Aucun; l'envoi réel exige des identifiants SMTP dans `.env` |
| 7. Dix extensions refusées (`incomplete_set`) | catalog-sync P2A26E1-197 | Aucun; demande une nouvelle synchro complète |
| 8. Sans route : échange terminé | Core P2A26E1-198 | Bouton « Échange terminé » sur une proposition acceptée (`ProposalAction.COMPLETE`) |
| 8. Sans route : suppression de compte | Auth + Core P2A26E1-199 | Plus › « Supprimer mon compte » (mot de passe), `/auth/account` exclu de `SessionLostInterceptor` |
| 8. Sans route : préférences thème/langue | Core P2A26E1-200 | `GET` à la connexion, `PATCH` à chaque choix (`AccountPreferencesViewModel`) |
| 8. Marqueur `scanned` non envoyé | Core P2A26E1-201 | `scanned: true` quand l’ajout confirme le candidat choisi au scan; l’Historique affiche « Scannée » (EN « Scanned ») sur ces acquisitions |
| 3. Numéro de collection comparé tel que stocké | Core P2A26E1-191 (absent du CHANGELOG) | Un seul `GET /catalog/cards?number=` avec le numéro imprimé, plus de lecture complète des deux formes ni de comparaison locale |
| 11. Prix non écrits par `verify` | catalog-sync P2A26E1-196 (noté « À venir » dans le CHANGELOG, mais dans le tag) | Aucun |
| Demande de la PO du 20 novembre : classement du scan | Core P2A26E1-191 | Aucun : `GET /catalog/cards/match` met d’abord les cartes qui concordent sur le nom **et** le numéro, puis le numéro seul, zéros initiaux ignorés |

### Écarts backend encore ouverts après v0.3.0

État au 25 novembre 2026, avant v0.3.1 (voir la section v0.3.1 plus haut pour la suite).

1. **`printedTotal`** : toujours `null` (P2A26E1-192); le dénominateur reste absent.
2. **`photoUrl`** absolue (`CORE_PUBLIC_URL`) et photos de classeurs d'amis relatives : Android les ramène sur son
   URL Core.

### Vérifications du 25 novembre 2026

- **Pile isolée `pokeledger-frontend-v030`** (Core `http://localhost:13000/`, Auth `http://localhost:13001/`), construite
  depuis les archives des tags `v0.3.0` (Auth, Core, catalog-sync, infra), sur une **copie** du volume de la pile v0.2.0
  migrée par les migrations 0.3.0; l'ancienne pile et son volume ne sont pas modifiés. Auth et catalog-sync se lancent
  avec les profils Compose `auth` et `workers` de l'infra v0.3.0.
- **Tests réels** contre cette pile (`POKELEDGER_LIVE_CORE_URL`, `POKELEDGER_LIVE_AUTH_URL`) : `CoreV1LiveIntegrationTest`
  (classeurs v2 par l'adaptateur, dont révision et doublon), `CoreV02LiveContractsTest` et le nouveau
  `CoreV03LiveContractsTest` (numéro `00…` trouvé, `scanned` dans l'historique, `?cardId=` sur tous les classeurs, `409`
  d'une révision périmée, préférences par défaut puis partielles, échange accepté puis terminé par le demandeur et
  `409` au second `complete`, suppression refusée avec un mauvais mot de passe puis acceptée, session perdue et
  connexion refusée ensuite) : **3 tests, 0 ignoré, 0 échec**. Les deux comptes de test sont supprimés à la fin.
- **Suite JVM en mode CI** (`testDebugUnitTest koverVerifyDebug lintDebug ktlintCheck detekt -Ppokeledger.testMocks=true`) :
  **1 466 tests, 0 échec, 3 ignorés** (les tests réels sans URL); Kover, Android Lint, ktlint et detekt réussis.
- **Non vérifié** : parcours sur téléphone (APK debug), envoi réel d'un courriel de récupération (aucun SMTP configuré
  **1 469 tests, 0 échec, 0 ignoré**, tests réels compris (lancés avec les URL de la pile); Kover, Android Lint, ktlint et detekt réussis.

---

## Historique — backend v0.2.0-preview

### Intégration v0.2.0-preview — 19 novembre 2026

Branche `feature/P2A26E1-153-brancher-backend-0.2.0`. Les quatre services sont pris au tag `v0.2.0-preview` de
`main` : Auth `76ee1b4`, Core `7cafe46`, catalog-sync `e2de54a`, infra `c1a24e6`. En debug, **tous les
interrupteurs `pokeledger.mock.*` valent `false`** : chaque fonctionnalité parle au vrai service. Chacun peut encore
être remis à `true` seul (`local.properties`). La section v0.1.0 plus bas reste l’historique de l’intégration
précédente; ce qui suit la remplace là où elles diffèrent.

| Fonction | Route(s) appelée(s) | Adaptation Android restante |
| --- | --- | --- |
| Inscription, connexion, refresh, déconnexion | Auth `/auth/*` | Aucune |
| Mot de passe oublié | Auth `POST /auth/forgot-password` (202), `POST /auth/reset-password` (204, `INVALID_CODE`, `EXPIRED_CODE`) | Aucune côté app; voir les écarts (SMTP) |
| Catalogue, fiche | `GET /catalog/cards` avec `finish` et `sort` envoyés à Core | Numéro de collection : formes « tapée » et « sans zéros initiaux » demandées à Core, puis comparaison normalisée; `printedTotal` masqué |
| Extensions, Pokémon | `GET /sets?name=&sort=`, `GET /pokemon?name=&nationalPokedexNumber=` | Plus aucune lecture complète du catalogue; vrais noms d’espèces, extensions sans carte et dates de sortie |
| Scan | `GET /catalog/cards/match` | Aucune (classement serveur) |
| Possessions, rayons, résumé | `/collection/items`, `GET /collection/sets`, `GET /collection/summary` | Plus de projection complète : pagination par extension et totaux du serveur |
| Photos, couverture | `PUT/DELETE /collection/items/{id}/photo`, `PUT /collection/items/{id}/cover` | `photoUrl` ramené sur l’URL Core de l’app (voir écarts) |
| Export, import, statistiques | `GET /collection/export`, `POST /collection/imports/preview` et `/{id}/confirm`, `GET /collection/statistics` | Aucune |
| Valeur de la collection | `GET /collection/valuation` | Aucune; prix réels TCGplayer (USD) quand catalog-sync les a écrits |
| Classeurs | Lectures v2 (`X-PokeLedger-Binders-Version: 2`), `PUT /binders/{id}/order`, écritures v0.1.0 | Révision comparée par une relecture juste avant chaque écriture; refus `ALREADY_IN_BINDER` d’une possession déjà placée |
| Objectifs, wishlist, manquantes | `/goals`, `/goals/{id}?sort=number`, `/goals/missing` | Progression de base du serveur; secrètes automatiques complétées côté Android (voir décision du 20 novembre) |
| Historique | `GET /history/events` par curseur, y compris `type=import` | Aucune; un compte neuf voit son vrai historique (vide au départ) |
| Profil, avatar, recherche, classeurs d’amis | `/profiles/me`, `/profiles/me/avatar`, `/profiles?username=`, `/profiles/{id}/binders[/{binderId}]` | Chemin relatif des photos d’un classeur d’ami résolu sur l’URL Core, session envoyée à cette route seulement |
| Amis, offres, propositions, contact | `/friend-requests`, `/friends`, `/trade-offers`, `/trade-proposals` | Aucune |

Code touché : `CoreV1CatalogApi` (extensions, Pokémon, filtres), `CoreV1InventoryApi` (rayons, résumé),
`CoreV1BindersApi` réécrit sur `CoreBinderRoutes` (plus d’état simulé de couleur ni de révision), `PrivatePhotoInterceptor.onCore`
et `photoUrlOf`, `SocialRepositoryImpl` (photos partagées), `BindersModule`, `gradle.properties`, README.

### Écarts backend v0.2.0-preview à suivre

**Demande de classement du scan (PO, 20 novembre 2026)** : pour `GET /catalog/cards/match`, nous souhaitons
que le backend croise le **nom lu et le numéro de collection lu** pour trier les candidats et placer la carte la
plus probable en premier. Il s'agit du numéro imprimé de la carte (par exemple `025/165`), pas du numéro Pokédex.
Une concordance sur les deux critères doit passer avant une concordance sur un seul; les lectures partielles ou
imparfaites doivent encore permettre des suggestions, avec un classement moins favorable. Les zéros initiaux
ne doivent pas pénaliser une correspondance (`025` et `25`). Le but est de se rapprocher autant que possible de
la bonne impression de la carte, sans présenter un candidat comme certain ni supprimer la confirmation de
l'utilisateur. Demande à vérifier avec le backend : ce paragraphe ne certifie pas que ce classement est déjà livré.

Chaque point demande une modification backend; les adaptations Android correspondantes sont à retirer une fois corrigé.

1. **Classeurs** : `POST`/`PUT /binders` et `POST`/`DELETE /binders/{id}/items` ignorent `expectedRevision` (un
   `PUT /binders/{id}` qui le contient répond 400) et répondent encore les formes v0.1.0 (identifiant numérique, lien).
   Android relit la révision (lecture v2) juste avant d’écrire : la fenêtre de perte de mise à jour est réduite, pas fermée.
   Lier deux fois la même possession est accepté sans changement par Core; le contrat refuse (`ALREADY_IN_BINDER`) et
   Android le fait à partir de la même relecture. Le détail v2 envoie toujours `cover: false` dans ses possessions.
2. **`printedTotal`** (cartes et `GET /sets`) : depuis P2A26E1-192 (Core PR #69, `develop`), Core renvoie toujours
   `null`, faute de source fiable pour le total imprimé hors secrètes. `GET /sets` ajoute `total`, le total général
   du fournisseur (secrètes comprises), que l'application n'affiche pas. Le dénominateur reste donc absent; il reste
   à stocker et renvoyer un vrai total imprimé (voir « Numéros imprimés et scan »).
3. **Numéro de collection** comparé tel que stocké : « 1 » ne trouve pas « 001 ». Android demande seulement la forme
   tapée et la forme sans zéros initiaux. Une normalisation côté Core est attendue.
4. **`photoUrl`** est une URL absolue construite avec `CORE_PUBLIC_URL` (défaut de l’infra :
   `http://10.0.2.2:3000`), donc inaccessible d’un téléphone qui joint Core autrement. Les photos des classeurs d’amis sont
   des chemins relatifs. Android ramène les deux routes privées de photo sur sa propre URL Core (requête conservée);
   toute autre URL est laissée telle quelle et ne reçoit jamais la session.
5. **Mot de passe oublié** : l’envoi du code exige un SMTP (`AUTH_MAIL_*`, `AUTH_SMTP_*`) que l’infra ne configure pas.
   La pile répond 202 mais aucun courriel ne part : le parcours ne peut pas être terminé de bout en bout dans la pile.
6. **Prix** : `catalog.card_prices` n’est écrite que par une synchro ou un `verify`. Sans nouvelle synchro complète,
   toutes les lignes ont `missingReason: "unknown"` et le total est `null` (affichage honnête « prix inconnu »).
7. **Catalogue partiel** : les dix extensions refusées (`incomplete_set`) restent à corriger dans catalog-sync.
8. **Sans route** : échange physique terminé (N3.10), suppression de compte (A5), préférences thème/langue sur le
   compte, marqueur `scanned` (N4.3, non envoyé par Android).
9. **`GET /binders?cardId=`** ne renvoie que les classeurs qui contiennent déjà la carte; le contrat les liste tous,
   avec `possessionIds` limité à la carte. Android fait deux lectures et les fusionne (sans cela, « Ajouter à un
   classeur » disait « Aucun classeur »).
10. **Tri Lignée** : le nom de base retire les suffixes (`V`, `VMAX`, `ex`…); « Eevee VMAX » évolue de « Eevee V »
    devient donc « eevee → eevee », une boucle, et toute la lignée d’Évoli (et des autres espèces dans ce cas, 305
    cartes en base) est classée « inconnue » (`coverage.known = 0` pour Eevee + Vaporeon). Ignorer les arêtes d’une
    espèce vers elle-même dans `lineageKeys` (`src/binders/binder-view.ts`).
11. **Prix** : `POST /catalog/verify` d’une carte déjà présente répond `found` sans interroger Cardex, donc sans écrire
    `catalog.card_prices`; seule une synchro les écrit. Le CHANGELOG annonce une écriture « par la synchro et par
    `verify` ».

### Revalidation sur le Galaxy — 25 novembre 2026 (P2A26E1-185, P2A26E1-186)

Revalidation des correctifs des 19 et 20 novembre, dont plusieurs n'avaient été vérifiés qu'en JVM.
La validation n'a d'abord demandé aucun changement de code. Les écarts qu'elle a relevés sont corrigés plus bas,
dans « Corrections du 25 novembre ».

**Versions vérifiées.** APK debug **0.3.0** (`versionCode 3`), commit `e0e6478` (fusion de `codex/release-0.3.0`),
construit avec `-Ppokeledger.authBaseUrl=http://localhost:13001/` et `-Ppokeledger.coreBaseUrl=http://localhost:13000/`.
Backend : pile isolée `pokeledger-frontend-v020`, construite sur **`v0.2.0-preview`** (dernier tag d'Auth, de Core et
de catalog-sync au 25 novembre), jointe par `adb reverse`. Téléphone : Galaxy S25 Ultra (SM-S938W, Android 17).
Compte : le compte de test existant, plus un compte de test neuf créé pour la pagination des offres.

**Suites.** `testDebugUnitTest koverVerifyDebug lintDebug ktlintCheck detekt -Ppokeledger.testMocks=true` :
**1 420 tests, 0 échec, 0 erreur, 2 ignorés** (les tests HTTP réels sans URL); ktlint, detekt, Android Lint et
Kover réussis (`BUILD SUCCESSFUL`).

**Méthode.** Pour provoquer des pannes, des réponses lentes ou une page incohérente sans toucher au backend, le
téléphone passait par un proxy local de test placé devant Core (`adb reverse tcp:13000 tcp:13100`). Une seule
vérification (statistiques) a utilisé une pause du conteneur Core. Les écritures ont été contrôlées par requêtes SQL
en lecture sur la base de la pile.

| Critère | Langue | Résultat |
| --- | --- | --- |
| Objectif existant : secrètes du set ajoutées, à part du % principal | EN, FR | ✅ « delta reign » : 0 %, base 0/104, secrètes 0/37 dans leur propre rangée. À l'enregistrement, les 37 secrètes sont persistées (141 cibles en base, 104 avant). |
| Cibles explicites conservées | EN | ✅ Heracross passé à quantité 2 et priorité Haute : relu `me6-1:2:high` après l'enregistrement, sans être écrasé par la projection. |
| Secrète d'un autre set retirable, secrète du set protégée | EN | ✅ Pikachu `bw1-115` (Rare Secret) : « Remove » présent avant et après persistance, puis retrait enregistré (secrètes 38 → 37). Une secrète du set (Zinnia's Trust) n'a pas de « Remove ». |
| Nouvel objectif | FR | ✅ Classic Collection (`me55c`) : le `POST /goals` envoie 30 cibles, dont les 3 secrètes; affichage 0/27 et secrètes 0/3. |
| Reprise d'un détail en erreur | EN | ✅ `GET /goals/4` en 503 : les anciennes cartes restent affichées, avec un avertissement et « Try again ». La reprise relit seulement `GET /goals/4`, sans relire la liste. |
| Pagination incohérente rejetée | EN | ✅ Une carte en double dans la page 1 des secrètes : la lecture s'arrête et l'erreur s'affiche, sans progression inventée. |
| Statistiques après erreur | EN | ✅ Les anciens totaux disparaissent au changement de filtre. L'erreur s'affiche avec « Try again »; la reprise garde le filtre « Common ». Changer d'onglet ferme Statistiques. |
| Classeurs : écritures, placement, confirmation de sortie | FR, EN | ✅ Ajouts et retraits confirmés en base, `PUT /binders/13/order` 200. La barre du bas demande une confirmation : « Continuer » garde le placement, « Discard » laisse l'ordre en base inchangé. |
| Réponses tardives entre classeurs | FR | ✅ Pendant un retrait ralenti de 6 s, la boîte « Retrait… » reste modale et bloque le retour. L'autre classeur ouvert ensuite ne reçoit ni message ni contenu étranger. |
| Brouillon d'offre conservé | FR | ✅ Mewtwo ajouté à la proposition, puis « Voir le profil » et retour : le brouillon est intact. |
| Pagination et reprise des offres | FR, EN | ✅ 25 offres (23 créées pour le test) : « Voir la suite » / « Show more » vers la page 2 en 503, puis « Réessayer » / « Try again » relit **page=2**. |
| Recherche de possession (nouvelle offre) | FR | ✅ Avec des réponses ralenties, passer de « Abra » à « Bulb » vide aussitôt les résultats; seuls ceux de « Bulb » s'affichent. |
| Formulaire de publication sur écran court | FR | ✅ `wm size 1080x1150` : « Publier l'offre » est atteignable en défilant. |
| Reprise du tri du catalogue (écran court) | FR | ✅ `GET /sets?sort=release_date_desc` en 503 : les extensions A → Z restent affichées avec l'erreur. « Réessayer » relit avec le tri choisi. |
| Photo et orientations EXIF | FR | ✅ JPEG de test en orientation 2 (miroir) et 5 (transposée) choisis dans la galerie : le recadrage et la photo enregistrée sont à l'endroit. |
| Callback OCR tardif | FR | ✅ Lecture lancée puis écran quitté aussitôt : au retour, aucun résultat ni message, et aucun appel `match`. Témoin sans interruption : « Aucun texte lisible… ». |
| Boutons et libellés | FR, EN | ✅ « Voir le profil » / « View profile » et « Ajouter en ami » / « Add as friend » sur une même ligne; « See my goals » centré sur toute la largeur. Les libellés tiennent sur une ligne. |

**Écarts relevés pendant la validation** (non bloquants, aucun ne touche le backend). Les quatre premiers sont
corrigés plus bas :

1. **Objectifs :** quitter l'éditeur avec la flèche Retour abandonne les changements sans confirmation. La
   confirmation existe seulement pour le placement d'un classeur.
2. **Objectifs :** une carte de **base** d'un objectif d'extension propose « Remove ». Un toucher dans la zone de
   l'ancien bouton, après la fermeture du clavier, a retiré Heracross sans confirmation (non enregistré).
3. **Libellés FR :**
   - Il manque l'espace avant « ? » dans « Abandonner le placement? » et « Retirer du classeur? ».
   - La forme varie entre « manque 105 » (base) et « 37 exemplaires manquants » (secrètes).
4. **Recherche de possession :** une requête part à chaque touche, sans délai d'attente. Les réponses périmées sont
   bien écartées.
5. **Statistiques :** quand Core ne répond pas du tout (conteneur en pause), l'erreur n'apparaît qu'au délai d'appel,
   environ 60 s. Une erreur HTTP s'affiche tout de suite. **Non modifié** : les délais d'OkHttp
   (`NetworkModule`, 15 s de connexion, 45 s de lecture, 60 s par appel) valent pour toute l'app, y compris l'envoi
   de photos et l'import. Les raccourcir pour cet écran toucherait ces envois.

**Corrections du 25 novembre (Android seulement).**

1. **Sortie de l'éditeur d'objectif :** avec des changements non enregistrés, « ‹ » ou le retour système demande
   « Abandonner les modifications ? » (« Discard your changes? »). « Continuer » garde le formulaire; « Abandonner »
   le ferme sans enregistrer. Sans changement, la sortie reste immédiate. Une suppression refusée ou un doublon
   refusé ne comptent pas comme des changements. Code : `GoalEditorViewModel.requestClose`, `GoalEditorScreen`.
2. **Cartes de base d'un objectif d'extension :** décision de la PO du 25 novembre, elles ne peuvent pas être
   retirées. Désormais, **toute carte de l'extension de l'objectif**, de base ou secrète, n'a pas de bouton de
   retrait, et le ViewModel refuse aussi son retrait (`GoalEditorUiState.isLocked`). Les cartes d'autres
   extensions restent retirables, y compris les secrètes.
3. **Libellés FR :**
   - une espace précède désormais « ? » dans les onze titres et questions qui l'oubliaient, comme le reste de l'app;
   - les secrètes suivent la forme de la base : « Cartes secrètes : 0 sur 37 · manque 37 » (EN : « · 37 missing »).
4. **Recherche de possession :** les résultats précédents s'effacent toujours à la première touche, mais la requête
   n'est envoyée qu'après une pause de 300 ms, la même que les autres recherches de l'app
   (`NewOfferViewModel`, `SEARCH_DEBOUNCE_MILLIS`).

Validation des corrections :
- **Suite complète** (`testDebugUnitTest koverVerifyDebug lintDebug ktlintCheck detekt -Ppokeledger.testMocks=true`) :
  **1 428 tests, 0 échec, 2 ignorés**; ktlint, detekt, Android Lint et Kover réussis. Rejouée sur la branche de
  la PR, basée sur `develop` (`fc2b6d9`) : **1 440 tests, 0 échec, 2 ignorés**, mêmes analyses réussies.
- **Nouveaux tests :**
  - sortie avec ou sans changements, puis « Continuer » et « Abandonner » (ViewModel et écran);
  - cartes de base verrouillées, alors que les cartes d'une autre extension restent retirables (ViewModel et écran);
  - une seule requête pour une saisie rapide de possession.
- **Tests ajustés aux nouveaux libellés :** titres de dialogue avec « ? », et forme des secrètes.

APK reconstruit et réinstallé sur le Galaxy, vérifié en français :
- les progressions affichent « manque 37 » et « manque 3 »;
- Heracross n'a plus « Retirer »;
- une modification puis « ‹ » ouvre la question; « Continuer » reste dans le formulaire;
- un retour système redemande, puis « Abandonner » ferme : la base garde `2 | high`;
- sans modification, la sortie est immédiate;
- le titre du classeur affiche « Retirer du classeur ? »;
- la recherche « Bulb » trouve Bulbasaur.

Preuves : `fixes-full.log`, `fixes-targeted.log`, `fixes-install.log` et les captures `f01` à `f04`.

**Non vérifié :**
- Lecture OCR d'une vraie carte, et photo EXIF prise par la caméra plutôt que par la galerie.
- Pagination des amis, des demandes et de la recherche par pseudo : la base ne compte que 17 profils, et Auth limite
  les inscriptions à 10 par heure. Ces cas sont couverts par les tests JVM.
- Un backend plus récent que `v0.2.0-preview` : aucun tag n'existe.

**Données de test laissées dans la pile isolée :**
- Compte `qa_reval_a9b572` et ses 23 offres.
- Objectif « QA reval classic » et classeur « QA reval B ».
- Pour le compte de test existant :
  - Abra et Bulbasaur dans « eevee »;
  - photo de test sur Abra;
  - Heracross à quantité 2 et priorité Haute dans « delta reign ».

**Preuves** (non versionnées) dans `build/integration-evidence/2026-11-25/` :
- `full-suite.log`, `assemble.log` et `install.log`;
- 42 captures dans `captures/`, préfixées par domaine et par langue. Elles ne montrent que des comptes de test;
- dans `outils/`, le proxy de pannes, le script d'amorçage des offres et le pilote ADB.

### Parcours sur téléphone — 19 novembre 2026

Corrections de la revue statique du 20 novembre : les réponses de sauvegarde/retrait d'un classeur sont ignorées
après l'ouverture d'un autre classeur; les listes Social reprennent la page réellement échouée et repartent à zéro
lors d'un changement de critères; la recherche d'ajout bloque sa pagination dès la saisie et écarte les réponses
d'une recherche précédente. Le recadrage des photos applique aussi les orientations EXIF avec miroir.

Seconde revue : Amis et demandes reprennent aussi la page échouée, y compris après un rafraîchissement. La barre
du bas demande confirmation avant d'abandonner un placement modifié et bloque la sortie pendant son enregistrement.
Consulter le profil du propriétaire d'une offre conserve le brouillon de proposition (quantité et cartes choisies).
Les callbacks OCR et photo portent un identifiant de capture pour écarter ceux d'un scan interrompu. Les actions
« Voir l'offre » et « Ajouter en ami » se partagent toute la largeur de la ligne; « Voir mes objectifs » occupe toute
la largeur de la fiche, avec des libellés centrés.

Validation de cette seconde série : 1 404 tests recensés, aucun échec, 2 tests HTTP réels ignorés sans URL explicite;
ktlint, detekt, Android Lint et seuils Kover réussis. Les parcours JVM couvrent le refus puis la confirmation
d'abandon d'un placement par la barre du bas et le brouillon conservé après consultation d'un profil. Les trois
boutons demandés ont été vérifiés visuellement sur le Galaxy avec l'APK debug réel réinstallé.

Troisième revue : l'éditeur d'objectifs conserve `card.isSecret` dès la sélection d'une carte; une secrète
apparaît immédiatement dans sa section, sans attendre l'enregistrement et la relecture. La règle reste inchangée :
les secrètes d'un objectif d'extension s'ajoutent explicitement et ne comptent pas dans son pourcentage principal.
Les statistiques effacent les anciens totaux quand les filtres changent et montrent toute erreur avec reprise.
Les offres et propositions attendent une identité chargée avant de déterminer les actions du participant;
un échec de profil est affiché au lieu de supposer qu'il s'agit du demandeur. Les lectures d'amis et de demandes
ignorent les réponses antérieures à un rafraîchissement plus récent ou à une action. Enfin, changer d'onglet ferme
Statistiques, comme les autres écrans de Plus. Ces corrections sont uniquement Android, sans changement backend.

Validation de cette troisième série : 43 tests ciblés réussis, puis suite complète de 1 408 tests recensés,
aucun échec, 2 tests HTTP réels ignorés sans URL explicite (1 406 exécutés). `ktlintCheck`, `detekt`, `lintDebug`
et `koverVerifyDebug` réussis, y compris le seuil de récupération. Les nouveaux scénarios couvrent la sélection
d'une secrète, les statistiques après panne, l'identité indisponible puis relue, une réponse d'amis tardive après
retrait et la fermeture des statistiques par la barre du bas. Aucun nouveau contrôle sur téléphone ou serveur réel
pour cette série. Preuves locales : `build/review-fixes-targeted.log` et `build/review-fixes-full.log`.

Quatrième revue : la recherche de possession pour une nouvelle offre efface les résultats et la pagination
précédents dès le changement du texte; une reprise demande la page réellement échouée. Le formulaire de
publication défile pour garder ses commandes accessibles dans une fenêtre courte. Le catalogue garde les
extensions déjà lues pendant un changement de tri, avec un indicateur de chargement, puis affiche l'erreur et
« Réessayer » si la lecture échoue; la reprise utilise le tri choisi. Aucun changement backend.

Validation : 22 tests ciblés réussis, puis suite complète de 1 411 tests recensés (1 409 exécutés,
2 tests HTTP réels ignorés sans URL explicite), aucun échec. `ktlintCheck`, `detekt`, `lintDebug` et
`koverVerifyDebug` réussis, récupération comprise. Le test de publication exerce une fenêtre de 220 dp de haut
et atteint le bouton par défilement; les autres scénarios vérifient la page 1 après une recherche échouée et
la reprise du tri avec les anciennes extensions conservées. Aucun nouveau contrôle sur téléphone ou serveur réel.
Preuves locales : `build/review-fourth-targeted.log` et `build/review-fourth-full.log`.

### Objectifs : erreurs de détail et secrètes automatiques — 20 novembre 2026

Une panne du détail d'un objectif n'est plus ignorée : ses anciennes cartes restent avec un avertissement,
ou un message indique qu'elles n'ont pas pu être chargées. « Réessayer » relit uniquement cet objectif.
Une nouvelle lecture globale invalide les anciennes réponses de détail et de photos; un objectif devenu
introuvable disparaît. Les autres objectifs restent utilisables.

Décision explicite de la PO : inclure **toutes les secrètes automatiquement** dans les objectifs d'extension,
pour les nouveaux et les existants, avec une rangée Manquantes/Acquises distincte et hors du pourcentage principal.
Cette décision remplace l'ajout uniquement manuel décrit plus haut. **Backend inchangé**, à la demande de la PO.
`SetGoalSecrets` lit toutes les pages du catalogue filtré par extension et `secret=true`; les secrètes qui
manquent aux cibles sont complétées avec les quantités de l'inventaire de cette extension, toutes finitions
additionnées. Une lecture incomplète ou incohérente échoue explicitement. Le pourcentage de base reste celui
de Core; la progression séparée porte sur toutes les secrètes affichées. Aucun nom ni classement secret inventé.

La création envoie les secrètes dans les `targets` du `POST /goals` existant. Pour les anciens objectifs,
la lecture n'écrit rien : les nouvelles cibles (quantité 1, priorité Moyenne) sont une projection Android,
conservant les cibles explicites. Elles sont persistées au prochain « Enregistrer » par le `PATCH` existant.
Avant cet enregistrement, les autres clients et le filtre serveur de wishlist ne connaissent pas ces cibles
supplémentaires. Aucun service backend, schéma de données ou déploiement modifié.

Validation : 192 tests ciblés réussis, puis 1 417 tests recensés dans la suite complète (1 415 exécutés,
2 tests HTTP réels ignorés sans URL explicite), aucun échec. `ktlintCheck`, `detekt`, `lintDebug` et
`koverVerifyDebug` réussis, récupération comprise. Tests de reprise ciblée, avertissement des détails anciens,
secrètes séparées, quantités de finitions additionnées et cibles explicites dans le POST existant.
APK debug normal installé sur le Galaxy : les objectifs existants « champion » et « delta reign » affichent
respectivement 7 et 37 secrètes, avec les pourcentages principaux conservés à 0 % et 2 %. Captures vérifiées
`goals-secrets-visible-s.png` et `goals-secrets-delta-s.png` dans le dossier temporaire des vérifications téléphone.
Preuves locales : `build/goals-secrets-targeted.log`, `build/goals-secrets-full.log`, `build/goals-secrets-install.log`.

Revue suivante des objectifs : la protection contre le retrait compare aussi l'extension de la carte à celle
de l'objectif. Une secrète d'une autre extension ajoutée manuellement reste donc retirable; la même règle
commande le bouton et la validation du formulaire. La reprise d'un détail actualise la progression principale
si le serveur la fournit, en plus de celle des secrètes; sans ce champ, le résumé serveur reste la référence.
La lecture des secrètes refuse désormais les identifiants répétés et tout écart entre le nombre de cartes
réellement lues et le total annoncé, même si ce total n'a pas changé entre deux pages.

Validation de cette reprise : 83 tests ciblés réussis, puis 1 420 tests recensés (1 418 exécutés,
2 tests HTTP réels ignorés sans URL explicite), aucun échec. `ktlintCheck`, `detekt`, `lintDebug` et
`koverVerifyDebug` réussis, récupération comprise. Régressions couvertes : retrait d'une secrète d'une autre
extension et protection de celles du set choisi (ViewModel et interface), progression serveur actualisée après
reprise ciblée, pagination complète sur deux pages et refus des doublons ou d'une dernière page incomplète.
Aucune intervention backend ni nouvelle vérification mobile. Preuves :
`build/goals-review-followup-targeted.log` et `build/goals-review-followup-full.log`.

Reprise du 20 novembre : harmonisation des boutons secondaires et de retrait, libellés adaptés sur une ligne,
titres stabilisés et choix des finitions répartis sans couper les noms. Captures revues pour Collection, fiches,
photos, Social, connexion, récupération, inscription, valeur et statistiques; nouvelles vérifications sur le Galaxy
pour Doubles, classeurs, catalogue, objectifs, historique, profil, réglages et thème. Collection et réglages également
vérifiés en anglais. Ajout d'un Eevee holo après 8 s d'inactivité : 3 → 4; modification après une nouvelle pause de
8 s : 4 → 3, sans erreur réseau. La quantité initiale du compte de test est restaurée. Le classeur « Pause » et
l'offre du précédent essai sont présents en base. Ces observations ne garantissent pas l'absence d'erreur réseau
dans toutes les conditions. Validation locale finale : 1 395 tests recensés, aucun échec, 2 tests HTTP réels ignorés
sans leurs URL explicites; ktlint, detekt, Android Lint et seuils Kover réussis.

Galaxy S25 Ultra (SM-S938W, Android 17), APK debug de cette branche, pile isolée v0.2.0 par `adb reverse`, deux
comptes de test neufs (A et B) plus un compte existant migré depuis la base v0.1.0. Parcouru en français et en anglais :
connexion refusée, mot de passe oublié (demande 202, code refusé `INVALID_CODE`), inscription et connexion
automatique, catalogue (extensions datées, recherche, filtres Finition et Pokémon), fiche, ajout cumulatif, photo
(galerie, recadrage, envoi, affichage privé), couverture, modification avec fusion de finitions, retrait confirmé qui
nomme le classeur, Doubles, classeur (création en couleur, ajout, une entrée par carte, tris, glisser puis
enregistrement atomique, renommage/couleur, suppression), objectif d’extension (progression du serveur, cibles par
numéro, suppression), export et import CSV (aperçu, confirmation, une ligne d’historique), historique, statistiques,
valeur (sans prix), profil (visibilité, message de contact, avatar), recherche par pseudo, demande d’ami acceptée, offre
visible par l’ami, proposition, acceptation et contact, retrait de l’offre, scan (lecture sans carte : message propre).

Défauts trouvés et corrigés dans la branche :

- **Écritures après une pause** : « Impossible de joindre le serveur » sur la connexion après une déconnexion, et sur un
  ajout. Node ferme une connexion inactive après 5 s, OkHttp la gardait 5 min et les écritures ne sont jamais rejouées.
  Le pool garde désormais les connexions inactives 4 s au plus (`NetworkModule`); reproduit 3 fois sur 3 avant, 0 sur 3
  après.
- « Ajouter à un classeur » sans aucun classeur proposé (écart 9).
- Total imprimé de Core affiché hors du catalogue (« 51/64 » dans une offre) : ignoré dans `CatalogMappers` dès que le
  catalogue est réel.
- Confirmation « Proposition envoyée » cachée sous la barre du bas : le retour d’une action d’offre est ramené à l’écran.
- Offre retirée encore affichée « Active » : l’état suit la réponse de Core.
- Pluriels : statistiques par rareté, aperçu et bilan d’import, confirmation de retrait d’un seul exemplaire.
- Rareté non traduite dans l’écran d’ajout; texte d’inventaire vide qui proposait une saisie « à la main » (retirée par
  la PO); consigne de placement qui parlait encore de la poignée ≡ retirée.

Après ces corrections : suite JVM en mode CI **1 395 tests, aucun échec**, deux tests ignorés (les tests réels sans
URL), `koverVerifyDebug`, `lintDebug`, `ktlintCheck`, `detekt` réussis; les deux tests réels réussissent contre la pile
isolée (après redémarrage du seul conteneur Auth, dont la limite de 10 inscriptions par heure et par IP était atteinte).

Non vérifié : scan d’une vraie carte (OCR et correspondances), prix réels, avatar envoyé depuis la caméra, refus ou
annulation d’une proposition, conflit de révision provoqué depuis deux téléphones.
Améliorations possibles, non faites : la puce Pokémon affiche « #133 » alors que `GET /pokemon` fournit le nom; la fiche
d’une offre propose « Ajouter en ami » même entre amis (le refus est expliqué).

### Vérifications du 19 novembre 2026

Pile isolée Docker `pokeledger-frontend-v020` (Core `http://localhost:13000/`, Auth `http://localhost:13001/`),
construite depuis les archives des tags `v0.2.0-preview`, avec une **copie** du volume de la pile v0.1.0 (21 280 cartes)
migrée par les migrations 0.2.0; l’ancienne pile et son volume ne sont pas modifiés. `CORE_PUBLIC_URL` y vaut
`http://localhost:13000`.

- Requêtes HTTP réelles (curl) sur chaque route du tableau : formes conformes aux DTO Android; `PUT /binders/{id}/order`
  avec une révision dépassée → 409; `PUT /binders/{id}` avec `expectedRevision` → 400 (d’où l’écart 1).
- `CoreV1LiveIntegrationTest` (parcours catalogue, inventaire, classeurs v2, ordre atomique, fusion, retrait) et le
  nouveau `CoreV02LiveContractsTest` (récupération, extensions, Pokémon, scan, rayons, résumé, photo, couverture,
  export, statistiques, import, valeur, objectifs, historique, profil, recherche, classeurs d’amis, offres,
  propositions) réussissent contre cette pile, avec `POKELEDGER_LIVE_CORE_URL` et `POKELEDGER_LIVE_AUTH_URL`.
- Suite JVM complète en mode CI (`-Ppokeledger.testMocks=true`) : 1 393 tests, aucun échec, deux tests ignorés (les
  deux tests réels, sans URL de pile); `koverVerifyDebug`, `lintDebug`, `ktlintCheck` et `detekt` réussis.
- **Non vérifié** : parcours sur téléphone (APK debug et `BackendMainInstrumentedTest`), envoi réel d’un code de
  récupération, prix réels, deux comptes amis échangeant une proposition de bout en bout.

---

## Historique — backend main / v0.1.0

Références distantes vérifiées le 12 novembre 2026. Aucun code de `develop` ou de branche de fonctionnalité n’est utilisé.

## Lecture rapide — debug normal au 13 novembre 2026

| Fonction | État effectif | Routes ou adaptation |
| --- | --- | --- |
| Inscription, connexion, session, déconnexion | Réel, Auth | `POST /auth/register`, `/auth/login`, `/auth/refresh`, `/auth/logout` |
| Catalogue et fiche | Réel, Core | `GET /catalog/cards`, `GET /catalog/cards/{id}` |
| Ajout hors catalogue | Retiré du frontend | Décision de la PO du 13 novembre 2026; anciennes possessions conservées |
| Possessions, quantités, finitions, retrait | Réel, Core | `GET`, `POST /collection/items`; `PATCH`, `DELETE /collection/items/{id}` |
| Extensions, rayons, totaux et doubles | Projections de données réelles | Toutes les pages nécessaires; les doubles de chaque possession viennent de Core. Aucune route `/sets`, `/collection/sets` ou `/collection/summary` prétendue livrée |
| Classeurs | Réel avec adaptations Android | CRUD `/binders`; liens `/binders/{id}/items`; positions unitaires et tris projetés, sauvegarde non atomique. Couleur, révision et unicité par carte (O3/N1) simulées sur le téléphone : un conflit n’est détecté qu’entre changements du même téléphone |
| Correspondances après OCR | Simulé sur catalogue réel par défaut; réel avec `pokeledger.mock.scan=false` | Simulation : recherche Core par mots du nom et numéro Pokédex, classement du mock. Réel : `GET /catalog/cards/match` de Core (sur `develop` de Core, pas encore sur `main`) |
| Objectifs, wishlist, progression | Simulés avec quantités réelles | État local du mock par compte; relecture Core avant calcul; aucune route d’objectifs livrée |
| Historique | Simulé, vide honnête | Un compte sans événement voit une liste vide (A2, choix de la PO), sans exemples ni mention de démonstration; aucune lecture `/history/events` réelle |
| Photos et couverture | Simulées sur ce téléphone | Fichiers privés locaux liés au compte et aux possessions réelles; aucun envoi de photo à Core |
| Export CSV | Simulé depuis inventaire réel | Relecture complète puis génération locale; aucune route d’export livrée |
| Mot de passe oublié | Parcours simulé | Ne réinitialise aucun compte Auth réel |
| Profil (N3.1–N3.2) | Simulé | `GET/PATCH /profiles/me`, `GET /profiles/{id}` proposés sur Core; [profile-contract.md](../api/profile-contract.md) |
| Amis et échanges (N3.3–N3.9) | Simulés, stock réel relu | [trades-contract.md](../api/trades-contract.md); aucune modification de stock par un échange |
| Social : recherche par pseudo, nom affiché, avatar, classeurs d’amis | Simulés (`pokeledger.mock.profile`) | `GET /profiles?username=`, `GET /profiles/{id}/binders[/{binderId}]`, `PUT/DELETE /profiles/me/avatar` proposés sur Core; [social-contract.md](../api/social-contract.md). Avec Core réel, les classeurs d’autres comptes restent une démonstration locale |
| Import CSV et statistiques (N2) | Simulés, stock réel relu et écrit par `POST /collection/items` | [collection-tools-contract.md](../api/collection-tools-contract.md); import non atomique tant que Core n’a pas N2.2 |
| Langue FR/EN (A4) | Local au téléphone | Aucune API; `LocaleManager` dès Android 13 |
| Estimation de valeur | Prix fictifs sur possessions réelles | Plus › Valeur de la collection; source/date, inconnus exclus du total; aucune route de prix livrée ([contrat proposé](../api/valuation-contract.md)) |

Les réglages et les limites de release sont détaillés plus bas. Le mode `-Ppokeledger.testMocks=true` est réservé aux tests de parcours/CI; ce n’est pas le build utilisé pour les mesures Galaxy.

| Dépôt | Commit de main, tag v0.1.0 |
| --- | --- |
| Auth | `0e5aef6906ce1700a1aaa31c729e9000e1aeff93` |
| Core | `25d1572ef6dc368665729f024c8e41a7dc314082` |
| catalog-sync | `64daa49c00d1495e59aa99158f45e3a432249044` |
| infra | `7a5ad94f64993a3fc4d6ad4ee38b1f9cdeb5617b` |

## Branché sur les routes livrées

- Auth : inscription, connexion par courriel ou username, renouvellement, déconnexion. Contrat inchangé.
- Catalogue : `GET /catalog/cards` et `GET /catalog/cards/{id}`. Les anciens chemins `/cards` ne sont plus utilisés.
- Inventaire : lecture paginée, filtres disponibles, ajout cumulatif, modification quantité/finition, retrait. Les quantités et les doubles par possession viennent toujours de Core.
- Ajout hors catalogue supprimé : aucun appel de vérification ni de création personnelle; ajout depuis le catalogue uniquement.
- Classeurs : tableaux et identifiants numériques de v0.1.0 convertis à la frontière data; renommage par `PUT`, liens par `/binders/{id}/items`, retrait et déplacement par identifiant de possession, distinct de l’identifiant du lien. Les confirmations existantes et les quantités restent inchangées. Core impose `complete` à la création : `false` est envoyé à la demande explicite de la PO; le renommage ne change pas ce champ.
- Placement : positions 0-based côté Core, 1-based dans le contrat Android. Contrôle de la liste avant les déplacements; une erreur après un envoi déclenche un avertissement de sauvegarde potentiellement partielle et une relecture. Une sauvegarde atomique n’est pas promise.

## Adaptations temporaires autorisées côté frontend

Les écrans, les composants, les couleurs et la navigation sont conservés. Le formulaire hors catalogue et ses contrats Android sont supprimés.

- Extensions du catalogue : déduites de toutes les pages des cartes réelles. Une extension sans carte n’est pas accessible par ce contournement.
- Pokémon : saisie directe du numéro national dans Collection et Catalogue, avec validation et confirmation. Ces écrans ne lisent plus le catalogue complet pour proposer une liste de Pokémon. Aucun nom d’espèce n’est inventé à partir du nom d’une impression.
- Filtre de finition et comparaison normalisée du numéro de collection : appliqués après lecture de toutes les pages des candidats, avant la pagination affichée. Aucun paramètre inconnu n’est envoyé à Core.
- Inventaire par extension et résumés : calculés à partir de toutes les possessions correspondant aux filtres, jamais seulement des pages affichées. Le résumé additionne le champ `duplicates` fourni par Core.
- Tris des classeurs : réutilisent les règles de tri existantes d’Android, sur les possessions relues de Core. La lignée utilise exclusivement les données `evolvesFrom` disponibles.
- Les agrégations arrêtent leur lecture si une page échoue ou si le compte change; aucun résultat partiel n’est présenté comme complet. La pagination par numéro de page de Core ne garantit pas un instantané pendant des modifications concurrentes.

Les lecteurs d'extensions, de Pokémon (si un autre parcours le demande) et de correspondances du scan partagent désormais un instantané **en mémoire seulement, 30 secondes**, lié à la session. Un verrou partage les lectures concurrentes; seules les lectures complètes réussies entrent dans cet instantané. Les relectures forcées invalident cet instantané. Une génération empêche une lecture commencée avant cette invalidation de réactiver un instantané périmé. Les pages d’une recherche globale par finition ou numéro réutilisent aussi cet instantané complet; les autres critères restent envoyés au serveur. Les objectifs simulés forcent toujours leur relecture avant le calcul; cet instantané n'est ni un mode hors ligne ni un cache persistant de collection.

Le transport borne l'attente (connexion 15 s, lecture 45 s, appel HTTP 60 s). Les GET peuvent reprendre une connexion interrompue; les écritures gardent `retryOnConnectionFailure(false)` afin de ne pas doubler un ajout dont la réponse serait perdue. Ces limites s'appliquent à chaque appel HTTP, pas à toute une agrégation de 213 pages. Un rond accompagne les attentes, les listes restent présentes et les échecs conservent leur reprise.

Ces adaptations peuvent charger le catalogue ou l’inventaire entier et multiplier les requêtes. Elles ne remplacent pas les routes serveur manquantes pour les volumes cibles (10 000 cartes). Aucun cache de collection ne devient un mode hors ligne. Les appels Core capturent leur session avant la file réseau; les réponses tardives et les agrégations interrompues par un changement de session ne remplissent pas les données simulées d’un autre compte. Une catégorie absente est affichée « Non renseignée », sans inventer Pokémon.

## Fonctions conservées en simulation

- Correspondances du scan : algorithme du mock existant, appliqué aux cartes réelles du catalogue pour que le candidat choisi puisse être ajouté. CameraX et l’OCR restent ceux du frontend. Core a livré `GET /catalog/cards/match` sur `develop` (pas encore sur `main`) : l’application l’appelle quand `pokeledger.mock.scan=false`; la simulation reste le défaut jusqu’à sa livraison sur `main`.
- Objectifs/wishlist et progression : stockage et règles du mock. Les formulaires utilisent les identifiants réels et relisent les quantités réelles avant le calcul simulé. La règle provisoire de classification des secrètes du mock n’est pas présentée comme un contrat backend.
- Historique : mock; pas de reconstruction d’un historique serveur à partir des lectures courantes.
- Photos et couverture : simulation locale rattachée aux identifiants réels du compte. Les fichiers restent sur ce téléphone, jamais envoyés au backend; ils ne suivent pas le compte sur un autre appareil. Une possession est revérifiée avant une modification de photo simulée.
- Export : génération simulée existante, après relecture complète de l’inventaire réel; aucune route d’export n’est prétendue disponible.
- Mot de passe oublié : mock indépendant d’Auth. **Il ne peut pas changer le mot de passe d’un compte Auth réel.** Les comptes de démonstration de MockServer restent séparés des comptes distants.

Interrupteurs debug : `pokeledger.mock.auth/catalog/inventory/binders=false`; `pokeledger.mock.goals/history/recovery/photos/scan/export/profile/trades/import/valuation=true`. Les interrupteurs supplémentaires évitent de désactiver la récupération simulée en branchant Auth, ou les photos simulées en branchant l’inventaire. En release, tous les mocks restent forcés à false : les fonctionnalités non livrées ne sont pas rendues réelles pour autant; une release complète reste dépendante de ces livraisons.

Les routes administrateur de synchronisation sont livrées mais restent hors périmètre : aucun nouvel écran administrateur, à la demande explicite de la PO. Les parcours existants seulement sont branchés.

## Besoins backend à suivre

1. `GET /sets`, `GET /pokemon` (numéro et vrai nom d’espèce), inventaire par pages d’extensions et résumés filtrés : éviter les lectures complètes et inclure les extensions sans carte.
2. Filtre catalogue `finish`, normalisation des numéros et pertinence de la recherche, pour garder le comportement sans filtrage complet local.
3. Classeurs : clarifier ou rendre facultatif le champ `complete`, absent du modèle frontend; résumés avec nombre de possessions et liens d’une carte, projections de possession normalisées et tris serveur; sauvegarde atomique de l’ordre avec détection des conflits. Les écritures unitaires actuelles peuvent être partielles ou concurrencées.
4. Création de carte personnelle retirée du périmètre frontend par la PO.
5. Routes de photos protégées et couverture, y compris lecture d’images autorisée au propriétaire (le chargeur public actuel n’envoie aucun jeton aux domaines d’images).
6. `GET /catalog/cards/match` (sur `develop` de Core, à livrer sur `main`), objectifs/wishlist/progression, historique, export, récupération de mot de passe : garder les simulations jusqu’à livraison sur main et validation des contrats.
7. Exposer la classification des secrètes sans la déduire de la rareté côté frontend.
8. Infra v0.1.0 : `postgres/init/01-init.sh` contient des fins de ligne CRLF dans le commit livré; un lancement depuis une copie Windows exécutable échoue avec `env: bash\r: No such file or directory`. Les scripts de la copie de test sont normalisés en LF, sans modifier les dépôts backend. À corriger dans la release infra et ses règles de fins de ligne.
9. Synchronisation Cardex : le passage complet du 13 novembre 2026 refuse dix extensions avec `incomplete_set`, car leurs listes contiennent plus de cartes que leurs champs `total`. Les totaux annoncés donnent 21 159 cartes; les listes donnent 21 280 cartes. Extensions concernées : `xy7`, `smp`, `tk-sm-l`, `tk-sm-r`, `sm10`, `sm11`, `swshp`, `svp`, `sve`, `mep`. Faire évoluer le contrôle de complétude pour distinguer une liste réellement tronquée d’un total d’extension incohérent, en validant la pagination, les identifiants uniques et les détails. Ne pas simplement supprimer cette protection ni prendre le nombre de cartes reçues comme preuve de complétude. Prévoir un diagnostic exploitable et une reprise; garder les possessions existantes. Le contournement local utilise les jobs `verify` par identifiant déjà livrés, sans modifier les sources backend ni transformer le rapport `partial` en succès.

### Bilan final Cardex — 13 novembre 2026

L'import est **complet : 21 280 cartes officielles dans 198 extensions**. Les métadonnées du fournisseur annonçaient 21 159 cartes. Le passage complet initial conserve son verdict honnête `partial` (19 710 cartes, 188 extensions); les 1 570 cartes des dix extensions refusées ont ensuite toutes reçu `found` par les jobs `verify {type: card, id}` déjà livrés. Aucun code backend ni rapport initial n'a été modifié, aucun ajout direct en base. Il n'est pas nécessaire de relancer l'import complet.

La vérification finale authentifiée des **213 pages Core** a pris 1 962 ms (moyenne 9 ms/page, maximum 17 ms) et a trouvé 21 282 identifiants uniques : 21 280 cartes officielles et deux fixtures. Parmi les cartes officielles, 21 239 ont une image; les 41 autres gardent le cadre neutre. Les deux fixtures et leur extension restent distinctes du catalogue Cardex; elles ne sont pas supprimées car des possessions de test les référencent.

### Catalogue à la demande — amélioration backend reportée

Décision de la PO du 13 novembre 2026 : conserver le backend livré et terminer l’import Cardex pour l’intégration actuelle; traiter le chargement à la demande dans une tâche backend ultérieure. Aucun changement de cette architecture n’est inclus ici.

Problème : la pagination actuelle de `GET /catalog/cards` porte seulement sur les cartes déjà importées dans PostgreSQL. Elle ne cherche pas les cartes encore absentes auprès de Cardex. De plus, les contournements Android pour les extensions, les Pokémon et certains filtres relisent toutes les pages avant d’afficher leur résultat.

Amélioration à réaliser : permettre au backend de récupérer auprès de Cardex les informations nécessaires à la recherche ou à l’extension demandée, par pages, puis de les conserver en cache. Le téléphone continue à parler uniquement à Core; la clé et les appels Cardex restent côté serveur. Livrer aussi les listes d’extensions et de Pokémon ainsi que les filtres serveur manquants pour supprimer les lectures complètes côté Android.

Critères attendus :

- Ouvrir le catalogue, choisir une extension ou afficher la page suivante ne nécessite ni l’import complet préalable ni le téléchargement de toutes les cartes par le téléphone.
- La recherche reste complète par rapport au catalogue du fournisseur, même si son cache local est partiel; pagination, filtres et totaux décrivent le même ensemble de résultats.
- Les résultats déjà en cache sont réutilisés. Définir la fraîcheur du cache, sa mise à jour, la gestion des requêtes identiques simultanées et le rôle éventuel de la synchronisation en arrière-plan.
- Respecter les limites et indisponibilités de Cardex; une réponse incomplète ou une erreur fournisseur ne devient jamais « aucune carte trouvée » ou un verdict d’absence.
- Conserver les identifiants des cartes déjà possédées, les possessions et les cartes personnelles; préserver le rendu et la navigation du frontend.

Les capacités de recherche et de pagination de Cardex devront être validées lors de cette tâche avant de fixer le contrat. Le maintien éventuel d’un catalogue miroir complet en arrière-plan reste à trancher avec cette conception.

## Vérifications

### Validation finale de la latence — 13 novembre 2026

Le parcours opt-in `BackendMainInstrumentedTest` réussit sur le Galaxy S25 Ultra, Android 17, en **20,188 s**, avec l’APK debug normal et un nouveau compte Auth réel. Il vérifie inscription, ajout de deux exemplaires, Doubles non vide, création/ouverture d’un classeur vide, exemples d’historique, recherche de candidats réelle avec classement simulé, pagination catalogue de 20 cartes et objectif de trois exemplaires (deux acquis). Aucun défilement n’est effectué dans une boucle d’attente.

| Action | Temps observé sur le dernier parcours |
| --- | ---: |
| Extensions du catalogue, première ouverture avec recherche | 4 529 ms |
| Doubles, une carte en double et son résumé | 218 ms |
| Liste de classeurs vide | 158 ms |
| Ouverture d’un classeur vide | 265 ms |
| Historique simulé avec exemples | 157 ms |
| Candidats « Eevee », Pokédex 133, cache invalidé | 110 ms |
| Page suivante de ces candidats | 6 ms |
| Réouverture d’un objectif non vide avec sa vignette | 313 ms |

Les mesures UI comprennent les interactions et les attentes de rendu du test; le scan mesure uniquement l’appel de recherche depuis le téléphone, **sans photo, OCR ni rendu de la liste**. Elles utilisent une pile locale via ADB, 21 282 cartes de catalogue et un petit inventaire : aucun percentile réseau, test de charge à 10 000 possessions, mesure de classeur rempli sur téléphone ou garantie de moins de 5 s pour le scan complet n’est revendiqué. Les premières ouvertures d’extensions ont varié de 2,8 à 4,53 s pendant cette reprise; les 213 GET demeurent tant que la route dédiée manque.

Les lectures complètes de possessions rejettent aussi les identifiants répétés, même si le total est inchangé. Les photos locales sont appliquées aux éléments reçus sans recalculer leurs doubles; la mise à jour des données simulées indexe les possessions une fois par page au lieu de parcourir toute la liste pour chaque élément. Les photos des cartes acquises dans les objectifs gardent leur cache propre et lisent au plus quatre pages simultanément; un total modifié, une lecture incomplète ou des doublons ne deviennent pas un cache complet.

**78 tests ciblés réussis, aucun échec ni test ignoré**, après ces changements (adaptateurs Core, pagination, objectifs, photos et historique). La lecture de neuf pages de photos prend trois groupes de 100 ms dans le test virtuel, avec quatre appels simultanés au maximum. Ce test n’est pas une mesure réseau.

Preuves locales ignorées : `build/integration-evidence/overnight-galaxy-test3.log`, `overnight-galaxy-timings.log`, `overnight-galaxy-proof/`, `overnight-latency-unit2.log`. L’outil auxiliaire `.test` est désinstallé; l’APK normal reste installé, données conservées.

Après les changements CI : **1 251 tests complets réussis**, aucun échec ni test ignoré, couverture **95,98 %**, récupération **100 %**, analyses vertes, en **4 min 35 s** sur le poste avec 3 Go de tas Gradle et deux workers. Le test HTTP réel était activé. Voir [`docs/quality/ci-performance.md`](../quality/ci-performance.md) pour distinguer ce résultat local du runner distant et de la revue Claude inchangée.

Après les corrections de revue : **1 252 tests complets réussis**, aucun échec ni test ignoré, couverture **95,97 %**, récupération **100 %**, analyses vertes, en **4 min 16 s** avec les mêmes réglages et le test HTTP réel activé. Les erreurs de sérialisation après un déplacement déclenchent aussi l’avertissement de placement potentiellement partiel et la relecture. Les deux traces statiques sont dans [`docs/quality/reviews/`](../quality/reviews/); elles ne prétendent pas avoir exécuté ces tests.

Les tests de contrats `CoreV1AdaptersTest` emploient de vraies requêtes HTTP avec les formes v0.1.0 (pagination complète, erreur d’une page suivante, routes, ids de classeur/lien/possession, absence d’écriture avant confirmation, ordre partiellement sauvegardé).

Les parcours existants avec comptes de démonstration se lancent avec :

```powershell
.\gradlew.bat '-Ppokeledger.testMocks=true' testDebugUnitTest
```

Cette option force uniquement les services de l’APK debug de test en simulation; le build debug normal reste connecté au backend. La CI utilise la même option pour tests et couverture. Ne pas réutiliser l’APK de ce mode pour tester le serveur.

Résultats exécutés :

- Suite JVM/Compose : 1222 tests, aucun échec, aucun test ignoré lors de la vérification finale avec la pile réelle activée. Le test de pile réelle reste ignoré par défaut en CI quand ses URL explicites ne sont pas fournies.
- Couverture globale : environ 96,1 %, au-dessus de 90 %; vérification des classes de récupération à 100 % réussie.
- Parcours HTTP réel : inscription, login par username, refresh, refus sans session, ajouts cumulatifs, doubles, rayons, classeurs, placement, renommage, fusion de finitions, retrait et invalidation du jeton après logout.
- Parcours sur Galaxy S25 Ultra (SM-S938W, Android 17) : inscription et connexion automatique réelles, catalogue, choix de carte et ajout dans la vraie base. Test instrumenté `BackendMainInstrumentedTest`, activé explicitement avec `backendMainIntegration=true`.
- Les deux cartes `integration-eevee` et `integration-vaporeon` et leur extension `integration-set` sont des **fixtures de test sans image**, uniquement dans la pile isolée. Elles ne proviennent pas d’une synchronisation Cardex.
- Cardex réel : la clé correcte est configurée uniquement dans le `.env` ignoré du worker, jamais dans le frontend. Lecture des extensions et des cartes réussie avec le client livré. Le frontend vérifie `Alakazam` de `base1`, reçoit `found`, relit `base1-1` puis l’ajoute réellement. Une carte personnelle au nom unique reçoit `absent`; sa préparation ne crée aucune possession, sa confirmation crée exactement la quantité demandée, sans extension officielle. Le scénario `unavailable` a aussi été vérifié sans création de possession.
- Vérification des numéros : le total après `/` est retiré des critères et du POST local; avant de conclure à l’absence, les formes avec et sans zéros initiaux sont vérifiées si elles diffèrent. Cette adaptation ne remplace pas une normalisation et une vérification cohérentes côté backend.


### Reprise du 13 novembre 2026 — filtres, chargements et téléphone

- Collection et Catalogue : la puce Pokémon ouvre une saisie du numéro national avec validation et application explicite. Ces écrans ne téléchargent plus le catalogue pour proposer une liste Pokémon. Le bouton Extension du Catalogue ouvre une recherche, puis le choix; la liste initiale des extensions reste disponible.
- Les listes restent présentes pendant les relectures et les pages suivantes. Les attentes (métadonnées, résumés, images, recherches, écritures et pagination) montrent un petit rond; les vrais échecs conservent leur message et leur reprise. Les changements P2A26E1-152 de listes et de navigation sont conservés.
- Suite complète : **1 229 tests, aucun échec ni test ignoré**, couverture globale **96,02 %**, vérification de récupération à 100 % réussie. Après le dernier raccordement d'invalidation du cache lors d'une création personnelle : **45 tests ciblés** de transport, adaptateurs et injection réussis. Les analyses finales `lintDebug`, `ktlintCheck` et `detekt` sont vertes.
- APK debug **normal**, Auth/catalogue/inventaire/classeurs réels, construit et installé sur le **SM-S938W, Android 17**. Le parcours instrumenté final réussit en **18,2 s** : inscription réelle, ajout, saisie Pokémon 133, recherche et choix de Jungle, pagination jusqu'à **20 cartes (deux pages de 10)**, puis déconnexion. L'outil de test a été retiré; l'application normale reste installée et ouverte sur la connexion. Aucun commit ni push effectué.

Diagnostic initial, avant la refonte et les lectures par groupes : ouvrir Collection ne déclenche plus la lecture complète du catalogue pour une liste Pokémon inutilisée. Les lectures complètes partagées en mémoire évitent aussi leur répétition entre métadonnées et pages de recherche globale par finition/numéro. Le premier accès aux extensions prenait alors environ **7 à 11 s** observées sur téléphone (8,223 s lors du parcours final), contre la preuve antérieure de **1,962 s** pour les 213 pages API depuis le poste. La mesure téléphone comprend les actions d'ouverture et de recherche; elle ne sépare pas transport, conversion et rendu. Le coût des 213 appels nécessaires demeure tant que la route d'extensions manque. Le chargement à la demande reste reporté, conformément à la décision de la PO. Aucun lien causal avec une connexion périmée du pool n'a été démontré pour l'ancien bandeau réseau; la reprise des GET et l'absence de reprise des écritures sont vérifiées séparément par HTTP.

Mémoire : un relevé pendant l'instrumentation donne environ **265 Mio PSS** (271 089 Kio), avec l'outil de test attaché; ce point de mesure ne constitue pas un profil de fuite ni une mesure release. Aucun plantage applicatif n'a été constaté dans les journaux collectés pendant le parcours final.

Les essais répétés ont atteint la limite Auth locale : **429 `TOO_MANY_REQUESTS`**, dix inscriptions par heure et par IP dans main. Seul le conteneur Auth de la pile isolée a été redémarré pour réinitialiser ce compteur en mémoire; les données, les commits et les sources backend restent conservés. Les premières tentatives de pagination comportaient des attentes de test erronées (20 cartes supposées par page au lieu de 10), puis une boucle de défilement pendant l'attente. Cette boucle a été retirée : le test final attend l'augmentation du nombre de lignes sans déplacer l'écran, puis effectue un seul déplacement.

Preuves locales ignorées sous `build/integration-evidence/` : `resume-full-suite.json`, `resume-targeted-suite.json`, `resume-validated.log`, `resume-cache-validation.log`, `resume-final-analysis.log`, `resume-normal-apk.log`, `resume-galaxy-test.log`, `resume-galaxy-network.log`, `resume-galaxy-memory.txt` et les six captures dans `galaxy-final-success/`. APK : `app/build/outputs/apk/debug/app-debug.apk`, SHA-256 `6309ab9aeadbdd7ff87983474449765184adc4d1c87d3b0bf7794ebb6918dbd3`.

### Refonte du sélecteur et accélération — 13 novembre 2026

À la suite du retour de la PO sur l'ergonomie, le choix d'extension remplace désormais le contenu du Catalogue par un panneau dédié : champ de recherche arrondi identique à celui de l'application, lignes alignées à gauche avec contraste normal, sélection indiquée, bouton Fermer et retour sans modification des critères. Une seule liste est affichée. La liste et le défilement du Catalogue restent conservés à la fermeture. Aucun champ de texte dans une fenêtre de dialogue supplémentaire.

La latence initiale provenait toujours de la reconstruction des extensions à partir des 213 pages du catalogue : l'instantané de 30 secondes ne pouvait pas accélérer une première lecture. Ces lectures complètes se font maintenant par **groupes d'au plus quatre GET simultanés**, après la première page. L'ordre des pages reste conservé. Une page manquante, un total qui change, des identifiants répétés ou un changement de session interrompent la lecture; aucun instantané partiel n'est conservé. Les recherches de Catalogue et Collection ignorent aussi les critères identiques aux critères courants.

Première mesure sur le même Galaxy après ce changement : **2,049 s** entre l'ouverture du Catalogue et le choix d'extension disponible, contre environ **8–11 s** auparavant. Le parcours réel complet passe en **12,695 s**. Ce sont des mesures de parcours, comprenant les interactions du test; elles ne constituent pas un profil CPU ou une garantie de latence réseau. La liste d'extensions côté serveur reste nécessaire pour éviter de transférer toutes les cartes et obtenir un chargement encore plus court. Le backend et l'import complet n'ont pas été modifiés.

Validation de la version finale : **1 235 tests, aucun échec/erreur/test ignoré**, couverture globale **95,99 %**, contrôle de récupération à 100 % et analyses `lintDebug`, `ktlintCheck`, `detekt` réussis. Tests ajoutés pour la concurrence maximale de quatre lectures, l'ordre et la complétude, l'annulation après une erreur ou un changement de session, le rejet des pages invalides et le sélecteur sans double liste. Les preuves de cette reprise sont sous `build/integration-evidence/refactor-*`.

### Chargement des objectifs — 13 novembre 2026

Le mode mixte (objectifs simulés, Core réel) relisait le catalogue entier puis l’inventaire pour la liste et pour chaque vignette d’objectif. Ces lectures persistaient aussi une copie du catalogue dans les préférences du mock. Le correctif prépare les quantités une fois pour la liste et partage cette préparation avec ses détails. Une ouverture de fiche et une nouvelle ouverture de liste relisent les quantités; les changements d’inventaire, de catalogue et de session invalident la préparation. Les métadonnées sont limitées aux cartes ou extensions visées, et réutilisées en mémoire par identifiant. Une liste vide ne fait aucun appel Core.

Les projections de cartes distantes sont maintenant transitoires et les lectures du mock ne sauvegardent plus son état. La migration retire les anciens instantanés distants sans retirer objectifs, photos, comptes ou sessions. Les mutations restent persistées. Le délai artificiel du mock est retiré seulement pour ce mode déjà connecté au réseau. Le chargement des photos acquises garde sa lecture distincte et son cache de cinq minutes dans `OwnedPhotos`.

Validation du correctif : **1 241 tests, zéro échec, zéro test ignoré**, couverture globale **96,00 %**, récupération à 100 %, `lintDebug`, `ktlintCheck` et `detekt` réussis. Les six nouveaux tests HTTP vérifient la lecture unique pour trois objectifs, les métadonnées limitées à une carte manquante, la liste vide sans requête, l’échec de rafraîchissement, le changement de compte et la migration sans perte d’objectif ni de photo.

Sur le Galaxy, l’objectif de test enregistré (une carte ciblée à deux exemplaires, un exemplaire possédé) affiche sa progression et sa vignette en **166 ms après redémarrage du processus**, puis **297 ms à la réouverture**. Le test instrumenté de continuation réussit en **2,05 s**. Ces mesures sur une petite collection ne constituent pas une mesure à 10 000 cartes. La création réelle du compte, de la possession et de l’objectif a été exécutée dans le parcours précédent; deux tentatives de ce parcours ont été interrompues par des erreurs du test (défilement d’un bouton fixe, puis lecture trop précoce de la liste après sauvegarde). Les attentes sont corrigées et ne font aucun défilement en boucle. La continuation réutilise le compte de test et possède son propre interrupteur `backendMainGoalContinuation=true`.

APK debug normal installé, outil de test retiré, application laissée sur la connexion. SHA-256 : `2e72c266a330fd0f4fac01a508a6cab3b54ffd748afc065d37d7f534071f7e7b`. Preuves : `goals-full-final.log`, `goals-full-result.json`, `goals-galaxy-continuation.log`, `goals-galaxy-metrics.log`, captures `goals-galaxy-proof/` sous `build/integration-evidence/`. Le sélecteur arrondi sans liste dupliquée y est aussi capturé. Aucun commit, push ou changement backend.

### Doubles, classeurs, historique et scan — optimisation ciblée

À la demande de la PO, vérification limitée aux composants concernés pour éviter une nouvelle suite complète. Doubles ne télécharge plus les extensions en entrant dans l’onglet : leur lecture commence à l’ouverture du filtre Extension, avec un indicateur et une reprise à la prochaine ouverture en cas d’échec. Les projections de possessions nécessaires aux totaux et aux classeurs lisent toutes leurs pages par groupes d’au plus quatre GET; ordre, contrôle de session, total et taille des pages restent vérifiés. Les compteurs des classeurs utilisent aussi des groupes de quatre; un classeur vide ne télécharge ni inventaire ni catalogue, y compris pour Lignée. Un classeur non vide en Lignée conserve sa lecture des métadonnées complètes.

Le scan ne charge plus le catalogue complet pour classer ses correspondances : les candidats sont l’union des résultats des mots du nom lu et du numéro national lu, puis le même classement nom/numéro/Pokédex est appliqué. Les mots permettent aussi de conserver les noms courts contenus dans le texte OCR. Les doublons entre requêtes sont retirés. Les candidats complets de cette recherche restent en mémoire 30 secondes pour « Plus », liés à la session, au texte et à la révision du catalogue. Aucun changement de moteur OCR ni de route backend.

L’historique **reste simulé**, selon la demande explicite de la PO. Depuis le plan du 13 novembre (A2, choix de la PO), un compte Auth réel sans événement simulé voit un historique vide honnête : plus d’exemples ni de mention « Données de démonstration ». Le délai artificiel de 450 ms est retiré et les lectures ne réenregistrent plus l’état du mock. Les scénarios simulés de panne et de liste vide des comptes mock sont conservés.

Validation ciblée : **128 tests concernés**, dont le test de réutilisation des candidats rejoué après correction de son instance de test; les quatre tests de cette reprise sont verts. `ktlintCheck` et `detekt` réussis. Aucune suite complète ni nouveau parcours instrumenté relancé. APK debug normal construit et installé sur le Galaxy, avec historique simulé. Preuves : `tabs-final-targeted.log`, `tabs-test-recheck.log`, `tabs-normal-apk.log`, `tabs-recheck-result.json` sous `build/integration-evidence/`. Le test de concurrence vérifie neuf pages ordonnées en trois groupes de temps (300 ms virtuelles au lieu de 900 ms séquentielles), quatre requêtes au plus, et le rejet d’un changement de total ou de session; il ne mesure pas la latence réelle du téléphone.

### Accès local préparé

La pile isolée Docker se nomme `pokeledger-frontend-main-lf`; ses sources exportées de main sont dans `build/backend-main-v0.1.0/infra`. Les seuls changements de cette copie sont les fins de ligne des scripts et son `.env` local avec sa clé Cardex non versionnée; aucun dépôt backend n’a été modifié. Cette copie et ses preuves sont ignorées par Git. Un `gradlew clean` supprime cette copie : ne pas l’utiliser comme emplacement de déploiement durable.

Auth écoute sur `http://localhost:13001/`, Core sur `http://localhost:13000/`. Les URL sont configurées dans le `local.properties` non versionné du frontend. Sur téléphone, refaire après une reconnexion ADB :

```powershell
adb reverse tcp:13000 tcp:13000
adb reverse tcp:13001 tcp:13001
```

Créer un compte via l’application : les comptes du mock ne sont pas des comptes Auth réels. Aucun mot de passe de compte de test n’est conservé dans le dépôt.

Pour reprendre cette pile, depuis la copie infra :

```powershell
docker compose -p pokeledger-frontend-main-lf --profile auth --profile workers up -d
```

Pour l’arrêter en conservant sa base :

```powershell
docker compose -p pokeledger-frontend-main-lf --profile auth --profile workers down
```

Un ancien volume vide `pokeledger-frontend-main_pgdata`, issu de l’essai initial bloqué sur les fins de ligne, n’a pas été supprimé. La pile active utilise un volume distinct. Aucun volume préexistant n’a été effacé.

## Plan du 13 novembre 2026 — changements Android

Contrats cibles du plan du 13 novembre 2026 appliqués côté Android; les routes
absentes de main restent simulées, et activer leur Retrofit ne les livre pas.

- **O1** : `GET /sets?name=&sort=release_date_desc|name_asc` (dates, récentes par défaut; dérivées des cartes et
  sans date sur main), `GET /pokemon?name=&nationalPokedexNumber=`, `GET /catalog/cards` avec `secret` et `type`
  (envoyés à main) et `sort` (appliqué localement sur main). « Secrètes » = `secret=true`.
- **O2** : contrat déjà aligné (`/collection/sets`, `/collection/summary`, `/collection/items`); projections inchangées.
- **O3 / N1** : `PUT /binders/{id}` `{name,color,expectedRevision}`, `POST/DELETE /binders/{id}/items` par possession
  avec révision, `PUT /binders/{id}/order` `{entryIds,expectedRevision}`; une entrée par carte; palette fixe de dix
  couleurs ou défaut. Les anciens classeurs du mock à plusieurs finitions gardent la couverture, sinon la première.
- **A1** : `GET /goals/{id}?sort=number`; `isSecret` nullable; progression du serveur affichée.
- **A3** : création hors catalogue retirée du frontend et des mocks par la PO le 13 novembre 2026. Coil n’envoie la session qu’à `GET /collection/items/{id}/photo`.
- **A4** : APK FR/EN, choix Système/Français/English dans Plus.
- **N2, N3** : voir les contrats ci-dessus.

### Numéros imprimés et scan — 14 novembre 2026

Diagnostic confirmé dans `origin/main:src/cards/card-view.ts` de Core : `printedTotal` est alimenté
par `card.set?.total`. Ce total inclut les secrètes : Scarlet & Violet fournit ainsi 258 alors que
Annihilape 109 porte 109/198. Le DTO CardexSet et la persistance du synchroniseur ne conservent
actuellement que `total`. Il faut ajouter une métadonnée imprimée distincte depuis une source vérifiée,
la stocker et la retourner dans `printedTotal`; ne pas remplacer `total`, nécessaire à la complétude
et à la pagination. Android masque temporairement ce dénominateur dans l'adaptation Core, sans table
locale de valeurs inventées. Le numéro de collection reste visible. Le matcher compare le dénominateur
seulement quand il est fiable; avec Core actuel il classe nom + numéro avant le nom seul.

Mise à jour du 24 novembre 2026 (P2A26E1-192, Core PR #69 fusionnée dans `develop`) : Core ne renvoie plus
`catalog.sets.total` comme `printedTotal`. Le champ vaut `null` sur toutes les cartes (catalogue, correspondances
du scan, possessions, classeurs, objectifs) et sur `GET /sets`. `GET /sets` ajoute `total` (total général du
fournisseur, secrètes comprises), par exemple `{"id":"sv1","total":258,"printedTotal":null}`. Côté Android :

- aucun changement de comportement : le dénominateur était déjà masqué, et `null` donne le même affichage
  (numéro seul, sans `/total`);
- `total` est ignoré (`ignoreUnknownKeys`) : `CardSetDto` ne le lit pas et ne doit pas l'afficher comme total imprimé;
- l'adaptation qui force `printedTotal = null` (`CoreV1PrintedTotal.kt`, `CoreV1CatalogApi.kt`, `trustPrintedTotal` dans `CatalogMappers.kt`) devient redondante
  avec ce Core, mais reste utile tant qu'un Core antérieur (`main`, v0.2.0) peut encore être joint. À retirer quand
  Core renverra un vrai total imprimé, pas avant;
- demande backend inchangée : stocker un total imprimé hors secrètes depuis une source vérifiée et le renvoyer
  dans `printedTotal`.

Le scan n'extrait plus le Pokédex : nom partiel et/ou numéro XX/XX suffisent. Les requêtes Core ciblent
les mots lisibles et le numéro avant `/`, avec pagination complète des seuls candidats et cache de
30 secondes lié à la session. Aucun chargement intégral de catalogue pour une lecture de numéro seul.
