# Contrat API — Catalogue et inventaire (`/catalog/*`, `/collection/*`)

Récit P2A26E1-22 « Ajouter des cartes du catalogue ou saisies manuellement » (RU06 ; frontend FE-09,
backend BE-07). Service : **Core**.

> **Statut : proposé par le frontend, à valider par le backend.** Le schéma Prisma de Core est encore vide :
> aucune de ces routes n'existe. Le frontend les propose en suivant l'architecture (`docs/` du dépôt
> d'infrastructure) et les règles RM-INV-01 à 15, RM-CAT-12 à 14. Le mock `MockInventoryApi` /
> `MockCatalogApi` répond exactement comme ce document; toute modification est reportée ici, puis dans les
> DTO et les tests.

## Principes

- Toutes les routes sont privées : `Authorization: Bearer <token>` (voir `auth.md`). Un `401 UNAUTHORIZED`
  veut dire session perdue (reconnexion). Un `403` ne déconnecte pas.
- Une **possession** = utilisateur + carte + finition + quantité (RM-INV-01). L'utilisateur vient de la
  session, jamais du corps de la requête. Une possession d'un autre compte est invisible : `404`.
- Finitions : `normal`, `holo`, `reverse` (pas de `promo`). Pas d'état physique, pas de langue : l'anglais.
- Une opération refusée n'a **aucun effet** (RM-INV-14).
- Le scan et la recherche ne créent jamais de possession (RM-SCN-08) : seul `POST /collection/items` en crée.
- Format d'erreur commun : `{ "statusCode", "code", "message", "errors": [{ "field", "code" }] }`. L'application
  traduit `code`; elle n'affiche jamais `message`.

## Parcours

| Étape | L'application fait | Le serveur répond |
| --- | --- | --- |
| Choisir une carte | `GET /catalog/cards?query=eevee&page=1` | `200` avec une page de cartes |
| Ajouter (catalogue) | `POST /collection/items` avec `cardId`, `finish`, `quantity` | `201` (nouvelle possession) ou `200` (cumulée), avec le **total** |
| Carte absente de l'API | `POST /catalog/verify`, puis `POST /collection/local-cards`, puis `POST /collection/items` | voir ci-dessous |
| Voir l'inventaire | `GET /collection/items?page=1` | `200` avec une page de possessions |
| Changer la finition | `PATCH /collection/items/{id}` avec `finish` | `200` avec la possession résultante |

## Cartes du catalogue

### `GET /catalog/cards`

Paramètres : `query` (nom, optionnel, 100 caractères au plus), `page` (défaut 1), `pageSize` (défaut 20,
50 au plus). Liste paginée (RM-CAT-13), **classée par pertinence** : les noms qui commencent par `query` d'abord, puis ceux dont un mot commence par `query`, puis ceux qui la contiennent (la plus proche du début d'abord). Le classement se fait avant la pagination.

```json
{
  "items": [
    {
      "id": "9a5d1c0e-3b2f-4c59-8d41-7e6f0a1b2c3d",
      "name": "Eevee",
      "collectorNumber": "133/165",
      "setName": "151",
      "category": "pokemon",
      "rarity": "Common",
      "availableFinishes": ["normal", "holo", "reverse"],
      "isLocal": false
    }
  ],
  "page": 1,
  "pageSize": 20,
  "total": 1
}
```

| Champ | Règles |
| --- | --- |
| `id` | Identifiant de la carte **dans PokeLedger**. Ce n'est pas l'identifiant du fournisseur Cardex, qui reste côté serveur |
| `collectorNumber` | Numéro de collection affiché sur la carte (`133/165`). Distinct du numéro Pokédex |
| `setName` | Extension officielle; `null` pour une carte locale (jamais dans un set officiel) |
| `category` | `pokemon`, `trainer` ou `energy` |
| `rarity` | Texte du fournisseur ou `null` |
| `availableFinishes` | Finitions déduites des clés de prix de la carte (RM-INV-03); les trois si le fournisseur n'en donne aucune |
| `isLocal` | `true` pour une carte créée par l'utilisateur |

### `POST /catalog/verify`

Demande au serveur si la carte existe chez le fournisseur (RM-CAT-14).

```json
{ "name": "Pikachu des Alpes", "collectorNumber": "12/99" }
```

`200 OK` :

```json
{ "verdict": "absent", "verificationId": "c2f7e6a4-5b1d-4e0a-9f3c-1d2e3f4a5b6c", "matches": [] }
```

| `verdict` | Sens | L'application |
| --- | --- | --- |
| `found` | Le fournisseur connaît la carte : `matches` la liste | Propose ces cartes du catalogue; ne crée rien |
| `absent` | Le fournisseur répond et ne la connaît pas : `verificationId` est fourni, valable 15 minutes | Permet de créer la carte locale |
| `unavailable` | Le fournisseur ne répond pas | Message d'indisponibilité; **jamais** « non répertoriée »; création refusée |

| Statut | `code` | Quand |
| --- | --- | --- |
| `400` | `VALIDATION_FAILED` | `name` vide ou trop long (100 caractères au plus) |

## Carte locale

### `POST /collection/local-cards`

Crée une carte propre à l'utilisateur (RM-CAT-12) : identifiant et propriétaire propres, aucun identifiant
Cardex, aucun set officiel. Exige un verdict `absent` récent.

```json
{
  "name": "Pikachu des Alpes",
  "collectorNumber": "12/99",
  "category": "pokemon",
  "rarity": "Rare",
  "verificationId": "c2f7e6a4-5b1d-4e0a-9f3c-1d2e3f4a5b6c"
}
```

| Champ | Règles |
| --- | --- |
| `name` | Obligatoire. 100 caractères au plus. Le serveur retire les espaces autour |
| `collectorNumber` | Optionnel. 20 caractères au plus |
| `category` | Obligatoire : `pokemon`, `trainer`, `energy` |
| `rarity` | Optionnelle. 50 caractères au plus |
| `verificationId` | Obligatoire : celui du dernier `absent` pour ce `name` |

`201 Created` : la carte (même forme que dans `GET /catalog/cards`, `isLocal: true`, `setName: null`,
`availableFinishes` : les trois).

| Statut | `code` | Quand |
| --- | --- | --- |
| `400` | `VALIDATION_FAILED` | champs invalides : `errors` en donne un par champ (`REQUIRED`, `TOO_LONG`, `INVALID`) |
| `409` | `VERIFICATION_REQUIRED` | `verificationId` absent, expiré, d'un autre compte ou d'un autre nom : refaire la vérification |

## Inventaire

### `POST /collection/items`

Ajoute des exemplaires. `quantity` est un **incrément** : ajouter 2 puis 3 donne 5 (RM-INV-06). Le cumul est
atomique : deux ajouts simultanés ne perdent aucun exemplaire.

```json
{ "cardId": "9a5d1c0e-3b2f-4c59-8d41-7e6f0a1b2c3d", "finish": "holo", "quantity": 2 }
```

| Champ | Règles |
| --- | --- |
| `cardId` | Obligatoire. Une carte du catalogue ou une carte locale **du même compte** |
| `finish` | Obligatoire. Une des `availableFinishes` de la carte |
| `quantity` | Obligatoire. Entier de 1 à 2 147 483 647. **Aucun plafond de 10 000** |

`201 Created` (nouvelle possession) ou `200 OK` (cumul sur une possession existante), même corps :

```json
{
  "id": "7b1e4d2a-6c3f-4a8e-b5d0-9e8f7a6b5c4d",
  "card": { "id": "9a5d1c0e-3b2f-4c59-8d41-7e6f0a1b2c3d", "name": "Eevee", "...": "..." },
  "finish": "holo",
  "quantity": 5
}
```

`quantity` de la réponse est le **total** après ajout.

| Statut | `code` | Quand |
| --- | --- | --- |
| `400` | `VALIDATION_FAILED` | `quantity` : `REQUIRED`, `NOT_INTEGER`, `NOT_POSITIVE`; `finish` : `INVALID`, `NOT_AVAILABLE`; `cardId` : `REQUIRED`, `INVALID` |
| `404` | `CARD_NOT_FOUND` | carte inconnue, ou carte locale d'un autre compte (même réponse) |
| `409` | `QUANTITY_OVERFLOW` | le total dépasserait 2 147 483 647 |
| `429` | `TOO_MANY_REQUESTS` | trop de requêtes |

### `GET /collection/items`

Possessions du compte, paginées (`page`, `pageSize` comme pour le catalogue), triées par nom de carte puis
finition. Une collection vide donne `200` avec `items: []` et `total: 0` : ce n'est pas une erreur
(RM-INV-15).

```json
{ "items": [ { "id": "...", "card": { "...": "..." }, "finish": "holo", "quantity": 5 } ], "page": 1, "pageSize": 20, "total": 1 }
```

### `PATCH /collection/items/{id}`

Change la finition d'une possession (RM-INV-05). Si le compte possède déjà cette carte dans la finition
visée, les deux possessions sont **fusionnées** et les quantités s'additionnent. 🟡 *Règle RM-INV-08 à écrire
côté backend : cette somme est la proposition du frontend.*

```json
{ "finish": "reverse" }
```

`200 OK` : la possession résultante (même corps que `POST /collection/items`). Si la fusion a eu lieu, `id`
est celui de la possession conservée.

| Statut | `code` | Quand |
| --- | --- | --- |
| `400` | `VALIDATION_FAILED` | `finish` : `INVALID`, `NOT_AVAILABLE` |
| `404` | `ITEM_NOT_FOUND` | possession inconnue ou d'un autre compte |
| `409` | `QUANTITY_OVERFLOW` | la fusion donnerait un total au-delà de 2 147 483 647 |

## Erreurs communes

| Statut | `code` | Quand |
| --- | --- | --- |
| `401` | `UNAUTHORIZED` | session absente, expirée ou révoquée |
| `500` | `INTERNAL_ERROR` | erreur inattendue |

## État dans l'application

- Mocks : `pokeledger.mock.catalog` et `pokeledger.mock.inventory` (voir le README). Le catalogue est une
  liste fixe (`MockCatalogData`); les possessions et les cartes personnelles sont gardées en mémoire par
  `MockInventoryApi`, perdues à la fermeture de l'application.
- Le jeton Bearer est envoyé par le client OkHttp partagé (connexion, P2A26E1-68); un `401` renvoie à la
  connexion (`SessionLostInterceptor`). Les mocks ne vérifient pas le jeton.
- Écrans : choix d'une carte (recherche + page suivante), ajout (finition, quantité), carte hors catalogue
  (vérification puis création), inventaire avec changement de finition. Thème Évoli, clair et sombre.
