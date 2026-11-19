# Social — contrat frontend (recherche, nom affiché, avatar, classeurs d’autrui)

Décisions de la PO du 15 novembre 2026 : voir `AGENTS.md`, section « Social — décisions de la PO du 15 novembre 2026 ».
**Aucune de ces routes n’existe sur Core** : elles sont **proposées** et simulées par `MockSocialApi` tant que
`pokeledger.mock.profile` vaut `true` (défaut debug). Le Retrofit réel (`SocialApi`) vise le même contrat sur l’URL de
Core. Les routes d’amis et d’échanges restent celles de `trades-contract.md`; le profil, celles de
`profile-contract.md`, complétées ci-dessous.

## Identité

- `username` est le pseudo unique choisi à l’inscription, **immuable** : champ Auth existant (3 à 20 caractères
  `[A-Za-z0-9_]`, espaces externes retirés, casse conservée, unique sans distinction de casse). La clé interne `id`
  reste opaque; aucun nouveau champ d’identifiant.
- `displayName` vaut d’abord `username`; modifiable, 1 à 20 points de code Unicode après `trim`, espaces et accents
  permis. Le changer ne modifie ni le pseudo ni la connexion.
- La recherche porte sur une **sous-chaîne de `username`** seulement, sans distinction de casse, jamais sur
  `displayName`. Correspondance exacte en premier, puis pseudo en minuscules, puis `id` (ordre stable). Recherche vide :
  aucun résultat. Le compte connecté n’apparaît jamais dans ses propres résultats.
- Profil privé non ami : identité minimale visible dans la recherche (photo, nom affiché, pseudo) et demande d’ami
  permise; ni profil détaillé ni classeurs. Profil public : consultable par tout compte connecté. Tous les classeurs
  suivent la visibilité du profil.
- Visiteurs : classeurs en **lecture seule**, avec les photos personnelles des cartes. Jamais l’inventaire, les
  quantités, doubles, valeur ni le message de contact.

## Formats de profil

`PublicProfile` (aussi dans les amis, demandes et propriétaires d’offres) :

```json
{"id":"profile-ondine","username":"Ondine","visibility":"public","displayName":"Ondine","avatarUrl":null}
```

`OwnProfile`, pour le propriétaire seulement :

```json
{"id":"profile-ondine","username":"Ondine","visibility":"public","contactMessage":null,"revision":2,"displayName":"Ondine","avatarUrl":null}
```

`displayName` absent d’une réponse vaut `username`; `avatarUrl` absent vaut `null`.

`PATCH /profiles/me`, corps envoyé par Android :

```json
{"visibility":"public","contactMessage":null,"expectedRevision":2,"displayName":"Ondine collection"}
```

`200` : `OwnProfile`, révision incrémentée. `id` et `username` ne sont jamais modifiables. `displayName` absent (anciens
clients) conserve sa valeur. Erreurs : `400 VALIDATION_FAILED` (`displayName`, `INVALID_LENGTH` hors 1 à 20),
`409 REVISION_CONFLICT`, `401`. Les règles de visibilité et de contact (500 points de code) ne changent pas.

`GET /profiles/{profileId}` renvoie `404 PROFILE_NOT_FOUND` si l’accès est refusé : apparaître dans la recherche ne
donne pas le droit d’ouvrir le profil.

## Recherche

`GET /profiles?username=ond&page=1&pageSize=30`, sans corps, avec session :

```json
{"items":[{"profile":{"id":"profile-ondine","username":"Ondine","visibility":"public","displayName":"Ondine","avatarUrl":null},"canView":true,"relationship":"none"}],"page":1,"pageSize":30,"total":1}
```

- `relationship` : `none`, `friend`, `incoming`, `outgoing`, calculé par le serveur.
- `canView` : calculé par le serveur selon la visibilité et l’amitié actuelles; un profil privé non ami a `false`.
- Sans résultat : `items:[]`, `total:0`. Pagination à partir de 1; `pageSize` maximal proposé : 100 (Android : 30).

Android s’en sert aussi pour :

- **ajouter un ami par pseudo** (Plus › Amis) : il cherche le pseudo saisi, retient le résultat dont `username` est
  égal sans distinction de casse, puis envoie `POST /friend-requests` `{"recipientId":"<id>"}` (route inchangée). Pas
  de correspondance exacte : aucune demande n’est envoyée;
- **connaître le lien** avec un profil public ouvert. Tant que la recherche n’a pas répondu, ou si elle échoue, aucun
  bouton « Ajouter en ami » n’est proposé.

## Classeurs d’un autre profil

`GET /profiles/{profileId}/binders?page=1&pageSize=30`, sans corps :

```json
{"items":[{"id":"binder-1","name":"Favoris","cardCount":1,"color":null}],"page":1,"pageSize":30,"total":1}
```

`GET /profiles/{profileId}/binders/{binderId}?page=1&pageSize=30`, sans corps :

```json
{"id":"binder-1","name":"Favoris","items":[{"id":"entry-1","position":1,"card":{},"finish":"normal","photoUrl":null}],"page":1,"pageSize":30,"total":1}
```

- `card` : objet `CatalogCardDto` complet du contrat catalogue (évite une requête par carte); `{}` ci-dessus abrège.
- `finish` : `normal`, `holo` ou `reverse`; une autre valeur fait échouer la page côté Android.
- `photoUrl` : photo personnelle, affichée à la place de l’image du catalogue.
- `position` suit l’ordre du propriétaire. La liste des classeurs est triée par nom, puis `id`.
- **Jamais** de `possessionId`, d’objet d’inventaire ni de quantité.

Accès : authentifier et revérifier l’accès **à chaque page**; vérifier que le classeur appartient au profil de la route.
`404 PROFILE_NOT_FOUND` si le profil est inaccessible, `404 BINDER_NOT_FOUND` si le classeur est absent ou à un autre
profil, `401` sans session. Un retrait d’amitié ou un passage au privé révoque les lectures suivantes, y compris les
fichiers photo. Android vide alors le classeur affiché (`404`); il ne fait jamais l’autorisation lui-même. Les
modifications restent réservées au propriétaire, sur les routes existantes de `binders-contract.md`.

## Avatar

`PUT /profiles/me/avatar`, multipart :

```text
photo: avatar.jpg (image/jpeg)
expectedRevision: 2
```

Android envoie un **carré** recadré sur le téléphone (gestes, cadre rond), réduit à 2048 px au plus et réencodé en JPEG
(au plus 5 Mio, limites photo existantes). Limites serveur proposées, non validées par le backend : vérifier le contenu
réel de l’image, pas seulement le type MIME ou le nom.

`200` : `OwnProfile` complet, révision suivante. `DELETE /profiles/me/avatar?expectedRevision=3`, sans corps :
`200` `OwnProfile` avec `avatarUrl:null`. Erreurs simulées : `400 VALIDATION_FAILED` (`photo`, `INVALID_IMAGE`) et
`409 REVISION_CONFLICT`; des erreurs plus précises (`413`, `415`) sont à convenir avec le backend.

L’avatar fait partie de l’identité recherchable, même pour un profil privé. **L’URL doit changer à chaque
remplacement** (URL versionnée) : Android relit `GET /profiles/me` à chaque retour sur Plus et un cache d’images
garderait sinon l’ancienne photo. Nettoyage des anciens fichiers, contrôle d’accès et cache : à définir par le backend.

### Lecture de l’avatar servi par Core (P2A26E1-180)

Constaté dans Core (`develop`, `profiles.service.ts`, `social/public-profile.ts`, `profiles.controller.ts`,
`docs/api-profils.md`) : `avatarUrl` est un **chemin relatif** `profiles/avatars/{avatarId}` (UUID v4 de la version),
qui se résout sous l’URL de base de Core. `GET /profiles/avatars/{avatarId}` exige la session Bearer (tout compte
connecté peut lire l’image) et répond le JPEG avec `Cache-Control: private, no-store`; le remplacement ou le retrait
rend l’ancienne URL inaccessible. Décision du 19 novembre : Core garde cet accès protégé, les avatars ne sont pas publics.

Android :

- `avatarUrl` est résolu contre `CORE_BASE_URL` à la lecture de chaque profil (`resolveAvatarUrl`, dans les deux
  convertisseurs de `ProfileRepositoryImpl` par lesquels passent son profil, les amis, la recherche et les
  propriétaires d’offres). Une URL absolue `http(s)` (celle du simulateur) est gardée telle quelle; une valeur vide
  ou non résoluble (autre schéma, URL de base invalide) ne donne pas d’avatar : la pastille d’initiale s’affiche.
  Coil ne reçoit donc jamais d’URL relative.
- Le chargeur d’images ajoute la session (`PrivatePhotoInterceptor`) seulement aux `GET` vers l’hôte, le port, le
  schéma et le chemin de base de Core, sur `/profiles/avatars/{id}` ou `/collection/items/{id}/photo`. Aucun autre
  hôte, chemin ni méthode ne la reçoit, et le jeton n’est jamais journalisé.
- Un `401`, `404` ou toute erreur de chargement affiche la pastille d’initiale, sans plantage.

## Simulation et limites

Profils, noms affichés et avatars sont gardés dans le serveur simulé local, avec les amis et demandes. Ondine, Pierre et
Régis reçoivent une fois un classeur « Favoris » construit depuis leurs possessions simulées; le compte réel n’est pas
modifié. Avec Core réel et `pokeledger.mock.profile=true`, les classeurs sociaux restent une démonstration locale : ils
ne lisent pas les classeurs d’un autre vrai compte. Avec `pokeledger.mock.profile=false`, ces fonctions dépendent des
routes ci-dessus; tant que Core ne les fournit pas, la recherche et l’ajout d’ami par pseudo échouent avec une erreur
serveur.
