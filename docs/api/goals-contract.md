# Contrat API — Objectifs et wishlist (`/goals/*`)

> **Mise à jour du 13 novembre 2026 (plan A1)** : `GET /goals/{id}?sort=number` (extension, numéro, id; inconnus en dernier), `isSecret` nullable (null = non secrète), progression du serveur affichée sans recalcul contradictoire. Toutes les finitions sont additionnées (décision de la PO).

Récits P2A26E1-37 « Gérer les objectifs et la wishlist » (RU11 ; frontend FE-13, backend BE-12) et P2A26E1-40
« Calculer la progression des objectifs » (RU12). Service : **Core**.

> **Statut : proposé par le frontend, à valider par le backend.** Core n'a encore aucune route d'objectifs
> (relevé de toutes les branches le 2026-11-05).
> Le frontend les propose en suivant l'architecture (schéma `goals`, `docs/` du dépôt d'infrastructure) et les
> règles RM-GOL-01 à 12. Le mock `MockGoalsApi` répond exactement comme ce document; toute modification est
> reportée ici, puis dans les DTO et les tests.

## Principes

- Toutes les routes sont privées : `Authorization: Bearer <token>` (voir `docs/api/auth.md`). Un `401 UNAUTHORIZED`
  veut dire session perdue (reconnexion). L'utilisateur vient de la session, jamais du corps de la requête.
  Un objectif d'un autre compte est invisible : `404 GOAL_NOT_FOUND` (même réponse qu'un objectif inconnu).
- **Wishlist et objectifs ont la même structure** (RM-GOL-01) : un objectif a un `kind` (`wishlist`, `set` ou
  `custom`). Un seul stock de cartes recherchées; aucune route séparée pour la wishlist. Aucune unicité de la
  wishlist n'est imposée (à confirmer).
- Une **carte recherchée** (`target`) = carte + `targetQuantity` (entier de 1 à 2 147 483 647) + `priority`
  (`high`, `medium`, `low` : Haute, Moyenne, Basse; sans rapport avec la priorité des tickets Jira) (RM-GOL-03).
- Une carte recherchée mais non possédée **ne crée aucune possession** (RM-GOL-04) : `owned` vaut 0. Ajouter ou
  retirer une carte recherchée ne change jamais l'inventaire.
- Une carte peut figurer dans **plusieurs objectifs** (RM-GOL-05) : `owned` est le total possédé (toutes finitions)
  et n'est jamais réservé ni multiplié ; chaque objectif le lit indépendamment. Il est recalculé à chaque lecture
  (RM-GOL-12). Par carte : `acquis = min(owned, targetQuantity)`, `manquant = max(targetQuantity − owned, 0)` (RM-GOL-06).
- **Doublon dans un objectif (RM-GOL-08, règle proposée)** : une même carte ne peut figurer qu'une fois dans
  un objectif. Un doublon est **refusé** (`DUPLICATE_CARD`), jamais fusionné ni additionné, donc sans double
  comptage. Pour viser plus d'exemplaires, on augmente `targetQuantity`.
- **Cartes secrètes (RM-GOL-09, décision PO du 20 novembre 2026)** : un objectif d'extension inclut
  **toutes les secrètes automatiquement**, séparées du set de base et hors du pourcentage principal.
  `isSecret` vient du serveur, sans déduction Android par numéro ou rareté. Sans modification backend :
  Android lit `GET /catalog/cards?setId=&secret=true` et les possessions de cette extension pour compléter
  les anciens objectifs en lecture seulement (cible 1, priorité Moyenne pour les nouvelles secrètes).
  Les quantités et priorités déjà explicites restent. À la création, les secrètes sont envoyées dans `targets`
  avec la priorité choisie; à l'enregistrement d'un objectif existant, les cibles affichées sont persistées par
  le `PATCH` existant. Aucune écriture automatique à l'ouverture; avant cet enregistrement, les secrètes
  ajoutées à la lecture sont une projection Android et ne sont pas encore des cibles sur les autres clients.
- **Objectif vide (RM-GOL-07, règle proposée)** : un objectif sans carte est valide (`targets: []`) ; l'écran
  l'affiche explicitement, sans pourcentage (« — »).
- **Progression (règle choisie avec la PO, RM-GOL-11 toujours ouverte avec le client)** : une carte est
  **atteinte** quand `owned` (toutes finitions confondues) est au moins `targetQuantity`. `progress` =
  `{ completed, total }` : cartes atteintes sur cartes comptées. Un objectif d'extension ne compte pas ses
  secrètes (RM-GOL-09); une wishlist ou une sélection compte toutes ses cartes. Le serveur la calcule à chaque
  lecture (RM-GOL-12) : ajouter une carte recherchée à l'inventaire la fait monter. L'application affiche
  `round(completed / total × 100)` %, jamais 100 % avant que toutes les cartes soient atteintes (6 sur 9 :
  67 %, 112 sur 165 : 68 %, comme la maquette). Si le client tranche « toutes les finitions », seule la
  définition d'« atteinte » change côté serveur.
- Une opération refusée n'a **aucun effet**.
- Format d'erreur commun : `{ "statusCode", "code", "message", "errors": [{ "field", "code" }] }`. L'application
  traduit `code`; elle n'affiche jamais `message`.

## Parcours

| Étape | L'application fait | Le serveur répond |
| --- | --- | --- |
| Voir les objectifs | `GET /goals` | `200` avec la liste et la progression (sans pagination : 100 objectifs au plus par compte) |
| Voir les cartes manquantes | `GET /goals/missing` | `200` avec les cartes manquantes de tous les objectifs |
| Ouvrir un objectif | `GET /goals/{id}` | `200` avec ses cartes recherchées |
| Choisir une extension | `GET /sets` (catalogue, `docs/api/inventory.md`) | `200` avec les extensions; l'application garde celles qui sont prises en charge |
| Créer | `POST /goals` | `201` avec l'objectif complet |
| Modifier | `PATCH /goals/{id}` (nom et cartes) | `200` avec l'objectif complet |
| Supprimer | `DELETE /goals/{id}` | `200` avec `{ "id" }` |

L'application n'affiche un succès **qu'après** la réponse `2xx`; elle relit ensuite la liste.

## Routes

### `GET /goals`

```json
{
  "items": [
    { "id": "5d0c…", "name": "Ma wishlist", "kind": "wishlist", "setId": null, "setName": null, "targetCount": 3,
      "progress": { "completed": 1, "total": 3, "acquired": 4, "target": 7, "missing": 3 } },
    { "id": "7a1e…", "name": "Compléter 151", "kind": "set", "setId": "sv3pt5", "setName": "151", "targetCount": 10,
      "progress": { "completed": 6, "total": 9, "acquired": 6, "target": 9, "missing": 3 },
      "secretProgress": { "completed": 0, "total": 1, "acquired": 0, "target": 1, "missing": 1 } }
  ]
}
```

Trié par nom. `targetCount` compte toutes les cartes recherchées (base et secrètes); `progress` suit la règle
des principes. Sans `progress`, l'application ne compte aucune carte atteinte (aucun succès inventé).

Quantités de `progress` et de `secretProgress` (P2A26E1-40, **proposition à valider par le backend**) : en
**cartes** `completed` sur `total`; en **exemplaires** `acquired` (somme de `min(owned, targetQuantity)`, RM-GOL-06),
`target` (somme des `targetQuantity`) et `missing` (somme de `max(targetQuantity − owned, 0)`). Une valeur
absente vaut 0 (`missing` est alors déduit de `target − acquired`); sans `target`, l'écran n'affiche pas la
ligne des exemplaires. `secretProgress` ne paraît que pour un objectif d'extension qui contient des cartes
secrètes (RM-GOL-09, Q8) : elles ne sont **jamais** dans `progress` ni dans son pourcentage. Une wishlist et un
objectif ont les mêmes règles (RM-GOL-01, Q19); les secrètes qu'ils contiennent comptent dans `progress`.

### `GET /goals/missing`

Les cartes encore manquantes de **tous** les objectifs du compte, pour la section « Cartes manquantes » :
chaque carte une seule fois, avec son plus grand manque et sa priorité la plus haute (une carte recherchée par
deux objectifs ne manque pas deux fois : les exemplaires possédés ne sont jamais réservés, RM-GOL-05).
Triées par priorité (Haute d'abord), puis par nom.

```json
{
  "items": [
    { "card": { "id": "sv8pt5-60", "name": "Umbreon", "...": "..." }, "missing": 1, "priority": "high", "goalCount": 1 }
  ]
}
```

Une carte d'une priorité inconnue est ignorée.

### `GET /goals/{id}`

```json
{
  "id": "7a1e…",
  "name": "Compléter 151",
  "kind": "set",
  "setId": "sv3pt5",
  "setName": "151",
  "progress": { "completed": 0, "total": 1, "acquired": 1, "target": 2, "missing": 1 },
  "secretProgress": null,
  "targets": [
    {
      "card": { "id": "sv3pt5-133", "name": "Eevee", "setId": "sv3pt5", "setName": "151", "number": "133",
                "printedTotal": 165, "supertype": "Pokémon", "rarity": "Common",
                "availableFinishes": ["normal", "holo"], "isLocal": false },
      "targetQuantity": 2,
      "priority": "high",
      "owned": 1,
      "isSecret": false
    }
  ]
}
```

`card` a la forme de `docs/api/inventory.md`. Les cartes sont triées par nom.

### `POST /goals`

```json
{
  "name": "Compléter 151",
  "kind": "set",
  "setId": "sv3pt5",
  "defaultPriority": "medium",
  "targets": [
    { "cardId": "sv3pt5-133", "targetQuantity": 1, "priority": "high" }
  ]
}
```

| Champ | Règles |
| --- | --- |
| `name` | Obligatoire. 100 caractères au plus. Le serveur retire les espaces autour |
| `kind` | Obligatoire : `wishlist`, `set` ou `custom` |
| `setId` | Obligatoire si `kind` = `set` (identifiant d'une extension prise en charge de `GET /sets`), sinon ignoré |
| `defaultPriority` | Optionnelle (défaut `medium`). Pour `kind` = `set` : priorité des cartes de base ajoutées par le serveur |
| `targets` | Optionnel. Cartes recherchées explicites. Pour `kind` = `set`, le serveur ajoute **toutes les cartes du set de base** avec `targetQuantity` 1 et `defaultPriority` (l'utilisateur ne les saisit pas une à une, RM-GOL-02); une entrée explicite pour la même carte remplace la valeur par défaut |

Chaque entrée : `cardId` (carte du catalogue ou carte locale **du même compte**), `targetQuantity`, `priority`.

`201 Created` : l'objectif complet (même forme que `GET /goals/{id}`).

| Statut | `code` | Quand |
| --- | --- | --- |
| `400` | `VALIDATION_FAILED` | `errors` donne un code par champ : `name` (`REQUIRED`, `TOO_LONG`), `kind` (`INVALID`), `setId` (`REQUIRED`, `NOT_FOUND`), `targets[i].cardId` (`CARD_NOT_FOUND`, `DUPLICATE_CARD`), `targets[i].targetQuantity` (`REQUIRED`, `NOT_INTEGER`, `NOT_POSITIVE`, `TOO_LARGE`), `targets[i].priority` (`INVALID`). `i` est la position dans `targets` |

### `PATCH /goals/{id}`

Remplace le nom et la liste des cartes recherchées (le `kind` et l'extension ne changent plus) :

```json
{ "name": "Ma wishlist", "targets": [{ "cardId": "sv3pt5-133", "targetQuantity": 3, "priority": "low" }] }
```

Mêmes règles et mêmes erreurs que `POST`. `200 OK` : l'objectif complet. `404 GOAL_NOT_FOUND` : objectif inconnu ou d'un autre compte.

### `DELETE /goals/{id}`

Supprime l'objectif et ses cartes recherchées; **l'inventaire et les autres objectifs ne changent pas**. `200 OK` :
`{ "id": "7a1e…" }`. `404 GOAL_NOT_FOUND` : déjà supprimé, ou d'un autre compte.

## Erreurs communes

| Statut | `code` | L'application |
| --- | --- | --- |
| `401` | `UNAUTHORIZED` | Session perdue : retour à la connexion |
| `429` | `TOO_MANY_REQUESTS` | « Trop de requêtes, réessayez plus tard »; la saisie est conservée |
| `5xx` / réseau coupé | – | Message d'erreur; la saisie est conservée; aucun succès affiché |

## État dans l'application

- Onglet « Objectifs » de la barre du bas : les objectifs avec leur pourcentage, leur ligne « Sélection
  personnelle · 6 cartes sur 9 » et leur barre de progression, puis « Cartes manquantes » (priorité Haute,
  Moyenne, Basse). Création, modification, suppression avec confirmation. Rien n'est écrit localement : la
  liste et les cartes manquantes sont relues à chaque ouverture de l'onglet, donc la progression suit les
  cartes ajoutées depuis.
- Chaque objectif affiche : le pourcentage (cartes atteintes sur cartes comptées, entre 0 et 100 %, « — » pour un
  objectif vide), « 4 sur 7 exemplaires · manque 3 », « Objectif terminé » quand toutes les cartes sont atteintes
  (jamais pour un objectif vide) et, pour une extension, « Cartes secrètes : 1 sur 1 · 0 exemplaire manquant » à
  part. Chargement, liste vide, erreur réseau (avec « Réessayer », la liste affichée restant en place en cas
  d'échec d'une relecture) et objectif terminé sont des états distincts. Tirer la liste vers le bas la relit, même vide ou en erreur. Les mots « exemplaire » et « manquant » s’accordent (pluriels Android).
- Le mock (`pokeledger.mock.goals=true`) garde les objectifs du compte connecté dans le serveur simulé
  (`MockServer`, persistant), lit `owned` dans l'inventaire simulé et calcule la progression avec la même règle
  que l'application (`GoalRules.progress`). Le compte de démo Ash démarre avec « Famille Évoli » (6 cartes sur
  9) et « Extension 151 » (`MockSeed`).
- Points à confirmer avec le backend (P2A26E1-17) : unicité de la wishlist, règle de doublon, plafonds
  (100 objectifs, nombre de cartes par objectif), routes `GET /goals/missing` et `GET /sets`, règle de
  progression (RM-GOL-11 avec le client), quantités et `secretProgress` de P2A26E1-40.
  **RM-GOL-11 reste ouverte** (toutes les finitions ou une seule par carte) : la règle appliquée est « exemplaires de
  toutes les finitions additionnés », isolée dans `GoalTarget` et `GoalRules`; si le client choisit l'autre règle, seul
  le calcul de `owned` / « atteinte » change, pas le format.

## Couverture des règles RM-GOL

Core n'a encore aucune route ni aucun modèle d'objectifs : seules les règles de `pokeledger-infra/docs`
sont décidées. Le contrat et le mock ci-dessus sont une proposition du frontend.

- **Décidées et appliquées** : RM-GOL-01 à 06, 09 et 12.
- **« À écrire » côté backend, règle proposée ici** : RM-GOL-07 (objectif vide valide, sans pourcentage) et
  RM-GOL-08 (doublon refusé, `DUPLICATE_CARD`).
- **Ouverte avec le client, règle provisoire choisie avec la PO** : RM-GOL-11 (une carte compte quand ses
  exemplaires, toutes finitions confondues, atteignent la cible).
- **Non mise en œuvre** : RM-GOL-10 (cartes locales). Le formulaire ne propose que les cartes du catalogue
  officiel; une carte locale ne peut donc pas augmenter la complétion d'une extension officielle. Le mock
  accepte déjà une carte locale du même compte dans un objectif, comme le prévoit le contrat.
