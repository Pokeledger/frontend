# Import/export : recherche comparative (P2A26E1-119)

Vérifié le **18 novembre 2026** (lecture des pages publiques le jour même). Rien ici n'est tiré de la mémoire : ce qui
n'a pas pu être lu est marqué **non vérifié**. Aucun fichier exemple réel n'a pu être téléchargé (voir « Limites »).

## Services étudiés et indices d'adoption

Aucun chiffre d'utilisateurs vérifiable n'a été trouvé sur les pages consultées. Les indices ci-dessous sont des
**indices de présence**, pas des parts de marché.

| Service | Indice vérifiable | Limite de l'indice |
| --- | --- | --- |
| TCGplayer (app) | Source des exports que Collectr, Poketrack et TurnZero HQ disent importer | Dépendance d'autres services, pas un compte d'utilisateurs |
| [Collectr](https://getcollectr.notion.site/Import-Export-Your-Collection-9aa6e5f4d0cd4efb995dadc992760c8e) | Cité comme format reconnu par CollectHolo, Poketrack, TurnZero HQ; comparatif tiers | Page officielle illisible (Notion) : colonnes **non vérifiées** |
| [mTCG](https://mtcg.app/en/help/import-export-collection-csv) | Documentation d'import/export dédiée | Page répond 403 : seuls des extraits de recherche lus |
| [CollectHolo](https://www.collectholo.com/help-center/guides/bulk-import) | Guide lu en entier | Petit service, sert de source de schéma |
| [Poketrack](https://www.poketrack.io/import) | Import TCGplayer/Collectr/tableur | Bêta |
| [TurnZero HQ](https://turnzerohq.com/pokemon/import-export) | Import TCGplayer, Collectr, Dragon Shield; export complet | Pas de liste complète de valeurs |
| [TCG Stacked](https://www.tcgstacked.com/compare/tcg-stacked-vs-collectr) | Import CSV, lignes non appariées signalées | Aucun détail de colonnes |

Dragon Shield et Pokellector : aucune documentation d'import/export lisible trouvée (**non vérifié**).

## Tableau comparatif

| Service | Import | Export | Schéma / identifiants | Finitions | Limites |
| --- | --- | --- | --- | --- | --- |
| TCGplayer app | — | CSV par courriel, colonnes au choix (TCGplayer Id, Set, Number, Printing, Quantity d'après Poketrack, tiers) | ID produit TCGplayer, extension, numéro | Printing (ex. « Reverse Holofoil », « Near Mint Reverse Holofoil » selon TurnZero) | Colonnes exactes **non vérifiées** à la source |
| Collectr | CSV TCGplayer assisté (support) | Palier Pro (comparatif tiers) | ID TCGplayer requis à l'import | Non précisé | Format non vérifié |
| mTCG | CSV, tabulation ou point-virgule acceptés | CSV (plan Collector/PRO) | `card_id` propre à mTCG, `game`, extension/numéro/nom, variante, langue, quantité | variante | 5 000 lignes, 5 Mo, 99 ex./ligne (contrat inventaire existant) |
| CollectHolo | CSV (Collectr et TCGplayer reconnus) | — | `product_name` ou `cardmarket_id`; `set_name`, `collector_number`, `language`, `quantity` | `printing_variance` : holofoil, reverseHolofoil, firstEdition… | 5 Mo; 500 lignes (gratuit) / 5 000 (PRO) |
| Poketrack | CSV TCGplayer/Collectr/tableur | — | TCGplayer Id, ou extension + numéro, ou nom | Printing | bêta, par extension |
| TurnZero HQ | CSV TCGplayer, Collectr, Dragon Shield, tableur | CSV complet, ré-importable | ID, ID TCGplayer, code d'extension + numéro, nom d'extension + numéro, nom + numéro; **le nom seul ne suffit jamais** | texte normalisé | non précisé |

## Constats

1. **Méthode commune** : un CSV à en-tête, colonnes trouvées par **nom**, qui identifie un tirage par
   *extension + numéro de collection* (+ nom pour contrôler), avec une colonne de **finition** et une de **quantité**.
   Aucun service n'impose un format de fichier propre (JSON, XML) : ce sont toutes des variantes de CSV.
2. Les identifiants de catalogue (`card_id` mTCG, ID TCGplayer, `cardmarket_id`) sont propres à chaque service et
   **absents du catalogue PokeLedger** : l'appariement passe par extension + numéro + nom.
3. Les finitions externes (« Holofoil », « Reverse Holofoil », « Normal », `reverseHolofoil`) se ramènent aux trois
   finitions PokeLedger. Les autres (1st Edition, Unlimited, états, gradation) **ne sont pas représentables**.
4. Les autres colonnes (condition, prix, grade, langue ≠ anglais) n'ont pas d'équivalent PokeLedger (cartes
   anglaises seulement, pas d'état physique).

## Périmètre retenu

Le backend (Core `develop`, `src/collection/import-csv.ts`, `docs/api-inventaire.md`, vérifié le 18 novembre 2026)
n'a **qu'une valeur de format**, `pokeledger_csv_v1`, mais son lecteur reconnaît les colonnes par nom et accepte les
alias des fichiers de type CollectHolo/Collectr. Aucun nouveau type de fichier n'est donc ajouté : conforme à la
consigne (« une variante de CSV », pas de nouveau format sans justification).

| Direction | Format | Décision |
| --- | --- | --- |
| Import | CSV PokeLedger (`pokeledger_card_id`, `finish`, `quantity`, …) | Conservé, inchangé |
| Import | CSV de type **CollectHolo / Collectr** (`product_name`, `set_name`, `collector_number`, `printing_variance`, `quantity`; `holofoil`, `reverseHolofoil`) | **Retenu** : appariement exact sans casse par extension + numéro + nom; fichier officiel CollectHolo vérifié (SHA-256 `eb643cf5…`, `app/src/test/resources/import/collectholo-portfolio.csv`) |
| Import | Export de l'app TCGplayer, Poketrack, TurnZero | Colonnes exactes non vérifiées à la source; lisibles seulement si elles portent les noms ci-dessus. **Non annoncé** comme pris en charge |
| Export | CSV PokeLedger | Conservé; `variant`, `language`, `game` **vides** (comme Core) : l'export est relisible par PokeLedger |
| Export | mTCG, Collectr, TCGplayer | **Non pris en charge** (variante requise par mTCG, ID TCGplayer requis par Collectr; absents du modèle). Annoncé dans le dialogue d'export |
| Autres (JSON, XLSX, Dragon Shield, Pokellector) | Exclus : aucune documentation lisible, aucune demande du client |

### Pertes et ambiguïtés (à l’aperçu)

- Condition, prix, grade, langue, 1st Edition : ignorés, signalés à l'aperçu.
- Extension + numéro correspondant à plus d'une carte, finition absente ou inconnue : ligne **ambiguë**, rejetée avec
  motif, jamais choisie arbitrairement.
- Les quantités s'additionnent à l'existant (import cumulatif, règle de P2A26E1-55).

## Limites de cette recherche

- Pages mTCG (403) et Collectr (Notion) illisibles : en-têtes exacts **à confirmer avec de vrais fichiers**.
- Aucun fichier exemple externe réel n'a été obtenu; les tests devront en recevoir (ou être marqués « d'après
  documentation »).

## Écart corrigé pendant ce travail

Le mock d'export de l'Android remplissait `variant` (« Holofoil ») et `language`/`game`; Core les laisse vides et
**refuse à l'import** toute ligne avec une variante externe (`UNSUPPORTED_CARD_REPRESENTATION`). Le mock suit
maintenant Core : l'aller-retour export → import passe sans rejet (cumulatif : les quantités s'ajoutent).
