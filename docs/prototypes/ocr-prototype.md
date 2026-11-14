# Prototype OCR — scan d'une carte (P2A26E1-19)

Ce document est la **fiche du prototype exigé par le récit** : ce que l'application essaie de lire, comment elle
se rabat, et le protocole pour mesurer ce que l'OCR lit réellement sur le Galaxy S25 Ultra.

> **Statut des mesures : à faire.** Le code, les tests JVM et la chaîne caméra → OCR → correspondance → ajout
> sont en place, mais **aucune mesure n'a encore été prise sur le téléphone** : la section « Résultats » est vide
> à dessein. Il ne faut ni la remplir de valeurs supposées, ni annoncer une reconnaissance prise en charge avant
> qu'elle soit vérifiée. Les critères « prototype sur Galaxy S25 Ultra » et « parcours vérifié sur Android réel »
> du récit restent ouverts jusque-là.

## Ce que l'application fait

| Étape | Choix | Où |
| --- | --- | --- |
| Caméra | CameraX (`ImageCapture`), une photo à la fois, gardée en mémoire seulement (rien n'est écrit sur le téléphone) | `ui/scan/CameraScanner.kt` |
| OCR | ML Kit Text Recognition, **modèle latin embarqué** (aucun téléchargement), cartes **anglaises** seulement | `ui/scan/CameraScanner.kt` |
| Lecture de la carte | Analyse des lignes de texte (texte + position verticale + hauteur) | `domain/scan/CardTextParser.kt` |
| Correspondance | `POST /catalog/match` (voir `docs/api/inventory.md`) | `data/catalog` |
| Choix | Au plus 10 candidats, puis « Plus… ». L'utilisateur choisit la carte, la finition et la quantité | `ui/scan`, `ui/addcard` |

### Ce que le lecteur cherche

| Information | Règle | Si absente |
| --- | --- | --- |
| Nom anglais | Le texte le **plus grand** du quart supérieur de la photo, sans l'étape (« Basic », « Stage 1/2 »), sans les PV (« HP 120 ») et sans la ligne « Evolves from … ». Une Énergie garde « Basic » (« Basic Fire Energy » est son nom) | Si le numéro Pokédex est lu, la recherche se fait avec lui seul; sinon « nom illisible » : reprise ou recherche manuelle |
| Numéro de collection | Motif `133/165` (lettres admises : `TG05/TG30`), cherché d'abord dans la moitié basse | Envoyé sans numéro : le serveur propose toutes les impressions |
| Numéro **national** du Pokédex | Début de la ligne d'espèce « No. 133 … » (confirmé prioritaire par le client). Valeur de 1 à 1500 | Repli sur le nom anglais |

Le numéro de collection (`133/165`) et le numéro national du Pokédex (`133`) sont deux informations différentes :
le premier ne sert qu'à départager les impressions, jamais à trouver le Pokémon.

**Hypothèses à confirmer par les mesures** (le récit : « aucune extraction OCR n'est garantie sans prototype ») :

1. la ligne « No. xxx » est imprimée **et** lisible sur les cartes des extensions récentes (Écarlate et Violet,
   Évolutions prismatiques, 151) — sinon seul le nom sert, et il faut dériver le numéro national côté serveur
   à partir du nom (métadonnées du catalogue);
2. le nom reste dans le quart supérieur de la photo quand la carte est cadrée dans le guide;
3. les cartes holo, « full art » et à illustration spéciale ne cachent pas le nom au point de le rendre illisible.

Si une hypothèse est fausse, on adapte `CardTextParser` (et ses tests) avant tout autre développement.

### Replis (aucun n'ajoute une possession)

| Situation | Ce que l'utilisateur voit | Sortie |
| --- | --- | --- |
| Permission caméra jamais demandée | Explication, puis « Autoriser la caméra » (la permission n'est **jamais** demandée au lancement) | Recherche à la main |
| Permission refusée | Message + « Autoriser la caméra » encore possible | Recherche à la main |
| Permission refusée pour de bon | « Ouvrir les réglages » | Recherche à la main |
| Photo floue, sombre ou vide (aucun texte) | « Aucun texte lisible… » | Relire ou recherche à la main |
| Du texte mais pas de nom | « Le nom de la carte n'a pas pu être lu » | Relire ou recherche à la main |
| Lecture interrompue (appli en arrière-plan, échec de capture ou de l'OCR) | « La lecture a été interrompue » | Relire ou recherche à la main |
| Caméra indisponible | Message, bouton de capture désactivé | Recherche à la main |
| Aucune correspondance | « Aucune carte du catalogue ne correspond… rien n'a été ajouté » | Scanner de nouveau, ou recherche à la main **préremplie avec le nom lu** (modifiable) |
| Erreur réseau ou serveur | Erreur + « Réessayer » (ce n'est pas « aucune correspondance ») | Réessayer |
| Carte non anglaise ou Énergie non reconnue | Même chemin que « aucune correspondance » ou « illisible » (le message rappelle que seules les cartes en anglais sont reconnues) | Reprise ou recherche manuelle |

Le scan des Énergies par leur nom puis le choix de l'extension est **non prioritaire** : la consultation et
l'ajout manuel des Énergies restent disponibles. La reconnaissance des cartes non anglaises est hors périmètre.

## Protocole de mesure (Galaxy S25 Ultra)

À faire avec l'APK debug installé (`./gradlew installDebug`), le mock du catalogue pouvant rester actif : on
mesure l'OCR, pas le serveur. Pour **voir ce que l'OCR a lu**, l'écran des résultats affiche « Lu sur la carte
(à vérifier) » avec le nom, le numéro de collection et le numéro Pokédex trouvés.

1. Réunir au moins 15 cartes anglaises : communes, rares, holo, reverse, « full art », Dresseur, Énergie, trois
   extensions différentes dont une ancienne et une récente.
2. Pour chaque carte, sous chacune des **conditions d'éclairage** : lumière du jour près d'une fenêtre, lumière
   artificielle de bureau, lumière faible, reflet direct (carte holo inclinée), carte posée sur un fond sombre
   puis clair.
3. Noter, par carte et par condition : nom lu (exact / erroné / absent), numéro de collection (idem), numéro
   Pokédex (présent sur la carte? lu?), durée entre « Lire la carte » et l'affichage des candidats (cible :
   moins de 5 secondes avec le vrai serveur), et si la bonne carte est dans les 10 premiers candidats.
4. Refaire quelques cartes avec une photo volontairement floue, un doigt devant le texte, deux cartes dans le
   cadre, une carte française : vérifier les messages de repli du tableau ci-dessus.
5. Vérifier dans les deux langues (français livré; anglais en changeant la langue du téléphone une fois la
   langue anglaise remise dans `localeFilters`).

### Résultats

| Carte (extension, numéro) | Éclairage | Nom lu | N° de collection lu | N° Pokédex présent / lu | Durée | Dans les 10 premiers |
| --- | --- | --- | --- | --- | --- | --- |
| _à mesurer_ | | | | | | |

**Conclusion et stratégie de repli retenue :** _à écrire d'après les mesures_ (le numéro Pokédex est-il
exploitable? sinon, le nom anglais seul, et le serveur déduit le numéro national).

## Réponses simulées

Avec `pokeledger.mock.catalog=true`, `POST /catalog/match` répond sans réseau (voir le README, « Scénarios du
scan »). La caméra et l'OCR sont, eux, toujours réels : le mock ne remplace que le serveur.
