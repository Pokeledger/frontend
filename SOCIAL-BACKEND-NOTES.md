# Social — contrat frontend et besoins backend

15 novembre 2026. Décisions et disposition validées par la PO. Travail exclusivement Android; aucun backend modifié. Les routes ci-dessous sont proposées et simulées avec `pokeledger.mock.profile=true`; elles ne sont pas déclarées livrées par Core. Voir aussi `docs/api/profile-contract.md` et `docs/api/trades-contract.md` pour le contrat social antérieur.

## Identité et accès confirmés

- `username` est le pseudo unique choisi à l’inscription, immuable. Réutiliser le champ Auth existant : 3–20 caractères `[A-Za-z0-9_]`, espaces externes retirés, casse conservée, unicité sans distinction de casse. Aucun nouveau champ `handle` ni remplacement de la clé interne `id`.
- `displayName` vaut initialement `username`; modifiable, 1–20 points de code Unicode après trim, espaces et accents permis. Les comptes/profils existants sans ce champ reprennent leur pseudo. Changer ce nom ne modifie ni le pseudo ni la connexion.
- La recherche correspond à une sous-chaîne de `username` uniquement, sans distinction de casse. Jamais une recherche de `displayName`. Résultats : photo, nom affiché, pseudo. Correspondance exacte en premier, puis pseudo normalisé et id pour un ordre stable. Recherche vide : aucun résultat.
- Résultat privé : identité minimale visible, demande d’ami permise; profil détaillé et classeurs visibles uniquement aux amis. Profil public : consultable par les comptes connectés. Tous les classeurs suivent le profil, sans réglage par classeur.
- Visiteurs : classeurs en lecture seule, avec photos personnelles des cartes lorsqu’elles existent. Jamais l’inventaire, les quantités possédées, doubles, valeur ou message de contact.
- Galerie ou caméra pour l’avatar, recadrage plein écran par gestes (pincer pour zoomer, glisser pour déplacer) et cadre rond. Le fichier envoyé est un carré, affiché dans un cercle. Aucun changement backend : le recadrage reste fait sur le téléphone.
- L’avatar s’affiche aussi dans la carte de compte de l’onglet Plus, lue avec `GET /profiles/me` (`avatarUrl`) à chaque retour sur Plus. Aucune route nouvelle; l’URL doit changer à chaque remplacement (URL versionnée, voir « Avatar »), sinon le cache d’images peut garder l’ancienne photo.

## Formats de profil

`PublicProfile` (également dans amis, demandes et propriétaires d’offres) :

```json
{"id":"profile-ondine","username":"Ondine","visibility":"public","displayName":"Ondine","avatarUrl":null}
```

`OwnProfile` seulement pour le propriétaire :

```json
{"id":"profile-ondine","username":"Ondine","visibility":"public","contactMessage":null,"revision":2,"displayName":"Ondine","avatarUrl":null}
```

`GET /profiles/me` et `GET /profiles/{profileId}` : mêmes routes que le contrat précédent. Le second renvoie 404 `PROFILE_NOT_FOUND` si l’accès au profil est refusé. Le résultat de recherche minimal ne donne pas automatiquement le droit d’ouvrir le profil.

`PATCH /profiles/me`, corps Android exact :

```json
{"visibility":"public","contactMessage":null,"expectedRevision":2,"displayName":"Ondine collection"}
```

200 : OwnProfile et révision incrémentée. `username` et `id` ne sont jamais modifiables par ce PATCH. `displayName` absent conserve sa valeur pour les anciens clients. Erreurs : 400 `VALIDATION_FAILED` (`displayName`, `INVALID_LENGTH` pour longueur hors 1–20), 409 `REVISION_CONFLICT`, 401. Les règles existantes de visibilité et contact (500 points de code) restent applicables.

## Recherche

`GET /profiles?username=ond&page=1&pageSize=30` sans corps, avec session. Réponse 200 exacte :

```json
{"items":[{"profile":{"id":"profile-ondine","username":"Ondine","visibility":"public","displayName":"Ondine","avatarUrl":null},"canView":true,"relationship":"none"}],"page":1,"pageSize":30,"total":1}
```

`relationship` : `none`, `friend`, `incoming`, `outgoing`. `canView` calculé par le serveur selon le profil et la relation actuelle; jamais fourni par le client. Ne pas inclure le compte connecté dans ses résultats. Un profil privé non ami garde l’identité minimale mais `canView:false`. Réponse vide : mêmes champs, `items:[]`, `total:0`. Pagination positive; pageSize maximal proposé 100, Android utilise 30. Aucun total partiel.

## Demandes d’amis : conserver les routes

Android résout le pseudo via la recherche, puis réutilise `POST /friend-requests` :

```json
{"recipientId":"profile-ondine"}
```

201 :

```json
{"id":"request-1","sender":{"id":"profile-ash","username":"Ash_Ketchum","visibility":"private","displayName":"Ash_Ketchum","avatarUrl":null},"recipient":{"id":"profile-ondine","username":"Ondine","visibility":"public","displayName":"Ondine","avatarUrl":null},"status":"pending"}
```

Conserver 400 SELF, 404 PROFILE_NOT_FOUND, 409 FRIEND_REQUEST_ALREADY_EXISTS (amis ou demande en attente dans l’un ou l’autre sens).

- `GET /friends?page=1&pageSize=20` : `{items:[PublicProfile],page,pageSize,total}`.
- `GET /friend-requests?direction=incoming&page=1&pageSize=20` (ou `outgoing`) : `{items:[FriendRequest],page,pageSize,total}`.
- `POST /friend-requests/{id}/accept` et `/reject`, sans corps : FriendRequest; destinataire seulement.
- `DELETE /friends/{profileId}`, sans corps : 200 `{"id":"profile-ondine"}`.

Aucun changement des routes d’offres et propositions d’échange. Leurs profils inclus bénéficient des champs d’identité supplémentaires.

## Lecture des classeurs

`GET /profiles/{profileId}/binders?page=1&pageSize=30`, sans corps :

```json
{"items":[{"id":"binder-1","name":"Favoris","cardCount":1,"color":null}],"page":1,"pageSize":30,"total":1}
```

`GET /profiles/{profileId}/binders/{binderId}?page=1&pageSize=30`, sans corps :

```json
{"id":"binder-1","name":"Favoris","items":[{"id":"entry-1","position":1,"card":{"id":"sv3pt5-7","name":"Squirtle","setId":"sv3pt5","setName":"151","number":"7","printedTotal":165,"rarity":"Common","supertype":"Pokémon","types":["Water"],"nationalPokedexNumbers":[7],"imageSmall":null,"evolvesFrom":null,"availableFinishes":["normal","reverse"],"isLocal":false,"isSecret":false},"finish":"normal","photoUrl":null}],"page":1,"pageSize":30,"total":1}
```

`card` réutilise CatalogCardDto (métadonnées incluses pour éviter une requête par carte); exemple illustratif, pas une affirmation sur les données catalogue du serveur. `photoUrl` remplace visuellement l’image catalogue. `position` suit l’ordre du propriétaire. La réponse ne contient ni `possessionId` ni objets d’inventaire ni quantités. Les anciennes cartes personnelles déjà dans un classeur utilisent leurs métadonnées conservées, sans inventer de carte de catalogue.

Liste triée par nom puis id; contenu dans l’ordre du propriétaire. Authentifier et revérifier l’accès à chaque page, vérifier que le classeur appartient au profil de la route. 404 PROFILE_NOT_FOUND si profil inaccessible; 404 BINDER_NOT_FOUND si classeur absent ou d’un autre profil; 401 sans session. Les modifications restent réservées au propriétaire sur les routes existantes. Retrait d’amitié ou passage au privé : révoquer les lectures suivantes, y compris les fichiers photo; ne pas compter sur les boutons Android pour l’autorisation.

## Avatar

`PUT /profiles/me/avatar`, corps multipart (pas JSON) :

```text
photo: fichier JPEG/PNG/WebP
expectedRevision: 2
```

Android réutilise les limites photo existantes : 5 Mio après préparation; décodage de source jusqu’à 40 Mio, réduction à 2048 px, recadrage carré et réencodage JPEG. Propositions de limites serveur, pas des limites déjà validées côté backend. Vérifier effectivement le contenu de l’image et ne pas se fier uniquement au MIME ou au nom de fichier.

200 : OwnProfile complet, URL et révision suivante. `DELETE /profiles/me/avatar?expectedRevision=3`, sans corps : 200 OwnProfile avec `avatarUrl:null` et révision suivante. Le mock retourne 400 VALIDATION_FAILED (`photo`, `INVALID_IMAGE`) pour un fichier non conforme aux limites MIME/taille et 409 REVISION_CONFLICT; prévoir des erreurs plus précises (413/415) lors de l’accord backend. Aucun succès Android avant une réponse correcte.

L’avatar fait partie de l’identité recherchable, y compris pour les profils privés. Les photos personnelles de cartes gardent les droits du classeur. URLs versionnées, retrait/remplacement, nettoyage des anciens fichiers, contrôles d’accès et cache doivent être définis par le backend.

## Simulation et limites

Les profils, noms et avatars sont persistés dans le serveur simulé local partagé. Les amis et demandes réutilisent ce même état. Les profils de démonstration Ondine, Pierre et Régis reçoivent une fois un classeur Favoris construit depuis leurs possessions simulées existantes; ce seed ne modifie pas la collection du compte réel. Les cartes simulées n’ont aucune image catalogue. La photo personnelle est reprise quand elle existe.

Avec Core réel, ces lectures sociales montrent les données présentes dans le mock du téléphone : elles ne lisent pas à distance les classeurs d’un autre vrai compte et ne synchronisent pas deux appareils. Le backend devra fournir les nouvelles routes pour ce comportement réel. Les fichiers simulés restent privés à l’app; leur URL `.invalid` est interceptée localement.

Tests ciblés ajoutés : recherche pseudo seulement, casse/fragment, nom initial/modifié et limites, profil privé recherchable sans accès, accès ami, révocation, propriétaire de classeur, pagination, photos sans stock, avatar/révision/retrait et absence de session. La validation sur téléphone FR/EN reste distincte des tests JVM.

## Validation frontend — 16 novembre 2026

Avec Java 21 et `-Ppokeledger.testMocks=true` : `:app:testDebugUnitTest`, `:app:koverXmlReportDebug`, `:app:koverVerifyDebug`, `:app:assembleDebug`, `:app:ktlintCheck`, `:app:detekt` et `:app:lintDebug` réussissent. Résultat : 1 353 tests réussis, 1 ignoré, aucun échec; couverture des lignes 95,18 % (17 110 / 17 976), seuil global de 95 % respecté et vérification récupération à 100 % réussie.

L’APK debug produit utilise les données simulées pour toutes les fonctionnalités (`testMocks=true`). Aucun déploiement sur téléphone effectué. Restent à valider sur appareil : sélection galerie, caméra, zoom/repositionnement avec aperçu rond et parcours FR/EN. Les tests automatisés ne remplacent pas ces essais matériels.
