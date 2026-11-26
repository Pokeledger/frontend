# Profil — contrat frontend (P2A26E1-10, P2A26E1-71, N3.1–N3.2)

> Mise à jour Social (15 novembre 2026) : [contrat Social](social-contract.md). Le pseudo Auth est maintenant l’identifiant public recherché; nom affiché, avatar et lecture des classeurs autorisés y sont décrits. Les sections antérieures ci-dessous restent la référence pour les routes inchangées.

Le profil suit la tâche **N3.1–N3.2** du plan commun du 13 novembre 2026. Aucune route de profil n'existe sur les `main` d'Auth (`0e5aef6`) ni de Core (`25d1572`) :
les routes ci-dessous sont **proposées**, simulées par `MockProfileApi` tant que `pokeledger.mock.profile`
vaut `true` (défaut debug). Le Retrofit réel vise le même contrat, sur l'URL de **Core** (choix de la PO).

La première version de develop (nom affiché, description, `GET/PUT /auth/profile`) est remplacée : la description,
la ligne Courriel et `/auth/profile` n'existent pas (choix de la PO : « strictement la doc »). Le nom affiché revient
le 15 novembre 2026 sous la forme `displayName` modifiable, avec `avatarUrl` : voir [contrat Social](social-contract.md).

## Données

```typescript
type PublicProfile = {id:string; username:string; visibility:"public"|"private"; displayName:string; avatarUrl:string|null};
type OwnProfile = PublicProfile & {contactMessage:string|null; revision:number};
```

- `id` : identifiant opaque du profil. Depuis le 15 novembre 2026, on partage le **pseudo** (`username`), que la
  recherche résout en `id` pour la demande d'ami; elle ne cherche jamais le nom affiché.
- `displayName`, `avatarUrl` : nom affiché modifiable (1 à 20 points de code) et photo de profil; détails dans le
  [contrat Social](social-contract.md).
- `visibility` : **privé par défaut** (comptes existants et nouveaux). Privé = profil et offres d'échange visibles
  par les **amis seulement**; public = par tous les comptes. Choix de la PO.
- `contactMessage` : facultatif, **500 points de code Unicode au plus** (limite proposée par le frontend, le plan la
  laisse ouverte). Jamais montré dans un profil, une offre ou à un ami : seulement par N3.9 aux participants d'une
  proposition acceptée. Un message vide est envoyé `null`.
- `revision` : protège des modifications faites depuis deux téléphones.

## Routes proposées (Core, `Authorization: Bearer <session>`)

| Méthode | Route | Corps | Réponse |
| --- | --- | --- | --- |
| `GET` | `/profiles/me` | — | `200 OwnProfile` (créé privé au premier accès) |
| `PATCH` | `/profiles/me` | `{visibility, contactMessage, expectedRevision}` | `200 OwnProfile`, révision suivante |
| `GET` | `/profiles/{profileId}` | — | `200 PublicProfile` si public, ami ou soi-même; sinon `404 PROFILE_NOT_FOUND` |

Le plan accepte « au moins un champ » dans le PATCH; Android envoie toujours les deux, `contactMessage` écrit même
`null`. Erreurs : `400 VALIDATION_FAILED` (champ `visibility` ou `contactMessage`, code `TOO_LONG`), `401`,
`409 REVISION_CONFLICT`. Une visibilité inconnue dans une réponse est une erreur serveur : rien n'est deviné.

## Comportement Android

Mon profil (depuis Plus ou Social) : photo (galerie, caméra, retrait), pseudo (bouton « Copier mon pseudo »), nom
affiché, visibilité et message de contact en lecture, puis Modifier / Enregistrer / Annuler; le nom affiché se modifie
avec la visibilité et le contact. Un conflit relit le profil et
l'explique; une erreur réseau ou serveur garde la saisie. Le profil d'un autre compte (depuis une offre ou Amis)
n'affiche que `PublicProfile`, le lien d'amitié ou « Ajouter en ami » et ses classeurs autorisés; un 404 n'affiche
rien de lui.

## Mock

Les profils sont gardés dans l'état social partagé du serveur simulé (`MockSocialState`), avec Auth simulé ou réel
(le compte réel y est identifié par son id Auth). Comptes de démonstration (mot de passe `Pikachu25`) :

| Courriel | Profil |
| --- | --- |
| `ash@pokeledger.test` | privé, sans contact; ami de Pierre; demande reçue de Régis |
| `ondine@pokeledger.test` | public, avec contact |
| `pierre@pokeledger.test` | privé, ami d'Ash |
| `regis@pokeledger.test` | public |
| `profileoffline@pokeledger.test` | lecture et sauvegarde : erreur réseau |
| `profileservererror@pokeledger.test` | lecture et sauvegarde : erreur serveur |
| `profilerefused@pokeledger.test` | lecture normale, sauvegarde refusée `400` |

## Préférences d'affichage du compte (P2A26E1-200)

Livré dans Core **v0.3.0** et **branché** dans Android (`PreferencesApi`, `AccountPreferencesRepositoryImpl`,
`AccountPreferencesViewModel`). Le thème reste aussi gardé sur le téléphone (`PreferencesThemeStore`, premier
affichage sans réseau) et la langue par `AppLanguages`. Comportement d'Android :

- à la connexion (une fois par session), `GET` : les valeurs du compte remplacent celles du téléphone; la langue
  n'est appliquée (recréation de l'activité) que si elle diffère;
- chaque thème appliqué (Plus › Thème) et chaque langue choisie (Plus › Langue) part en `PATCH` avec les seuls
  champs changés;
- un choix fait pendant la lecture de connexion l'emporte : la valeur lue n'est pas appliquée;
- un `PATCH` en échec (hors ligne) garde le choix sur le téléphone et le renvoie avec le choix suivant; pas de
  nouvel essai automatique au retour du réseau.

Mock : `MockPreferencesApi` (avec `pokeledger.mock.profile`), mêmes défauts et mêmes refus.

```typescript
type Preferences = {
  theme: "eevee"|"vaporeon"|"jolteon"|"flareon"|"espeon"|"umbreon"|"leafeon"|"glaceon"|"sylveon"; // AppTheme.key
  darkMode: "system"|"light"|"dark";   // ThemeChoice.dark : null → "system", false → "light", true → "dark"
  language: "system"|"fr"|"en";        // AppLanguage : SYSTEM → "system", FRENCH → "fr", ENGLISH → "en"
};
```

| Méthode | Route | Corps | Réponse |
| --- | --- | --- | --- |
| `GET` | `/profiles/me/preferences` | — | `200 Preferences` ; défauts `eevee`, `system`, `system` si rien n'est enregistré |
| `PATCH` | `/profiles/me/preferences` | `Partial<Preferences>` | `200 Preferences` ; seuls les champs envoyés changent |

Un `PATCH {}` ne change rien et renvoie `200` avec les valeurs actuelles.

Erreurs : `400 VALIDATION_FAILED` (`UNKNOWN_FIELD` ou `INVALID_VALUE` par champ ; corps qui n'est pas un objet
JSON : `INVALID_VALUE` sur le champ `body`), `401`. Pas de `revision` : le
dernier écrit gagne (réglage d'affichage). Un client qui n'appelle pas ces routes n'est pas touché.

Priorité proposée : à la connexion, Android lit `GET` et applique la valeur du compte (elle remplace le local) ;
ensuite, chaque changement local est envoyé par `PATCH`. Hors ligne, garder le local et renvoyer au retour du réseau.
