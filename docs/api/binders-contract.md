# Contrat API — Classeurs virtuels (`/binders/*`)

> **Mise à jour du 13 novembre 2026 (plan O3/N1)** : le contrat Android suit désormais le plan backend du 13 novembre 2026 : `PUT /binders/{id}` `{name,color,expectedRevision}` (remplace `PATCH`), `POST /binders/{id}/items` `{itemId,expectedRevision}` (remplace `/cards` et `possessionId`), `DELETE /binders/{id}/items/{itemId}?expectedRevision=` par **possession** (plus par entrée), `PUT /binders/{id}/order` `{entryIds,expectedRevision}` (`400 INVALID_ORDER`, `409 REVISION_CONFLICT`, remplace `ORDER_MISMATCH`). Une seule entrée par carte, toutes finitions (`409 CARD_ALREADY_IN_BINDER`); couleur de palette ou `null`; `color` et `revision` dans `BinderSummary` et `Binder`. Les passages ci-dessous qui disent le contraire sont remplacés.

> **Core v0.3.0 (25 novembre 2026)** : toutes les routes ci-dessus existent. Avec `X-PokeLedger-Binders-Version: 2`,
> `POST`/`PUT /binders` et `POST`/`DELETE /binders/{id}/items` comparent `expectedRevision` dans la même transaction
> (`409 REVISION_CONFLICT` sans modification) et répondent par le **détail du classeur** (ordre personnel). Android
> renvoie donc ce détail pour l'ajout et le retrait (`BindersApi.addItem`/`removeItem`), plus l'entrée seule ni
> l'identifiant de l'entrée retirée. Lier de nouveau la même possession : Core répond le classeur inchangé (même
> révision); Android le traduit en `409 ALREADY_IN_BINDER`, sans relecture. `GET /binders?cardId=` liste tous les
> classeurs (une seule lecture).
>
> **Core v0.3.3 (2 décembre 2026, P2A26E1-216 ; Android P2A26E1-221)** : `POST /binders/{id}/items` accepte encore
> `expectedRevision` mais **ne le compare plus** : jamais de `409 REVISION_CONFLICT` sur un ajout. Deux téléphones qui
> ajoutent chacun une carte différente au même classeur depuis la même révision gardent les deux cartes (révision +2).
> Android envoie toujours la révision lue (Core la valide; l'adaptateur s'en sert pour reconnaître la même possession
> liée de nouveau), n'a plus de résultat `Conflict` pour l'ajout et **relit toujours** les classeurs de la carte après
> un ajout, même en échec (une réponse perdue a pu être appliquée). `PUT /binders/{id}`, `PUT /binders/{id}/order` et
> `DELETE /binders/{id}/items/{itemId}` gardent `409 REVISION_CONFLICT`. Le mock (`MockBindersApi`) suit ce contrat.
>
> Historique, intégration main/v0.1.0 : ce document décrit la surface Android et ses propositions. Les routes réellement livrées, leurs écarts et les adaptateurs utilisés sont documentés dans [backend-integration.md](../integration/backend-integration.md). Ne pas déduire de ce contrat proposé qu’une route existe dans la release backend.

Récits P2A26E1-31 « Gérer les classeurs virtuels » (RU09, EF06) et P2A26E1-34 « Associer une carte à
plusieurs classeurs » (RU10, EF06). Service : **Core**. Règles : RM-BND-01 à 08 (`pokeledger-infra/docs`).

> **Statut : proposé par le frontend, à valider par le backend.** Relevé des dépôts backend le 2026-11-06 :
> `develop` de Core n'a **aucune route de classeurs**. La branche non fusionnée `feature/ajout-carte-cartable`
> en propose, limitées au développement (garde `ENABLE_UNPROTECTED_BINDERS_ROUTE`), qui **contredisent les
> règles décidées** :
>
> | Branche de Core | Règle décidée | Ce contrat |
> | --- | --- | --- |
> | L'utilisateur est dans le chemin (`/:userId/binder`) | Le propriétaire vient de la session (RM-BND-01) | Aucun identifiant d'utilisateur dans le chemin ni le corps |
> | Une quantité et un état (`normal`, `holographique`, `reverse-holo`, `full-holo`) par carte de classeur | Un classeur associe des **possessions** sans dupliquer ni modifier la quantité (RM-BND-03, RM-BND-08); finitions `normal`, `holo`, `reverse` (RM-INV-03) | `POST /binders/{id}/cards` ne reçoit que `possessionId` |
> | Identifiants entiers, cartes saisies à la main dans le classeur | Une carte hors catalogue est une carte locale de l'inventaire (RM-CAT-12) | Identifiants opaques; aucune carte manuelle dans un classeur |
> | Pas d'ordre ni de tri | Ordre manuel enregistré, tris temporaires non destructifs (RM-BND-05, RM-BND-06) | `PUT /binders/{id}/order` et `?sort=` |
>
> Les mocks `MockBindersApi` et `MockInventoryApi` répondent exactement comme ce document; toute modification
> est reportée ici, puis dans les DTO et les tests.

## Principes

- Toutes les routes sont privées : `Authorization: Bearer <token>` (voir `docs/api/auth.md`). Un `401
  UNAUTHORIZED` veut dire session perdue. Un classeur ou une possession d'un autre compte est invisible : `404`.
- Un **classeur** a un propriétaire et un nom (RM-BND-01). Il contient des **entrées** : chacune place une
  **possession** (carte + finition, voir `docs/api/inventory.md`) dans le classeur (RM-BND-03). La quantité
  affichée est celle de la possession : un classeur n'en garde aucune copie.
- Une même possession peut être dans plusieurs classeurs (scénario S4 : elle reste à 5 dans A et dans B).
  Deux finitions d'une même carte sont deux possessions, donc deux entrées possibles.
- Créer, renommer, supprimer, trier ou réordonner un classeur ne modifie **jamais** une quantité possédée
  (RM-BND-08). **Supprimer un classeur retire ses entrées, jamais les possessions** (RM-BND-02).
- Une carte **non possédée** n'entre pas dans un classeur (RM-BND-07) : `POST /binders/{id}/cards` demande une
  possession, et une carte à quantité 0 n'en est pas une. Elle se suit dans la wishlist (`docs/api/goals-contract.md`).
- Une opération refusée n'a **aucun effet**.
- Format d'erreur commun : `{ "statusCode", "code", "message", "errors": [{ "field", "code" }] }`. L'application
  traduit `code`; elle n'affiche jamais `message`.
- **Noms** : obligatoires, 100 caractères au plus, espaces autour retirés. Deux classeurs peuvent porter le même
  nom (décision du frontend, à confirmer : RM-BND-01 dit seulement « nom validé »).

## Ordre et tris (RM-BND-05, RM-BND-06)

- L'**ordre personnel** est la position des entrées dans le classeur (`position`, à partir de 1). Une nouvelle
  entrée prend la dernière place. `PUT /binders/{id}/order` l'enregistre.
- `GET /binders/{id}?sort=` renvoie les entrées dans l'ordre demandé **sans rien enregistrer** :
  - `custom` (défaut) : l'ordre personnel;
  - `number` : numéro imprimé sur la carte (`133/165` vaut 133), puis extension, nom, finition; une carte sans
    numéro exploitable passe en dernier;
  - `lineage` : les cartes dont la **lignée d'évolution est connue**, groupées par famille et par ordre
    d'évolution (la première de la famille, puis ses évolutions par numéro), puis toutes les autres **par
    numéro** (repli déterministe).
  - Ajoutés par P2A26E1-147 (proposés, mêmes règles : des vues, jamais enregistrées; à égalité, l'ordre de
    `number`) : `name` (nom A → Z), `set` (extension A → Z, cartes personnelles à la fin, puis numéro), `rarity`
    (de la plus commune à la plus rare selon la liste des raretés connues; une rareté inconnue ou absente à la
    fin), `finish` (normale, holo, reverse) et `pokedex` (numéro national le plus petit de la carte; Dresseurs
    et Énergies, sans numéro, à la fin).
- Dans chaque entrée, `position` reste la place de l'**ordre personnel**, quel que soit le tri : revenir à
  `custom`, y compris après un rechargement, rend l'ordre enregistré.
- **Lignée** : une carte a une lignée connue quand la donnée dit de quelle carte elle évolue (`evolvesFrom`), ou
  qu'une autre carte du catalogue évolue d'elle. Les Dresseurs, les Énergies et tout Pokémon que la donnée ne
  décrit pas sont **inconnus** : le serveur ne déduit aucune évolution (le nom `Umbreon ex` vaut `Umbreon`).
  `coverage` indique, pour le tri `lineage`, combien de **cartes** (pas de possessions) du classeur ont une
  lignée connue; l'application l'affiche pour que rien ne soit présenté comme connu sans donnée.
- **Champ proposé sur la carte** : `evolvesFrom` (nom de la carte dont elle évolue, ou absent). Core ne le garde
  que dans le détail d'une carte (`03-architecture.md`) : il faut l'ajouter à `GET /cards`, ou fournir la
  lignée autrement.

## Parcours

| Étape | L'application fait | Le serveur répond |
| --- | --- | --- |
| Lister mes classeurs | `GET /binders` | `200` avec les classeurs, par nom |
| Créer | `POST /binders` `{ "name" }` | `201` avec le classeur |
| Renommer | `PATCH /binders/{id}` `{ "name" }` | `200` avec le classeur |
| Supprimer (après confirmation) | `DELETE /binders/{id}` | `200` `{ "id" }` |
| Voir un classeur, trié | `GET /binders/{id}?sort=custom\|number\|lineage\|name\|set\|rarity\|finish\|pokedex` | `200` avec les entrées |
| Placer une possession | `POST /binders/{id}/cards` `{ "possessionId" }` | `201` avec l'entrée |
| Retirer une entrée (après confirmation) | `DELETE /binders/{id}/cards/{entryId}` | `200` `{ "id" }` |
| Enregistrer le placement | `PUT /binders/{id}/order` `{ "entryIds" }` | `200` avec le classeur en ordre personnel |
| Savoir quels classeurs contiennent une carte | `GET /binders?cardId=` | `200`, avec `possessionIds` |
| Retirer une possession de l'inventaire (après confirmation) | `DELETE /collection/items/{id}` | `200` `{ "id" }` |

## Routes

### `GET /binders`

Les classeurs du compte, triés par nom (sans égard à la casse), sans pagination. Filtre facultatif `name` (proposé) :
ne garde que les classeurs dont le nom **contient** le texte, sans égard à la casse (espaces autour retirés; un
texte vide ne filtre pas). L'application s'en sert pour la recherche du sélecteur « Ajouter à un classeur » : sans
recherche, tous les classeurs sont listés; en tapant, la liste se recharge depuis le serveur (après une courte pause
de frappe) avec ce qui correspond. `cardId` et `name` se combinent.

```json
{
  "items": [
    { "id": "b1", "name": "Famille Évoli", "cardCount": 6, "possessionIds": [] },
    { "id": "b2", "name": "À échanger", "cardCount": 0, "possessionIds": [] }
  ]
}
```

| Champ | Règles |
| --- | --- |
| `cardCount` | Nombre d'entrées du classeur |
| `possessionIds` | Seulement avec le filtre `cardId` : les possessions **de cette carte** (toutes finitions) que le classeur contient. Sert à la fiche de la carte : classeurs qui la contiennent, et « déjà dans ce classeur » par possession. Sinon, vide ou absent |

### `GET /binders/{id}`

```json
{
  "id": "b1",
  "name": "Famille Évoli",
  "sort": "lineage",
  "entries": [
    {
      "id": "e1",
      "position": 4,
      "possession": { "id": "p1", "card": { "id": "sv3pt5-133", "name": "Eevee", "...": "..." }, "finish": "holo", "quantity": 1 }
    }
  ],
  "coverage": { "known": 5, "total": 6 }
}
```

`entries` n'est pas paginé : un classeur doit pouvoir être réordonné en entier (limite par classeur à fixer avec
le backend). `possession` a la forme de `docs/api/inventory.md`. `coverage` n'est présent que pour `sort=lineage`.

| Statut | `code` | Quand |
| --- | --- | --- |
| `400` | `VALIDATION_FAILED` | `sort` inconnu (`errors`: `sort` `INVALID`) |
| `404` | `BINDER_NOT_FOUND` | classeur inconnu ou d'un autre compte |

### `POST /binders` et `PATCH /binders/{id}`

Corps `{ "name": "Famille Évoli" }`. `201` / `200` : le classeur (même forme qu'un élément de `GET /binders`).

| Statut | `code` | Quand |
| --- | --- | --- |
| `400` | `VALIDATION_FAILED` | `name` : `REQUIRED` (vide ou espaces), `TOO_LONG` (plus de 100 caractères) |
| `404` | `BINDER_NOT_FOUND` | (`PATCH`) classeur inconnu |

### `DELETE /binders/{id}`

Supprime le classeur et ses entrées; **les possessions restent**. `200` `{ "id" }` (et non `204` : le client a
besoin d'un corps, comme pour les objectifs). `404 BINDER_NOT_FOUND` si le classeur n'existe pas (le client le
traite comme déjà supprimé).

### `POST /binders/{id}/cards`

```json
{ "possessionId": "p1" }
```

`201` avec l'entrée `{ id, possession, position }` (dernière place). La quantité de la possession n'est pas
modifiée (RM-BND-03).

| Statut | `code` | Quand |
| --- | --- | --- |
| `404` | `BINDER_NOT_FOUND` | classeur inconnu |
| `404` | `POSSESSION_NOT_FOUND` | possession inconnue ou d'un autre compte (RM-BND-04) |
| `409` | `ALREADY_IN_BINDER` | la possession est déjà dans ce classeur : **refusé sans effet**, jamais doublé (RM-BND-04) |

### `DELETE /binders/{id}/cards/{entryId}`

Retire l'entrée du classeur; la possession reste dans l'inventaire. `200` `{ "id" }`. `404 BINDER_NOT_FOUND` ou
`404 ENTRY_NOT_FOUND` (le client le traite comme déjà retirée).

### `PUT /binders/{id}/order`

```json
{ "entryIds": ["e3", "e1", "e2"] }
```

Remplace l'ordre personnel. La liste doit contenir **exactement** les entrées du classeur, chacune une fois.
`200` : le classeur en ordre personnel (`sort: "custom"`).

| Statut | `code` | Quand |
| --- | --- | --- |
| `404` | `BINDER_NOT_FOUND` | classeur inconnu |
| `409` | `ORDER_MISMATCH` | la liste ne correspond plus au contenu (entrée ajoutée, retirée ou répétée) : le client relit le classeur |

## Inventaire : retrait d'une possession (RM-INV-09)

### `DELETE /collection/items/{id}`

Route décrite dans `docs/api/inventory.md` (P2A26E1-25). Ce que les classeurs y ajoutent : les **entrées de
classeur de la possession sont retirées avec elle** (RM-INV-09), la carte du catalogue est conservée et les
**objectifs et la wishlist ne changent pas** (scénario S5). L'application demande une confirmation qui nomme les
classeurs concernés (elle les lit avec `GET /binders?cardId=`).

### Modification d'une possession (`PATCH /collection/items/{id}`, finition et quantité)

Modifier la quantité d'une possession ne change pas ses entrées de classeur. Quand la fusion de deux possessions a lieu (RM-INV-08, voir `docs/api/inventory.md`), les entrées de classeur de
la possession absorbée **passent à la possession conservée**; un classeur qui contenait les deux n'en garde
qu'une (jamais de doublon, RM-BND-04). Proposition du frontend, à confirmer avec RM-INV-08.

## Erreurs communes

| Statut | `code` | Quand |
| --- | --- | --- |
| `401` | `UNAUTHORIZED` | session absente, expirée ou révoquée |
| `429` | `TOO_MANY_REQUESTS` | trop de requêtes |
| `500` | `INTERNAL_ERROR` | erreur inattendue |
| réseau coupé | – | message d'erreur; la saisie est conservée; aucun succès affiché |

## Couverture des règles RM-BND

- **Décidées et appliquées** : RM-BND-01 (propriétaire, nom validé, opérations par l'API), 02 (suppression sans
  toucher aux possessions), 03 (N-N avec des possessions, sans toucher à la quantité), 04 (pas de doublon,
  possession absente ou d'un autre compte refusée sans effet), 05 (ordre manuel enregistré, tris non
  destructifs, retour à l'ordre personnel après rechargement), 06 (tris par numéro et par lignée, repli
  déterministe, couverture indiquée), 07 (aucune carte non possédée dans un classeur), 08.
- **Retrait d'une possession** (RM-INV-09) : les associations sont retirées avec elle, les objectifs ne changent
  pas.
- **Hors de ce contrat** : cartes locales dans un classeur (une carte locale est une possession comme une autre
  et suit le même parcours), et le regroupement par extension.

## État dans l'application

- **Collection › onglet Classeur** : liste (chargement, vide, erreur et « Réessayer »), création et
  renommage dans un panneau au-dessus de la liste (la saisie est conservée en cas d'erreur de validation ou de
  réseau), suppression avec confirmation qui rappelle que les cartes restent dans l'inventaire. Rien n'est écrit
  localement : tout est relu depuis le serveur, et aucun succès n'est annoncé avant la réponse `2xx`.
- **Un classeur** : cartes avec finition et quantité, tri « Mon ordre » / « Numéro » / « Lignée » (un tri
  temporaire est une vue : « Mon ordre » rend l'ordre enregistré), bandeau de couverture pour la lignée, bouton
  **« Modifier le placement »** : les cartes se déplacent en les faisant glisser, touchées n’importe où (plus de poignée), ou avec les
  actions d'accessibilité « Monter » / « Descendre »; « Enregistrer le placement » envoie l'ordre, « Annuler »
  demande confirmation s'il y a des déplacements non enregistrés. Retirer une carte du classeur demande une
  confirmation et précise qu'elle reste dans l'inventaire.
- **Fiche de la carte** : la ligne « Classeurs » nomme ceux qui la contiennent; « Ajouter à un classeur » ouvre
  un sélecteur à la place de la fiche (finition de l'exemplaire si plusieurs, classeurs déjà occupés signalés et
  non sélectionnables, **ligne de recherche** par nom qui recharge la liste en tapant). Après un ajout, le
  sélecteur **se ferme tout seul** s'il n'y a qu'un classeur ou si tous les autres contiennent déjà cet
  exemplaire (la fiche confirme l'ajout); sinon il reste ouvert pour placer l'exemplaire ailleurs;
  « Retirer » (par possession) demande confirmation et dit de combien de classeurs la carte sera aussi retirée,
  en précisant que les objectifs et la wishlist ne changent pas. Une carte non possédée n'a pas de bouton de
  classeur : une note renvoie vers les objectifs (la wishlist).
- **Mock** (`pokeledger.mock.binders=true`) : voir le README. Les classeurs sont gardés par le serveur simulé
  (survivent à un redémarrage); Ash démarre avec « Famille Évoli » (6 cartes, dans un ordre qui n'est pas celui
  des numéros) et « À échanger » (vide).
- **Points à confirmer avec le backend (P2A26E1-17)** : le contrat entier (Core n'a pas de routes de classeurs
  sur `develop`), l'unicité des noms, la limite d'entrées par classeur (le contenu n'est pas paginé), le champ
  `evolvesFrom` sur la carte, le fusionnement des entrées lors d'un changement de finition (RM-INV-08), et
  `DELETE /collection/items/{id}`.
