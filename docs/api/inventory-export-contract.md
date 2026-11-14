# Export de l’inventaire — P2A26E1-116 / FE-18

Contrat provisoire du frontend, à valider avec BE-17. En debug, activer
`pokeledger.mock.inventory=true` selon le [README](../../README.md). Le mock lit les
possessions persistées du compte authentifié, indépendamment des filtres ou de la page
affichée. En build connecté, Retrofit utilise la même route sur Core avec le jeton
de session.

## Téléchargement

`GET /collection/export`, sans identifiant de compte ni paramètre de filtre.
Réponse `200` avec `Content-Type: text/csv; charset=utf-8` et
`Content-Disposition: attachment; filename=pokeledger-inventory.csv`.
Sans session, le mock renvoie `401`. Les classeurs, objectifs, données de compte
et secrets sont exclus.

CSV UTF-8 sans BOM, virgule comme séparateur, lignes CRLF, guillemets doubles
pour encadrer les champs qui contiennent une virgule, un guillemet ou un saut
de ligne. Un guillemet dans un champ encadré est doublé. L’inventaire vide
contient seulement l’en-tête.

| Colonne | Valeur |
| --- | --- |
| `pokeledger_card_id` | Identifiant opaque du catalogue ou ID local du compte. |
| `finish` | Finition PokeLedger (`normal`, `holo`, `reverse`). |
| `quantity` | Nombre exact d’exemplaires de cette carte et finition. |
| `set_name`, `number`, `name` | Extension, numéro de collection et nom pour l’appariement externe. |
| `variant` | Base (champ vide), `Holofoil` ou `Reverse Holofoil` selon la finition. L’appariement est à vérifier dans l’aperçu mTCG. |
| `language`, `game` | `en`, `Pokemon` pour les cartes de catalogue représentables. |

Les cartes personnalisées, les cartes de scénario et les possessions sans
correspondance descriptive conservent les trois premières colonnes. Les champs
externes restent vides. La restauration d’une carte personnalisée requiert son
ID local existant sur le compte. Le CSV ne recrée pas une fiche personnalisée
supprimée ou absente d’un autre compte. Le futur import interne doit traiter les
trois premières colonnes, préserver les quantités et finitions, et signaler les
identifiants introuvables. Ce parcours reste à vérifier avec BE-17.

## Format externe étudié

| Application | Champs, identifiants et limites |
| --- | --- |
| [mTCG](https://mtcg.app/en/help/import-export-collection-csv) | CSV UTF-8 avec en-tête, virgule, tabulation ou point-virgule. Appariement Pokémon par extension, numéro et nom avec variante, langue et quantité. Le `card_id` mTCG est propre à son catalogue. Colonnes inconnues ignorées. Maximum 5 000 lignes, 5 Mo et 99 exemplaires par ligne. |
| [Collectr](https://getcollectr.notion.site/Import-Export-Your-Collection-9aa6e5f4d0cd4efb995dadc992760c8e) | Import assisté du CSV TCGplayer avec identifiant produit TCGplayer requis. Le catalogue simulé ne fournit pas cet identifiant. L’encodage et les variantes prises en charge ne sont pas précisés dans cette documentation. |

mTCG est le format externe candidat car son aperçu permet de vérifier une
correspondance sans convertir les identifiants de catalogue. Le CSV conserve les
quantités exactes, même au-delà des limites externes. L’utilisateur doit
contrôler les correspondances et les variantes dans l’aperçu et exclure les
lignes non appariées de l’import externe. PokeLedger ne suit pas l’état
physique des cartes, que mTCG initialise à NM si le champ est absent. La documentation établit la
compatibilité des colonnes. Un essai de bout en bout dans mTCG (fonction Plus)
reste nécessaire pour prouver la restitution des exemplaires et finitions.

## Vérification

- [Exemple](../../app/src/test/resources/inventory/example.csv) avec deux Évoli
  normaux, quatre Évoli reverse et un Mew ex holo.
- [Inventaire vide](../../app/src/test/resources/inventory/empty.csv).
- `InventoryExportTest` vérifie le téléchargement simulé, les quantités et
  finitions, la séparation des comptes et le traitement d’une carte locale.
- `InventoryExportViewModelTest` couvre le retour annulé, l’écriture locale,
  les erreurs réseau et d’écriture, puis la reprise.
- Sur Android réel, ouvrir **Collection › Inventaire › Exporter l’inventaire**,
  vérifier l’avertissement, annuler le sélecteur, puis reprendre et enregistrer
  dans Téléchargements. Comparer le contenu aux possessions du compte. Essayer
  avec un compte vide et une destination refusée, puis reprendre avec une
  destination accessible. Après une erreur d’écriture, l’app tente de supprimer
  le fichier incomplet si le fournisseur de documents le permet. En mode connecté, provoquer une coupure réseau et
  vérifier que le sélecteur ne s’ouvre pas et que l’action reste disponible.
  Refaire en français et en anglais lorsque l’anglais est activé dans le build.
