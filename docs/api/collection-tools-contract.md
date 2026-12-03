# Import et statistiques — contrat frontend (N2)

Suit la tâche **N2** du plan commun du 13 novembre 2026. **Aucune de ces routes n'existe sur Core main**
(`25d1572`) : elles sont simulées par `MockCollectionToolsApi` tant que `pokeledger.mock.import` vaut `true`
(défaut debug). Le Retrofit réel (`CollectionToolsApi`) vise le même contrat sur l'URL de Core.

## Décisions de la PO (13 novembre 2026)

| Point ouvert | Décision appliquée |
| --- | --- |
| Limites du fichier | **32 Mio et 100 000 lignes de données** depuis Core v0.3.3 (P2A26E1-215, P2A26E1-221 ; avant : 1 Mio et 10 000). Vérifiées sur le téléphone avant l'envoi (`ImportLimits`, lignes comptées sur les octets sans copie en texte), par Core et par le mock : `413 IMPORT_TOO_LARGE` au-delà, message « Le fichier dépasse la limite de 100 000 lignes ou de 32 Mio. Divisez-le en plusieurs fichiers. » (FR/EN) |
| Point d'entrée de l'import | Bouton « Importer » à côté d'« Exporter » (Collection › Inventaire) |
| Écran des statistiques | Plus › Statistiques, sans graphique |

## Routes

| Route | Entrée | Réponse |
| --- | --- | --- |
| `POST /collection/imports/preview` | multipart `file` (CSV) + `format=pokeledger_csv_v1` | `201 ImportPreview`; aucune écriture |
| `POST /collection/imports/{importId}/confirm` | `{previewRevision}` | `200 ImportResult`; rejeu = même résultat sans nouvel ajout |
| `GET /collection/statistics` | `setId`, `rarity`, `finish` facultatifs (`setId=personal` pour les cartes personnelles) | `200 CollectionStatistics` sur tout l'ensemble filtré |

Formats `ImportPreview`, `ImportResult`, `CollectionStatistics` : ceux du plan backend du 13 novembre 2026 (N2).
Erreurs : `400 INVALID_IMPORT` (en-tête illisible), `413 IMPORT_TOO_LARGE`, `415 UNSUPPORTED_IMPORT_FORMAT`,
`409 IMPORT_PREVIEW_STALE` (inventaire changé depuis l'aperçu, ou révision différente), `410 IMPORT_PREVIEW_EXPIRED`.

## Règles du mock

- Format lu : l'en-tête de l'export (`pokeledger_card_id,finish,quantity,...`). Seules les trois premières colonnes
  servent; les colonnes externes ne servent à aucun appariement (rien n'est inventé).
- Ligne **reconnue** : carte connue du compte (catalogue ou carte personnelle du compte), finition existante pour la
  carte, quantité entière positive. **Non reconnue** : carte inconnue (`CARD_NOT_FOUND`). **Invalide** :
  `INVALID_FINISH`, `FINISH_NOT_AVAILABLE`, `INVALID_QUANTITY`, `MISSING_COLUMNS`.
- Les lignes d'une même carte et finition s'additionnent dans l'aperçu (avant → après cumulés).
- Confirmation : ajout cumulatif par carte et finition, jamais de remplacement ni de retrait; un **seul** événement
  `import` dans l'historique (A2.4). `cardsCreated`/`cardsUpdated` comptent les possessions carte/finition, pas les
  lignes; `unrecognized` compte toutes les lignes ignorées. L'aperçu expire après 30 minutes.
- Avec l'inventaire réel (Core main), le mock relit le vrai stock puis écrit chaque ajout par `POST /collection/items`.
  Core main n'offre pas d'import atomique : une erreur au milieu, y compris une écriture restée sans réponse, est
  rapportée (`500 IMPORT_PARTIAL`), jamais comme un succès. Android en fait `ImportConfirmResult.Partial` : l'aperçu
  est oublié, le dialogue n'offre plus que « Fermer » et demande de vérifier l'inventaire avant de réimporter le
  fichier (sinon les lignes déjà écrites seraient ajoutées deux fois).
- Statistiques : `copies`, `distinctCards`, `references` (carte + finition), `duplicates` (au-delà du premier
  exemplaire, par carte et finition), répartition par rareté. Complétion par extension selon une **règle provisoire**
  (une carte compte dès un exemplaire, secrètes à part, cartes personnelles hors complétion), seulement quand le
  total de l'extension est connu (catalogue simulé); sinon l'écran dit que la complétion est indisponible.

## À valider avec le backend avant gel

Dénominateurs de complétion et effet des filtres sur la complétion, alias de formats externes à l'import, durée de
validité d'un aperçu, et atomicité/idempotence réelles de la confirmation.

### Limites numériques et catalogue (13 novembre 2026)

Chaque possession garde une quantité positive représentable sur 32 bits. L'aperçu refuse une ligne dont le cumul, y compris les lignes précédentes du même CSV, dépasserait cette limite. Les totaux `copiesToAdd` et `copiesAdded` utilisent des entiers 64 bits pour additionner plusieurs possessions sans débordement. Les cartes personnelles historiques ne sont pas importables : les nouveaux ajouts proviennent uniquement du catalogue.

### Formats lus à l'import (18 novembre 2026, P2A26E1-119)

Une seule valeur `format=pokeledger_csv_v1`; le lecteur reconnaît les colonnes **par nom** (voir
[import-export-research.md](import-export-research.md)) : identité par `pokeledger_card_id`/`cardex_id`, ou
`set_name` + `number`/`collector_number` + `name`/`product_name` (exact, sans casse); `finish`/`printing_variance`
(`holofoil` → holo, `reverseHolofoil` → reverse); `quantity`. Motifs de rejet de ligne (Core) : `INVALID_COLUMN_COUNT`,
`MISSING_CARD_IDENTITY`, `INVALID_FINISH`, `INVALID_QUANTITY`, `UNSUPPORTED_CARD_REPRESENTATION` (variante, grade,
langue ≠ `en`, jeu ≠ Pokémon, produit scellé), `CARD_NOT_FOUND` et `AMBIGUOUS_CARD` (non reconnues), `FINISH_UNAVAILABLE`,
`QUANTITY_OVERFLOW`. Une carte ou une finition n'est jamais choisie arbitrairement. Le mock applique les mêmes règles;
les anciens codes `FINISH_NOT_AVAILABLE` et `MISSING_COLUMNS` n'existent plus. Expiration réelle de l'aperçu : 15 min.
