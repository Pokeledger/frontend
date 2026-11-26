# Amis et échanges — contrat frontend (N3.3–N3.9)

> Mise à jour Social (15 novembre 2026) : [contrat Social](social-contract.md). Le pseudo Auth est maintenant l’identifiant public recherché; nom affiché, avatar et lecture des classeurs autorisés y sont décrits. Les sections antérieures ci-dessous restent la référence pour les routes inchangées.

Suit la tâche **N3** du plan commun du 13 novembre 2026. **Aucune de ces routes n'existe sur Core main**
(`25d1572`) : elles sont simulées par `MockTradesApi` tant que `pokeledger.mock.trades` vaut `true` (défaut debug).
Le Retrofit réel (`TradesApi`) vise le même contrat sur l'URL de Core.

**N3.10, échange terminé (Core v0.3.0, P2A26E1-198)** : `POST /trade-proposals/{id}/complete`, corps
`{ "expectedRevision": n }`, fait passer une proposition `accepted` à `completed` (final). Les **deux participants**
peuvent confirmer, une seule confirmation suffit. Aucune quantité n'est modifiée; le contact n'est plus lisible
(`403`). Android affiche « Échange terminé » (EN « Trade completed ») sur une proposition acceptée, avec confirmation,
à côté de l'annulation. `409 REVISION_CONFLICT` ou `INVALID_TRANSITION` : la proposition est relue; si elle est déjà
`completed` (l'autre participant a confirmé), aucune erreur n'est affichée. Mock : même règle dans `MockTradesApi`.

## Décisions de la PO (13 novembre 2026)

| Point ouvert du plan | Décision appliquée |
| --- | --- |
| Visibilité privé/amis/public | `public` \| `private`; privé = profil **et offres** visibles par les amis seulement |
| Copies offertes | **Toutes les copies** d'une possession (quantité offerte ≤ quantité possédée) |
| Cartes personnelles | **Non publiables** (`400 VALIDATION_FAILED`, champ `itemId`, code `LOCAL_CARD_NOT_ALLOWED`) |
| Annulation après acceptation | Permise aux **deux participants**; le contact devient `403` dès l'annulation; sinon sans durée limite |
| Demande d'ami | Depuis une offre (propriétaire), une proposition (autre participant), un résultat de Social › Rechercher ou la saisie d'un pseudo, résolu en identifiant par la recherche (15 novembre 2026, [contrat Social](social-contract.md)) |
| Publication d'une offre | Depuis Social › Échanges › Mes offres › « + Nouvelle offre » seulement |
| Navigation | 6ᵉ onglet **Social** (15 novembre 2026) : Échanges (Offres, Mes offres, Propositions), Amis et Rechercher; Mon profil depuis Social et Plus, **Amis** aussi dans Plus |
| Profil par défaut | Privé |

## Formats

`PublicProfile`, `FriendRequest`, `Offer` et `Proposal` sont ceux du plan backend du 13 novembre 2026 (N3). `Offer` est
expurgée : `offeredCard{card,finish}` et la quantité offerte, jamais la possession, la quantité totale, les doubles,
la couverture ni la photo du propriétaire. Pagination P : `page` défaut 1, `pageSize` 20 (max 100), réponse
`{items,page,pageSize,total}`. Identifiants texte opaques.

## Routes et règles du mock

| Route | Règles appliquées |
| --- | --- |
| `POST /friend-requests` `{recipientId}` | `201`; soi-même `400` (`SELF`); inconnu `404 PROFILE_NOT_FOUND`; déjà amis ou demande en attente dans un sens ou l'autre `409 FRIEND_REQUEST_ALREADY_EXISTS`. Un profil privé peut recevoir une demande : il apparaît dans la recherche par pseudo, ou son identifiant a été montré par un échange |
| `GET /friend-requests?direction=incoming\|outgoing` + P | Demandes **en attente** seulement (les acceptées deviennent des amis), création décroissante puis id |
| `POST /friend-requests/{id}/accept\|reject` | Destinataire seulement (sinon `404`); déjà traitée `409 INVALID_TRANSITION` |
| `GET /friends` + P | Nom d'utilisateur puis id |
| `DELETE /friends/{profileId}` | `200 {id}`; non ami `404 FRIEND_NOT_FOUND`; les offres privées de l'autre disparaissent aussitôt |
| `POST /trade-offers` `{itemId,quantity}` | Possession du compte; quantité ≥ 1 et ≤ stock relu, sinon `409 OFFER_UNAVAILABLE` |
| `PATCH /trade-offers/{id}` `{quantity,expectedRevision}` | Propriétaire; `409 REVISION_CONFLICT`; stock relu |
| `DELETE /trade-offers/{id}?expectedRevision=` | Propriétaire; statut `withdrawn`; aucune carte retirée |
| `GET /trade-offers` + P + filtres | Actives et visibles (publiques, d'un ami, ou les siennes); filtres combinés par ET; `matchesMyWishlist` = cartes cibles des objectifs du compte; création décroissante puis id |
| `GET /trade-offers/{id}` | Visible ou `404 OFFER_NOT_FOUND` |
| `POST /trade-proposals` `{offerId,quantity,offeredItems?:[{itemId,quantity}]}` | Offre visible, pas la sienne (`400 OWN_OFFER`), active, quantité ≤ offerte (`409 OFFER_UNAVAILABLE`) |
| `GET /trade-proposals?direction=&status=` + P | Reçues (propriétaire) ou envoyées; participants seulement |
| `POST /trade-proposals/{id}/accept\|reject\|cancel` `{expectedRevision}` | Accepter/refuser : propriétaire, en attente. Annuler : demandeur en attente, ou l'un ou l'autre une fois acceptée. Sinon `409 INVALID_TRANSITION`. L'acceptation relit l'offre et le stock du propriétaire. **Aucune décrémentation de stock** |
| `GET /trade-proposals/{id}/contact` | Acceptée : `{participants:[{profileId,username,contactMessage}]}`; sinon `403 CONTACT_NOT_AVAILABLE`; non-participant `404` |

Avec l'inventaire réel (Core main), le mock relit d'abord l'inventaire réel du compte (`syncForMocks`) avant de
publier, modifier ou accepter : l'offre est vérifiée contre le vrai stock.

## Comportement Android

- Échanges › Offres : recherche par nom, puce « Ma wishlist », offre ouverte : carte, finition, quantité, propriétaire,
  « Voir le profil », « Ajouter en ami », quantité puis « Proposer un échange ».
- Mes offres : « + Nouvelle offre » choisit une possession (cartes personnelles grisées) et la quantité; l'offre ouverte
  permet de changer la quantité ou de la retirer (confirmation : le stock reste intact).
- Propositions : Reçues | Envoyées, état; ouverte : actions permises seulement, avec confirmation, contact affiché
  uniquement après acceptation et oublié dès que le serveur le refuse.
- Plus › Amis : ajout par pseudo exact, demandes reçues (accepter/refuser) et envoyées, amis (retrait confirmé).
  Social › Amis montre les mêmes listes, sans le formulaire d'ajout; Social › Rechercher ajoute depuis un résultat.
- Une réponse illisible (statut, finition ou visibilité inconnus) est une erreur serveur; un refus relit l'élément.

## Données de démonstration

Ondine (public, contact) offre Umbreon holo et Squirtle; Pierre (privé, ami d'Ash) offre Sylveon; Régis (public)
offre Mew ex et a envoyé une demande à Ash. Mot de passe `Pikachu25` pour chacun, afin d'essayer les deux côtés
d'un échange sur deux téléphones. Ces données sont ajoutées aussi aux données simulées déjà gardées sur un téléphone.

## Reste à trancher avec le backend

Offres concurrentes et réservations, contre-offres ou troc carte contre carte, confirmation physique (N3.10), durée
de conservation des demandes refusées, et publication de la visibilité réelle des collections : aucune route de
lecture d'inventaire d'autrui n'est ajoutée.

### Cartes proposées depuis l’inventaire — choix de la PO, 15 novembre 2026

Extension **proposée et simulée**, absente du backend actuel. Aucune nouvelle route n'est nécessaire :
le corps de `POST /trade-proposals` reçoit `offeredItems`, liste facultative des possessions du demandeur
avec leur quantité. Android ouvre l’inventaire (recherche, filtres et pagination), puis la fiche
limitée à « Ajouter à la proposition ». Chaque ajout revient à l’offre; le parcours peut être répété.
Les lectures passent par les routes de collection existantes, sans lecture des classeurs.
Une possession n’apparaît qu’une fois dans la proposition. Sa finition
est celle de la possession choisie; la quantité doit être entière, positive et ne pas dépasser le stock.
Les cartes personnelles, les possessions d'un autre compte et les doublons d'itemId sont refusés.
L'absence de cartes en retour garde le comportement existant de demande simple.

Les réponses de création, liste, détail et transition ajoutent `offeredCards`, instantanés
`{card,finish,quantity}` visibles seulement aux deux participants. Aucun identifiant de possession,
photo personnelle, quantité totale de stock ou contenu de classeur n'est partagé. Les anciennes
propositions sans ce champ restent lisibles avec une liste vide. Pour une création avec cartes en retour,
Android compare les instantanés de la réponse aux quantités envoyées. Un ancien serveur qui ignore
`offeredItems` a tout de même créé la proposition simple : Android ne la présente ni comme une proposition
à deux côtés ni comme un échec (un nouvel envoi la dupliquerait). Il annonce « proposition envoyée, sans
vos cartes en échange » et vide le brouillon.

À l'envoi et à l'acceptation, le serveur doit vérifier les possessions des **deux** comptes : identité,
carte, finition et quantité. Un retrait, une quantité devenue insuffisante ou une finition changée
rend l'acceptation impossible (`409 OFFER_UNAVAILABLE`). Le mock conserve les références privées
et les instantanés, vérifie à nouveau les deux côtés et ne décrémente aucun stock. Avec Core réel,
les échanges restent simulés et le stock distant de l'autre participant n'est pas synchronisé en temps
réel; seul le backend peut garantir une validation distante des deux comptes à l'acceptation.
