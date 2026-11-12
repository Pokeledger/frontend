# Récupération du mot de passe — contrat proposé

P2A26E1-130, frontend P2A26E1-132. **Proposition frontend, backend non implémenté et Q27
non détaillée dans l’export du ticket.** Les choix ci-dessous restent à confirmer par l’équipe.
Ce document complète [`docs/api/auth.md`](docs/api/auth.md), sans modifier son contrat publié.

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

Format existant d’Auth : `{"statusCode":400,"code":"INVALID_CODE","errors":[]}`.

| Statut / code | Traitement |
| --- | --- |
| `400 INVALID_CODE` | Code incorrect, déjà utilisé, absent ou compte inconnu : même refus |
| `410 EXPIRED_CODE` | Code expiré, proposer une nouvelle demande |
| `400 VALIDATION_ERROR` | `errors: [{"field":"password","code":"TOO_SHORT"}]`, mêmes codes que l’inscription |
| `400` sur la demande | Saisie refusée, sans indication d’existence du compte |
| `403 RECOVERY_REFUSED` | Refus générique, sans indication d’existence du compte |
| `429 TOO_MANY_REQUESTS` | Attendre puis réessayer manuellement |
| Réseau / `5xx` / statut ou corps inattendu | Garder la saisie et proposer de réessayer |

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
| `refused@pokeledger.test` | Refus générique |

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

**À vérifier avant clôture Jira :** backend et décisions Q27 à confirmer, CI, revue par un pair
et un agent, parcours sur téléphone réel FR/EN. L’APK reste français seulement, comme avant :
les traductions `values-en` sont prêtes mais leur livraison dépend du récit de choix de langue.
Ces vérifications ne sont pas déclarées faites par la seule présence des tests.
