# Contrat API — Catalogue et inventaire (`/cards`, `/sets`, `/catalog/*`, `/collection/*`)

> Intégration main/v0.1.0 : ce document décrit la surface Android et ses propositions. Les routes réellement livrées, leurs écarts et les adaptateurs utilisés sont documentés dans [backend-integration.md](../integration/backend-integration.md). Ne pas déduire de ce contrat proposé qu’une route existe dans la release backend.

Récits P2A26E1-22 « Ajouter des cartes du catalogue ou saisies manuellement » (RU06 ; frontend FE-09,
backend BE-07), P2A26E1-28 « Consulter son inventaire et ses doubles » (RU08), P2A26E1-13 et P2A26E1-77
(catalogue). Service : **Core**.

> **Statut : proposé par le frontend, à valider par le backend.** Relevé des dépôts backend le 2026-11-05,
> toutes les branches : Core n'expose que `GET /cards` (route temporaire de développement, filtres `name`,
> `setId`, `rarity`, `supertype`, `type`, réponse `[{ "id" }]` sans pagination) et propose `GET /cards/:cardId`
> (`ROUTES.md`, branche `docs/routes`). Le frontend utilise **ces chemins et ces noms de paramètres**; ce que
> Core n'a pas encore (pagination, champs de la carte, `number`, `nationalPokedexNumber`, `finish`,
> `GET /sets`, inventaire) est une proposition, signalée comme telle. Les champs d'une carte reprennent les
> noms de la table `catalog.cards` de Core (`id`, `setId`, `name`, `number`, `rarity`, `supertype`, `types`,
> `imageSmall`). Les mocks `MockCatalogApi` / `MockInventoryApi` répondent exactement comme ce document;
> toute modification est reportée ici, puis dans les DTO et les tests.

## Principes

- Toutes les routes sont privées : `Authorization: Bearer <token>` (voir `auth.md`). Un `401 UNAUTHORIZED`
  veut dire session perdue (reconnexion). Un `403` ne déconnecte pas.
- Une **possession** = utilisateur + carte + finition + quantité (RM-INV-01). L'utilisateur vient de la
  session, jamais du corps de la requête ni du chemin. Une possession d'un autre compte est invisible : `404`.
- Finitions : `normal`, `holo`, `reverse` (pas de `promo`). Pas d'état physique, pas de langue : l'anglais.
- Une opération refusée n'a **aucun effet** (RM-INV-14).
- Le scan et la recherche ne créent jamais de possession (RM-SCN-08) : seul `POST /collection/items` en crée.
- Format d'erreur commun : `{ "statusCode", "code", "message", "errors": [{ "field", "code" }] }`. L'application
  traduit `code`; elle n'affiche jamais `message`.

## Parcours

| Étape | L'application fait | Le serveur répond |
| --- | --- | --- |
| Parcourir ou chercher le catalogue | `GET /cards?name=eevee&page=1&pageSize=10` | `200` avec une page de cartes |
| Ouvrir une fiche | `GET /cards/{cardId}` | `200` avec la carte, `404 CARD_NOT_FOUND` |
| Lister les extensions | `GET /sets` | `200` avec toutes les extensions |
| Ajouter (catalogue) | `POST /collection/items` avec `cardId`, `finish`, `quantity` | `201` (nouvelle possession) ou `200` (cumulée), avec le **total** |
| Carte absente de l'API | `POST /catalog/verify`, puis `POST /collection/local-cards`, puis `POST /collection/items` | voir ci-dessous |
| Voir l'inventaire | `GET /collection/items?page=1` (filtres et ordre facultatifs) | `200` avec une page de possessions |
| Voir l'inventaire par extension | `GET /collection/sets?page=1` (mêmes filtres de recherche) | `200` avec une page d'extensions, chacune avec ses premières cartes |
| Voir les doubles | `GET /collection/items?minQuantity=2` et `GET /collection/summary?minQuantity=2` | `200` avec les possessions doublées, puis leurs totaux |
| Scanner une carte | `POST /catalog/match` avec ce que l'OCR a lu | `200` avec une page de candidats (jamais de possession créée) |
| Changer la finition | `PATCH /collection/items/{id}` avec `finish` | `200` avec la possession résultante |
| Retirer une possession | `DELETE /collection/items/{id}` (après confirmation) | `200` avec `{ "id" }` |

## Cartes du catalogue

### `GET /cards`

Chemin et filtres de la route de Core, comparés **exactement, sans égard à la casse**, tous combinés :
`name`, `setId`, `rarity`, `supertype` (`Pokémon`, `Trainer`, `Energy`). **Proposés en plus** : `number`
(numéro de collection : `133`, `0133` et `133/165` désignent la même carte), `nationalPokedexNumber` (1 à
1025; une espèce, donc plusieurs cartes possibles, toutes extensions; le **filtre Pokémon** de l'application,
P2A26E1-147, envoie aussi ce paramètre : si l'utilisateur a en plus tapé un autre numéro Pokédex dans la
recherche, aucune carte ne peut répondre aux deux et l'application n'envoie pas de requête), `finish` (`normal`, `holo`, `reverse`),
`page` (défaut 1) et `pageSize` (défaut 20, 50 au plus). Un paramètre absent n'est pas envoyé. Écarts avec la
route actuelle de Core, à valider :

- `name` : Core compare le nom **exactement**; l'application l'envoie pendant la frappe (après 300 ms de pause)
  et attend une recherche **par contenu, classée par pertinence** : le nom qui commence par le texte, puis un
  mot qui commence par le texte, puis le nom qui le contient (le plus près du début d'abord).
- Réponse : Core renvoie aujourd'hui `[{ "id" }]` sans pagination; l'application attend la page ci-dessous.
  Sans critère, la liste est tout le catalogue, page par page (RM-CAT-13).
- Core refuse aujourd'hui les paramètres inconnus (`400`) : `page`, `pageSize` et les filtres proposés sont à
  ajouter à sa liste.

```json
{
  "items": [
    {
      "id": "sv3pt5-133",
      "name": "Eevee",
      "setId": "sv3pt5",
      "setName": "151",
      "number": "133",
      "printedTotal": 165,
      "rarity": "Common",
      "supertype": "Pokémon",
      "types": ["Colorless"],
      "nationalPokedexNumbers": [133],
      "imageSmall": "https://…",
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
| `id` | Identifiant opaque du fournisseur, comme `catalog.cards.id` (`sv3pt5-133`). L'application n'en déduit rien |
| `number`, `printedTotal` | Numéro imprimé et taille du set imprimée après lui : l'application affiche `133/165`. Distincts du numéro Pokédex. Une carte locale garde le numéro saisi |
| `setId`, `setName` | Extension officielle; `null` pour une carte locale (jamais dans un set officiel) |
| `supertype` | `Pokémon`, `Trainer` ou `Energy`, lu sans égard à la casse ni à l'accent. Inconnu : Pokémon |
| `rarity` | Texte du fournisseur ou `null`. Le filtre de l'application propose une liste provisoire de raretés connues |
| `nationalPokedexNumbers` | Numéros nationaux des espèces de la carte; vide pour Dresseur et Énergie |
| `imageSmall` | URL **https** de l'image, ou `null`. Affichée dans le catalogue, l'inventaire, la fiche, les classeurs, les objectifs et les candidats du scan (P2A26E1-19, P2A26E1-147); un cadre neutre « Pas d'image » si absente, en `http://` ou en échec. Le catalogue simulé n'en donne **aucune** : le client ne veut pas de fausses images |
| `availableFinishes` | Finitions déduites des clés de prix de la carte (RM-INV-03); les trois si le fournisseur n'en donne aucune |
| `isLocal` | `true` pour une carte créée par l'utilisateur |

| Statut | `code` | Quand |
| --- | --- | --- |
| `400` | `VALIDATION_FAILED` | page invalide, `name` de plus de 100 caractères, `setId` inconnu |
| `403` | `SET_NOT_SUPPORTED` | extension non prise en charge (RM-CAT-09); l'application ne la propose pas au filtre |

### `GET /cards/{cardId}` (proposé par `ROUTES.md` de Core)

La carte, même forme qu'un élément de `GET /cards`. `404 CARD_NOT_FOUND` si elle est inconnue. Sert la fiche
d'une carte que l'utilisateur ne possède pas; pour une carte possédée, la fiche lit la carte dans ses
possessions (une carte locale n'est pas dans le catalogue).

### `GET /sets` (proposé)

Toutes les extensions, sans pagination (environ 200), pour les filtres Extension et les objectifs d'extension :

```json
{ "items": [{ "id": "sv3pt5", "name": "151", "printedTotal": 165, "supported": true }] }
```

`supported: false` : extension affichée mais non prise en charge (RM-CAT-09). Une liste incomplète ne doit
jamais être présentée comme complète : en cas de panne, l'application affiche « Réessayer ».

Depuis P2A26E1-147, c'est aussi le **premier écran du catalogue** : l'application liste les extensions, puis
les cartes de celle choisie (`GET /cards?setId=`). Une recherche ou un filtre sans extension interroge tout le
catalogue.

### `GET /pokemon` (proposé, P2A26E1-147)

Les Pokémon dont le catalogue a des cartes, pour le filtre Pokémon du catalogue et de l'inventaire, sans
pagination (1025 au plus) :

```json
{ "items": [{ "nationalPokedexNumber": 133, "name": "Eevee" }] }
```

`name` est le nom du fournisseur (anglais, comme les cartes). Le filtre envoie le **numéro national**
(`nationalPokedexNumber` de `GET /cards`, `GET /collection/items`, `/sets` et `/summary`), jamais un numéro de
collection ni un identifiant fournisseur. L'application trie par numéro, garde un seul nom par numéro et ignore
un numéro ≤ 0 ou un nom vide. Core peut calculer la liste depuis `catalog.cards` (numéros distincts); le nom à
retenir pour un numéro (« Eevee » plutôt que « Eevee ex ») est **à décider par le backend** (le mock prend le
nom de carte le plus court, sans « ex »). Une panne affiche « Pokémon indisponibles. Réessayer »; les autres
filtres restent utilisables.

### `POST /catalog/verify`

Demande au serveur si la carte existe chez le fournisseur (RM-CAT-14). Chemin prévu par Core (`ROUTES.md`);
le corps et la réponse ci-dessous sont proposés.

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

### `POST /catalog/match`

Récit P2A26E1-19 « Scanner une carte et confirmer la correspondance » (frontend, **proposé**). Propose des cartes
du catalogue pour ce que le scan a lu sur **une** carte physique anglaise. Il ne crée **aucune possession**
(RM-SCN-08) : l'utilisateur choisit une carte, puis `POST /collection/items` ajoute, avec la finition et la
quantité qu'il a confirmées.

Paramètres de requête : `page` (défaut 1), `pageSize` (défaut 20, 50 au plus; l'application demande 10).

```json
{ "name": "Eevee", "collectorNumber": "133/165", "pokedexNumber": 133 }
```

| Champ | Règles |
| --- | --- |
| `name` | Nom anglais lu par l'OCR (100 caractères au plus). Optionnel si `pokedexNumber` est fourni. Peut contenir des erreurs de lecture ou des mots en trop : le serveur le rapproche du nom des cartes |
| `collectorNumber` | Numéro imprimé dans l'extension (`133/165`). Optionnel. Sert à départager les impressions d'une même carte |
| `pokedexNumber` | Numéro **national** du Pokédex (1 à 1500), prioritaire pour trouver le Pokémon (confirmé par le client). Optionnel : il n'est pas imprimé de façon lisible sur toutes les cartes, voir `docs/prototypes/ocr-prototype.md`. Ce n'est pas le numéro de collection |

Au moins `name` ou `pokedexNumber` est exigé. Les champs absents ne sont pas envoyés (jamais de chaîne vide).

`200 OK` : même forme que `GET /catalog/cards` (`items`, `page`, `pageSize`, `total`), **classée par
pertinence** : correspondance du numéro Pokédex d'abord, puis du numéro de collection, puis le nom le plus proche.
Aucune correspondance donne `200` avec `items: []` et `total: 0` : ce n'est pas une erreur. Il n'y a **pas de
plafond** sur `total`; l'application affiche les 10 premières propositions (`pageSize=10`) et un bouton « Plus… »
qui demande la page suivante.

| Statut | `code` | Quand |
| --- | --- | --- |
| `400` | `VALIDATION_FAILED` | ni `name` ni `pokedexNumber`, ou `name` trop long |
| `401` | `UNAUTHORIZED` | session perdue |
| `429` | `TOO_MANY_REQUESTS` | trop de requêtes |

La recherche doit répondre en moins de 5 secondes (exigence du client).

## Carte locale

### `POST /collection/local-cards`

Crée une carte propre à l'utilisateur (RM-CAT-12) : identifiant et propriétaire propres, aucun identifiant
Cardex, aucun set officiel. Exige un verdict `absent` récent.

```json
{
  "name": "Pikachu des Alpes",
  "collectorNumber": "12/99",
  "supertype": "Pokémon",
  "rarity": "Rare",
  "verificationId": "c2f7e6a4-5b1d-4e0a-9f3c-1d2e3f4a5b6c"
}
```

| Champ | Règles |
| --- | --- |
| `name` | Obligatoire. 100 caractères au plus. Le serveur retire les espaces autour |
| `collectorNumber` | Optionnel. 20 caractères au plus |
| `supertype` | Obligatoire : `Pokémon`, `Trainer`, `Energy` (comme une carte du catalogue) |
| `rarity` | Optionnelle. 50 caractères au plus |
| `verificationId` | Obligatoire : celui du dernier `absent` pour ce `name` |

`201 Created` : la carte (même forme que dans `GET /cards`, `isLocal: true`, `setId` et `setName` à `null`,
`number` : le numéro saisi, `availableFinishes` : les trois).

| Statut | `code` | Quand |
| --- | --- | --- |
| `400` | `VALIDATION_FAILED` | champs invalides : `errors` en donne un par champ (`REQUIRED`, `TOO_LONG`, `INVALID`) |
| `409` | `VERIFICATION_REQUIRED` | `verificationId` absent, expiré, d'un autre compte ou d'un autre nom : refaire la vérification |

## Inventaire

### `POST /collection/items`

Ajoute des exemplaires. `quantity` est un **incrément** : ajouter 2 puis 3 donne 5 (RM-INV-06). Le cumul est
atomique : deux ajouts simultanés ne perdent aucun exemplaire.

```json
{ "cardId": "sv3pt5-133", "finish": "holo", "quantity": 2 }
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
  "card": { "id": "sv3pt5-133", "name": "Eevee", "...": "..." },
  "finish": "holo",
  "quantity": 5,
  "duplicates": 4
}
```

`quantity` de la réponse est le **total** après ajout; `duplicates` suit la règle des doubles ci-dessous.

| Statut | `code` | Quand |
| --- | --- | --- |
| `400` | `VALIDATION_FAILED` | `quantity` : `REQUIRED`, `NOT_INTEGER`, `NOT_POSITIVE`; `finish` : `INVALID`, `NOT_AVAILABLE`; `cardId` : `REQUIRED`, `INVALID` |
| `404` | `CARD_NOT_FOUND` | carte inconnue, ou carte locale d'un autre compte (même réponse) |
| `409` | `QUANTITY_OVERFLOW` | le total dépasserait 2 147 483 647 |
| `429` | `TOO_MANY_REQUESTS` | trop de requêtes |

### `GET /collection/items`

Possessions du compte, paginées (`page`, `pageSize` comme pour le catalogue). Une collection vide donne `200`
avec `items: []` et `total: 0` : ce n'est pas une erreur (RM-INV-15). Récit P2A26E1-28 (RU08) : inventaire et
doubles.

Filtres facultatifs (proposés), tous combinés, mêmes noms que `GET /cards` quand ils existent (RM-INV-12, Q15) :

| Paramètre | Règle |
| --- | --- |
| `name` | Contenu dans le nom, sans égard à la casse; 100 caractères au plus |
| `nationalPokedexNumber` | 1 à 1025 : les possessions dont la carte porte ce numéro (toutes extensions, toutes finitions) |
| `setId`, `rarity`, `finish` | Comme `GET /cards`. `setId=personal` : les cartes personnelles, qui n'ont aucune extension |
| `quantity` | Entier ≥ 1 : quantité **exacte d'une possession** (une carte dans une finition), jamais le total de la carte |
| `minQuantity` | Entier ≥ 1 : quantité **minimale d'une possession**. La vue Doubles envoie `minQuantity=2` |
| `cardId` | Les possessions d'une carte, toutes finitions (la fiche de la carte) |
| `sort` | `name` (défaut), `set`, `rarity`, `quantity` ou `quantity_asc`, voir ci-dessous |

Avec 1 normale + 1 holo d'une carte, `minQuantity=2` ne renvoie rien : la règle porte sur chaque finition.
Un `setId` ou une `rarity` qu'aucune possession ne porte n'est pas une erreur : `200` avec une liste vide
(le filtre porte sur les possessions du compte, pas sur le catalogue; contrairement à `GET /cards`).

Ordre (`sort`), les possessions d'une même carte restant ensemble :

- `name` : nom de la carte (sans égard à la casse), puis identifiant de la carte, puis finition dans l'ordre
  `normal`, `holo`, `reverse`. C'est l'ordre de la route sans `sort`.
- `set` : nom de l'extension (sans égard à la casse; les cartes personnelles, sans extension, à la fin), puis
  numéro de collection (valeur numérique de ses premiers chiffres, `25` avant `133`; sans chiffres à la fin),
  puis les clés de `name`. L'écran d'une extension s'en sert avec `setId`. La vue « Par extension » de
  l'application, elle, lit `GET /collection/sets`.
- `rarity` : les plus rares d'abord (ordre du fournisseur, à confirmer), puis les clés de `name`; une rareté
  inconnue ou absente à la fin.
- `quantity` : le plus d'exemplaires d'abord (toutes finitions de la carte additionnées), puis les clés de
  `name`.
- `quantity_asc` : le moins d'exemplaires d'abord (même total par carte), puis les clés de `name`.

Les finitions d'une même carte se suivent : l'application les regroupe en une vignette (une carte coupée entre
deux pages est réunie quand la suite arrive). L'ordre doit être stable d'une page à l'autre.

L'onglet Inventaire propose « Par extension » (`set`) ou « Par carte » avec le choix du tri (`name`, `rarity`,
ou une puce « Quantité » : croissant `quantity_asc` ou décroissant `quantity`). Ces ordres classent les cartes
une à une : ils passent à la vue « Par carte », et « Ordre par défaut » rend la vue et le tri d'avant.

```json
{ "items": [ { "id": "...", "card": { "...": "..." }, "finish": "holo", "quantity": 5, "duplicates": 4 } ], "page": 1, "pageSize": 20, "total": 1 }
```

`photoUrl` (proposé, P2A26E1-147 et P2A26E1-148) : URL **https** de la photo de cet exemplaire envoyée par
l'utilisateur, absente sans photo. Toute réponse qui porte une possession (`/collection/items`,
`/collection/sets`, `POST`, `PATCH`) la donne. L'application l'affiche **à la place** de `imageSmall`, dans la
collection de l'utilisateur seulement (le catalogue ne change jamais); une URL `http://` est ignorée.

`cover` (proposé, P2A26E1-147) : `true` pour l'exemplaire que l'utilisateur a choisi pour montrer la carte dans
l'inventaire (au plus un par carte), absent ou `false` sinon. La vignette de l'inventaire prend alors la photo de
cet exemplaire, ou l'image de la carte avec le reflet de sa finition s'il n'a pas de photo. Sans choix, elle prend
la finition la plus brillante possédée (holo, puis reverse) et la photo d'un exemplaire s'il y en a une.

### `GET /collection/sets` (proposé)

La vue « Par extension » de la Collection : **une ligne par extension**, avec les premières cartes possédées, pour
qu'une extension lointaine ne demande pas de charger les cartes de celles qui la précèdent. Paginé **par
extension** (`page` à partir de 1, `pageSize` comme pour les cartes), triées par nom (sans égard à la casse), les
cartes personnelles (qui n'ont aucune extension) en dernier. Filtres facultatifs, mêmes noms que
`GET /collection/items` : `name`, `nationalPokedexNumber`, `rarity`, `finish`, `quantity`, `minQuantity` (ils
réduisent les cartes de chaque ligne; une extension sans carte correspondante n'est pas listée). L'extension
(`setId`) ne s'applique pas. `sort` ordonne les extensions : `name` (défaut, par nom), `cards` (le plus de
cartes possédées d'abord) ou `cards_asc` (le moins d'abord), puis par nom; un autre `sort` donne `400`. C'est la
puce « Quantité » de la vue « Par extension ». Mêmes erreurs `400` que `GET /collection/items`.

```json
{
  "items": [
    {
      "setId": "sv3pt5",
      "setName": "151",
      "cardCount": 7,
      "items": [ { "id": "...", "card": { "...": "..." }, "finish": "holo", "quantity": 1 } ]
    },
    { "cardCount": 1, "items": [ { "id": "...", "card": { "...": "..." }, "finish": "normal", "quantity": 2 } ] }
  ],
  "page": 1,
  "pageSize": 10,
  "total": 3
}
```

| Champ | Règles |
| --- | --- |
| `setId`, `setName` | Absents pour les cartes personnelles (aucune extension officielle) |
| `cardCount` | Nombre de **cartes** (pas de possessions) que le compte possède de l'extension |
| `items` | Les possessions des **10 premières cartes** de l'extension, par numéro de collection (les finitions d'une carte ensemble). Si `cardCount` dépasse 10, la ligne se termine par « Voir tout » |

Une ligne montre trois cartes à la fois; on la fait glisser pour voir les autres. Toucher le **nom de l'extension**
(ou « Voir tout ») ouvre toutes ses cartes : `GET /collection/items?setId=<setId>&sort=set` (les cartes
personnelles : `setId=personal`), paginé comme l'inventaire.

| Statut | `code` | Quand |
| --- | --- | --- |
| `401` | `UNAUTHORIZED` | session absente, expirée ou révoquée |
| `400` | `VALIDATION_FAILED` | `page` < 1; `name` trop long; `finish` inconnue; `nationalPokedexNumber` hors de 1 à 1025; `quantity` ou `minQuantity` < 1; `sort` inconnu. `errors` nomme le paramètre |

#### Doubles (Q7)

Règle du service, confirmée par le client : les doubles se comptent **par carte et par finition**.
`duplicates = max(quantity - 1, 0)` pour chaque possession. 1 normale + 1 holo = aucun double; 2 holo =
1 double; 3 holo + 2 reverse = 3 doubles. Le champ `duplicates` est **obligatoire** dans toute possession
renvoyée (`GET`, `POST` et `PATCH /collection/items`) : l'application l'affiche et ne le recalcule pas. Une
possession sans `duplicates` rend la réponse illisible (erreur serveur pour l'application).

### `GET /collection/summary` (proposé)

Totaux des possessions qui répondent aux mêmes filtres que `GET /collection/items` (sans `page`, `pageSize`,
`sort` ni `cardId`), calculés par le serveur sur toute la collection, pas seulement sur une page (Q29 :
environ 10 000 cartes par compte).

```json
{ "copies": 412, "distinctCards": 287, "duplicates": 38 }
```

| Champ | Règle |
| --- | --- |
| `copies` | Somme des quantités (exemplaires totaux) |
| `distinctCards` | Cartes différentes : une carte possédée en deux finitions compte une fois |
| `duplicates` | Somme des `duplicates` des possessions retenues |

L'onglet Doubles l'appelle avec ses filtres et `minQuantity=2` : « 38 doubles · sur 25 cartes »
(`duplicates`, `distinctCards`). Mêmes erreurs `400` que `GET /collection/items`.

### `PATCH /collection/items/{id}`

Change la finition et/ou la quantité d'une possession (RM-INV-05, P2A26E1-25). `quantity`, si fournie,
est le **total souhaité**, pas un incrément. Sans elle, le total courant est conservé pour l'ancien
parcours. L'écran d'édition envoie toujours les deux champs en une requête atomique.
Si le compte possède déjà cette carte dans la finition
visée, les deux possessions sont **fusionnées** et les quantités s'additionnent. 🟡 *Règle RM-INV-08 à écrire
côté backend : cette somme est la proposition du frontend.*

```json
{ "finish": "reverse", "quantity": 3 }
```

`200 OK` : la possession résultante, même corps que `POST /collection/items`, `duplicates` compris :
`{ "id": "...", "card": { "...": "..." }, "finish": "reverse", "quantity": 3, "duplicates": 2 }`. Si la fusion a eu lieu, `id`
est celui de la possession conservée.
La quantité saisie remplace celle de la source **avant** fusion : 2 holo + 4 reverse,
saisie 3 reverse → 7 reverse. Cette sémantique reste proposée, à confirmer avec le backend.

| Statut | `code` | Quand |
| --- | --- | --- |
| `400` | `VALIDATION_FAILED` | `finish` : `INVALID`, `NOT_AVAILABLE`; `quantity` : `NOT_INTEGER`, `NOT_POSITIVE`, `TOO_LARGE` |
| `404` | `ITEM_NOT_FOUND` | possession inconnue ou d'un autre compte |
| `409` | `QUANTITY_OVERFLOW` | la fusion donnerait un total au-delà de 2 147 483 647 |

### `DELETE /collection/items/{id}`

Retire tous les exemplaires de la possession (carte + finition), sans toucher aux autres finitions.
Pour un retrait partiel, utiliser `PATCH` avec une quantité entière d'au moins 1.
`200 OK` : `{ "id": "identifiant-retiré" }`; l'application exige cet acquittement.
Un corps illisible ou un identifiant différent est une erreur, jamais un succès.
`404 ITEM_NOT_FOUND` : possession déjà retirée, inconnue ou appartenant à un autre compte.

Après succès ou `404`, la fiche corrige les possessions affichées puis les relit. Un échec de relecture
conserve le résultat confirmé avec un message d'erreur et une action Réessayer. Les lectures antérieures
sont annulées et leurs réponses ignorées. Au retour à son onglet, la Collection relit les pages déjà chargées si l'inventaire a changé dans l'application (pages de 50, `pageSize` de ce contrat, 5 requêtes au plus), en gardant la position; les changements faits sur un autre téléphone se lisent en tirant pour rafraîchir.

Le serveur simulé commun persiste le retrait par compte. Les objectifs/wishlist conservent leurs cibles :
leur progression et les cartes manquantes sont recalculées depuis les possessions à chaque lecture.
Les associations aux classeurs partent avec la possession retirée (RM-INV-09, `docs/api/binders-contract.md`) : la
confirmation nomme les classeurs concernés et rappelle que les objectifs et la wishlist ne changent pas, et le
serveur simulé retire ces associations.
La résolution des modifications simultanées reste à confirmer avec le client.

### `PUT /collection/items/{id}/photo` (proposé, backend P2A26E1-148)

Envoie la photo d'un exemplaire (la carte physique de l'utilisateur, dans cette finition) et remplace la
précédente. `multipart/form-data`, une seule partie `image` (nom de fichier indicatif). Types acceptés :
`image/jpeg`, `image/png`, `image/webp`; **5 Mio au plus**. L'application réduit d'abord une grande photo
(2048 px de côté au plus, JPEG, redressée selon l'EXIF), ne lit jamais plus de 40 Mio d'un fichier, et refuse
avant l'envoi ce que le serveur refuserait. La photo vient de l'appareil photo, de la galerie, ou du **scan** :
en confirmant une carte scannée, l'utilisateur peut cocher « Utiliser la photo du scan pour cette carte »; la
photo est alors envoyée par cette route pour l'exemplaire que `POST /collection/items` vient de créer ou de
compléter (jamais sans cette case cochée).

`200 OK` : la possession, même corps que `POST /collection/items`, avec `photoUrl`. Proposition : `photoUrl` est
une URL **signée et à durée limitée** (ou publique et non devinable) que l'application charge comme une image du
catalogue, **sans** jeton de session : le chargeur d'images n'envoie jamais le jeton. Le stockage et la durée de
conservation sont à décider par le backend (P2A26E1-148). La photo est privée : jamais visible d'un autre compte.

| Statut | `code` | Quand |
| --- | --- | --- |
| `404` | `ITEM_NOT_FOUND` | possession inconnue ou d'un autre compte |
| `413` | `PHOTO_TOO_LARGE` | plus de 5 Mio |
| `415` | `UNSUPPORTED_MEDIA_TYPE` | ni JPEG, ni PNG, ni WebP |

### `DELETE /collection/items/{id}/photo` (proposé, backend P2A26E1-148)

Retire la photo : l'image du catalogue est de nouveau affichée. `200 OK` : la possession, sans `photoUrl`;
`404 ITEM_NOT_FOUND` comme ci-dessus. Proposition : retirer la possession retire aussi sa photo; une fusion de
finitions (`PATCH`) garde la photo de la possession conservée.

### `PUT /collection/items/{id}/cover` (proposé, P2A26E1-147)

Choisit cet exemplaire pour montrer sa carte dans l'inventaire; les autres exemplaires de la même carte du compte
perdent ce choix (`cover: false`). Sans corps. `200 OK` : la possession, avec `cover: true`.
`404 ITEM_NOT_FOUND` comme ci-dessus. Proposition : quand une fusion de finitions (`PATCH`) fait disparaître
l'exemplaire choisi, la possession conservée devient l'exemplaire choisi.

Si la carte a été ajoutée mais que sa photo du scan n'a pas pu être enregistrée, l'écran d'ajout le dit
(« La carte est ajoutée, mais la photo n'est pas enregistrée : … ») et propose « Réessayer la photo » ou
« Continuer sans la photo »; la carte n'est jamais ajoutée deux fois.

Messages de l'application : hors ligne (« Impossible de joindre le serveur »), erreur serveur, fichier trop
gros (« 5 Mo au maximum »), format non pris en charge, permission caméra refusée (la galerie reste
disponible), aucune application de caméra, image illisible, exemplaire retiré ailleurs. Aucun succès n'est
affiché avant la réponse `200`.

## Erreurs communes

| Statut | `code` | Quand |
| --- | --- | --- |
| `401` | `UNAUTHORIZED` | session absente, expirée ou révoquée |
| `500` | `INTERNAL_ERROR` | erreur inattendue |

## Points relevés dans le backend, hors de ce contrat

- La branche `feature/ajout-carte-cartable` de Core (non fusionnée, sans documentation) ajoute des classeurs
  (`/:userId/binder`, `binder/:binderId/cards`…). Son modèle porte une quantité et des états
  `normal`/`holographique`/`reverse-holo`/`full-holo` par carte de classeur, et l'utilisateur dans le chemin.
  Cela diffère des règles (RM-BND-03 : un classeur associe des possessions sans dupliquer les quantités;
  RM-INV-03 : finitions `normal`, `holo`, `reverse`; l'utilisateur vient de la session). Les classeurs de l'application suivent
  les règles : voir `docs/api/binders-contract.md`.

## État dans l'application

- Mocks : `pokeledger.mock.catalog` et `pokeledger.mock.inventory` (voir le README). Un seul catalogue simulé
  (`MockCatalogData` : identifiants du fournisseur, cartes de la maquette Évoli) sert le catalogue, l'ajout,
  l'inventaire et les objectifs. Les possessions et cartes personnelles appartiennent au compte connecté et
  sont gardées par le serveur simulé (`MockServer`) dans les préférences privées de l'application debug :
  elles survivent à un redémarrage. Le compte de démo Ash démarre avec un inventaire (`MockSeed`) : 18
  exemplaires de 10 cartes, 7 doubles sur 4 cartes, et Eevee en 1 normale + 1 holo (aucun double). Le compte
  administrateur n'a aucune possession (collection vide). Une recherche `offline`, `servererror`, `toomany` ou
  `unauthorized` dans la Collection simule l'échec correspondant de la liste et du résumé.
- Le jeton Bearer est envoyé par le client OkHttp partagé; un `401` renvoie à la connexion
  (`SessionLostInterceptor`). Sans session, les mocks répondent `401`. Avec Auth simulé, ils vérifient son
  jeton; avec Auth réel, ils utilisent l'identifiant du compte connecté, sans stocker son jeton, dans un
  espace de données simulées distinct de celui des comptes Auth simulés.
- Écrans : Collection, onglets Inventaire (grille d'une vignette par carte sous le nom de son extension, ou « Par
  carte » avec un tri; recherche par nom ou n° Pokédex, filtres Rareté, Finition, Quantité; le filtre `setId` de la
  route n'y est plus offert), Doubles (mêmes critères sauf la quantité, « +1 Holo » par finition, résumé des
  doubles) et Classeur,
  Catalogue (toutes les cartes, recherche par nom, n° Pokédex ou n° de collection, filtres Extension, Rareté,
  Finition, Catégorie), fiche de la carte (possessions par finition, édition préremplie et retrait confirmé, ajout), ajout
  (finition, quantité), carte hors catalogue (vérification puis création). Thème Évoli, clair et sombre.
- Mock du scan : `POST /catalog/match` est simulé par `MockCatalogApi` (voir le README, « Scénarios du scan »). Écran : onglet Scan (P2A26E1-19, voir `docs/prototypes/ocr-prototype.md`).
