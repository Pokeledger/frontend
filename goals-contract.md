# Contrat API — Objectifs et wishlist (`/goals/*`)

Récit P2A26E1-37 « Gérer les objectifs et la wishlist » (RU11 ; frontend FE-13, backend BE-12). Service : **Core**.

> **Statut : proposé par le frontend, à valider par le backend.** Core n'a encore aucune route d'objectifs.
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
- **Cartes secrètes (RM-GOL-09)** : `isSecret` est calculé par le serveur (classement par rareté, RM-CAT-05). Un
  objectif d'extension n'inclut **que les cartes du set de base** à sa création; une secrète n'y entre que si
  l'utilisateur l'ajoute explicitement. L'application présente les secrètes à part et ne les compte jamais avec
  le set de base. Aucun pourcentage de complétion n'est calculé ici (RM-GOL-11 est ouverte; progression : P2A26E1-40).
- **Objectif vide (RM-GOL-07, règle proposée)** : un objectif sans carte est valide (`targets: []`) ; l'écran
  l'affiche explicitement.
- Une opération refusée n'a **aucun effet**.
- Format d'erreur commun : `{ "statusCode", "code", "message", "errors": [{ "field", "code" }] }`. L'application
  traduit `code`; elle n'affiche jamais `message`.

## Parcours

| Étape | L'application fait | Le serveur répond |
| --- | --- | --- |
| Voir les objectifs | `GET /goals` | `200` avec la liste (sans pagination : 100 objectifs au plus par compte) |
| Ouvrir un objectif | `GET /goals/{id}` | `200` avec ses cartes recherchées |
| Choisir une extension | `GET /goals/set-options` | `200` avec les extensions proposées |
| Créer | `POST /goals` | `201` avec l'objectif complet |
| Modifier | `PATCH /goals/{id}` (nom et cartes) | `200` avec l'objectif complet |
| Supprimer | `DELETE /goals/{id}` | `200` avec `{ "id" }` |

L'application n'affiche un succès **qu'après** la réponse `2xx`; elle relit ensuite la liste.

## Routes

### `GET /goals`

```json
{
  "items": [
    { "id": "5d0c…", "name": "Ma wishlist", "kind": "wishlist", "setId": null, "setName": null, "targetCount": 3 },
    { "id": "7a1e…", "name": "Compléter 151", "kind": "set", "setId": "151", "setName": "151", "targetCount": 4 }
  ]
}
```

Trié par nom. `targetCount` compte toutes les cartes recherchées (base et secrètes).

### `GET /goals/set-options`

Extensions parmi lesquelles choisir pour un objectif d'extension : `{ "items": [{ "id": "151", "name": "151" }] }`.

### `GET /goals/{id}`

```json
{
  "id": "7a1e…",
  "name": "Compléter 151",
  "kind": "set",
  "setId": "151",
  "setName": "151",
  "targets": [
    {
      "card": { "id": "9a5d…", "name": "Eevee", "collectorNumber": "133/165", "setName": "151",
                "category": "pokemon", "rarity": "Common", "availableFinishes": ["normal", "holo"], "isLocal": false },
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
  "setId": "151",
  "defaultPriority": "medium",
  "targets": [
    { "cardId": "9a5d…", "targetQuantity": 1, "priority": "high" }
  ]
}
```

| Champ | Règles |
| --- | --- |
| `name` | Obligatoire. 100 caractères au plus. Le serveur retire les espaces autour |
| `kind` | Obligatoire : `wishlist`, `set` ou `custom` |
| `setId` | Obligatoire si `kind` = `set` (identifiant de `set-options`), sinon ignoré |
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
{ "name": "Ma wishlist", "targets": [{ "cardId": "9a5d…", "targetQuantity": 3, "priority": "low" }] }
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

- Écran « Objectifs » (accueil → « Mes objectifs ») : liste (chargement, vide, erreur), création, modification,
  suppression avec confirmation. Rien n'est écrit localement : tout est relu depuis le serveur.
- Le mock (`pokeledger.mock.goals=true`) garde les objectifs en mémoire et lit la quantité possédée dans
  l'inventaire (réel ou simulé), donc `owned` suit les ajouts de cartes.
- Points à confirmer avec le backend (P2A26E1-17) : unicité de la wishlist, règle de doublon, plafonds
  (100 objectifs, nombre de cartes par objectif), route des extensions (`set-options` ou route du catalogue).

## Couverture des règles RM-GOL

Core n'a encore aucune route ni aucun modèle d'objectifs : seules les règles de `pokeledger-infra/docs`
sont décidées. Le contrat et le mock ci-dessus sont une proposition du frontend.

- **Décidées et appliquées** : RM-GOL-01 à 06, 09 et 12.
- **« À écrire » côté backend, règle proposée ici** : RM-GOL-07 (objectif vide valide) et RM-GOL-08
  (doublon refusé, `DUPLICATE_CARD`).
- **Ouverte** : RM-GOL-11 (complétion d'un set, toutes les finitions ou une seule). Aucun pourcentage n'est affiché.
- **Non mise en œuvre** : RM-GOL-10 (cartes locales). Seules les cartes du catalogue officiel sont proposables
  dans le formulaire; une carte locale ne peut donc pas augmenter la complétion d'une extension officielle.
  Le contrat prévoit déjà `cardId` « carte du catalogue ou carte locale du même compte » : à traiter avec la progression (P2A26E1-40).
