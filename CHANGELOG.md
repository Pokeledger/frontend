# Versions de PokeLedger Android

## 1.1.0 — 4 décembre 2026

Version préparée depuis `develop` pour intégration dans `main`. Alignée sur le serveur de production (Auth `v0.3.1`, Core `v0.3.4`, catalog-sync `v0.3.3`, infra `v0.4.1`).

### Nouveautés

- APK de production (P2A26E1-221) : le build release vise `https://auth.pokeledger.trade/` et `https://api.pokeledger.trade/` et doit être signé (`checkReleaseSigning`; clé et mots de passe hors dépôt, dans `local.properties` ou les variables `POKELEDGER_RELEASE_*`). Un build debug peut aussi viser la production depuis `local.properties`.
- Import CSV jusqu’à 100 000 lignes et 32 Mio, les limites de Core `v0.3.3` (P2A26E1-215, P2A26E1-221) : lignes comptées sans copier le fichier en texte, refus clair en français et en anglais au-delà.
- Ajouts simultanés dans un même classeur (P2A26E1-216, P2A26E1-221) : un ajout n’a plus de conflit de révision; les classeurs de la carte sont relus après chaque ajout, même en échec.
- Valeur de la collection : un prix que la source ne date pas affiche « date du prix inconnue, lu le … » (Core `v0.3.4`, P2A26E1-222).

### Corrections

- « Normale » n’est plus proposée pour une carte dont la rareté n’existe qu’en holo (Rare Holo, secrète, ultra, illustration…) quand le serveur ne connaît pas ses finitions : une copie normale de ces cartes n’avait jamais de prix (P2A26E1-222).
- `develop` reprend le numéro de version de `main` (la 1.0.0 n’y avait pas été reportée).

### Limites de cette version

- L’APK release n’a été vérifié que sur un émulateur (Android 16) avec la production : connexion, import de 100 000 lignes, export et réimport, ajout simultané en classeur. Le téléphone réel, le scan et le mot de passe oublié restent à vérifier avec l’APK release.
- 76 cartes de la production avec une version normale déclarée (surtout des Rare Holo de l’ère EX) perdent aussi « Normale » dans l’app; la correction complète demande que Core distingue une finition inconnue.
- Une partie des cartes reste en « prix inconnu »; la couverture dépend de la synchronisation complète de catalog-sync `v0.3.3`.

## 1.0.0 — 26 novembre 2026

Version préparée depuis `develop` pour intégration dans `main`.

### Nouveautés

- Branchement sur le backend v0.3.x (Core `v0.3.1`, vérifié avec Core `v0.3.2` et catalog-sync `v0.3.1`) : classeurs v2 avec révisions, échange physique terminé, préférences du compte (thème, mode sombre, langue) gardées sur Core, suppression du compte, marqueur « Scannée » par acquisition dans l’historique, photos en chemin relatif.
- Total imprimé (« 133/165 ») calculé par l’application tant que Core ne le fournit pas : cartes non secrètes de l’extension, moins les raretés de voûte brillante; vérifié sur 20 extensions réelles et affiché aussi dans l’historique et la valeur.
- Écran de valeur de la collection synthétisé (P2A26E1-205); revalidation des objectifs, libellés et recherche (P2A26E1-204).
- Social, offres et propositions plus lisibles : onglets soulignés, propositions en cartes avec avatar et statut, choix des cartes données en échange avec miniature, finition et quantité.
- Connexion, inscription et mot de passe oublié refaits sur un cadre commun : logo, une carte, champs identiques, un seul bouton principal, actions secondaires en liens et étapes de la récupération indiquées.
- Corrections du parcours sur téléphone : rareté « None » du fournisseur affichée comme inconnue, « Ajouter en ami » qui reconnaît un ami ou une demande en cours, clavier fermé avant la connexion, bouton « Appliquer le thème » toujours visible.

### Limites de cette version

Beaucoup de cartes restent en « prix inconnu » : environ 55 % des cartes n’ont aucun prix TCGplayer chez Cardex, et les autres n’ont un prix qu’après une synchronisation du catalogue (voir la limite des prix dans [le bilan d’intégration](docs/integration/backend-integration.md)). Le total imprimé reste calculé côté Android en attendant un vrai `printedTotal` de Core.

Le parcours du mot de passe oublié est vérifié de bout en bout par l’API avec un serveur de courriel local; la pile d’infra n’envoie pas encore de courriel. Le scan d’une vraie carte, les classeurs d’un ami et les nouveaux écrans de compte sur téléphone restent à vérifier. Aucune modification backend n’accompagne cette release.

Les URL HTTPS de production ne sont pas encore configurées : cette release du code ne publie aucun APK signé de production. Les garde-fous du build release restent actifs.

## 0.3.0 — 20 novembre 2026

Version préparée depuis `develop` pour intégration dans `main`.

### Nouveautés

- Branchement de toutes les fonctionnalités debug aux services Auth et Core v0.2.0-preview, avec interrupteurs de simulation indépendants conservés pour les tests.
- Catalogue, extensions, Pokémon, rayons et résumés lus depuis les routes dédiées du backend; classeurs v2 avec couleurs, tris et enregistrement atomique du placement.
- Profil et avatar, amis, offres, propositions et contact; import CSV avec aperçu, statistiques et estimation de valeur lorsque les prix sont disponibles.
- Application en français et en anglais, choix de la langue et des neuf thèmes Eeveelutions gardés sur le téléphone.
- Toutes les cartes secrètes incluses automatiquement dans les objectifs d’extension, affichées séparément et exclues du pourcentage principal.
- Corrections de pagination, réponses tardives, conservation des brouillons, erreurs de chargement, connexions inactives et orientations des photos; actions centrées et boutons adaptés à la largeur disponible.

### Limites de cette version

Les adaptations et écarts backend restent détaillés dans [le bilan d’intégration](docs/integration/backend-integration.md), notamment les révisions des classeurs, le total imprimé, les numéros de collection, les URL de photos, le SMTP et les prix. Le classement du scan par nom et numéro est une demande à vérifier côté backend.

Pour les anciens objectifs, les secrètes supplémentaires sont complétées en lecture côté Android et persistées au prochain enregistrement explicite. Aucune modification backend n’accompagne cette release.

Les URL HTTPS de production ne sont pas encore configurées : cette release du code ne publie aucun APK signé de production. Les garde-fous du build release restent actifs. Le scan complet d’une vraie carte et les autres limites de validation sont consignés dans le bilan d’intégration.

## 0.2.0 — 13 novembre 2026

Version issue de `develop`, préparée pour la troisième rencontre client.

### Nouveautés

- Inventaire et doubles par carte et finition, recherche, filtres et rafraîchissement conservant les données affichées.
- Modification et retrait des possessions; classeurs virtuels, association à plusieurs classeurs et placement accessible.
- Scan CameraX et lecture ML Kit, choix d’une correspondance puis confirmation explicite de la finition et de la quantité.
- Progression des objectifs et cartes manquantes, améliorations du défilement et du retour Android.
- Badges et reflets des finitions, photos des exemplaires, navigation du catalogue par extension et nouvelle icône.
- Historique filtrable, export CSV et parcours de récupération du mot de passe.
- Branchement du debug normal aux services Auth, catalogue, inventaire et classeurs de la version backend main/v0.1.0; lectures et caches optimisés.
- Amélioration de la compilation et des caches de la CI Android, sans retrait des contrôles ni modification de l’étape Claude review.

### Limites de cette version

Les objectifs/progressions, l’historique, les correspondances du scan, l’export et la récupération restent simulés en debug. Les photos et la couverture sont locales au téléphone. Les mesures de recherche de candidats n’incluent pas la capture, l’OCR ni le rendu; le délai complet du scan reste à mesurer.

L’application est livrée en français; les traductions anglaises restent préparées mais exclues de l’APK. Le debug local exige les serveurs démarrés et les relais USB décrits dans [backend-integration.md](backend-integration.md).

Cette version du code ne constitue pas un APK de production distribué : les URL HTTPS de production ne sont pas encore configurées. Les garde-fous du build release restent actifs et aucun APK signé de production n’est publié.

Voir [backend-integration.md](backend-integration.md) pour la matrice réel/simulé et les preuves de validation, et [ci-performance.md](ci-performance.md) pour les mesures et limites de la CI.
