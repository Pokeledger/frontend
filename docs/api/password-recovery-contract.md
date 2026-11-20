# Récupération du mot de passe — contrat proposé

P2A26E1-130, frontend P2A26E1-132. Les routes sont implémentées par Auth (`develop`, `src/recovery`);
les codes d’erreur ci-dessous sont ceux qu’il émet réellement. Ce document complète
[`docs/api/auth.md`](auth.md).

## Parcours

Depuis la connexion : courriel → demande → confirmation neutre → code à six chiffres,
nouveau mot de passe et confirmation → réussite → connexion avec courriel prérempli.
Le choix du code évite d’ajouter un lien profond Android; aucun lien n’est intercepté.
La récupération ne crée pas de session.

Les validations du courriel et du mot de passe reprennent celles de l’inscription. La confirmation
reste locale. Le code comporte exactement six chiffres ASCII; ses espaces de début et de fin sont
retirés. Le mot de passe n’est jamais tronqué ni normalisé.

## Routes Auth, publiques, HTTPS en production

| Route | Corps JSON | Réussite |
| --- | --- | --- |
| `POST /auth/forgot-password` | `{"email":"ash@example.com"}` | `202`, sans corps |
| `POST /auth/reset-password` | `{"email":"ash@example.com","code":"123456","password":"nouveau mot de passe"}` | `204`, sans corps |

Le courriel est trimé et passé en minuscules. Aucun secret n’est envoyé dans une URL ni renvoyé
par ces routes. Le transport ne reprend pas les requêtes automatiquement.

La demande répond **exactement de la même façon**, que le compte existe ou non :
« Si un compte correspond à ce courriel, un code lui a été envoyé. »
Le backend devra aussi éviter les différences de temps de réponse et de limitation révélant
l’existence d’un compte. Un compte inconnu ne reçoit aucun message.

Proposition : expiration après 15 minutes, usage unique, cinq essais au plus, nouvelle demande
après 60 secondes au minimum. Une nouvelle demande invalide le code précédent. Le serveur
génère un code aléatoire, ne garde que son empreinte et limite les abus par adresse et par source.
L’application laisse le serveur décider de l’expiration et de la limitation, sans compte à rebours local.

### Erreurs

Format d’Auth (`ApiExceptionFilter`) : `{"statusCode":400,"code":"INVALID_CODE","message":"…"}`,
plus `errors: [{"field","code"}]` pour un refus de validation.

P2A26E1-179 : l’application lit maintenant les codes **réellement émis par Auth** (`develop`,
`src/recovery` et `src/common/errors`). `VALIDATION_FAILED` est le code commun à Auth et à Core
(décision du 19 novembre : Auth ne change pas); l’ancien `VALIDATION_ERROR` proposé ici n’est plus lu.

| Statut / code | Traitement |
| --- | --- |
| `400 INVALID_CODE` | Code incorrect, déjà utilisé, absent ou compte inconnu : même refus |
| `410 EXPIRED_CODE` | Code expiré, proposer une nouvelle demande |
| `400 VALIDATION_FAILED`, `errors` sur `password` | Message sous le mot de passe : `REQUIRED`, `TOO_SHORT`, `TOO_LONG`, `INVALID_CHARACTERS` (règle de l’inscription); code inconnu : message générique du champ |
| `400 VALIDATION_FAILED`, `errors` sur `code` | Message sous le code : `REQUIRED`, `INVALID_FORMAT` (pas exactement six chiffres) |
| `400 VALIDATION_FAILED`, autre champ ou sans `errors` | Saisie refusée (`email` absent ou de plus de 254 caractères, JSON illisible) |
| `400` sur la demande | Saisie refusée, sans indication d’existence du compte |
| `429 TOO_MANY_REQUESTS` | Attendre puis réessayer manuellement |
| Réseau / `5xx` / statut ou corps inattendu | Garder la saisie et proposer de réessayer |

Si `password` et `code` sont refusés ensemble, le message du mot de passe l’emporte. Auth vérifie
d’abord la forme (courriel, format du code, présence du mot de passe), puis le code, et seulement
ensuite la règle du mot de passe : un mot de passe trop court avec un mauvais code donne `INVALID_CODE`.
Un courriel mal formé mais présent reçoit la réponse neutre `202` (Auth ne contrôle que sa présence
et sa longueur). Auth n’émet **aucun `403`** : l’ancienne branche `RECOVERY_REFUSED` a été retirée,
un `403` est maintenant traité comme un statut inattendu.

Aucune réussite n’est affichée avant `202` ou `204`, respectivement. Une réponse perdue après
réinitialisation peut laisser le mot de passe changé : l’utilisateur peut revenir à la connexion
ou demander un autre code; le client ne rejoue rien.

Après réinitialisation, proposition : révoquer toutes les sessions **du seul compte concerné**.
Ne modifier ni l’identité ni les collections, photos, classeurs et objectifs.

## Mock commun

`MockPasswordRecoveryApi` implémente la même interface Retrofit que le service réel.
Il utilise `pokeledger.mock.auth`, forcé à `false` en release, et les comptes de `MockServer`.
La modification du mot de passe, les empreintes des codes, les dates de demande et les essais
survivent au redémarrage du serveur simulé. Les anciens enregistrements se lisent sans migration.

Le mock n’envoie **aucun courriel**. En debug, après une demande :

| Saisie | Résultat |
| --- | --- |
| Compte existant, code `123456` | Mot de passe changé; l’ancien ne fonctionne plus |
| Courriel inconnu ou autre code | Même refus de code inutilisable |
| Code `000000` | Code expiré (scénario de démonstration) |
| `offline@pokeledger.test` | Erreur réseau |
| `servererror@pokeledger.test` | Erreur serveur |
| `toomany@pokeledger.test` | Trop de tentatives |
| Courriel vide ou de plus de 254 caractères | `400 VALIDATION_FAILED` sur `email` (saisie refusée) |
| Code qui n’a pas six chiffres, mot de passe vide | `400 VALIDATION_FAILED` sur `code` ou `password` |
| Mot de passe refusé par la règle de l’inscription | `400 VALIDATION_FAILED` sur `password`, après la vérification du code |

Le simulateur émet les mêmes codes qu’Auth (`VALIDATION_FAILED`, jamais `403`).

Les délais et limites sont aussi appliqués au mock. Son code fixe est une commodité de démonstration :
contrairement au service réel proposé, une nouvelle demande réutilise `123456`. Il ne doit jamais
servir de générateur de codes en production.

## Secrets et vérifications

Code et mots de passe restent en mémoire, masqués par défaut et dans `toString()`, jamais dans
`SavedStateHandle`, les URL ou les journaux. Quitter le parcours annule l’attente et les efface;
une rotation conserve le ViewModel. Après mort du processus, seuls le courriel et l’étape reviennent.
La saisie et les envois sont bloqués pendant une requête, sauf le retour qui permet de quitter.

Tests automatisés : routes HTTP et JSON, erreurs et confidentialité des journaux, validation,
double appui, reprise, annulation, restauration sans secrets, parcours Compose, changement de
mot de passe persistant et révocation des sessions sans toucher aux données de collection.
`./gradlew :app:koverVerifyRecovery :app:koverLogRecovery` impose et affiche 100 % des lignes
par classe de récupération (domaine, DTO, dépôt, mock, état, ViewModel, Compose et injection).
La vérification est aussi appelée par `koverVerifyDebug` en CI et n'ajoute aucune exclusion aux
règles du projet. La navigation partagée reste dans le rapport global et les tests de parcours.

**À vérifier avant clôture Jira :** CI, revue par un pair et un agent, parcours sur téléphone réel
(FR/EN) contre le vrai Auth (`pokeledger.mock.recovery=false`). Ces vérifications ne sont pas déclarées
faites par la seule présence des tests.
