# Versions de PokeLedger Android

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
