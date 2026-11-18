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
| Correspondance | `GET /catalog/cards/match` (voir `docs/api/inventory.md`) | `data/catalog` |
| Choix | Au plus 10 candidats, puis « Plus… ». L'utilisateur choisit la carte, la finition et la quantité | `ui/scan`, `ui/addcard` |

### Ce que le lecteur cherche

| Information | Règle | Si absente |
| --- | --- | --- |
| Nom anglais | Le texte le **plus grand** du quart supérieur de la photo, sans l'étape (« Basic », « Stage 1/2 »), sans les PV (« HP 120 ») et sans la ligne « Evolves from … ». Une Énergie garde « Basic » (« Basic Fire Energy » est son nom) | Recherche avec le numéro de collection seul; sans numéro non plus, reprise ou recherche manuelle |
| Numéro de collection | Motif `133/165` (lettres admises : `TG05/TG30`), cherché seulement dans le bas de la carte (à partir de 55 % de sa hauteur) | Envoyé sans numéro : le serveur propose toutes les impressions |
| Numéro **national** du Pokédex et attaques | Ignorés : aucun critère de recherche n'en est extrait | Sans objet |

Le nom peut être partiel : les noms connus contenant le fragment restent candidats. Le numéro de collection
seul suffit aussi. Quand les deux sont lisibles, les candidats correspondant au nom et au numéro complet
passent en premier. Le dénominateur imprimé est distinct du total du catalogue, qui inclut les secrètes.

**Hypothèses à confirmer par les mesures** :

1. le nom reste dans le quart supérieur et le numéro de collection dans le bas du cadre;
2. les cartes holo, « full art » et à illustration spéciale permettent encore de lire au moins un de ces éléments;
3. les rebords du cadre de l'aperçu coïncident avec ceux de la photo et de la zone analysée (portrait et paysage).

Si une hypothèse est fausse, on adapte `CardTextParser` (et ses tests) avant tout autre développement.

### Replis (aucun n'ajoute une possession)

| Situation | Ce que l'utilisateur voit | Sortie |
| --- | --- | --- |
| Permission caméra jamais demandée | Explication, puis « Autoriser la caméra » (la permission n'est **jamais** demandée au lancement) | Recherche à la main |
| Permission refusée | Message + « Autoriser la caméra » encore possible | Recherche à la main |
| Permission refusée pour de bon | « Ouvrir les réglages » | Recherche à la main |
| Photo floue, sombre ou vide (aucun texte) | « Aucun texte lisible… » | Relire ou recherche à la main |
| Du texte mais ni nom ni numéro de collection | « Ni le nom ni le numéro de collection n'ont pu être lus » | Relire ou recherche à la main |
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
(à vérifier) » avec le nom et le numéro de collection trouvés.

1. Réunir au moins 15 cartes anglaises : communes, rares, holo, reverse, « full art », Dresseur, Énergie, trois
   extensions différentes dont une ancienne et une récente.
2. Pour chaque carte, sous chacune des **conditions d'éclairage** : lumière du jour près d'une fenêtre, lumière
   artificielle de bureau, lumière faible, reflet direct (carte holo inclinée), carte posée sur un fond sombre
   puis clair.
3. Noter, par carte et par condition : nom lu (exact / partiel / erroné / absent), numéro de collection (idem), durée entre « Lire la carte » et l'affichage des candidats (cible :
   moins de 5 secondes avec le vrai serveur), et si la bonne carte est dans les 10 premiers candidats.
4. Refaire quelques cartes avec une photo volontairement floue, un doigt devant le texte, deux cartes dans le
   cadre, une carte française : vérifier les messages de repli du tableau ci-dessus.
5. Vérifier dans les deux langues avec le sélecteur Système / Français / English dans Plus.
6. Conserver la photo du scan et vérifier ses quatre bords; choisir ensuite une photo de galerie, ajuster
   son recadrage puis comparer l'aperçu à l'image enregistrée. Annuler ne doit rien envoyer.

### Résultats

| Carte (extension, numéro) | Éclairage | Nom lu | N° de collection lu | Cadrage identique | Durée | Dans les 10 premiers |
| --- | --- | --- | --- | --- | --- | --- |
| _à mesurer_ | | | | | | |

**Conclusion des mesures :** _à remplir sur téléphone_. Repli décidé : nom et/ou numéro de collection;
sans aucun de ces éléments, recherche manuelle. Aucune déduction de numéro Pokédex.

## Réponses simulées

Avec `pokeledger.mock.catalog=true` ou `pokeledger.mock.scan=true`, `GET /catalog/cards/match` répond sans réseau (voir le README, « Scénarios du
scan »). La caméra et l'OCR sont, eux, toujours réels : le mock ne remplace que le serveur.
