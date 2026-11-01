# Contrat API — Inscription (`POST /auth/register`)

Récit P2A26E1-4 « Créer un compte » : sous-tâches frontend P2A26E1-65 et backend P2A26E1-5.
Service : **Auth** (microservice NestJS distinct de Core, schéma PostgreSQL `auth`).

> **Statut : proposition du frontend, à valider par le backend.** L'application Android et ses réponses
> simulées suivent déjà ce contrat ([`AuthDtos.kt`](../../app/src/main/java/ca/cstjean/pokeledger/data/auth/remote/AuthDtos.kt),
> [`MockAuthApi.kt`](../../app/src/main/java/ca/cstjean/pokeledger/data/auth/mock/MockAuthApi.kt)).
> Toute modification doit être reportée dans ce fichier, puis dans les DTO et les tests.

## Requête

```http
POST /auth/register
Content-Type: application/json
```

```json
{
  "email": "ash@example.com",
  "username": "ash_ketchum",
  "password": "Pikachu25"
}
```

| Champ | Type | Obligatoire | Règles |
| --- | --- | --- | --- |
| `email` | string | oui | Format courriel valide, 254 caractères maximum. |
| `username` | string | oui | 3 à 20 caractères, `[A-Za-z0-9_]` seulement. |
| `password` | string | oui | Au moins **8 points de code Unicode** et au plus **72 octets en UTF-8**, avec au moins une lettre et un chiffre. |

- Aucun autre renseignement n'est demandé : pas de confirmation de courriel, pas de données personnelles
  supplémentaires. La confirmation du mot de passe n'existe que dans le formulaire Android et n'est pas
  envoyée.
- L'application retire les espaces au début et à la fin du courriel et du username avant l'envoi. Le mot
  de passe est envoyé tel quel.
- **Normalisation et unicité côté serveur** (le serveur fait foi) :
  - courriel : espaces retirés, conversion en minuscules, unique;
  - username : espaces retirés, casse conservée pour l'affichage, unicité **insensible à la casse**
    (`Ash` et `ash` désignent le même compte).
- Le minimum se compte en **points de code**, soit les caractères tels que l'utilisateur les voit : un
  émoji compte pour 1. En TypeScript : `[...password].length`, et non `password.length`, qui compte les
  unités UTF-16 (un émoji y compte pour 2).
- Le maximum se compte en **octets UTF-8**, pas en caractères : c'est la limite de bcrypt, qui tronque
  silencieusement au-delà de 72 octets. Une lettre accentuée compte pour 2 octets, un émoji pour 4. Le
  serveur doit refuser (`TOO_LONG`) plutôt que tronquer. Si le backend retient argon2id, il garde quand
  même cette limite pour rester aligné avec l'application.
- « Lettre » et « chiffre » sont pris au sens **Unicode**, pas seulement ASCII : une lettre est un
  caractère de la catégorie `L` (`é`, `ß` ou `ж` comptent), un chiffre un caractère de la catégorie `Nd`
  (`0`-`9`, mais aussi `٣`). En TypeScript : `/\p{L}/u` et `/\p{Nd}/u`. L'application vérifie point de
  code par point de code avec `Character.isLetter()` et `Character.isDigit()`, qui suivent les mêmes
  catégories, y compris hors du plan de base (`𝐀`, `𝟏`). Un serveur qui vérifierait
  `[A-Za-z]` et `[0-9]` refuserait des mots de passe acceptés par l'application.
- Le mot de passe est haché. Il n'apparaît jamais dans une réponse ni dans un journal.

## Réponse — succès `201 Created`

```json
{
  "id": "3f6c2a8e-7d4b-4e7a-9a51-2c0b8f1d6e93",
  "email": "ash@example.com",
  "username": "ash_ketchum",
  "createdAt": "2026-11-01T12:00:00.000Z"
}
```

| Champ | Type | Description |
| --- | --- | --- |
| `id` | string (UUID) | Identifiant du compte. C'est aussi le `sub` des futurs JWT. |
| `email` | string | Courriel normalisé. |
| `username` | string | Username tel qu'enregistré. |
| `createdAt` | string (ISO 8601, UTC) | Date de création. |

- **Aucun jeton n'est retourné.** La session (`accessToken`, `refreshToken`) est ouverte par
  `POST /auth/login` (récit P2A26E1-7). Après l'inscription, l'application affiche la confirmation et
  l'utilisateur passe ensuite à la connexion.
- Aucun secret dans la réponse : ni mot de passe ni hash.
- Les champs supplémentaires sont tolérés (`ignoreUnknownKeys`).

## Erreurs

Toutes les erreurs ont la même forme :

```json
{
  "statusCode": 409,
  "code": "ACCOUNT_CONFLICT",
  "message": "Email or username already used.",
  "errors": [
    { "field": "email", "code": "ALREADY_USED" }
  ]
}
```

| Champ | Type | Description |
| --- | --- | --- |
| `statusCode` | number | Code HTTP. |
| `code` | string | Code d'erreur global (tableau ci-dessous). |
| `message` | string | Texte destiné au développeur, en anglais. **L'application ne l'affiche pas** : elle traduit les codes en FR/EN. |
| `errors` | array | Erreurs par champ. Obligatoire pour 400 et 409, absent ou vide pour les autres codes. |
| `errors[].field` | string | `email`, `username` ou `password`. |
| `errors[].code` | string | Code d'erreur du champ (tableau ci-dessous). |

### Codes globaux

| HTTP | `code` | Quand | Comportement Android |
| --- | --- | --- | --- |
| 400 | `VALIDATION_FAILED` | Un ou plusieurs champs invalides | Message sous chaque champ fautif |
| 409 | `ACCOUNT_CONFLICT` | Courriel et/ou username déjà utilisés | Message sous chaque champ déjà utilisé (les deux peuvent être signalés à la fois) |
| 429 | `TOO_MANY_REQUESTS` | Limite de débit, facultatif | Message « erreur serveur, réessayez plus tard » |
| 500 | `INTERNAL_ERROR` | Erreur inattendue | Message « erreur serveur, réessayez plus tard » |

Un 400 ou un 409 sans `errors` exploitable est traité comme une erreur serveur.

### Codes par champ (`errors[].code`)

| Code | Champs | Signification |
| --- | --- | --- |
| `REQUIRED` | tous | Champ absent ou vide |
| `INVALID_FORMAT` | `email` | Format invalide |
| `TOO_SHORT` | `username`, `password` | Sous la longueur minimale |
| `TOO_LONG` | tous | Au-dessus de la longueur maximale |
| `INVALID_CHARACTERS` | `username` | Caractère hors `[A-Za-z0-9_]` |
| `MISSING_LETTER` | `password` | Aucune lettre |
| `MISSING_DIGIT` | `password` | Aucun chiffre |
| `ALREADY_USED` | `email`, `username` | Déjà utilisé par un autre compte (409 seulement) |

Un code inconnu de l'application est affiché comme « valeur non acceptée ». Le backend peut donc ajouter
un code sans casser les versions déjà installées.

### Exemples

`400 Bad Request` :

```json
{
  "statusCode": 400,
  "code": "VALIDATION_FAILED",
  "message": "Invalid fields.",
  "errors": [
    { "field": "username", "code": "TOO_SHORT" },
    { "field": "password", "code": "MISSING_DIGIT" }
  ]
}
```

`409 Conflict` (courriel et username déjà pris) :

```json
{
  "statusCode": 409,
  "code": "ACCOUNT_CONFLICT",
  "message": "Email or username already used.",
  "errors": [
    { "field": "email", "code": "ALREADY_USED" },
    { "field": "username", "code": "ALREADY_USED" }
  ]
}
```

`500 Internal Server Error` :

```json
{
  "statusCode": 500,
  "code": "INTERNAL_ERROR",
  "message": "Internal server error."
}
```

## Points à confirmer avec le backend

- Port local du service Auth : l'application suppose `3001` (Core sur `3000`), modifiable dans
  `gradle.properties` ou `local.properties`.
- Forme des erreurs : le format NestJS par défaut (`message: string[]`) ne permet pas de savoir quel
  champ est fautif. Un filtre d'exceptions ou un `exceptionFactory` du `ValidationPipe` doit produire le
  format ci-dessus.
- Révéler qu'un courriel est déjà utilisé est voulu à l'inscription (critère « identifiant déjà utilisé
  visible »). La connexion (P2A26E1-7), elle, ne doit pas révéler l'existence d'un compte.
