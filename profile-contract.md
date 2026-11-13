# Profil — contrat frontend (P2A26E1-10, P2A26E1-71)

Le backend Auth ne publie pas encore de route de profil. Ces routes et ces champs sont donc proposés
par le frontend, puis simulés par `MockProfileApi`. Le vrai Retrofit utilise le même contrat. Le contrôle
`pokeledger.mock.profile` (vrai par défaut) choisit l'implémentation, séparément de `pokeledger.mock.auth` :
avec Auth réel, la connexion passe par le serveur et seul le profil reste simulé.

## Données

Le profil contient le courriel et le nom d'utilisateur du compte, affichés en lecture seule, ainsi que
deux champs facultatifs modifiables : `displayName` (40 points de code Unicode au plus) et `bio`
(160 points de code au plus). Une valeur vide est transmise comme `null` pour effacer ce champ.
Le mot de passe, le rôle et l'identifiant du compte ne sont jamais affichés ni modifiables ici.
Les détails personnalisés ne sont pas montrés à d'autres utilisateurs dans cette version.

## Routes proposées

Les deux routes exigent `Authorization: Bearer <token>` et n'acceptent que le compte de la session.

| Méthode | Route | Réponse |
| --- | --- | --- |
| `GET` | `/auth/profile` | `200` avec `email`, `username`, `displayName` et `bio`; les deux derniers peuvent être `null` |
| `PUT` | `/auth/profile` | `200` avec le profil sauvegardé; corps `{ "displayName": "...", "bio": "..." }` |

Une requête invalide répond `400 VALIDATION_FAILED`; une session invalide répond `401 UNAUTHORIZED`.
Une sauvegarde refusée ne modifie aucun champ. L'application conserve le brouillon en cas d'erreur
réseau ou serveur, et relit le profil au prochain accès à l'écran.

## Mock

Ash a `displayName = "Ash Ketchum"` et `bio = "Trainer from Pallet Town."`; les nouveaux comptes
commencent sans détail public. Les modifications restent dans le serveur simulé partagé et survivent
au redémarrage de l'application.

Avec Auth réel, le compte n'existe pas dans le mock : le nom d'utilisateur vient de la session, et le
nom affiché et la description sont gardés dans les données simulées de ce compte. La session ne
fournit pas le courriel, donc l'écran n'affiche pas cette ligne (`email` vaut `null`). La route réelle
devra le renvoyer.

Comptes de démonstration (mot de passe `Pikachu25`) :

| Courriel | Lecture | Sauvegarde |
| --- | --- | --- |
| `profileoffline@pokeledger.test` | erreur réseau | erreur réseau |
| `profileservererror@pokeledger.test` | erreur serveur | erreur serveur |
| `profilerefused@pokeledger.test` | profil vide | refus `400` |
