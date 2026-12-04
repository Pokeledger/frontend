# Estimation de la collection — P2A26E1-113

**Contrat proposé par le frontend**, non livré par Core main/v0.1.0.
Le client n'a confirmé ni fournisseur ni budget. Aucune intégration directe à une source de prix
n'est faite par Android. Les prix de démonstration sont fictifs, explicitement signalés, sans
valeur marchande. La devise CAD du mock n'est pas une décision client.

## Parcours

**Plus › Valeur de la collection**, barre basse conservée; Retour revient à Plus.
Chaque ouverture, « Actualiser » ou tirer pour rafraîchir relit l'estimation.
Une seule lecture à la fois. Une panne initiale affiche une erreur et « Réessayer »;
une panne de rafraîchissement garde l'instantané précédent, daté et signalé comme potentiellement
périmé. Aucun cache persistant, aucune modification de l'inventaire.
Changer d'onglet permet toujours de consulter le stock; le chargement de la collection ne dépend
jamais du service de prix. Les ViewModels sont séparés par session.

Une ligne par possession (carte + finition) : nom, extension/numéro disponibles, finition,
quantité, prix unitaire, devise ISO explicite, source, date de référence et sous-total.
**Présentation compacte (P2A26E1-205, rencontre #4 : trop long à faire défiler).** Un panneau de
résumé en tête : total des prix connus en grand, date d'estimation, deux tuiles (exemplaires avec
prix · exemplaires exclus du total et nombre de cartes sans prix), puis les avertissements.
Sous le résumé, une barre reste fixe pendant le défilement : filtre « Toutes / Avec prix / Sans
prix » (nombre de lignes de chacun) et tri « Valeur » (sous-total décroissant, lignes sans prix à la
fin, jamais classées comme zéro) ou « Nom ». Chaque possession tient sur une seule rangée qui ne
passe jamais à la ligne : icône de finition, nom · extension · numéro, ×quantité, puis sous-total à
droite (ou « Prix inconnu » / « Source indisponible »). La place va d'abord au montant puis à la
quantité; seul le nom cède avec « … » (un montant plus large que la rangée finit lui aussi par « … »,
jamais coupé sans signe). Toucher la ligne déplie le nom complet, le prix unitaire, le sous-total, la
source et la date de référence, ou la raison d'exclusion du total. Filtre et tri sont locaux à l'écran : la route
et le corps de la réponse ne changent pas.
Le total est celui des **seuls exemplaires avec prix**, quantités incluses; le nombre de cartes
distinctes ayant au moins une finition sans prix et le nombre d'exemplaires exclus sont affichés.
Un prix inconnu n'est jamais zéro. Un prix connu de zéro est valide. Sans aucun prix connu, le
total est indisponible; une collection vide a son propre état.

## Route proposée

`GET /collection/valuation`, jeton opaque de la session (même client Core authentifié).
Android envoie `Cache-Control: no-cache`. Lecture seule, sans filtre d'inventaire :
le serveur renvoie un instantané **complet et cohérent**, sans pagination ni total partiel.
Le format léger sans images vise les quelque 10 000 cartes du compte.
Le backend devra respecter les délais réseau de l'application et définir sa politique de
fraîcheur de prix; une actualisation ne promet pas qu'un fournisseur publie un nouveau cours.

```json
{
  "currency": "CAD",
  "estimatedAt": "2026-11-13T19:00:00Z",
  "total": "9.00",
  "items": [
    {
      "id": "p1",
      "cardId": "sv3pt5-133",
      "name": "Eevee",
      "setName": "151",
      "number": "133",
      "finish": "holo",
      "quantity": 2,
      "price": {
        "amount": "4.50",
        "source": "PokeLedger demo",
        "referencedAt": "2026-11-13T19:00:00Z"
      }
    },
    {
      "id": "p2",
      "cardId": "sv3pt5-134",
      "name": "Vaporeon",
      "finish": "reverse",
      "quantity": 1,
      "missingReason": "unknown"
    }
  ]
}
```

- Une seule devise ISO 4217 par réponse, avec 0 à 3 décimales monétaires; pas de conversion Android
  ni d'addition de devises différentes. Tout prix doit être exprimé dans cette devise.
- Montants : chaînes décimales positives ou nulles, sans exposant, au plus 30 chiffres entiers;
  décimales au plus égales à la précision de la devise. Calcul exact avec `BigDecimal`, jamais `Double`.
- `total` = somme exacte des prix unitaires × quantités de toutes les lignes connues; `null`
  si aucune n'a de prix (y compris collection vide). Un total incohérent est une erreur serveur,
  jamais corrigé silencieusement.
- `id` unique et couple `(cardId, finish)` unique. Identifiants et nom non vides,
  `quantity` entier de 1 à `Int.MAX_VALUE`, `finish` = `normal|holo|reverse`.
- Exactement un prix complet ou une raison d'absence : `unknown` ou `source_unavailable`.
  Un prix comporte une source non vide et un instant ISO-8601 au plus égal à `estimatedAt`.
- Les prix connus peuvent rester présents lors d'une panne partielle de la source. Une panne
  totale de la source peut renvoyer `200` avec toutes les lignes `source_unavailable` et `total: null`.
  Aucun instant de référence n'est inventé pour un prix absent.
- `price.referencedAtIsReadDate` (facultatif, `false` par défaut) : `true` si la source ne date pas le prix;
  `referencedAt` est alors la date de lecture, et l'app affiche « date du prix inconnue, lu le … ».
- Erreurs : `401` session refusée (gestion de session existante), `403` refus d'accès,
  `429` limitation, `5xx` service défaillant, erreur réseau. Aucun de ces cas ne devient une
  collection vide. Une réponse incomplète/illisible/contradictoire est une erreur serveur.

## Simulation et bascule

`pokeledger.mock.valuation=true` par défaut en debug, forcé à `false` en release.
Le mock implémente la même interface Retrofit et passe par le même dépôt/validateur.
Avec l'inventaire réel ou simulé, il relit **toutes** les pages de possessions (50 par requête,
au plus quatre GET simultanés), vérifie complétude, unicité et session, puis calcule le total.
Une page échouée annule l'agrégation; jamais de prix sur la seule page visible. La pagination
Core par numéro de page reste soumise à ses limites de modifications simultanées.
La lecture ne persiste pas les données de collection dans le serveur simulé.

Dans `local.properties`, `pokeledger.mock.valuationScenario` choisit un scénario (reconstruire l'APK) :

| Valeur | Résultat |
| --- | --- |
| `success` (défaut) | Prix fictifs CAD : normale 1,25; holo 4,50; reverse et cartes personnelles inconnues |
| `empty` | Instantané vide simulé, sans supprimer les possessions |
| `unknown` | Toutes les possessions sans prix |
| `source-unavailable` | Source en panne pour toutes les possessions; stock toujours affiché |
| `offline` | Erreur réseau de l'estimation uniquement |
| `servererror` | HTTP 500 |
| `refused` | HTTP 403 |
| `toomany` | HTTP 429 |

Sans session : `401`. Un compte sans possessions (admin du mock) donne aussi le cas vide.
Un rafraîchissement relit les quantités et date les prix fictifs à nouveau.
Après publication et validation du contrat backend, `pokeledger.mock.valuation=false` utilise
la route Retrofit ci-dessus, sans changer l'UI ni les DTO. Ce réglage ne livre pas la route manquante.

## Vérification ciblée

```sh
./gradlew :app:testDebugUnitTest \
  --tests '*valuation*' \
  --tests '*MainActivityTest' \
  --tests '*ModulesTest' \
  :app:ktlintCheck :app:lintDebug -Ppokeledger.testMocks=true
```

Les tests couvrent les prix connus/inconnus/nuls, devises/précision, références invalides,
quantités maximales, 10 000 cartes, pages suivantes échouées, changement de session,
contrat HTTP réel via MockWebServer, mocks de panne/refus, chargement, rafraîchissement,
instantané périmé, retour, onglets et déconnexion/reconnexion sans fuite entre comptes.
