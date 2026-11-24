# Contrat API — Authentification (`/auth/*`)

Récits P2A26E1-4 « Créer un compte » (frontend P2A26E1-65, backend P2A26E1-5) et P2A26E1-7 « Se connecter
de manière sécurisée » (frontend P2A26E1-68, backend P2A26E1-8). Service : **Auth**.

> **Statut : implémenté et testé côté backend, à valider par le frontend.** Cette version reprend
> `docs/api/auth-register.md` du frontend et le complète avec la connexion, le renouvellement et la
> déconnexion. Toute modification est reportée dans ce fichier, puis dans les DTO et les tests.
>
> Ce que l'application fait déjà de ce contrat : voir [État dans l'application](#état-dans-lapplication).
>
> Récupération du mot de passe (P2A26E1-132) : les ajouts **proposés**, non publiés par le backend,
> sont séparés dans [`docs/api/password-recovery-contract.md`](password-recovery-contract.md).

## Parcours

| Étape | L'application fait | Le serveur répond |
| --- | --- | --- |
| Inscription | `POST /auth/register` | `201` avec le compte créé, **sans token** |
| Connexion | `POST /auth/login` avec `identifier` et `password` | `200` avec `token`, `expiresAt`, `user` |
| Requête privée (Auth ou Core) | `Authorization: Bearer <token>` | `200`, ou `401 UNAUTHORIZED` si la session n'est plus valide |
| Ouverture de l'application | `POST /auth/refresh` | `200` avec le nouvel `expiresAt`, ou `401 UNAUTHORIZED` |
| Déconnexion | `POST /auth/logout`, puis effacer le token | `204` |
| `401 UNAUTHORIZED` | effacer le token, afficher l'écran de connexion | — |

L'utilisateur reste connecté tant qu'il ouvre l'application : chaque ouverture repousse l'expiration. Il est
déconnecté s'il se déconnecte, si la session est révoquée, ou après 90 jours sans ouvrir l'application.

## Le token

- Une chaîne opaque : elle ne contient rien. L'application ne la décode pas, ne l'affiche pas, ne la
  journalise pas, et ne suppose rien de sa longueur.
- Il n'y en a qu'un. Pas de `refreshToken`.
- Tout ce que l'application doit savoir vient des **réponses** : l'identifiant dans `user.id`, le rôle dans
  `user.role`, l'expiration dans `expiresAt`.

## Rôle

Le serveur vérifie le rôle à **chaque requête** : Core lit le rôle de la session et répond
`403 FORBIDDEN` quand la route l'exige (les routes `/admin`). L'application n'a rien à vérifier pour être
autorisée.

Pour adapter l'interface, l'application lit `user.role` dans la réponse du login : `"user"` ou `"admin"`.

- Le rôle est **figé pour la durée de la session** : un changement de rôle ne prend effet qu'à la
  prochaine connexion. Le rôle affiché et le rôle appliqué par le serveur sont toujours les mêmes.
- Un `403` ne déconnecte pas.
- Une valeur de rôle inconnue se traite comme `"user"`.

## Pourquoi un seul token

Un JWT ne peut pas être révoqué avant son expiration. On lui donne donc une durée courte (l'access token)
et un second token pour le renouveler (le refresh token). Ici le serveur vérifie la session à chaque
requête et peut la révoquer à tout moment : un seul token suffit, sans durée courte ni second secret à
stocker.

| Avec un JWT | Ici |
| --- | --- |
| Le login renvoie `{ accessToken, refreshToken }` | Le login renvoie `{ token, expiresAt, user }` |
| Décoder le token pour lire l'identifiant, le rôle, l'expiration | Lire `user.id`, `user.role` et `expiresAt` dans la réponse. Ne jamais décoder |
| Token court (minutes), renouvelé en continu | Session longue, repoussée à chaque ouverture de l'application |
| Sur un `401`, rafraîchir puis rejouer la requête | **Ne pas rejouer.** Un `401 UNAUTHORIZED` veut dire que la session est perdue : reconnexion |
| Renouveler avec le `refreshToken` dans le corps | `POST /auth/refresh` avec le token en `Bearer`, sans corps. Le token ne change pas |
| Se déconnecter = effacer le token chez soi | `POST /auth/logout`, puis effacer : le serveur révoque la session |
| Un token ne peut pas être coupé avant son expiration | Coupé tout de suite : le prochain appel donne `401` |
| Rôle lu dans le token, valable jusqu'à son expiration | Rôle figé pour la session, appliqué par le serveur à chaque requête |

## Vie d'une session

```mermaid
sequenceDiagram
  autonumber
  participant App as App Android
  participant Auth as Auth
  participant Core as Core
  App->>Auth: POST /auth/login avec identifier et password
  Auth-->>App: 200 avec token, expiresAt, user
  Note over App: token rangé dans le stockage chiffré
  App->>Core: requête avec Bearer token
  Core-->>App: 200 avec les données du compte
  Note over App: ouverture de l'application, plus tard
  App->>Auth: POST /auth/refresh avec Bearer token
  Auth-->>App: 200 avec le nouvel expiresAt
  alt la session a été révoquée ou a expiré
    App->>Core: requête avec Bearer token
    Core-->>App: 401 UNAUTHORIZED
    Note over App: token effacé, écran de connexion
  else l'utilisateur se déconnecte
    App->>Auth: POST /auth/logout avec Bearer token
    Auth-->>App: 204
    Note over App: token effacé, écran de connexion
  end
```

## Routes

Requêtes et réponses en JSON (`Content-Type: application/json`), sauf les `204` qui n'ont pas de corps. Dates
en ISO 8601, UTC.

### `POST /auth/register`

Crée un compte, sans connecter l'utilisateur : l'application affiche la confirmation, puis passe à la
connexion.

```json
{ "email": "ash@example.com", "username": "Ash_Ketchum", "password": "une phrase de passe" }
```

| Champ | Règles |
| --- | --- |
| `email` | Obligatoire. 254 caractères au plus, de la forme `x@y.z`. Le serveur retire les espaces autour et met en minuscules. Unique |
| `username` | Obligatoire. 3 à 20 caractères parmi `A-Z`, `a-z`, `0-9`, `_`. Le serveur retire les espaces autour et **garde la casse**. Unique sans égard à la casse (`Ash` et `ash` sont le même compte) |
| `password` | Obligatoire. 8 à 128 caractères, sans obligation de composition, émojis refusés : voir les règles ci-dessous. Pris tel quel : les espaces comptent |

**Règles du mot de passe.** Ce sont les seules que le serveur applique, à l'inscription comme à la future réinitialisation.

| Règle | Valeur | Pourquoi |
| --- | --- | --- |
| Longueur | 8 à 128 caractères, comptés en points de code Unicode | NIST SP 800-63B-4 demande d'accepter au moins 64 caractères. argon2id hache tout le mot de passe, sans la coupure à 72 octets de bcrypt, donc aucune limite en octets |
| Composition | **aucune obligation** de lettre, chiffre, majuscule ou symbole | NIST SP 800-63B-4 interdit ces règles |
| Caractères acceptés | lettres de toutes écritures (accents compris), chiffres, ponctuation, symboles, espace | |
| Caractères refusés | émojis et pictogrammes (`😀`, `👍🏽`, `🇨🇦`, `♥`, `☺`), caractères de contrôle ou invisibles (tabulation, saut de ligne, espace de largeur nulle), espace insécable, marques combinantes | un émoji s'écrit de plusieurs façons selon le clavier (teinte, variante) : le même mot de passe saisi sur deux appareils pourrait ne plus correspondre. Refus : `400`, `INVALID_CHARACTERS` sur `password` |

- L'application peut être **plus stricte** que le serveur (exiger une lettre et un chiffre, par exemple), jamais plus permissive.
- Le formulaire de **connexion** n'applique aucune de ces règles : il envoie le mot de passe tel quel, non vide. Un compte créé ailleurs avec un mot de passe de 100 caractères doit pouvoir s'y connecter. Au-delà de 128 caractères, le serveur répond `401`.

`201 Created` :

```json
{
  "id": "3f6c2a8e-7d4b-4e7a-9a51-2c0b8f1d6e93",
  "email": "ash@example.com",
  "username": "Ash_Ketchum",
  "createdAt": "2026-11-01T12:00:00.000Z"
}
```

| Statut | `code` | Quand |
| --- | --- | --- |
| `400` | `VALIDATION_FAILED` | champs invalides : `errors` en donne un par champ |
| `409` | `ACCOUNT_CONFLICT` | courriel et/ou username déjà utilisés : `errors` les signale ensemble |
| `429` | `TOO_MANY_REQUESTS` | plus de 10 inscriptions par heure depuis la même adresse |
| `500` | `INTERNAL_ERROR` | erreur inattendue |

### `POST /auth/login`

```json
{ "identifier": "ash@example.com", "password": "une phrase de passe" }
```

`identifier` est le courriel **ou** le username, quelle que soit la casse. Une valeur qui contient `@` est un
courriel ; un username n'en contient jamais.

`200 OK`, avec `Cache-Control: no-store` :

```json
{
  "token": "Zk3b9c1QfV2m8X7yH0aTq5Ld6RwEoNsJuPvCx4Gt1Yh",
  "expiresAt": "2027-01-30T12:00:00.000Z",
  "user": {
    "id": "3f6c2a8e-7d4b-4e7a-9a51-2c0b8f1d6e93",
    "username": "Ash_Ketchum",
    "role": "user"
  }
}
```

| Statut | `code` | Quand |
| --- | --- | --- |
| `400` | `VALIDATION_FAILED` | `identifier` ou `password` absent : `errors` donne `REQUIRED` pour le champ |
| `401` | `INVALID_CREDENTIALS` | mauvais mot de passe, compte inconnu, identifiant ou mot de passe hors limites. **Même réponse dans tous ces cas** : rien ne dit si le compte existe |
| `429` | `TOO_MANY_REQUESTS` | 5 échecs en 15 minutes pour la même adresse et le même identifiant, ou plus de 20 tentatives en 15 minutes depuis la même adresse |

Un `429` ne bloque que l'adresse qui a échoué.

### `POST /auth/refresh`

Repousse l'expiration de la session. Pas de corps. En-tête : `Authorization: Bearer <token>`.

`200 OK`, avec `Cache-Control: no-store` :

```json
{ "expiresAt": "2027-02-02T09:30:00.000Z" }
```

Le token ne change pas. `expiresAt` ne dépasse jamais 365 jours après la connexion : au-delà, il faut se
reconnecter.

| Statut | `code` | Quand |
| --- | --- | --- |
| `401` | `UNAUTHORIZED` | token absent, malformé, inconnu, expiré ou révoqué. **Même réponse dans tous ces cas** |

### `POST /auth/logout`

Ferme la session du token reçu, et elle seule : les autres appareils restent connectés. Pas de corps.
En-tête : `Authorization: Bearer <token>`.

`204 No Content`, y compris quand la session n'existe déjà plus : se déconnecter deux fois est sans effet.

| Statut | `code` | Quand |
| --- | --- | --- |
| `401` | `UNAUTHORIZED` | l'en-tête `Authorization` est absent ou malformé |

### `DELETE /auth/account` (P2A26E1-199)

Supprime le compte connecté, **tout de suite et sans retour** : compte, **toutes** ses sessions (tous les appareils)
et, dans la minute qui suit côté Core, toutes ses données (profil, possessions et photos, classeurs, objectifs,
historique, amis, offres et propositions d'échange, cartes locales). Le courriel et le pseudo redeviennent libres.
Implémenté dans Auth (`develop`, PR #18 de `pokeledger-auth`) et Core (purge, `develop`, PR #71 de
`pokeledger-core-api`) ; proposition publiée dans le ticket, à confirmer par la PO.

Effet sur les **autres** utilisateurs : la purge supprime toutes les propositions d'échange où le compte participe,
**même acceptées**, donc aussi chez l'autre participant ; ses amitiés et demandes d'ami disparaissent des listes des
autres. Point signalé à la PO par Core.

En-tête : `Authorization: Bearer <token>`. Corps : `{ "password": "<mot de passe actuel>" }` (Retrofit :
`@HTTP(method = "DELETE", path = "auth/account", hasBody = true)`).

`204 No Content` : effacer la session locale et revenir à l'écran de connexion.

| Statut | `code` | Quand |
| --- | --- | --- |
| `400` | `VALIDATION_FAILED` | `password` absent ou vide (`errors` : `password` `REQUIRED`) |
| `401` | `INVALID_CREDENTIALS` | mauvais mot de passe : **rien n'est supprimé**, la session reste valide ; afficher l'erreur sur le champ |
| `401` | `UNAUTHORIZED` | session absente, expirée, ou compte déjà supprimé (requête rejouée) : retour à la connexion |
| `429` | `TOO_MANY_REQUESTS` | même limite que la connexion |

Attention : les deux `401` se distinguent par `code`. Seul `UNAUTHORIZED` veut dire « session perdue ».

Ordre des contrôles d'Auth : forme de l'en-tête (`401 UNAUTHORIZED`), puis corps (`400`), puis session et mot de
passe (`401`). Un token bien formé mais expiré, envoyé sans mot de passe, reçoit donc `400` et non `401`. Le
futur écran devrait refuser un champ vide avant l'envoi pour ne jamais tomber dans ce cas.

**Adaptation Android requise** : `SessionLostInterceptor` traite aujourd'hui tout `401` avec token (hors
`/auth/login`) comme une session perdue, sans lire `code`. Tel quel, un mauvais mot de passe sur `DELETE /auth/account`
déconnecterait l'utilisateur. Avant de brancher la route : exclure `/auth/account` de l'intercepteur comme
`/auth/login` (l'écran lit lui-même `code` : `INVALID_CREDENTIALS` → erreur sur le champ, `UNAUTHORIZED` → session
perdue), ou faire lire `code` à l'intercepteur et ne déconnecter que sur `UNAUTHORIZED`.

### Appeler Core

Même en-tête : `Authorization: Bearer <token>`. Core répond `401 UNAUTHORIZED` si la session n'est plus
valide (même corps que ci-dessus) et `403 FORBIDDEN` si le rôle ne suffit pas.

## Erreurs

```json
{
  "statusCode": 409,
  "code": "ACCOUNT_CONFLICT",
  "message": "Email or username already used.",
  "errors": [{ "field": "email", "code": "ALREADY_USED" }]
}
```

| Champ | Description |
| --- | --- |
| `statusCode` | le code HTTP |
| `code` | le code d'erreur global |
| `message` | pour le développeur, en anglais. **L'application ne l'affiche pas** : elle traduit les codes |
| `errors` | présent pour `400` et `409` : une entrée par champ en erreur |

Codes globaux :

| Statut | `code` | Sens |
| --- | --- | --- |
| `400` | `VALIDATION_FAILED` | champs invalides, ou corps illisible (alors sans `errors`) |
| `401` | `INVALID_CREDENTIALS` | identifiants refusés au login |
| `401` | `UNAUTHORIZED` | pas de session valide |
| `403` | `FORBIDDEN` | rôle insuffisant (Core) |
| `404` | `NOT_FOUND` | route inconnue |
| `409` | `ACCOUNT_CONFLICT` | courriel ou username déjà utilisé |
| `429` | `TOO_MANY_REQUESTS` | limite de débit atteinte |
| `500` | `INTERNAL_ERROR` | erreur inattendue |

Codes par champ (`errors[].code`), avec `errors[].field` parmi `email`, `username`, `password`, `identifier` :

| Code | Champs | Sens |
| --- | --- | --- |
| `REQUIRED` | tous | champ absent ou vide |
| `INVALID_FORMAT` | `email` | format invalide |
| `TOO_SHORT` | `username`, `password` | sous la longueur minimale |
| `TOO_LONG` | `email`, `username`, `password` | au-dessus de la longueur maximale |
| `INVALID_CHARACTERS` | `username`, `password` | `username` : caractère hors `A-Za-z0-9_`. `password` : émoji, pictogramme ou caractère invisible |
| `ALREADY_USED` | `email`, `username` | déjà utilisé (`409` seulement) |

Un code inconnu de l'application s'affiche comme une valeur non acceptée : le serveur peut ajouter un code
sans casser les versions installées. Un `400` ou un `409` sans `errors` exploitable se traite comme une
erreur serveur.

## Intégration Android

En développement, Auth répond sur le port 3001 de la machine qui exécute la stack. Depuis l'émulateur
Android : `http://10.0.2.2:3001/`, ce qui demande d'autoriser le HTTP en clair pour cette adresse dans les
builds de debug.

Règles :

1. **Stocker** le token dans un stockage chiffré (Keystore). Jamais en clair, ni dans les journaux, ni dans
   les rapports de plantage.
2. **Un `401 UNAUTHORIZED` = session perdue** : effacer le token, ouvrir l'écran de connexion. Pas de
   nouvelle tentative, pas d'intercepteur qui rafraîchit sur `401`.
3. **Un `401 INVALID_CREDENTIALS` n'est pas une session perdue** : c'est une erreur du formulaire de
   connexion. Il ne touche pas au token.
4. **Un `403` ne déconnecte pas.**
5. **Au démarrage** : sans token, écran de connexion. Avec un token, afficher l'application et appeler
   `POST /auth/refresh` en arrière-plan, au plus une fois par jour. `200` : continuer. `401` : session
   perdue. Pas de réponse (réseau coupé) : **garder le token** et réessayer plus tard. Seul un `401`
   l'efface.
6. **Ne pas comparer `expiresAt` à l'horloge du téléphone** pour décider de se déconnecter : seul le
   serveur sait si la session est valide. `expiresAt` sert à l'affichage.
7. **Déconnexion** : `POST /auth/logout`, puis effacer le token, même si l'appel échoue faute de réseau.
8. **`429`** : afficher « réessayez plus tard », sans réessayer en boucle.
9. **Tolérer les champs inconnus** dans les réponses (`ignoreUnknownKeys`).
10. **Ne jamais envoyer le mot de passe** ailleurs que vers `register` et `login`.

Les objets et les routes à ajouter :

```kotlin
@Serializable data class LoginRequestDto(val identifier: String, val password: String)
@Serializable data class SessionUserDto(val id: String, val username: String, val role: String)
@Serializable data class LoginResponseDto(val token: String, val expiresAt: String, val user: SessionUserDto)
@Serializable data class RefreshResponseDto(val expiresAt: String)

interface AuthApi {
    @POST("auth/login") suspend fun login(@Body body: LoginRequestDto): Response<LoginResponseDto>
    @POST("auth/refresh") suspend fun refresh(): Response<RefreshResponseDto>
    @POST("auth/logout") suspend fun logout(): Response<Unit>
}
```

Les deux intercepteurs OkHttp qui appliquent les règles 2 et 3 : un `401` sur `/auth/login` est un échec de
formulaire, tout autre `401` est une session perdue.

```kotlin
class BearerInterceptor(private val tokens: TokenStore) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val token = tokens.read() ?: return chain.proceed(chain.request())
        return chain.proceed(
            chain.request().newBuilder().header("Authorization", "Bearer $token").build()
        )
    }
}

class SessionLostInterceptor(private val onSessionLost: () -> Unit) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val response = chain.proceed(chain.request())
        val isLogin = chain.request().url.encodedPath.endsWith("/auth/login")
        if (response.code == 401 && !isLogin) onSessionLost() // efface le token, ouvre la connexion
        return response
    }
}
```

## Écarts avec `docs/api/auth-register.md` du frontend

| Sujet | Contrat du frontend | Auth | Effet sur l'application |
| --- | --- | --- | --- |
| Réponse d'inscription (`201`) | `id`, `email`, `username`, `createdAt` | identique | aucun |
| Format d'erreur et codes d'inscription | `statusCode`, `code`, `message`, `errors[]` | identique | aucun |
| Règles du courriel et du username | 254 ; 3 à 20 `[A-Za-z0-9_]` | identiques | aucun |
| Mot de passe, maximum | 72 **octets** UTF-8 | 128 **caractères** | aucun : le serveur accepte plus que l'application, jamais moins |
| Mot de passe, lettre et chiffre | obligatoires (`MISSING_LETTER`, `MISSING_DIGIT`) | non exigés | aucun : l'application peut garder sa règle plus stricte, ou la retirer pour suivre le serveur |
| Mot de passe, caractères | tout caractère accepté, émojis compris | **émojis, pictogrammes et caractères invisibles refusés** (`INVALID_CHARACTERS`) | **l'application doit refuser les mêmes caractères**, sinon l'utilisateur envoie un mot de passe que le serveur rejette. `FieldError.INVALID_CHARACTERS` existe déjà pour le username |
| `id` du compte | « le `sub` des futurs JWT » | il n'y a pas de JWT | retirer cette phrase du contrat |
| Connexion, renouvellement, déconnexion | à définir | les trois routes ci-dessus | ajouter les objets et les routes de la section précédente |
| `429` | facultatif | réel sur le login et l'inscription | afficher « réessayez plus tard » |

## Ce que le contrat ne couvre pas encore

- Pas de réinitialisation ni de changement de mot de passe (récit P2A26E1-130).
- Pas de liste des appareils connectés, ni de « déconnecter partout ».
- Pas de vérification du courriel : un compte est utilisable tout de suite.
- Les durées de session (90 jours d'inactivité, 365 jours au plus) et les limites de débit sont des valeurs
  proposées, à fixer : l'application suit `expiresAt` et ne les code pas en dur.

## Points à confirmer avec le frontend

1. **Le rôle** (`user.role` dans la réponse du login) : l'application en a-t-elle besoin, pour un écran
   réservé aux administrateurs par exemple ? Sinon on le retire.
2. **Les règles du mot de passe** : l'application garde-t-elle ses règles plus strictes (lettre et chiffre,
   72 octets), ou suit-elle le serveur (8 à 128 caractères, aucune obligation) ? Dans tous les cas, elle
   doit refuser les émojis, pictogrammes et caractères invisibles, comme le serveur.
3. **Après l'inscription** : le serveur ne renvoie pas de token. Aujourd'hui, l'application enchaîne avec
   un appel au login, ou renvoie l'utilisateur à l'écran de connexion. *Proposition, pas intégrée :* faire
   que l'inscription ouvre directement la session, en renvoyant aussi `token` et `expiresAt`, pour que
   l'utilisateur n'ait pas à se connecter. Les champs en plus sont tolérés, donc rien ne casserait.
4. **Le renouvellement** : à l'ouverture de l'application, au plus une fois par jour. Cela convient-il ?
5. **Les durées** : 90 jours d'inactivité et 365 jours au plus. Elles sont à fixer : un avis ?

## Preuves

Chaque comportement décrit ici est vérifié par un test contre la vraie base.

| Comportement | Test |
| --- | --- |
| Inscription, doublons, validation, `429` | `test/register.e2e-spec.ts`, `test/register-rate-limit.e2e-spec.ts` |
| Connexion, rôle, renouvellement, déconnexion, `429` | `test/login.e2e-spec.ts`, `test/login-rate-limit.e2e-spec.ts` |
| Le token ouvre l'accès à Core, la déconnexion le coupe, `403` selon le rôle | `test/core-session-guard.e2e-spec.ts` |

## État dans l'application

Section propre au frontend : ce que l'application Android fait déjà de ce contrat.

| Sujet | État |
| --- | --- |
| `POST /auth/register` | Implémenté ([`AuthApi.kt`](../../app/src/main/java/ca/cstjean/pokeledger/data/auth/remote/AuthApi.kt), [`AuthDtos.kt`](../../app/src/main/java/ca/cstjean/pokeledger/data/auth/remote/AuthDtos.kt)), simulé par [`MockAuthApi.kt`](../../app/src/main/java/ca/cstjean/pokeledger/data/auth/mock/MockAuthApi.kt) |
| Règles du mot de passe (point 2) | L'application **suit le serveur** : 8 à 128 points de code, aucune obligation de composition, et refuse les mêmes caractères (`INVALID_CHARACTERS`) : propriétés Unicode `Extended_Pictographic`, `Emoji_Modifier` et `Regional_Indicator`, catégories `Cc`, `Cf`, `Cs`, `Co` (contrôle, format, privé ; pas `Cn`, non attribué, qui dépend de la version d'Unicode du téléphone), `M*` (marques combinantes) et `Z*` sauf l'espace U+0020 ([`RegistrationRules.kt`](../../app/src/main/java/ca/cstjean/pokeledger/domain/auth/RegistrationRules.kt)). `MISSING_LETTER` et `MISSING_DIGIT` sont retirés |
| Marques combinantes et `Cf` (à confirmer avec le backend) | Le contrat accepte « les lettres de toutes écritures » mais refuse les marques combinantes et les caractères invisibles, ce qui exclut des mots de passe arabes (voyelles courtes), persans (ZWNJ U+200C), devanagari, thaïs, et les accents en NFD. L'application applique la règle telle quelle; elle suivra si le serveur normalise en NFC et accepte ces marques |
| `429 TOO_MANY_REQUESTS` à l'inscription | Message « Trop de tentatives. Réessayez plus tard. », sans nouvel essai automatique |
| `POST /auth/login` | Implémenté (P2A26E1-68), simulé par `MockAuthApi`. Le formulaire envoie le mot de passe tel quel (aucune règle d'inscription) et l'identifiant sans espaces autour. `401` = identifiants refusés, jamais session perdue. Le rôle (point 1) est lu : `admin` affiche une mention sur l'accueil, toute autre valeur vaut `user` |
| `POST /auth/refresh` | À chaque ouverture de l'application, au plus une fois par jour (point 4, horloge du téléphone, utilisée seulement pour espacer les appels). `200` : l'`expiresAt` est mis à jour. `401` : session perdue. Pas de réponse ou réponse inattendue : le token est gardé |
| `POST /auth/logout` | L'application efface d'abord le token (écran de connexion immédiat), puis prévient le serveur; un échec est ignoré |
| Stockage du token | Dans un seul enregistrement chiffré (AES-256-GCM) dont la clé reste dans le Keystore Android (`EncryptedSessionStore`). Une donnée illisible est effacée : l'utilisateur se reconnecte |
| Intercepteurs | `BearerInterceptor` (ajoute le token s'il n'y a pas déjà un `Authorization`) puis `SessionLostInterceptor` (`401` avec token, hors `/auth/login` : session perdue, sans nouvel essai). Un `403` ne déconnecte pas |
| Écart avec les extraits de ce contrat | `refresh` et `logout` reçoivent le token en paramètre (`@Header("Authorization")`) au lieu de le prendre à l'intercepteur : un renouvellement ou une déconnexion qui se termine après une nouvelle connexion ne touche ainsi jamais la nouvelle session. Sur le réseau, la requête est identique |
| Après l'inscription (point 3) | Pas de token à l'inscription : « Continuer » ouvre l'écran de connexion avec le courriel prérempli |
| Session perdue | Écran de connexion avec le message « Votre session a expiré ou n'est plus valide. Connectez-vous de nouveau pour continuer. » |
| `DELETE /auth/account` (P2A26E1-199) | **Pas encore branché** (contrat ci-dessus, décision de la PO à confirmer). À faire en même temps : exclure `/auth/account` de `SessionLostInterceptor` (ou lui faire lire `code`), sinon un mauvais mot de passe déconnecte. Sur `204` : effacer le token et ouvrir l'écran de connexion |
| Récupération du mot de passe | Le lien « Mot de passe oublié? » mène à un écran provisoire; la récupération elle-même est dans P2A26E1-130 |
