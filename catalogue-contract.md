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
| `cards` | `extensionId`, `category` nullable, `page` | `CataloguePage<CatalogueCard>` |
| `card` | identifiant opaque `id` | `CatalogueCard` |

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
| `imageUrl` | URL nullable réservée au futur adaptateur; aucun téléchargement dans le mock |
| `mockArtworkRes` | Ressource Android locale nullable, réservée au mock; illustration générique, pas une vraie carte |

Ces enums et champs sont un **contrat frontend provisoire**, pas le schéma vérifié de Cardex. Le mapping
des catégories, raretés, promos, images et identifiants devra être confirmé avec le backend avant
l'intégration réelle. Les champs manquants ne doivent pas être inventés.

Pour brancher l'API, fournir un `CatalogueRepository` à `CatalogueViewModel(repository)` via la factory
du ViewModel. Conserver les écrans et les tests du contrat; ajouter les tests du mapping HTTP et le
chargement d'images avec remplacement en cas d'échec. Retirer le sélecteur mock de l'écran connecté.

## Réponses simulées

Le mock utilise des pages de **3 éléments** et un délai de **350 ms** pour rendre le chargement visible.
Il fournit `151`, `Prismatic Evolutions`, `Promos` et une extension non prise en charge. Les six noms et
numéros du PDF sont préservés. Les miniatures et fiches utilisent une illustration vectorielle générique
locale dans la palette Évoli; sa description accessible indique qu'il ne s'agit pas de la carte réelle.
L'adaptateur backend laissera `mockArtworkRes` à null et utilisera le futur chargement de `imageUrl`.
`Energy Sticker`, `Basic Psychic Energy` et une promo `Eevee` illustrent
les autres catégories. Ces fixtures ne prouvent ni l'exactitude ni la couverture du fournisseur.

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

Le ViewModel conserve l'extension, la catégorie, les pages, la recherche et les filtres pendant le
retour d'une fiche et une recréation de l'activité. Les états de défilement des deux listes restent au
niveau du catalogue. Le bouton Retour et le retour système suivent la même hiérarchie.
Une fermeture du processus ne garantit pas la restauration des données du mock.

Nom, rareté et finition filtrent uniquement les pages chargées; l'interface l'indique lorsqu'il reste
des pages. La catégorie est envoyée au repository et redémarre sa pagination. La recherche serveur
complète appartient au récit P2A26E1-16.

La restriction « extensions visibles après découverte par scan » concerne la **vue de collection**,
hors de ce parcours. Aucune restriction n'est supposée sur le catalogue global. Les cartes locales
hors API, l'inventaire et le scan restent hors périmètre. La politique des cartes secrètes et le délai
de publication des nouveaux sets nécessitent encore un contrat backend confirmé.

## Vérifications et preuves pour Jira

Commande ciblée :

```sh
./gradlew testDebugUnitTest --tests '*Catalogue*' --tests '*MainActivityTest'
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
des valeurs nulles et vides. `MainActivityInstrumentedTest` vérifie le point d'entrée sur appareil.

Validation locale réalisée : **20 tests JVM/Compose réussis**, seuil de couverture des lignes de **90 %**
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
