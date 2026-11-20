# Documentation du frontend

`README.md` (installation, build, tests) et `AGENTS.md` (consignes des agents) restent à la racine du dépôt. Tout le reste est ici, rangé par usage.

| Dossier | Contenu |
|---|---|
| [`api/`](api/) | Contrats d'API : routes, corps JSON et erreurs suivis par les DTO, les mocks et les tests. `auth.md` est publié par le backend ; les autres sont proposés par le frontend tant que le backend ne les a pas publiés. |
| [`integration/`](integration/) | État réel du branchement au backend : ce qui est réel, ce qui est simulé, et les preuves (mesures, parcours sur téléphone). |
| [`quality/`](quality/) | CI et performance des contrôles, traces de revues statiques ([`quality/reviews/`](quality/reviews/)). |
| [`prototypes/`](prototypes/) | Prototypes et protocoles d'essai (OCR du scan). |

Les maquettes (`maquettes/`) et les logos (`logo/`) restent locaux : `.gitignore` ne partage que les fichiers Markdown de `docs/`.
