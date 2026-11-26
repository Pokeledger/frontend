# Contrat API — Historique de collection (`/history/events`)

Récit P2A26E1-43 « Conserver l'historique de collection » (EF08; frontend P2A26E1-107). Service : **Core**
(module `history`, tables `history.events` et `history.import_batches` de l'architecture).

> **Statut : proposé par le frontend, à valider par le backend.** Relevé des dépôts backend le 2026-11-11 :
> Core n'a aucune route d'historique; le module `history` n'est que prévu (`docs/03-architecture.md`). Le
> frontend reprend les conventions de Core : session Bearer (l'utilisateur n'apparaît jamais dans l'URL),
> identifiants entiers, finitions `normal` / `holo` / `reverse`, format d'erreur commun. Le mock
> (`MockHistoryApi`) répond exactement comme ce document; toute modification est reportée ici, puis dans les
> DTO et les tests.

## Règles

- **RM-HIS-01** : hors import, chaque acquisition, retrait ou correction validé produit **un événement daté**
  (carte + variation de quantité), écrit dans la **même transaction** que la mutation (RM-HIS-03). Une
  opération refusée n'en produit aucun.
- **RM-HIS-02** : un import confirmé produit **un seul** événement `import`, avec son **bilan**, même pour
  200 cartes. Le détail par ligne n'est **jamais** dans cette route (il peut rester lié au lot côté serveur).
- **RM-HIS-04** : un import rejoué ou périmé ne duplique pas l'événement.
- **RM-HIS-05** : lecture paginée, ordre **déterministe**, historique vide géré.
- **RM-HIS-06** : aucune restauration à une date antérieure : il n'y a **aucune** route d'écriture, de
  restauration ni de suppression d'événement.
- **RM-HIS-07** : le graphique temporel (optionnel, récit statistiques) se calcule à partir de ces événements.
  Chaque événement garde donc sa date, sa carte, sa finition et sa variation signée; l'application n'affiche
  aucun graphique dans ce récit.
- Un compte ne voit que ses événements; la session absente ou refusée répond `401`.

## `GET /history/events`

Les événements du compte connecté, **du plus récent au plus ancien**, par **curseur**.

| Paramètre | Description |
| --- | --- |
| `limit` | Nombre d'événements demandés (défaut 20, de 1 à 50). Absent : le défaut; hors limites : `400 INVALID_QUERY` (C0 du plan du 13 novembre) |
| `cursor` | Valeur `nextCursor` de la page précédente. Absent : le début (selon `order`) |
| `type` | Filtre : `acquisition`, `removal`, `correction` ou `import`. Absent : tous les types |
| `order` | `desc` (défaut : du plus récent au plus ancien) ou `asc` (du plus ancien au plus récent) |

Pourquoi un curseur et pas `page` : de nouveaux événements arrivent **en tête** pendant la consultation. Avec
des numéros de page, tout ce qui arrive entre deux lectures décalerait les pages et répéterait des lignes
(critère « aucune répétition entre pages »). Le curseur repart de la **position** du dernier événement lu.

- **Ordre** : `occurredAt` décroissant, puis `id` décroissant (départage les événements simultanés); avec
  `order=asc`, les deux sens s'inversent. Cet ordre est total : deux lectures de la même page rendent les mêmes
  lignes dans le même ordre.
- **Filtre et ordre avec le curseur** : un curseur n'est valable que pour le `type` et l'`order` de la requête
  qui l'a donné; l'application les renvoie tels quels avec chaque page. Changer l'un des deux, c'est repartir
  **sans curseur**. Une valeur inconnue de `type` ou d'`order` répond `400 INVALID_QUERY`.
- Le curseur est **opaque** pour l'application (jamais construit ni interprété). Un curseur illisible répond
  `400 INVALID_CURSOR`.
- Dernière page : `nextCursor` est `null`. Une page de `limit` événements exactement, sans suite, a aussi
  `nextCursor: null`; le serveur ne promet pas de page vide à la fin.
- Historique vide : `200` avec `{ "items": [], "nextCursor": null }`. Ce n'est pas une erreur.
- Rafraîchir : l'application relit **sans curseur** et remplace sa liste.

### Réponse `200`

```json
{
  "items": [
    {
      "id": 412,
      "type": "import",
      "occurredAt": "2026-11-10T19:04:12.000Z",
      "summary": { "copiesAdded": 214, "cardsCreated": 160, "cardsUpdated": 40, "unrecognized": 3 }
    },
    {
      "id": 411,
      "type": "acquisition",
      "occurredAt": "2026-11-10T14:22:05.000Z",
      "card": { "id": "sv3pt5-133", "name": "Eevee", "setName": "151", "number": "133" },
      "finish": "holo",
      "quantityDelta": 2
    },
    {
      "id": 409,
      "type": "correction",
      "occurredAt": "2026-11-09T08:10:44.000Z",
      "card": { "id": "sv3pt5-25", "name": "Pikachu", "setName": "151", "number": "25" },
      "finish": "reverse",
      "previousFinish": "normal",
      "quantityDelta": 1
    },
    {
      "id": 407,
      "type": "removal",
      "occurredAt": "2026-11-08T20:01:30.000Z",
      "card": { "id": "sv1-189", "name": "Charizard ex", "setName": "Scarlet & Violet", "number": "189" },
      "finish": "normal",
      "quantityDelta": -2
    }
  ],
  "nextCursor": "MjAyNi0xMS0wOFQyMDowMTozMC4wMDBafDQwNw"
}
```

### L'événement

| Champ | Type | Description |
| --- | --- | --- |
| `id` | entier | Identifiant stable de l'événement |
| `type` | texte | `acquisition`, `removal`, `correction` ou `import`. Une autre valeur est ignorée par l'application |
| `occurredAt` | texte | Date et heure ISO 8601 en UTC, le moment de la mutation validée |
| `card` | objet | `id`, `name`, `setName` et `number` (facultatifs sauf `id` et `name`). Absent pour `import` |
| `finish` | texte | Finition de la possession touchée. Pour une correction de finition : la finition **obtenue**. Absent pour `import` |
| `previousFinish` | texte | Correction de finition seulement : la finition quittée |
| `quantityDelta` | entier | Variation signée : positive pour une acquisition, négative pour un retrait, signée pour une correction (une correction de finition porte la quantité déplacée, positive). Absente pour `import` |
| `scanned` | booléen | Seulement sur une `acquisition` (Core v0.3.0, P2A26E1-201) : `true` si cet ajout confirmait un candidat du scan. Absent = non scanné (événements antérieurs). L’écran affiche un badge « Scannée » avec l’icône du scan |
| `summary` | objet | `import` seulement : `copiesAdded` (exemplaires ajoutés, entier 64 bits), `cardsCreated` (possessions créées), `cardsUpdated` (possessions existantes augmentées), `unrecognized` (lignes non reconnues, ignorées) |

### Erreurs

| Code | Sens | L'application |
| --- | --- | --- |
| `401 UNAUTHORIZED` | Session absente ou perdue | Reconnexion |
| `400 INVALID_CURSOR` | Curseur illisible | Erreur serveur, « Réessayer » repart du début |
| `429` | Trop de requêtes | Message dédié |
| `5xx`, réseau coupé | Panne | Message d'erreur; la liste déjà affichée est gardée |

Format d'erreur commun : `{ "statusCode", "code", "message" }`. L'application traduit `code`; elle
n'affiche jamais `message`.

## Ce que le frontend ne fait pas

- Aucune restauration de la collection à une date antérieure (RM-HIS-06), aucun bouton « Annuler ».
- Aucun détail par ligne d'un import, aucun graphique (option non prioritaire).
- Aucun calcul de variation ou de bilan : tout vient du serveur.
