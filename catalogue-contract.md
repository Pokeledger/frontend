# P2A26E1-13 — Contrat frontend du catalogue

## État et périmètre

Le parcours **extensions → cartes → fiche** est implémenté côté Android avec des réponses simulées.
Le visuel utilise uniquement la palette et les éléments de `Évoli.pdf`; les écrans absents du PDF
(extensions, fiches, états et sélecteur de scénarios) réutilisent ces éléments.

L'adaptateur HTTP reste à réaliser lorsque le backend PokeLedger fournira son Swagger/OpenAPI, son URL,
ses règles de session, sa pagination et ses codes d'erreur. Aucune route HTTP n'est inventée ici et
aucun appel direct à Cardex n'est autorisé. **BACKEND : non applicable à cette sous-tâche frontend**;
aucun serveur, modèle de base de données ou endpoint n'est implémenté dans ce dépôt.

## Contrat injectable

`CatalogueRepository` est la frontière entre l'interface et la source de données :

| Opération Kotlin suspendue | Paramètres | Succès |
| --- | --- | --- |
| `extensions` | `page`, entier à partir de 1 | `CataloguePage<CatalogueExtension>` |
| `extensionOptions` | Aucun | `List<CatalogueExtension>` complète pour le filtre, sans dépendance aux pages parcourues |
| `cards` | `extensionId`, `category` nullable, `page` | `CataloguePage<CatalogueCard>` |
| `card` | identifiant opaque `id` | `CatalogueCard` |
| `search` | `CatalogueSearchQuery`, `page` | `CataloguePage<CatalogueCard>` (P2A26E1-16, voir plus bas) |

Chaque opération retourne `CatalogueResponse.Success(value)` ou `CatalogueResponse.Failure(error)`.
Une liste vide est un succès avec `items = []` et `nextPage = null`; ce n'est pas une erreur.
Les erreurs sont `Offline`, `Unavailable`, `Forbidden`, `InvalidRequest` et `InvalidResponse`.
Le futur adaptateur devra convertir explicitement les erreurs réseau/HTTP vers ces valeurs, sans
transformer une panne en liste vide, et laisser se propager l'annulation des coroutines.

Une page contient `items` et `nextPage`. `nextPage = null` termine le chargement; sinon le numéro doit
être strictement supérieur à la page demandée. Les identifiants sont non vides, uniques, et ne doivent
pas répéter ceux des pages précédentes. Une page vide avec continuation est refusée. Les cartes d'une
page doivent correspondre à l'extension et à la catégorie demandées. Une fiche doit conserver l'ID
demandé. Toute réponse invalide affiche une erreur récupérable sans supprimer les pages déjà chargées.

`CatalogueExtension` contient `id`, `name` nullable et `supported`. Une extension non prise en charge
reste visible avec une indication explicite et ne peut pas être ouverte.

`CatalogueCard` contient :

| Champ | Sens / absence |
| --- | --- |
| `id` | Identifiant opaque de carte, distinct du numéro de collection |
| `name` | Nom anglais; remplacement localisé si absent |
| `extensionId`, `extensionName` | Extension officielle; remplacement si le nom manque |
| `collectionNumber` | Numéro de collection textuel, conservant les zéros; remplacement si absent |
| `category` | `Pokemon`, `Trainer`, `Energy`, `Promo` |
| `rarity` | `Uncommon`, `Rare`, ou absence dans le mock |
| `finishes` | Ensemble `Normal`, `Holo`, `Reverse`; ensemble vide = données indisponibles |
| `pokedexNumbers` | Numéros nationaux du Pokédex des espèces de la carte; vide pour Dresseur et Énergie |
| `imageUrl` | URL nullable réservée au futur adaptateur; aucun téléchargement dans le mock |
| `mockArtworkRes` | Ressource Android locale nullable, réservée au mock; illustration générique, pas une vraie carte |

Ces enums et champs sont un **contrat frontend provisoire**, pas le schéma vérifié de Cardex. Le mapping
des catégories, raretés, promos, images et identifiants devra être confirmé avec le backend avant
l'intégration réelle. Les champs manquants ne doivent pas être inventés.

Pour brancher l'API, fournir un `CatalogueRepository` à `CatalogueViewModel(repository)` via la factory
du ViewModel. Conserver les écrans et les tests du contrat; ajouter les tests du mapping HTTP et le
chargement d'images avec remplacement en cas d'échec. Le sélecteur de scénarios est réservé au build
debug; le retirer de l'écran connecté lors du branchement de l'API.

## Recherche et filtres du catalogue (P2A26E1-16, sous-tâche P2A26E1-77)

La recherche porte sur **tout le catalogue**, côté serveur, contrairement aux filtres nom, rareté et
finition de la liste d'une extension, qui ne portent que sur les pages chargées. Elle est affichée au-dessus
des extensions; tant qu'aucun critère n'est saisi, l'écran montre les extensions.

`CatalogueSearchQuery` :

| Champ | Sens | Validation côté application |
| --- | --- | --- |
| `text` | Texte saisi, interprété selon `field` | Espaces de début et de fin ignorés |
| `field` | `Name`, `PokedexNumber` ou `CollectionNumber` | `Name` : 100 caractères au plus. `PokedexNumber` : 1 à 1025, 4 chiffres au plus (`0133` = 133). `CollectionNumber` : lettres, chiffres, `/` et `-`, 16 caractères au plus |
| `extensionId` | Extension, ou null pour toutes | Doit exister; une extension non prise en charge est refusée (`Forbidden`) |
| `category` | `Pokemon`, `Trainer`, `Energy`, `Promo`, ou null | — |

Les trois types de recherche restent **distincts** dans le contrat, comme l'exige le récit : le numéro
national du Pokédex (priorité du client pour les Pokémon), le numéro de collection imprimé et le nom
anglais. Le numéro Pokédex identifie une espèce, pas une carte : toutes les cartes de l'espèce sont
conservées comme candidates, quelle que soit l'extension. Le nom anglais sert de repli, notamment pour
les cartes Dresseur et Énergie, qui n'ont pas de numéro Pokédex. Aucun nom français n'est demandé.
Le numéro de collection `133`, `0133` ou `133/165` désigne la même carte; la comparaison ignore le total et
les zéros de tête.

Un texte vide avec au moins un filtre parcourt les cartes filtrées. Un texte vide sans filtre n'est pas une
recherche : l'application n'envoie pas de requête, et le backend répond une liste vide s'il la reçoit.
Une saisie invalide affiche son message sous le champ, sans requête. Le futur adaptateur doit envoyer ces
critères tels quels et convertir le refus du backend en `InvalidRequest`.

Comportement de l'écran (`CatalogueSearchViewModel`) :

- La saisie est envoyée 300 ms après la dernière frappe; un changement de type ou de filtre part tout de suite.
- **Tout changement de critère repart de la page 1** et remonte la liste en haut.
- Une réponse n'est appliquée que si aucune recherche plus récente n'a commencé depuis sa requête (jeton
  de génération), en plus de l'annulation de la requête précédente. Une ancienne réponse ne peut donc pas
  remplacer une recherche plus récente, même si l'adaptateur ignore l'annulation.
- Les résultats sont paginés par le serveur, sans limite totale : « Charger la suite » demande la page
  suivante, et une erreur de pagination conserve les pages déjà affichées.
- **Aucun résultat** (« Aucune carte ne correspond… », avec réinitialisation) et **panne réseau** (message
  d'erreur du catalogue et « Réessayer ») sont des états distincts.
- « Réinitialiser la recherche » efface le texte, le type et les filtres et revient aux extensions; le
  retour système fait de même. Ouvrir une fiche puis revenir conserve les critères et les résultats.
- Une réponse dont une carte ne respecte pas l'extension ou la catégorie demandée est refusée
  (`InvalidResponse`), comme pour la liste d'une extension. Le texte n'est pas revérifié : le backend peut
  conserver plusieurs candidats si l'identification est ambiguë.

Le filtre Extension utilise `extensionOptions`, une source dédiée indépendante de `extensions(page)`.
Elle retourne toutes les extensions prises en charge (identifiants non vides et uniques), sans cartes.
Son chargement et ses erreurs sont affichés séparément; sa reprise conserve les critères de recherche.
Le mock fournit la liste complète même si aucune page de navigation n'a été chargée.
Le futur backend doit confirmer la route et le format de cette source. Si elle est paginée,
l'adaptateur doit récupérer et valider toutes les pages avant de publier la liste complète; une panne
ne doit jamais devenir une liste partielle présentée comme complète.

À confirmer avec le backend (P2A26E1-17) : nom et format des paramètres HTTP, taille des pages, recherche par
identifiant Cardex (prévue au récit, absente de l'écran tant que son format n'est pas connu), et mesure du
délai de 5 s sur l'API réelle. Le mock répond en 350 ms, plus 300 ms d'attente de frappe.

## Réponses simulées

Le mock utilise des pages de **3 éléments** et un délai de **350 ms** pour rendre le chargement visible.
Il fournit `151`, `Prismatic Evolutions`, `Promos` et une extension non prise en charge. Les six noms et
numéros du PDF sont préservés. Les miniatures et fiches utilisent une illustration vectorielle générique
locale dans la palette Évoli; sa description accessible indique qu'il ne s'agit pas de la carte réelle.
L'adaptateur backend laissera `mockArtworkRes` à null et utilisera le futur chargement de `imageUrl`.
`Energy Sticker`, `Basic Psychic Energy` et une promo `Eevee` illustrent
les autres catégories. Les Pokémon portent leur vrai numéro national (Eevee 133, Vaporeon 134, Jolteon 135,
Flareon 136, Espeon 196, Umbreon 197); la recherche 133 retourne donc deux candidats, dans deux extensions. Ces fixtures ne prouvent ni l'exactitude ni la couverture du fournisseur.

| Scénario sélectionnable | Réponse |
| --- | --- |
| Succès | Pages de données puis page terminale; ouverture des fiches |
| Vide | Liste vide terminale pour extensions/cartes |
| Erreur | `Unavailable` au premier appel de chaque requête; succès à la reprise |
| Sans connexion | `Offline` au premier appel; reprise simulant une reconnexion |
| Accès refusé | `Forbidden` au premier appel; reprise simulant un rétablissement des droits |
| Données absentes | Numéro et rareté absents, finitions vides, image absente; remplacements lisibles |

Les refus et reconnexions ne modifient aucune permission réelle. Les requêtes invalides (page inférieure
à 1, ID inconnu) échouent explicitement. Les numéros de page très élevés retournent une page vide sans
débordement arithmétique.

## Navigation et limites

Les deux ViewModels ont une clé unique par visite du catalogue. Ils conservent l'extension, la catégorie,
les pages, la recherche, les filtres et le scénario pendant le retour d'une fiche et une recréation de
l'activité. Revenir à l'accueil puis rouvrir le catalogue commence une nouvelle visite vide, y compris
après une déconnexion et une connexion à un autre compte. Les états de défilement restent au niveau du
catalogue. Le bouton Retour et le retour système suivent la même hiérarchie.
Une fermeture du processus ne garantit pas la restauration des données du mock.

Dans la liste d'une extension, nom, rareté et finition filtrent uniquement les pages chargées; un titre
précise cette portée et un message invite à charger la suite lorsqu'un filtre local est actif et qu'il
reste des pages. Le sélecteur Extension est réservé à la recherche globale : quitter une extension
passe par Retour, jamais par
« Tous ». La catégorie est envoyée au repository et redémarre sa pagination.
La recherche serveur sur tout le catalogue est décrite plus haut (P2A26E1-16).
Un refus d'ouverture d'une extension non prise en charge reste explicite; si la liste des extensions
était complète, « Réessayer » recharge sa première page au lieu de laisser l'erreur bloquée.

La restriction « extensions visibles après découverte par scan » concerne la **vue de collection**,
hors de ce parcours. Aucune restriction n'est supposée sur le catalogue global. Les cartes locales
hors API, l'inventaire et le scan restent hors périmètre. La politique des cartes secrètes et le délai
de publication des nouveaux sets nécessitent encore un contrat backend confirmé.

## Vérifications et preuves pour Jira

Commande ciblée :

```sh
./gradlew testDebugUnitTest --tests '*Catalogue*' --tests '*MainActivityTest'
```

Recherche seulement (P2A26E1-77) :

```sh
./gradlew testDebugUnitTest --tests '*CatalogueSearch*'
```

Vérifications complémentaires :

```sh
./gradlew assembleDebug lintDebug ktlintCheck detekt koverVerifyDebug
```

`CatalogueRepositoryTest` couvre pagination, catégories, noms anglais, cas vides, erreurs, refus,
reprises, données manquantes, filtres et validation. `CatalogueViewModelTest` couvre chargement,
pagination, conservation du contexte, annulation des requêtes et rejet des réponses invalides.
`CatalogueScreenTest` couvre le parcours, les reprises et les ressources anglaises/françaises
(dont le mode sombre) et la recréation de l'activité. `CatalogueFallbackTest` vérifie les remplacements
des valeurs nulles et vides. Pour la recherche, `CatalogueSearchQueryTest` couvre la validation des trois
types et la comparaison des numéros de collection; `CatalogueSearchRepositoryTest` couvre nom, numéro
Pokédex, numéro de collection, filtres combinés, pagination, refus et scénarios; `CatalogueSearchViewModelTest`
couvre l'attente de frappe, la remise à la page 1, le rejet des anciennes réponses, la distinction entre
aucun résultat et panne, la reprise et les réponses invalides; `CatalogueSearchScreenTest` couvre le
parcours recherche → fiche → retour, la validation, les filtres combinés et réinitialisés, et l'écran en
anglais et en français. `MainActivityInstrumentedTest` vérifie le point d'entrée sur appareil.
`CatalogueExtensionOptionsTest` couvre la source dédiée du filtre, ses reprises, ses réponses invalides
et les changements de scénario. `CatalogueSearchScreenTest` vérifie aussi la sélection d'une extension
absente des pages parcourues. `MainActivityTest` vérifie qu'une nouvelle visite ou une nouvelle session
ne réutilise pas les critères et le scénario précédents, tout en les conservant à la recréation de l'activité.

Validation locale initiale (P2A26E1-13) : **20 tests JVM/Compose réussis**, seuil de couverture des lignes de **90 %**
vérifié, APK debug compilé, Android Lint et ktlint réussis. Les tests instrumentés
compilent mais n'ont pas été exécutés sur téléphone. La tâche Gradle `detekt` réussit également
sous JDK 21 après correction de la configuration Java locale.

Preuves à joindre à **P2A26E1-13** après exécution :

| Preuve | Emplacement / action |
| --- | --- |
| Tests JVM | `app/build/reports/tests/testDebugUnitTest/index.html` |
| Couverture | `app/build/reports/kover/` |
| Android Lint | `app/build/reports/lint-results-debug.html` |
| ktlint et detekt | `app/build/reports/ktlint/`, `app/build/reports/detekt/` |
| APK debug | `app/build/outputs/apk/debug/app-debug.apk` |
| FR/EN sur Android réel | À réaliser : extensions, pagination, fiche, retour, chaque état et reprise |
| CI et revue d'un pair | À réaliser dans la PR |
| Liens Jira | À joindre manuellement; aucun accès Jira n'est configuré pour cette exécution |
| API réelle | Bloquée par le contrat backend absent; non validée |

Le JDK prévu est **21**, pour le launcher et le daemon Gradle. Utiliser un JDK complet contenant
`bin/jlink`, pas le JRE de l'extension Java de VS Code. Une configuration du daemon en JDK 25 fait
échouer le moteur de detekt 1.23.8, même avec sa cible JVM 21. La configuration locale a été corrigée
pour utiliser le JDK 21 installé dans le répertoire Java standard de macOS.
