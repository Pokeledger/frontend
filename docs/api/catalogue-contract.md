# Catalogue — contrat frontend (P2A26E1-13, P2A26E1-77, P2A26E1-143, P2A26E1-147)

> **Mise à jour du 13 novembre 2026 (plan O1/A3)** : `GET /sets?name=&sort=release_date_desc|name_asc` avec `releaseDate`; `GET /pokemon?name=&nationalPokedexNumber=`; `GET /catalog/cards` accepte `secret`, `type`, `sort`, et `Card.isSecret`; « Secrètes » = `secret=true`. La PO a retiré la création hors catalogue : aucune route de vérification ou de création personnelle n’est appelée par Android ni exposée dans ses mocks. Les nouveaux ajouts utilisent exclusivement les cartes du catalogue.

> Intégration main/v0.1.0 : ce document décrit la surface Android et ses propositions. Les routes réellement livrées, leurs écarts et les adaptateurs utilisés sont documentés dans [backend-integration.md](../integration/backend-integration.md). Ne pas déduire de ce contrat proposé qu’une route existe dans la release backend.

## État et périmètre

Le catalogue suit la maquette Évoli : onglet « Catalogue » de la barre du bas, champ « Nom de la carte »,
filtres Extension, Rareté, Finition, Catégorie et Pokémon. Depuis P2A26E1-147 (retour du client), il s'ouvre sur
la **liste des extensions** pour cibler vite un set; en choisir une liste ses cartes, page par page, sous
« ‹ Toutes les extensions » et son nom. Une recherche ou un filtre sans extension liste les cartes de tout le
catalogue (« Résultats dans tout le catalogue »). Toucher une carte ouvre la « Fiche de la carte ». Depuis P2A26E1-143, il n'y a **plus qu'un catalogue** dans
l'application : l'écran, l'ajout de cartes, l'inventaire et les objectifs lisent tous `CatalogRepository`
(`domain/catalog`), branché sur l'API Retrofit `CatalogApi` ou sur son mock `MockCatalogApi`.

Les routes, les champs et les écarts avec Core sont dans [`docs/api/inventory.md`](inventory.md) :
`GET /cards` (chemin et filtres de la route existante de Core), `GET /cards/{cardId}` (proposé par Core),
`GET /sets` (proposé), `GET /pokemon` (proposé, P2A26E1-147). Aucun appel direct à Cardex.

## Ce qui reste des récits P2A26E1-13 et P2A26E1-77

| Fonctionnalité | Où elle est maintenant |
| --- | --- |
| Parcourir une extension | Premier écran : la liste des extensions (P2A26E1-147); le filtre Extension change d'extension. « ‹ Toutes les extensions » ou « retour » revient à la liste |
| Filtre Pokémon | Puce « Pokémon » : un Pokémon du catalogue (`GET /pokemon`), envoyé en `nationalPokedexNumber`, combiné aux autres filtres. Aussi dans l'inventaire (Inventaire et Doubles) |
| Finitions | Chaque ligne montre les finitions de la carte (icône et nom, contour arc-en-ciel pour holo, acier pour reverse); la fiche permet de choisir la finition, qui brille sur l'image (holo : reflet arc-en-ciel; reverse : stries) et est préchoisie à l'ajout |
| Images | `imageSmall` si elle existe, sinon un cadre neutre « Pas d'image »; aucune fausse image dans les mocks |
| Extension non prise en charge (RM-CAT-09) | Visible dans le filtre avec « (non prise en charge) », impossible à choisir; le serveur répond `403` |
| Catégorie | Quatrième filtre : Pokémon, Dresseur, Énergie. Les promos sont une extension (« Black Star Promos ») |
| Recherche par nom, n° Pokédex, n° de collection | Sélecteur dans le champ de recherche; les trois restent distincts (`name`, `nationalPokedexNumber`, `number`) |
| Validation de la saisie | Nom ≤ 100 caractères; Pokédex 1 à 1025, 4 chiffres au plus (`0133` = 133); n° de collection : lettres, chiffres, `/`, `-`, 16 caractères au plus. Une saisie invalide affiche son message, sans requête |
| Filtres rareté et finition | Envoyés au serveur (avant : seulement sur les pages chargées) |
| Pagination | « Charger la suite »; une erreur de pagination garde les pages affichées |
| Réponses périmées | Attente de 300 ms après la frappe; tout changement vide les résultats et bloque immédiatement la pagination jusqu'à la réponse de la page 1; une réponse n'est appliquée que si aucune recherche plus récente n'a commencé (jeton de génération) |
| États | Chargement, aucun résultat (avec « Réinitialiser la recherche » quand un critère est actif), erreur avec « Réessayer », extensions indisponibles avec « Réessayer » |
| Fiche | Rareté, catégorie, possédées par finition, classeurs (bientôt), « Ajouter à ma collection », « Ajouter à un classeur » désactivé. Chaque relecture retire les anciennes possessions; si elle échoue, « Réessayer » relit les quantités sans rejouer le changement de finition |
| Contexte conservé | Les critères survivent à la recréation de l'activité; un autre compte ne retrouve jamais les critères du précédent (ViewModels par session) |

Retiré : le sélecteur de scénarios en debug, et (P2A26E1-147) le rond coloré et la vignette grise qui tenaient lieu
d'image. Les scénarios passent maintenant, comme pour les autres mocks,
par des mots de recherche (`offline`, `servererror`, `toomany`, `unauthorized`). L'illustration vectorielle
générique est remplacée par la vignette neutre de la maquette.

## Données simulées

`MockCatalogData` : 151 (`sv3pt5`), Prismatic Evolutions (`sv8pt5`), Scarlet & Violet (`sv1`), Black Star
Promos (`svp`) et une extension non prise en charge. Les cartes et numéros de la maquette sont repris (Eevee
133/165, Vaporeon, Jolteon, Flareon, Espeon 034, Umbreon 060, Sylveon, Glaceon, Mew ex…), avec leur vrai numéro
national. Les identifiants imitent ceux du fournisseur; les raretés, finitions et numéros sont illustratifs et
ne prouvent rien de Cardex. Aucune carte n'a d'image (`imageSmall` absent) : le client ne veut pas de fausses
images. `GET /pokemon` est calculé depuis ces cartes. Délai simulé : 450 ms. Les cartes de scénario ne sont listées que si on cherche
leur nom.

## Vérifications

```sh
./gradlew testDebugUnitTest --tests '*Catalog*' --tests '*CardQuery*' --tests '*MainActivityTest'
```

`CatalogRepositoryImplTest` (HTTP réel contre MockWebServer : chemins, noms de paramètres, mapping, erreurs),
`MockCatalogApiTest` (filtres, pertinence, pagination, scénarios), `CardQueryTest` (validation),
`CatalogueViewModelTest` (attente de frappe, réponses périmées, pagination, reprise, recréation) et
`CatalogueScreenTest` (affichage, filtres, états), `CatalogueSetsScreenTest` (extensions d'abord, finitions, puce
Pokémon), `PokemonFilterTest` (route `GET /pokemon`, filtre combiné, pas de fausse image) et
`CardDetailFinishTest` (choix de la finition, reflets, photo). `MainActivityTest` parcourt extensions → cartes →
fiche → retour.

À confirmer avec le backend (P2A26E1-17) : la réponse complète de `GET /cards` et sa pagination, la recherche
par contenu sur `name`, les filtres proposés, `GET /sets`, `GET /pokemon` (et le nom retenu par numéro), la liste des raretés pour le filtre, et le délai de
5 s sur l'API réelle.
