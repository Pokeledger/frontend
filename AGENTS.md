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

- **Backend v0.3.0 branché (25 novembre 2026)** : détail et preuves dans
  [`docs/integration/backend-integration.md`](docs/integration/backend-integration.md), section v0.3.0.
  - **Suppression de compte (P2A26E1-199)** : Plus › « Supprimer mon compte », mot de passe actuel obligatoire
    (`DeleteAccountViewModel`, `SessionManager.deleteAccount`). `DELETE /auth/account` est exclu de
    `SessionLostInterceptor` comme `/auth/login`; un `401 INVALID_CREDENTIALS` laisse la session ouverte et affiche
    l'erreur sous le champ (tests `SessionInterceptorsTest`, `DeleteAccountViewModelTest`, `DeleteAccountDialogTest`).
  - **Préférences du compte (P2A26E1-200)** : thème, mode et langue lus à la connexion et envoyés à chaque choix
    (`AccountPreferencesViewModel`, contrat dans `docs/api/profile-contract.md`).
  - **Échange terminé (N3.10, P2A26E1-198)**, **marqueur `scanned`** (P2A26E1-201) et **écritures v2 des classeurs**
    (révision contrôlée par Core, P2A26E1-187/188) : voir les contrats correspondants.

- **Lisibilité des actions (20 novembre 2026)** : les actions secondaires utilisent un bouton arrondi avec fond (`SecondaryPill`, y compris `LinkButton`); les retraits utilisent `DangerPill`. `PillLabel` garde les libellés adaptés sur une ligne, y compris pendant le chargement (`BusyLabel`). Les finitions se répartissent sur plusieurs rangées si nécessaire, sans couper leur nom. Les titres partagent une hauteur minimale de 48 dp pour stabiliser les en-têtes avec ou sans action.

- **Thèmes Eeveelutions (P2A26E1-133, RU23)** : Plus › Thème de l’application ouvre « Choix du thème » (Clair/Sombre, grille 3×3 des 9 thèmes, « Appliquer le thème »). Évoli reste le défaut; sans choix, le mode clair/sombre suit le système. Le choix est gardé **localement** (`PreferencesThemeStore`, `SharedPreferences` « pokeledger_theme »), lu au démarrage par `ThemeViewModel` dans `MainActivity`; il survit au redémarrage et à la déconnexion. Depuis Core v0.3.0 (P2A26E1-200), il **suit aussi le compte** : `GET /profiles/me/preferences` à la connexion remplace le choix du téléphone, chaque thème appliqué part en `PATCH` (`AccountPreferencesViewModel`, contrat dans `docs/api/profile-contract.md`). Changer de thème ne touche ni la langue ni les données. Palettes dans `ThemePalette.kt` (Évoli) et `EeveelutionPalettes.kt`, échantillonnées sur `docs/maquettes` puis ajustées pour garder un contraste d’au moins 4,5:1 (`ThemeTest`). **Aquali est volontairement plus foncé que Givrali** (décision du client, plus foncé que la maquette) : un test vérifie l’écart de luminance et de teinte. `MainActivity` peint la fenêtre avec le fond du thème enregistré avant la première image et règle les icônes des barres système selon le mode **choisi** (pas celui du téléphone); `window_background` n’est que le repli avant `onCreate`. L’écriture se fait hors du fil principal : si elle échoue, le thème s’applique et un message prévient qu’il ne sera pas retrouvé. Logos du sélecteur : `res/drawable-nodpi/theme_logo_*.webp` (copiés, réduits à 192 px et convertis en WebP sans perte depuis `docs/logo`).

- **Estimation de valeur** (P2A26E1-113) : Plus › Valeur de la collection, avec prix unitaire par
  possession/finition, devise explicite, source et date; total des seuls exemplaires avec prix, cartes
  et exemplaires sans prix distincts. Aucune source commerciale ni devise n'est confirmée par le client :
  `pokeledger.mock.valuation=true` affiche des prix **fictifs**, même avec Core réel, et ne modifie
  jamais la collection. Chaque ouverture et rafraîchissement relit l'estimation; une panne garde
  l'inventaire accessible, et un rafraîchissement échoué marque les anciens montants comme périmés.
  Contrat proposé, scénarios et tests dans [`docs/api/valuation-contract.md`](docs/api/valuation-contract.md);
  `GET /collection/valuation` n'est pas livré par main/v0.1.0.

- **Intégration v0.3.1 (25 novembre 2026)** : Core et infra `v0.3.1`, Auth et catalog-sync `v0.3.0`. `photoUrl` est
  un chemin relatif résolu sur l'URL Core de l'app (plus de `CORE_PUBLIC_URL`). Core ne donne toujours pas de total
  imprimé : l'app le compte par extension (`PrintedTotalRepository`, non secrètes moins les raretés de voûte brillante,
  hors promos et numéros non numériques) et l'affiche après le numéro dès qu'il est connu. Détail et vérification :
  [`docs/integration/backend-integration.md`](docs/integration/backend-integration.md). Cette entrée remplace les
  suivantes là où elles diffèrent, dont le passage « Core origin/main expose actuellement `set.total` ».
- **Intégration v0.2.0-preview (19 novembre 2026)** : Auth, Core, catalog-sync et infra au tag `v0.2.0-preview`.
  En debug, tous les `pokeledger.mock.*` valent `false` : récupération, scan, photos et couverture, export, import et
  statistiques, valeur, objectifs, historique, profil, amis et échanges sont réels; extensions, Pokémon, rayons et
  résumés viennent des routes Core (plus de lecture complète du catalogue ni de l’inventaire pour eux). Les classeurs
  lisent le format v2 et enregistrent l’ordre en une fois (`PUT /binders/{id}/order`). Adaptations restantes et écarts
  backend (révision ignorée par les écritures de classeurs, `printedTotal`, numéro non normalisé, `photoUrl` ramené sur
  l’URL Core de l’app, SMTP absent, prix) : [`docs/integration/backend-integration.md`](docs/integration/backend-integration.md).
  Cette entrée remplace la suivante là où elles diffèrent.
- **Intégration main / v0.1.0 (12 novembre 2026)** : les versions main des quatre services sont figées et détaillées dans [`docs/integration/backend-integration.md`](docs/integration/backend-integration.md), avec les routes branchées, adaptations temporaires autorisées et besoins backend. Cette section remplace les anciennes mentions ci-dessous « Core n’a aucune route » pour les fonctionnalités livrées. Debug normal : Auth, catalogue, inventaire et classeurs réels. Récupération, correspondances du scan, objectifs/progression, historique, photos/couverture et export restent simulés avec des interrupteurs distincts. Les vues sans route (extensions, Pokémon, rayons et totaux) lisent temporairement **toutes** les pages nécessaires; jamais de total partiel. Les numéros Pokémon ne donnent pas lieu à des noms inventés. Les tris de classeurs sont temporairement des projections Android; les déplacements unitaires de Core ne sont pas atomiques : une erreur entraîne un avertissement et une relecture. Ajout limité aux cartes du catalogue : création hors catalogue retirée par décision de la PO le 13 novembre 2026; les anciennes possessions personnelles restent consultables, modifiables et retirables. Les photos sont locales au téléphone tant que leur backend manque; la récupération simulée ne réinitialise aucun compte Auth réel. Les scénarios de parcours et la couverture utilisent `-Ppokeledger.testMocks=true`; cette option ne sert pas aux essais du serveur. Les décisions serveur et les contournements remplacent temporairement les passages correspondants de la table technique ci-dessous, sans modifier les règles client.

- **Écrans selon la maquette Évoli (P2A26E1-143)** : après la connexion, une barre du bas (`MainTab`) mène à
  Collection, Catalogue, Scan, Objectifs et Plus; l'accueil provisoire est supprimé. Collection : onglets
  Inventaire (par défaut « Par extension » : **une ligne par extension**, trois cartes en vue et les autres à faire
  glisser, lue par pages d'extensions (`GET /collection/sets`); toucher le nom de l'extension ou « Voir tout » ouvre
  toutes ses cartes; ou « Par carte »; « Par extension | Par carte | Filtres (n) » sont trois puces de même taille, centrées, sous la recherche. Les
  filtres sont **cachés au départ** (P2A26E1-147 : la liste prend la place) et s'ouvrent avec « Filtres », qui
  compte ceux en usage : une seule ligne Rareté | Finition | Pokémon | Ordre. « Ordre » (`QUANTITY_ORDER`) est
  le nom (défaut) ou la quantité, croissante ou décroissante : en Par extension il
  ordonne les extensions selon le nombre de cartes possédées (`GET /collection/sets?sort=cards|cards_asc`), en Par
  carte les cartes selon leurs exemplaires (ce qui passe à la vue « Par carte » depuis les extensions, jamais le
  contraire); le bouton « + Ajouter » n'est que sur cet onglet; une vignette par carte, finitions regroupées
  « 2 (Normale ×1, Holo ×1) », recherche par nom ou n° Pokédex et filtres Rareté et Finition envoyés au serveur,
  sans filtre Extension puisque la vue est déjà « Par extension ») et Classeur (voir « Classeurs » plus bas).
  Catalogue (P2A26E1-147) : s'ouvre sur la **liste des extensions**; en choisir une liste ses cartes page par
  page (« ‹ Toutes les extensions » ou « retour » revient à la liste); recherche par nom, n° Pokédex ou n° de
  collection (sélecteur dans le champ) et filtres Rareté, Finition, Catégorie, **Pokémon** (et Extension dans
  les cartes) : sans extension, ils cherchent dans tout le catalogue. Chaque ligne montre les finitions de la
  carte (badge icône + nom). Fiche de la carte (depuis la collection ou le catalogue) : image (photo de
  l'exemplaire si elle existe), sélecteur de **finition** (holo et reverse brillent chacun à leur façon sur
  l'image; la finition choisie est préchoisie par « Ajouter à ma collection »), rareté, catégorie, possédées
  par finition, puis « Mes exemplaires » : une tuile par finition possédée (deux en vue, les suivantes à faire glisser de côté; la troisième dépasse un peu) avec sa propre image (la photo de
  l'exemplaire, sinon l'image de la carte avec le reflet de sa finition), son badge, « Dans l'inventaire »
  (avec deux exemplaires ou plus), « Ajouter / Changer la photo », « Modifier » et « Retirer », classeurs, « Ajouter à ma collection »
  (ouvre l'ajout sur cette carte), « Ajouter à un classeur ». Scan : caméra et lecture du texte (voir « Scan d'une carte » plus bas); « Rechercher à la main » ouvre l'ajout existant.
  Plus : nom d'utilisateur, mention administrateur, déconnexion. Retour : ferme ce qui est ouvert, puis revient
  à Collection, puis quitte l'application. Les ViewModels des onglets sont liés à la session : un autre compte
  ne voit jamais les critères ni les listes du précédent.
- **Inventaire et doubles** (P2A26E1-28) : la Collection a trois onglets, Inventaire | Doubles | Classeur
  (la maquette ne dessine pas de vue Doubles : choix de la PO). Inventaire : recherche par nom ou n° Pokédex
  (sélecteur dans le champ; pas de n° de collection), barre basse (`SearchPill(compact)`). Le filtre Quantité
  « Exactement » / « Au moins » a été retiré (remplacé par le tri par quantité) et la pastille « n doubles » n'est plus
  affichée dans l'Inventaire; l'onglet Doubles garde les filtres Extension, Rareté, Finition et le tri « Nom
  (A → Z) » ou « Extension, puis numéro ». Doubles : mêmes contrôles sans la quantité, critères propres à
  l'onglet, « +2 Holo · +1 Reverse » par vignette, résumé « 38 doubles · sur 25 cartes » qui suit les filtres.
  À l'affichage d'un onglet, sa liste n'est relue que la première fois, après un échec sans cartes, ou si
  l'inventaire a changé dans l'app depuis sa lecture (ajout, modification, changement de finition ou retrait
  de P2A26E1-25, compté par `InventoryChanges`, même quand la réponse est perdue). Sinon, au retour d'une
  fiche par exemple, les pages chargées et la position de défilement restent (10 000 cartes, Q29). Une
  relecture après changement relit les pages déjà chargées (requêtes de 50, 5 au plus, soit 250 possessions; au-delà « Voir la suite »
  reprend) en gardant les cartes et
  la position à l'écran jusqu'à la réponse. Les changements faits sur un autre
  téléphone se lisent par « tirer pour rafraîchir » (Q28), qui relit la page 1 en gardant les cartes, et un
  échec les garde avec le message. Les extensions sont lues une fois pour les deux onglets (`SharedSets`), et relues en tirant pour rafraîchir.
  Chargement, vide, aucun résultat, erreur et texte invalide sont des états distincts.
- **Objectifs et wishlist** (P2A26E1-37, progression P2A26E1-143 et P2A26E1-40) : liste avec pourcentage, ligne « Sélection
  personnelle · 6 cartes sur 9 », barre de progression, exemplaires « 4 sur 7 exemplaires · manque 3 » (fournis par
  le service), « Objectif terminé » et, pour une extension, ses secrètes à part (`secretProgress`, jamais dans le %
  du set); tirer la liste la relit. Puis « Cartes manquantes » de tous les objectifs
  (une fois chacune, plus grand manque, priorité la plus haute, triées Haute → Basse). Création, modification et
  suppression avec confirmation, sans écriture locale : tout est relu depuis le serveur à chaque ouverture de
  l'onglet, et aucun succès n'est affiché avant la réponse `2xx`. Wishlist et objectifs partagent une seule
  structure (`kind` : `wishlist`, `set` ou `custom`; RM-GOL-01). Un objectif d'extension se crée en choisissant
  l'extension (`GET /sets`); ses secrètes sont séparées et hors progression (RM-GOL-09). Contrat
  [`docs/api/goals-contract.md`](docs/api/goals-contract.md), proposé : Core n'a aucune route d'objectifs.
- **Secrètes des objectifs (décision PO du 20 novembre 2026)** : les objectifs d'extension incluent désormais
  toutes les secrètes automatiquement, avec leur propre rangée Manquantes/Acquises, hors du pourcentage principal.
  Backend inchangé à la demande de la PO : `SetGoalSecrets` complète les lectures avec le catalogue filtré
  `secret=true` et les possessions de l'extension (toutes les finitions). Pas d'écriture lors d'un GET.
  Les cibles ajoutées à un ancien objectif ont quantité 1 et priorité Moyenne; les cibles explicites restent.
  La création les envoie dans `targets`; « Enregistrer » les persiste pour un ancien objectif. Avant cela,
  elles sont une projection Android, pas des cibles serveur. Une lecture incomplète est signalée par objectif,
  avec les anciennes cartes marquées périmées et une reprise ciblée. Seules les secrètes de l'extension
  choisie sont obligatoires; une secrète d'une autre extension ajoutée manuellement reste retirable.
  Cette décision remplace l'ancien ajout uniquement explicite des secrètes.
- **Historique de collection** (P2A26E1-107, récit P2A26E1-43) : **Plus › Historique** (écran ouvert par-dessus l'onglet, la barre du bas reste; « retour » revient à Plus). Chaque ligne montre sa date, son type écrit (Acquisition, Retrait, Correction, Import, jamais la couleur seule), la carte avec sa finition et la variation signée (« +2 exemplaires »), ou, pour un import, **une seule ligne** avec son bilan (exemplaires ajoutés, cartes nouvelles, cartes augmentées, lignes non reconnues), jamais une ligne par carte. Du plus récent au plus ancien par défaut, avec deux rangées de puces : le **type** (Tous par défaut, ou Acquisition, Retrait, Correction, Import) et l'**ordre** des dates (plus récent ou plus ancien d'abord); changer l'une relit depuis le début, et les pages suivantes gardent le même filtre et le même ordre. Lu par **curseur** opaque (`GET /history/events?cursor=&limit=&type=&order=`) : l'application ajoute les pages, ne répète jamais un identifiant, et « tirer pour rafraîchir » relit depuis le plus récent. Chargement, vide, erreur (avec « Réessayer ») et erreur d'une page suivante (la liste reste) sont des états distincts. **Aucune restauration** à une date antérieure, aucun détail par ligne d'un import, aucun graphique (option non prioritaire du récit statistiques; les événements gardent date, carte, finition et variation signée pour le permettre). Contrat [`docs/api/history.md`](docs/api/history.md), proposé : Core n'a aucune route d'historique (module `history` seulement prévu).
- **Classeurs virtuels** (P2A26E1-31, P2A26E1-34) : Collection › onglet Classeur (le choix d'onglet est gardé par
  `InventoryViewModel`, donc conservé en ouvrant un classeur ou une fiche). Liste, création et renommage dans un
  **panneau intégré** (pas une boîte de dialogue : voir les décisions), suppression confirmée qui rappelle que les
  cartes restent dans l'inventaire. Un classeur : tris « Mon ordre » / « Numéro » / « Lignée » / « Nom » / « Extension » / « Rareté » /
  « Finition » / « N° Pokédex » sur une ligne qui glisse (vues serveur, jamais enregistrées), bouton « Modifier le placement » (même grille de trois cartes, glisser la carte en la touchant n’importe où, dans les deux axes, ou « Monter » / « Descendre » pour
  l'accessibilité), « Enregistrer le placement ». Fiche de la carte : classeurs qui la contiennent, sélecteur
  « Ajouter à un classeur » (une possession une seule fois par classeur), « Retirer » de l'inventaire avec
  confirmation qui nomme les classeurs touchés. Une carte non possédée n'entre pas dans un classeur (RM-BND-07) :
  une note renvoie aux objectifs. Contrat [`docs/api/binders-contract.md`](docs/api/binders-contract.md), proposé : Core n'a aucune
  route de classeurs sur `develop`.
- **Ajout de cartes** (P2A26E1-22) : choix exclusivement dans le catalogue (recherche par nom, pagination), puis finition et
  quantité (entier ≥ 1, sans plafond de 10 000). Ouvert depuis « + Ajouter », Scan ou la fiche (qui le démarre
  sur sa carte : « retour » revient alors à la fiche).
- **Édition et retrait de possessions** (P2A26E1-25) : dans la fiche, chaque finition possédée permet
  d'éditer quantité et finition ensemble, avec les valeurs courantes et les seules finitions applicables.
  La quantité saisie remplace celle de la source avant fusion avec une finition déjà possédée
  (proposition à confirmer avec le backend). Le retrait complet exige confirmation; le retrait partiel
  passe par l'édition. Après succès ou `404`, les possessions affichées sont corrigées puis relues;
  un échec ne simule aucune sauvegarde. Les objectifs/wishlist conservent leurs cibles et relisent
  les quantités possédées à l'ouverture; les classeurs restent non implémentés. Scénarios de tests sur anciennes cartes
  personnelles : `inventory-offline`, `inventory-servererror`, `inventory-missing` (README).
- **Inscription** (P2A26E1-65) : écran, validation, états chargement/erreur/succès, en français (traductions
  anglaises prêtes dans `values-en/`, pas encore livrées). Une inscription réussie **connecte aussitôt** :
  Auth crée le compte sans session (`docs/api/auth.md`), l'application appelle `POST /auth/login` avec le
  courriel et le mot de passe saisis, puis ouvre la Collection. Si cette connexion échoue, la confirmation
  « Compte créé » reste et « Continuer » ouvre la connexion avec le courriel prérempli.
- **Connexion et session** (P2A26E1-68) : connexion par courriel ou nom d'utilisateur, session conservée
  chiffrée et restaurée au lancement (pas de reconnexion à chaque ouverture), renouvellement au plus une fois
  par jour, déconnexion (onglet Plus), retour à la connexion quand le serveur refuse la session.
- **Mot de passe oublié** (P2A26E1-132) : demande par courriel, confirmation neutre, code à six chiffres,
  nouveau mot de passe et confirmation, puis connexion explicite avec le courriel prérempli. Contrat
  **proposé** dans `docs/api/password-recovery-contract.md` (Q27 à confirmer, backend non implémenté).
  `PasswordRecoveryApi` et son mock partagent le dépôt et l'interrupteur `pokeledger.mock.auth`.
  Le mock modifie les comptes existants de `MockServer`, sans toucher à la collection, et révoque leurs
  sessions; code de démonstration `123456`, expiration 15 minutes, cinq essais, renvoi après 60 secondes.
  Les secrets restent en mémoire et sont effacés à la sortie; seuls le courriel et l'étape survivent
  à la mort du processus. Textes FR/EN livrés (A4).
- **Plan du 13 novembre 2026** (PR de P2A26E1-156) : les contrats cibles O1–O3, A1–A4, N1–N3
  sont appliqués côté Android; tout ce qui manque à Core/Auth main reste simulé (résumé à la fin de
  [`docs/integration/backend-integration.md`](docs/integration/backend-integration.md)). Décisions de la PO prises pour ce plan :
  - **Profil** (N3.1, refait depuis P2A26E1-71) : Core `GET/PATCH /profiles/me`, `GET /profiles/{id}`; strictement
    `OwnProfile` (nom affiché, description et courriel retirés); privé par défaut = visible par les amis seulement;
    message de contact de 500 points de code au plus, montré seulement après une proposition acceptée.
  - **Échanges** (N3) : 6ᵉ onglet Échanges; Profil et Amis dans Plus; toutes les copies peuvent être offertes, jamais
    une carte personnelle; offre publiée depuis Échanges › Mes offres seulement; proposition annulable par les deux
    participants même acceptée (le contact est alors retiré); demande d'ami depuis une offre, une proposition ou un
    identifiant de profil. N3.10 : « Échange terminé » sur une proposition acceptée, par l'un ou l'autre participant (Core v0.3.0). Mock : `pokeledger.mock.trades`.
  - **Classeurs** (N1) : une entrée par carte (possession représentative), palette fixe de dix couleurs ou défaut;
    les anciens classeurs gardent la copie de couverture, sinon la première dans l'ordre.
  - **Catalogue** (O1) : « Secrètes » = `secret=true`. **Objectifs** (A1) : toutes les finitions additionnées; pas de
    migration des objectifs locaux (Ash garde ses exemples du mock).
  - **Import et statistiques** (N2) : à côté de l'export, 1 Mio / 10 000 lignes; Plus › Statistiques.
    Mock : `pokeledger.mock.import`.
  - **Langue** (A4) : APK FR/EN, choix Système/Français/English dans Plus. Les tests Robolectric sont fixés en `fr`
    (`robolectric.properties`) : les pluriels suivent le français (« 0 carte »).
  - **Marqueur `scanned`** (N4.3) : envoyé (`true`) quand l’ajout confirme un candidat du scan (Core v0.3.0, P2A26E1-201).
- **Import de fichiers externes** (P2A26E1-119) : pas de nouveau format; Core lit `pokeledger_csv_v1` par nom de colonne et accepte les alias CollectHolo/Collectr (`docs/api/import-export-research.md`). L’export garde `variant`, `language`, `game` vides comme Core.
- **Mocks** : un serveur simulé commun (`data/common/mock/MockServer`) sert Auth, catalogue, inventaire, objectifs,
  classeurs et historique; ses données (comptes, sessions, possessions, cartes personnelles, objectifs, par compte) sont gardées
  dans les préférences privées de l'application debug. Avant, tout vivait en mémoire : un compte créé disparaissait
  à la fermeture et la session sauvegardée était refusée au renouvellement suivant, ce qui forçait une reconnexion.
  `MockSeed` crée les comptes de démo; Ash démarre avec un inventaire et deux objectifs proches de la maquette.
  Un seul catalogue simulé (`MockCatalogData`, identifiants du fournisseur, cartes de la maquette) sert tous les
  écrans : l'ancien catalogue d'interface (`MockCatalogueRepository`, sélecteur de scénarios) est supprimé.
  **Aucune donnée simulée n'a d'image de carte** (demande du client, P2A26E1-147) : les écrans montrent le cadre
  neutre « Pas d'image ». Les photos d'exemplaires envoyées au mock sont gardées dans un dossier privé de
  l'application debug (`mock-photos`) et servies au chargeur d'images par `MockPhotoInterceptor` (domaine
  réservé `photos.pokeledger.invalid`, jamais résolu).
- **Finitions, photos, filtre Pokémon** (P2A26E1-147, retours du client) : badge de finition (icône + nom,
  jamais la couleur seule) dans le catalogue, l'inventaire (icônes sur les vignettes) et la fiche; reflet
  arc-en-ciel pour holo, stries acier pour reverse, rien pour normale (`Modifier.finishShine`). Sur la fiche,
  « Photo » d'un exemplaire : prendre une photo (application caméra, permission demandée à ce moment) ou
  choisir dans la galerie (sélecteur de photos, sans permission), puis envoi (`PUT /collection/items/{id}/photo`,
  **proposé**, backend P2A26E1-148, simulé par `pokeledger.mock.inventory`); la photo remplace l'image de la
  carte **dans la collection de l'utilisateur seulement** (fiche, vignettes, classeurs; le catalogue ne change
  jamais); « Retirer ma photo (image d'origine) » la retire. « Dans l'inventaire » choisit l'exemplaire qui
  montre la carte dans l'inventaire (`PUT /collection/items/{id}/cover`, proposé). Au scan, en confirmant la
  carte, « Utiliser la photo du scan pour cette carte » (non cochée par défaut) envoie la photo du scan pour
  l'exemplaire ajouté; si elle échoue, la carte reste ajoutée et l'écran propose de réessayer ou de continuer. Filtre
  Pokémon (`GET /pokemon`, proposé) dans le catalogue, l'Inventaire et les Doubles. Icône du lanceur : le logo
  Évoli du projet (`docs/logo/claire/evoli.png`) dans la carte; l'icône monochrome en est un tracé vectoriel.
- **Scan d'une carte** (P2A26E1-19) : onglet **Scan** de la barre du bas (chaque visite repart de la caméra).
  Permission caméra demandée sur l'écran de
  scan, après une explication (jamais au lancement); un refus garde la recherche à la main. Une photo à la fois
  (CameraX), lue par ML Kit (modèle latin embarqué), analysée par `CardTextParser` (nom et numéro de collection XX/XX seulement), puis `GET /catalog/cards/match` (contrat dans `docs/api/inventory.md`, livré sur `develop` de Core,
  simulé par `pokeledger.mock.scan` tant qu'il n'est pas sur `main`). Au plus 10 candidats (nom, numéro, extension, image), puis « Plus… ».
  Le choix mène à l'écran d'ajout existant (finition, quantité, confirmation); sans correspondance, la recherche
  à la main est préremplie avec le nom lu. Rien n'est ajouté avant la confirmation; après l'ajout, retour à la
  Collection. **Les mesures de l'OCR sur le
  Galaxy S25 Ultra ne sont pas faites** : `docs/prototypes/ocr-prototype.md` donne le protocole, et les hypothèses de lisibilité du nom et du numéro de collection restent à confirmer.
- Les dépendances arrivent avec les récits qui en ont besoin (CameraX, ML Kit et Coil avec le scan).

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
| Langues | `values/` = français (défaut), `values-en/` = anglais, tous deux livrés (`localeFilters` = fr, en; A4). Choix Système/Français/English dans Plus, local au téléphone. Toute clé ajoutée doit exister dans les deux fichiers | L'app est en français quelle que soit la langue du téléphone. Les textes des bibliothèques (descriptions d'accessibilité de Compose et Material) restent en anglais sur un téléphone qui n'est pas en français, faute de locale d'application. La tâche de choix de la langue ajoutera `"en"` à `localeFilters` et le sélecteur |
| Backup | `allowBackup=false` et `data_extraction_rules.xml` excluant tout | Les données de session ne doivent pas quitter l'appareil (standards de sécurité) |
| Thème de fenêtre | `values/` clair et `values-night/` sombre | Pas de flash blanc au lancement en mode sombre |
| Architecture | Packages par couche (`domain/`, `data/`, `di/`, `ui/`), puis par fonctionnalité | Choix d'équipe (P2A26E1-65) |
| Services | Deux URL de base, `AUTH_BASE_URL` et `CORE_BASE_URL` (BuildConfig), un Retrofit par service. URL propres à chaque type de build, validées par le build (schéma, `/` final; `https://` en release). `checkReleaseUrls` bloque toute release vers les URL temporaires `.invalid` | Même découpage que le backend : Auth et Core sont deux déploiements |
| Injection / réseau | Hilt (KSP), Retrofit 3 + OkHttp 5 + kotlinx.serialization | Pile standard de Google; Hilt vérifie le graphe à la compilation |
| Mocks | Un interrupteur par fonctionnalité (`pokeledger.mock.<fonction>` → `BuildConfig.MOCK_<FONCTION>`), forcé à `false` en release. Le mock implémente l'interface Retrofit de la fonctionnalité, dans `data/<fonction>/mock/`, sur un serveur simulé commun et persistant (`data/common/mock/`, `di/MockModule.kt`). Avec Auth simulé, il vérifie le jeton; avec Auth réel, il utilise l'identifiant du compte connecté dans un espace de données séparé des comptes simulés, sans stocker le jeton réel | Le mock se retire fonction par fonction, y compris Auth en gardant Core simulé; il passe par le même dépôt et les mêmes DTO que l'API réelle, donc le contrat ne change pas. Un seul serveur : les fonctionnalités simulées voient les mêmes cartes, les mêmes comptes et les mêmes possessions. Sans session active, elles refusent l'accès |
| Carte hors catalogue | Création supprimée : seuls les ajouts de cartes du catalogue sont proposés, y compris par import. Les anciennes cartes personnelles restent lisibles et éditables; aucune migration destructive | Décision explicite de la PO, 13 novembre 2026. Formulaire, vérification et routes de création retirés du frontend et des mocks |
| Ajout cumulatif | `quantity` envoyée est un incrément; la réponse porte le total. L'écran garde la saisie en cas d'erreur et désactive le bouton pendant l'envoi. Pas de reprise automatique du client Core (`retryOnConnectionFailure(false)`) | RM-INV-06 : un POST rejoué après une réponse perdue ajouterait deux fois |
| Fusion de finitions | Changer la finition vers une finition déjà possédée additionne les quantités (proposition du mock) | RM-INV-08 est encore « à écrire » côté backend; à confirmer |
| Doubles | Calculés par le serveur : champ `duplicates` = `max(quantité − 1, 0)` par possession, filtre `minQuantity=2`, totaux par `GET /collection/summary`. L'application ne recalcule rien | Q7 (par carte **et** finition, confirmé). Avec 10 000 cartes paginées (Q29), seul le serveur voit toute la collection : une vue Doubles calculée sur les pages chargées serait incomplète. Décision de la PO, P2A26E1-28 |
| Relecture de la Collection | Pas de relecture automatique à chaque affichage : seulement après un changement fait dans l'app (`InventoryChanges`); le reste par « tirer pour rafraîchir » | Relire la page 1 au retour de chaque fiche faisait perdre les pages chargées et la position sur une grande collection (revue de la PR P2A26E1-28). Q28 : pas de synchronisation en temps réel, le rafraîchissement suffit |
| Filtre de quantité | Porte sur la quantité **d'une possession** (une finition), exacte (`quantity`) ou minimale (`minQuantity`), jamais sur le total de la carte | Q15 (« filtres nom, numéro et quantité »); cohérent avec la règle des doubles : 1 normale + 1 holo ne sort pas avec « au moins 2 ». Décision de la PO |
| Tri de l'inventaire | `sort=name` (défaut) ou `sort=set` : extension A → Z (cartes personnelles à la fin), puis numéro de collection | Q15 (« tris par extension et nom alphabétique »). Décision de la PO, P2A26E1-28 |
| Doublon dans un objectif | Une même carte n'apparaît qu'une fois dans un objectif : un doublon est **refusé** et nommé (`DUPLICATE_CARD`), jamais fusionné ni additionné; on augmente la quantité cible | RM-GOL-08 est « à écrire » côté backend : règle **proposée**, à confirmer. Aucun double comptage possible |
| Routes du catalogue | `GET /cards` avec les noms de paramètres de la route de Core (`name`, `setId`, `rarity`, `supertype`), `GET /cards/{cardId}` (proposé par Core), `GET /sets`; les champs de la carte reprennent la table `catalog.cards` (`number`, `supertype`, `imageSmall`…). Pagination, réponse complète et filtres en plus : proposés | Les mocks doivent rester compatibles avec les routes du backend (relevé de toutes les branches le 2026-11-05). Décision de la PO, P2A26E1-143 |
| Latence Doubles, classeurs, historique et scan | Doubles ne charge les extensions qu’à l’ouverture de ce filtre. Les projections complètes de possessions et les compteurs de classeurs sont lus par groupes d’au plus quatre GET, sans totaux partiels. Un classeur vide ne lit ni inventaire ni catalogue. Les candidats du scan sont recherchés par mots du nom et numéro de collection, classés comme avant, puis gardés 30 secondes pour les pages suivantes, avec contrôle de session et de révision | Évite le catalogue complet au changement d’onglet ou après une photo et les longues chaînes de lectures. Le tri Lignée d’un classeur non vide garde ses métadonnées complètes. L’historique reste simulé : pas de délai artificiel, pas d’écriture sur une lecture; un compte Auth réel sans événements simulés reçoit les exemples déterministes du mock, affichés comme démonstration, sans modifier sa collection ni ses objectifs |
| Objectifs simulés avec Core réel | Une ouverture relit les quantités une fois pour la liste et ses vignettes; les métadonnées manquantes sont lues par carte ou par extension visée. Aucune lecture du catalogue complet pour les objectifs. Les projections distantes restent en mémoire, indexées par identifiant, séparées par compte; seules les mutations des données simulées sont persistées. Les anciens instantanés sont compactés en conservant objectifs, photos et sessions | Évite les relectures et la sérialisation de 21 000 cartes par objectif. Un changement d’inventaire, de session ou du catalogue invalide la préparation; une liste vide ne déclenche aucune lecture Core. Les photos acquises gardent leur lecture et leur cache propres à `OwnedPhotos` |
| Progression d'un objectif | Une carte est atteinte quand ses exemplaires, toutes finitions confondues, atteignent la cible; % = cartes atteintes / cartes comptées, arrondi, jamais 100 % avant la fin; secrètes hors % d'un objectif d'extension; objectif vide sans % | RM-GOL-11 (une ou toutes les finitions) est **encore ouverte avec le client** : règle provisoire choisie par la PO, qui suit la maquette (« 6 cartes sur 9 · 67 % »). Calculée par le serveur (`progress`), même règle dans le mock (`GoalRules.progress`) |
| Historique | `GET /history/events` **par curseur** (`cursor` opaque, `limit` 20 par défaut, 50 au plus), ordre `occurredAt` décroissant puis `id` décroissant; `nextCursor` nul sur la dernière page. Lecture seule : aucune route d'écriture, de restauration ni de suppression | Des événements arrivent **en tête** pendant la lecture : avec `page`, la page suivante répéterait des lignes (critère « aucune répétition », RM-HIS-05). Le curseur part de la position du dernier événement lu. Même piste que celle notée pour l'inventaire. Proposé : à valider avec le backend |
| Événements d'une modification | Acquisition = variation positive; retrait = `-quantité`; correction = variation signée (aucun événement si la quantité ne change pas); correction de finition = la quantité déplacée avec `previousFinish`, plus une correction pour l'écart si la quantité change en même temps. Un import = un seul événement `import` avec `summary` | RM-HIS-01 à 03 : chaque état de chaque finition se reconstruit des événements (graphique futur, RM-HIS-07); une opération refusée n'écrit rien. Proposé : le détail du bilan d'import (`copiesAdded`, `cardsCreated`, `cardsUpdated`, `unrecognized`) est à valider |
| Classeurs et possessions | Un classeur place des **possessions** (carte + finition), jamais une quantité : ajouter, retirer, trier ou réordonner ne modifie aucune quantité (RM-BND-03, RM-BND-08). Une possession n'est placée qu'une fois dans un classeur (refus `ALREADY_IN_BINDER`, rien ne change) | Contrat de la PO/du client décidé (RM-BND). La branche `feature/ajout-carte-cartable` de Core met une quantité et un état par carte de classeur et l'utilisateur dans le chemin : elle contredit les règles et n'est pas suivie |
| Tris d'un classeur | `?sort=number\|lineage\|name\|set\|rarity\|finish\|pokedex` est une vue (les cinq derniers ajoutés par P2A26E1-147, à égalité par numéro) : rien n'est enregistré, « Mon ordre » rend l'ordre enregistré. La lignée vient de `evolvesFrom` ; ce qu'aucune donnée ne décrit est **inconnu** (jamais déduit, surtout pour Énergies et Dresseurs) et trié par numéro, avec la couverture affichée | RM-BND-05 et RM-BND-06, prototype demandé par le client (Q9) |
| Placement par glisser | Bouton « Modifier le placement » puis glisser la carte elle-même, touchée n’importe où (`ui/binders/ReorderState.kt`, sans bibliothèque; plus de poignée ≡, retirée à la demande de la PO le 15 novembre 2026), avec « Monter » / « Descendre » en actions d'accessibilité. Rien n'est enregistré avant « Enregistrer le placement »; annuler avec des déplacements demande confirmation | Décision de la PO. Un glisser seul exclut les lecteurs d'écran |
| Formulaire de classeur | Panneau au-dessus de la liste, pas une boîte de dialogue | Un champ texte dans une fenêtre de dialogue fait clignoter son curseur sans fin dans les tests Robolectric (la fenêtre prend le focus) et le panneau garde la liste en vue; les confirmations sans champ restent des boîtes de dialogue |
| Sélecteur de classeurs | Un panneau qui prend la place de la fiche (retour = le ferme), avec une recherche par nom qui recharge la liste depuis le serveur (`GET /binders?name=`), et qui se ferme tout seul quand l'exemplaire n'a plus de classeur où aller | Même raison que le formulaire de classeur (champ texte), et avec des dizaines de classeurs on ne peut pas tout défiler. Décision de la PO |
| Inventaire | « Par extension » par défaut : une ligne par extension (`LazyRow`, 30 % de la largeur par carte donc trois en vue), lue par **pages d'extensions** (`GET /collection/sets`), avec au plus 10 cartes par ligne puis « Voir tout »; le nom de l'extension ouvre toutes ses cartes (`setId`). « Par carte » propose les tris Nom et Quantité (Rareté est un filtre). L'ordre n'est pas un filtre : « Effacer les filtres » le garde | Décision de la PO : atteindre une extension ne doit pas obliger à charger les cartes des précédentes. `sets` et `sort` sont proposés (`docs/api/inventory.md`); le tri et la pagination viennent du serveur, la liste étant paginée |
| Retrait d'une possession | `DELETE /collection/items/{id}` après une confirmation qui nomme les classeurs concernés et précise que les objectifs et la wishlist ne changent pas | RM-INV-09; décision de la PO (validation par fenêtre) |
| Noms de classeurs | Deux classeurs peuvent porter le même nom | RM-BND-01 dit seulement « nom validé » : proposition, à confirmer |
| Contrat des objectifs | `docs/api/goals-contract.md`, avec les autres contrats dans `docs/api/` | Le contrat reste versionné et disponible en CI |
| Contrats API | `docs/api/*.md`, proposés par le frontend tant que le backend ne les a pas publiés. Auth : `docs/api/auth.md`, publié par le backend (session opaque en base, pas de JWT) | Les DTO, les mocks et les tests en découlent |
| Mot de passe | L'application suit les règles du serveur : 8 à 128 points de code, aucune obligation de composition, émojis et caractères invisibles refusés. Émojis reconnus avec `android.icu` (`RegistrationRulesTest` tourne donc sous Robolectric) | NIST SP 800-63B-4; refuser plus que le serveur bloquerait des comptes valides, refuser moins enverrait des mots de passe rejetés |
| Session | Un seul token opaque (pas de JWT). Stocké dans `SharedPreferences` privées, en un enregistrement chiffré AES-256-GCM dont la clé est dans le Keystore Android (`EncryptedSessionStore`, `AesGcmSessionCipher`, `AndroidKeystoreKey`). Pas `androidx.security:security-crypto` : dépréciée. Un enregistrement illisible est effacé (nouvelle connexion). `SessionManager` (domain) est l'unique propriétaire de la session : restauration, renouvellement, déconnexion | Le Keystore ne permet pas d'exporter la clé; aucune dépendance de plus. Robolectric n'a pas de Keystore : `AesGcmSessionCipher` est testé avec une clé logicielle, `AndroidKeystoreKey` par `AndroidKeystoreKeyTest` (androidTest) et exclu de Kover |
| Expiration | Seul le serveur décide : un `401` avec token (renouvellement, ou plus tard Core) = session perdue, sans nouvel essai. Un `401` sur `/auth/login` = identifiants refusés. Réseau coupé = on garde le token. `expiresAt` et l'horloge du téléphone ne servent jamais à déconnecter (l'horloge espace seulement les renouvellements à 24 h). `refresh` et `logout` nomment leur session (`@Header`), pour qu'une réponse tardive ne touche pas une session plus récente | `docs/api/auth.md`, règles 2 à 7 |
| Navigation | Pas de bibliothèque de navigation : `AppRoot` choisit l'écran d'après `SessionState` (restauration, déconnecté, connecté), puis `PrivateNavigation` tient l'onglet de la barre du bas et ce qui est ouvert par-dessus (fiche, ajout, formulaire d'objectif). Les écrans privés ne sont dans aucune pile de retour : après la déconnexion, « retour » quitte l'application. Les formulaires publics ont un ViewModel par visite (clé), donc vides après une déconnexion; les onglets ont un ViewModel par session | Cinq onglets et trois écrans superposés tiennent dans une table d'aiguillage simple; à remplacer par Navigation Compose si les écrans se multiplient |
| Thèmes | `AppTheme` (enum) → `ThemePalette` clair/sombre → `ColorScheme`. Évoli seulement, couleurs des maquettes. `accent` remplit les boutons (`primary`); `accentText` (`secondary`) sert aux textes et marques de focus sur les fonds | Ajouter un thème Eeveelution = une entrée et deux palettes (P2A26E1-133). `ThemeTest` impose un contraste WCAG AA (4,5:1) à chaque couleur de texte sur chaque fond, pour tous les thèmes |
| Scan : caméra et OCR | CameraX 1.6 (`ImageCapture`, photo en mémoire, jamais écrite sur le téléphone). Depuis P2A26E1-147, cette photo reste en mémoire (`ScanPhotoHolder`) jusqu'au scan suivant, et n'est envoyée que si l'utilisateur coche « Utiliser la photo du scan » en confirmant la carte et ML Kit Text Recognition (modèle latin **embarqué**, pas de téléchargement par Google Play services). `CameraScanner` est le seul code qui touche CameraX et ML Kit; il reste mince, et tout ce qu'il lit passe par `ScanViewModel`. `uses-feature camera.any` vaut `required=false` | « Une bibliothèque OCR existante » (récit); le modèle embarqué fonctionne sans réseau et sans Play services. Le code qui exige une caméra est exclu de Kover (`CameraScanner*`, `ScanRouteKt`) et vérifié sur téléphone |
| Scan : lecture et envoi | `CardTextParser` (domaine, pur) transforme les lignes OCR en `MatchQuery` (nom, numéro de collection, numéro Pokédex), tous optionnels. Le scan ne connaît pas l'inventaire : le `ScanViewModel` n'a que `CatalogRepository`. Le choix d'une carte ouvre `AddCardRoute` avec `AddCardStart` (carte choisie, ou nom pour la recherche à la main) | RM-SCN-08 : scanner ou chercher ne crée jamais de possession; seule la confirmation de l'écran d'ajout le fait, avec les protections existantes contre le double appui |
| Numéro Pokédex | Prioritaire pour trouver le Pokémon quand il est lu, mais **jamais garanti** : sinon le nom anglais. Ne pas le confondre avec le numéro de collection (`133/165`), qui ne départage que les impressions | Confirmé par le client; présence et lisibilité à mesurer (`docs/prototypes/ocr-prototype.md`) |
| Images des cartes | Coil 3 (`coil-compose` + `coil-network-okhttp`), URL `https://` seulement (une URL `http://` est ignorée), petit rond pendant le chargement, repli « Pas d'image » en cas d'absence ou d'échec (sans texte sous 64 dp, lu par les lecteurs d'écran). Partout où une carte est dessinée (`CardImage`) : plus de vignette grise ni de rond coloré à la place d'une image. Le chargeur d'images (`ImageModule`) a son propre client HTTP, **sans jeton de session** | Une image manquante ne doit jamais empêcher de choisir une carte. Le client ne veut pas de fausses images dans les données simulées (P2A26E1-147) |
| Finitions à l'écran | Badge `FinishBadge` : icône (carte nue, étincelle, stries) + nom, ou icône seule avec description sur les vignettes; contour arc-en-ciel (holo) ou acier (reverse) en décoration seulement. Reflet sur l'image (`finishShine`) : dégradé arc-en-ciel pour holo, stries diagonales pour reverse, aucun pour normale; statique (pas d'animation). Une vignette d'inventaire brille selon la finition possédée la plus brillante (holo, puis reverse) | Critère du client : reconnaître la finition d'un coup d'œil sans dépendre de la couleur. Le texte garde les couleurs de la surface, donc le contraste AA de `ThemeTest` |
| Fiche selon l'origine | Ouverte depuis le catalogue : « Ajouter à ma collection ». Ouverte depuis la collection (inventaire, extension, classeur) : pas de bouton d'ajout, la fiche parle des exemplaires possédés. Carte non possédée : **aucun** bouton « Ajouter à un classeur », seulement la note vers la wishlist (RM-BND-07); le serveur refuse aussi une possession inconnue (`POSSESSION_NOT_FOUND`) | Demande du client (P2A26E1-147) : on ajoute depuis le catalogue ou le scan; un bouton désactivé laissait croire qu'on pouvait classer une carte non possédée |
| Écran de scan | Sans défilement : « Retour » et le titre sur une ligne, la caméra prend la place restante, le bouton de capture et « Rechercher à la main » restent en bas, toujours visibles. Le cadre a la proportion d'une carte | Demande du client : le bouton ne doit pas demander de faire défiler |
| Finition sur la fiche | La fiche montre d'abord la finition possédée la plus brillante, sinon normale; le choix est transmis à l'ajout (`AddCardStart.finish`), qui le préchoisit si la carte existe dans cette finition | « Choisir la finition depuis le catalogue avant l'ajout »; rien n'est ajouté sans la confirmation de l'écran d'ajout (RM-SCN-08 inchangé) |
| Photo d'un exemplaire | Une photo par possession (carte + finition). Le choix de l'exemplaire est gardé dans le `SavedStateHandle` : Android arrête souvent l'application pendant que l'appareil photo est ouvert, et la photo doit revenir au bon exemplaire. Une image lue sans exemplaire est signalée, jamais ignorée en silence. La lecture d'un fichier s'arrête à 40 Mio. Appareil photo du système (`TakePicture`, fichier unique dans le cache privé partagé par un `FileProvider`) ou sélecteur de photos (`PickVisualMedia`, sans permission de stockage). Les photos choisies sont recadrées avec confirmation, puis réduites à 2048 px au plus, JPEG, redressées (EXIF). Multipart `image`. Aucun succès avant `200`; erreurs distinctes (hors ligne, serveur, trop gros, format, permission refusée, pas de caméra, illisible, exemplaire retiré) | Contrat **proposé** en attendant P2A26E1-148. Une photo de 50 Mpx dépasserait la limite : la réduction évite un refus systématique. `PhotoPickersKt` exige un vrai téléphone : exclu de Kover, le parcours est testé par `CardPhotoViewModel` |
| Filtre Pokémon | Puce « Pokémon » : ouvre un champ de numéro national, validation de 1 à 1025, puis « Appliquer » ou « Effacer ». Envoie `nationalPokedexNumber`, combiné aux autres filtres; aucun téléchargement de la liste Pokémon à l'ouverture de Collection ou Catalogue | Demande de la PO du 13 novembre 2026 : éviter le défilement et les lectures complètes inutiles. Le nom d'espèce n'est jamais inventé |
| Catalogue par extension | Premier écran = liste des extensions. Le bouton « Extension » ouvre un panneau intégré qui remplace la zone du Catalogue : recherche arrondie en haut, une seule liste de lignes alignées à gauche, sélection indiquée, « Fermer » ou retour sans modifier les critères. Choisir une extension = `setId`; la liste initiale n'est jamais dessinée en double derrière le sélecteur. En réel v0.1.0, les extensions sont déduites de toutes les cartes faute de `GET /sets`. Texte ou filtre sans extension = tout le catalogue | Refonte demandée par la PO le 13 novembre 2026 : supprimer la double liste et les petits boutons centrés peu lisibles |
| Lectures complètes du catalogue réel | Première page, puis groupes d'au plus quatre GET simultanés, assemblés dans l'ordre des pages. Compte, total, taille des pages et identifiants uniques vérifiés; une erreur annule le groupe et ne produit aucun résultat partiel. Instantané mémoire complet toujours lié à la session et invalidé lors des créations/vérifications. Un critère inchangé ne relance plus une recherche | Réduire les attentes des contournements v0.1.0 sans changer le backend ni ses contrats, et sans lancer des centaines de requêtes simultanément |
| Icône du lanceur | Couche avant = la carte vectorielle + le logo Évoli du projet (PNG `drawable-nodpi`); monochrome = contour de la carte + tracé vectoriel du même logo (le système ne garde que l'alpha) | Demande du client; le logo existe déjà dans `docs/logo` (choix de la PO) |
| Constantes de premier niveau | Pas de `const val` de premier niveau : ktlint les veut en `SCREAMING_SNAKE_CASE` et la config detekt en PascalCase. On les met dans un `object` (privé ou non) | Sortir de ce conflit sans désactiver une règle |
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
- Couverture **Kover** : 95 % des lignes au minimum, bloquant (`koverVerifyDebug`); l'équipe vise le plus près
  possible de 100 % (100 % des lignes à P2A26E1-65). Les branches restantes sont celles que le compilateur
  Compose ajoute aux `@Composable` (masques `$changed`). Exclusions :
  `BuildConfig`, `ComposableSingletons*`, les fonctions `@Preview` et le code qui exige une caméra ou ML Kit
  (`CameraScanner*`, `ScanRouteKt`), ou l'application caméra et le sélecteur de photos du système
  (`PhotoPickersKt`).
- P2A26E1-132 : les classes de récupération, leurs DTO, leur mock et leur injection exigent
  **100 % des lignes par classe** (`koverVerifyRecovery`, dépendance de `koverVerifyDebug` en CI).
  `koverLogRecovery` donne le détail. Aucune exclusion supplémentaire; le seuil global est de 95 %,
  notamment pour la navigation partagée (`AppRoot`), exercée par les tests de parcours.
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

### Intégration continue

Le diagnostic du 13 novembre 2026 et les preuves sont dans [`docs/quality/ci-performance.md`](docs/quality/ci-performance.md).

- Outil : **Bitbucket Pipelines** (`bitbucket-pipelines.yml`), image `eclipse-temurin:21-jdk`.
- Sur chaque PR, deux étapes en parallèle : **Build, tests et analyse statique** (un seul appel Gradle,
  compilation partagée, rapports Kover et seuils inclus) et **Claude review**, conservée à l’identique.
- Les contrôles Android sont relancés sur chaque push dans `main`. Les parcours JVM utilisent
  `-Ppokeledger.testMocks=true`; les tests HTTP réels sont opt-in, avec URL explicites de la pile isolée.
- SDK Android installé avec `sdkmanager` à la première exécution, puis mis en cache (`android-sdk`), en même
  temps que des caches distincts de dépendances, transformations, sorties Gradle, wrapper et Robolectric.
  Garder les paquets installés alignés sur `compileSdk`; une plateforme ou des build-tools manquants sont réparés.
- Conteneur Android de 8 Go, tas Gradle de 3 Go, deux workers, JVM de test de 1 Go. La stratégie Kotlin
  utilise `-Pkotlin.compiler.execution.strategy=in-process` : c’est une propriété Gradle, pas un `-D` JVM.
  Délai de 30 minutes, sans retrait de contrôle; profils de durée et XML des tests conservés en artefacts.
- Intégrité vérifiée : distribution Gradle (`distributionSha256Sum`), `gradle-wrapper.jar` (comparé à la
  somme publiée par Gradle) et zip `commandlinetools` (SHA-256 fixe).
- Rapports en artefacts avec `capture-on: always`, pour les avoir aussi quand une étape échoue.
- Un pipeline = **un seul statut de build** dans la PR, quel que soit le nombre d'étapes. Le merge check
  Bitbucket « Minimum number of successful builds » doit donc valoir **1**.
- La clé personnalisée `definitions.android-setup` (ancre YAML) est acceptée par Bitbucket : le pipeline réussit.
- La revue Claude répartit le diff par fichiers en entrées de 180 000 octets maximum, documents de référence
  complets inclus dans chaque entrée (`scripts/prepare-review.mjs`). Aucun contenu textuel n'est tronqué :
  un fichier ou des références trop volumineux font échouer la préparation avec un message explicite.
  Les résultats sont réunis dans un commentaire; un refus dans une partie entraîne un verdict final de refus.
  Les interactions entre parties restent une limite déclarée de la revue. Les tests du découpage tournent
  avec Node dans l'étape de revue, dont la durée maximale est de 30 minutes.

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
| P2A26E1-28 (revue avant PR) | La relecture après un changement est plafonnée à 250 possessions : modifier une carte au-delà ramène la position à la 250e (« Voir la suite » reprend) | Compromis gardé. Tout relire enchaînerait jusqu'à 200 requêtes de 50 sur 10 000 cartes (risque de `429`). Relire seulement la carte modifiée décale la pagination par numéro de page : à la page suivante, une possession serait sautée (retrait) ou en double (ajout). La correction est une pagination par curseur dans le contrat, à proposer au backend quand il écrira `/collection/items` |
| P2A26E1-28 (revue CI, partie 2) | `onShown()` ne serait pas rappelé au retour d'une fiche modifiée, la liste resterait périmée | Faux en pratique : dans `PrivateNavigation`, la fiche remplace la Collection, donc `InventoryRoute` quitte la composition et son `LaunchedEffect` repart au retour. Vérifié par `comingBackFromACard_keepsTheTab_andReadsTheListOnlyAfterAChange`. En le vérifiant, l'onglet interne perdu au retour a été corrigé (gardé par `PrivateNavigation`) |
| P2A26E1-147 (revues en boucle) | Les ViewModels d'ajout d'un flux déjà fermé (une clé par flux, gardés par l'activité) continuent d'observer la photo du scan | Gardé (P3) : ils ne font que mettre à jour un état que plus personne n'affiche, sans requête; c'est la conception existante d'un ViewModel par flux. À revoir si l'ajout passe à Navigation Compose |
| P2A26E1-147 (revues en boucle) | « Filtres » ouvert/fermé n'est pas restauré après la mort du processus | Gardé (P3) : il revient fermé, sans perte de donnée; les filtres eux-mêmes restent appliqués et comptés sur la puce |
| P2A26E1-147 (revues en boucle) | Sur une tuile d'exemplaire, « Modifier » et « Retirer » restent actifs pendant l'envoi d'une photo | Gardé (P3) : les deux requêtes sont indépendantes, chacune protégée contre le double appui, et la fiche relit les possessions après chacune |
| P2A26E1-147 (revues en boucle) | Le filtre Pokémon avait jusqu’à 1025 choix sans recherche | Remplacé le 13 novembre 2026 à la demande de la PO : saisie directe du numéro national |
| P2A26E1-147 (revues en boucle) | L'image du haut de la fiche paraissait écrasée sur une capture du téléphone | Non reproduit : le cadre est en 5:7 (`aspectRatio` sur la boîte qui porte l'image) et aucun test ne montre d'écart. À vérifier sur le Galaxy avec la version actuelle |

### Ajustements scan et photos du 14 novembre 2026

- OCR : seuls le nom dans le haut de la carte et le numéro de collection XX/XX dans le bas sont utilisés.
  Le numéro Pokédex et le texte des attaques ne servent jamais de critères. Un nom partiel ou un numéro
  seul suffit aux suggestions; sans les deux, proposer la recherche manuelle. Les noms connus contenant
  le fragment lu sont des candidats. Les correspondances nom + numéro complet passent avant les autres.
- Aperçu, capture, OCR et photo conservée partagent le ViewPort CameraX et son cropRect; le cadre visible
  contient l'aperçu lui-même. Les photos de galerie ou de caméra système passent par un recadrage 5:7
  (zoom et position, confirmation ou annulation) avant livraison au formulaire. Décodage, recadrage et
  encodage restent hors du thread principal et limités à 2048 px pour l'éditeur. La photo en attente de
  recadrage est gardée dans un fichier du cache privé (hors du dossier partagé par le FileProvider) : une
  rotation ou l'arrêt de l'application ne la perd pas. Un échec de décodage ou d'encodage est signalé
  (`Unreadable`) et ne bloque jamais le dialogue.
- Scan sur Core réel : le numéro lu est demandé tel qu'imprimé et sans ses zéros de tête (`025` et `25`),
  car Core main compare le numéro tel qu'il est stocké.
- Core origin/main expose actuellement `set.total` (secrètes comprises) comme `printedTotal`
  (`src/cards/card-view.ts`). L'adaptation Android retire ce dénominateur non fiable des cartes réelles,
  y compris dans les possessions; elle garde le numéro et ne fabrique aucune taille imprimée.
  Core `develop` (P2A26E1-192) renvoie désormais `printedTotal: null` partout et ajoute `total` à `GET /sets`
  (total fournisseur, secrètes comprises, jamais affiché comme total imprimé); l'adaptation reste jusqu'à un vrai
  total imprimé. Détail dans `docs/integration/backend-integration.md` (« Numéros imprimés et scan »).
  Le backend doit conserver séparément le total du catalogue et le total imprimé fourni par la source.
  Les DTO des mocks gardent leurs vrais dénominateurs imprimés.

- Échanges (15 novembre 2026) : une proposition peut joindre des possessions choisies dans l’inventaire,
  via l’inventaire puis la fiche limitée à « Ajouter à la proposition ». Chaque ajout revient à l’offre;
  le parcours peut être répété, avec une quantité par finition. Aucun ajout automatique aux offres publiques, aucun retrait d'inventaire
  ni de classeur. Extension **proposée** de `POST /trade-proposals` (`offeredItems`) et des réponses
  (`offeredCards`), sans nouvelle route. Réalisée dans le mock et Android; non livrée par Core.
  Les instantanés visibles aux deux participants ne contiennent ni identifiant de possession ni photo privée.
  Un serveur qui ignore `offeredItems` crée quand même la proposition simple : Android l'annonce envoyée
  sans les cartes (`PROPOSED_WITHOUT_CARDS`), jamais comme un échec, pour éviter un doublon au réessai.
- Classeurs : enregistrer pendant un glisser (deuxième doigt) relâche la carte glissée; elle ne reste ni
  décalée ni à faire défiler la grille.


### Social — décisions de la PO du 15 novembre 2026

- Échanges devient **Social**, avec Échanges, Amis et Rechercher, selon la maquette validée. Les échanges existants restent disponibles; Mon profil est aussi accessible depuis Social.
- Le pseudo `username` choisi à l’inscription est l’identifiant public unique et immuable (règles Auth actuelles). La clé interne `id` reste opaque. `displayName`, initialisé au pseudo, est librement modifiable (1–20 points de code après trim, espaces et accents permis). La recherche trouve les pseudos partiels ou complets, sans distinction de casse, jamais les noms affichés; chaque résultat montre nom affiché, pseudo et avatar.
- Même un profil privé peut apparaître dans la recherche avec son identité minimale; seul un profil public ou ami est ouvrable. Tous les classeurs suivent la visibilité du profil et sont consultables en lecture seule; **aucun inventaire d’autrui**, ni stock, doubles ou valeur. Les photos personnelles des cartes restent visibles dans les classeurs autorisés.
- Avatar depuis galerie ou caméra, recadrage carré avec zoom/repositionnement et aperçu rond. Routes et corps proposés dans [docs/api/social-contract.md](docs/api/social-contract.md). Services supplémentaires simulés par l’interrupteur profil, sans modification backend. Avec Core réel, les classeurs sociaux restent une démonstration locale et ne représentent pas les classeurs distants d’autres comptes.
- Cette décision remplace les restrictions précédentes qui retiraient le nom affiché et limitaient l’ajout d’amis à un identifiant opaque. Les routes de demande d’amis gardent `recipientId` après résolution du pseudo. Le contact conserve ses restrictions aux propositions acceptées.
