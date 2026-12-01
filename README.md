# Caméra Foyer

Page web pour consulter les vidéos journalières de la caméra de surveillance
du foyer et les supprimer après visionnage, sans attendre la purge
automatique des 7 jours. Backend Java / Spring Boot, frontend Vue 3, **pas de
base de données** : le dossier des vidéos fait foi.

Sixième projet **indépendant** de `lol-results`, `foot-results`,
`tennis-results`, `budget-foyer` et `calendrier-foyer` : repo séparé, ports
différents (backend 8086 / 8386 en HTTPS, Vite 5179).

## 1. Principe

- Chaque nuit, un script côté serveur ([`serveur/`](serveur/README.md))
  assemble les enregistrements de la caméra en **un fichier par jour**,
  `AAAA-MM-JJ.mp4`, plus sa timeline des mouvements `AAAA-MM-JJ.json`, dans
  `/var/lib/motion/jours`. Une purge automatique (cron) supprime les fichiers
  de plus de 7 jours pleins.
- Le **backend** liste ce dossier et supprime un fichier à la demande. Il ne
  sert **pas** les vidéos elles-mêmes.
- **nginx** (le conteneur du frontend) sert directement les vidéos sous
  `/videos/AAAA-MM-JJ.mp4`, avec la prise en charge des requêtes Range :
  on peut avancer ou reculer dans la vidéo sans la télécharger en entier.

## 2. Backend (Spring Boot)

```bash
cd backend
mvn spring-boot:run
```

| Variable d'environnement | Rôle | Défaut |
|---|---|---|
| `VIDEOS_DIR` | Dossier contenant les fichiers `AAAA-MM-JJ.mp4` | `/var/lib/motion/jours` |
| `RETENTION_DAYS` | Le `N` du cron de purge `find /var/lib/motion/jours -name "*.mp4" -mtime +N -delete` : la vidéo du jour J reste jusqu'au jour J+N+1 inclus | `7` |
| `DATA_DIR` | Données de l'appli, hors de portée de la purge : `vignettes/` (cache), `gardees/` (vidéos gardées), `perso/` (vidéos personnelles) | `/var/lib/camera-foyer` |
| `FFMPEG_PATH` / `FFPROBE_PATH` | Exécutables ffmpeg et ffprobe | `/usr/bin/ffmpeg` / `/usr/bin/ffprobe` |
| `NICE_PATH` | `nice`, pour lancer ffmpeg en priorité minimale (ignoré s'il est absent) | `/usr/bin/nice` |
| `CORS_ALLOWED_ORIGINS` | Motifs d'origines autorisées, séparés par des virgules (ex: `http://*:8186,https://*:8286`) | `http://*:5179,https://*.ts.net:[*]` |

| Méthode | URL | Description |
|---|---|---|
| GET | `/api/videos` | `[{ "date": "AAAA-MM-JJ", "size": <octets>, "purgeDate": "AAAA-MM-JJ" }]` (`purgeDate` : dernier jour avant la purge), de la plus récente à la plus ancienne |
| GET | `/api/videos/{date}/timeline` | Moments de mouvement : `{ "available", "events": [{ "start": "HH:MM:SS", "end", "offset", "duration" }] }` (`offset` = position en secondes dans la vidéo). `available: false` si la journée n'a pas de `.json` |
| POST | `/api/videos/{date}/keep` | Garde la vidéo : elle est **déplacée** dans `DATA_DIR/gardees`, que le cron ne parcourt pas. 409 si déjà gardée |
| GET | `/api/kept` | Vidéos gardées `[{ "date", "size" }]` |
| GET | `/api/kept/{date}/thumbnail` | Vignette d'une vidéo gardée |
| GET | `/api/kept/{date}/timeline` | Timeline d'une vidéo gardée (le `.json` suit sa vidéo quand on la garde ou la libère) |
| POST | `/api/kept/{date}/unkeep` | Ne plus garder : retour dans les vidéos du jour, ou suppression immédiate si le cron l'aurait déjà purgée → `{ "deleted": true/false }` |
| DELETE | `/api/kept/{date}` | Supprime une vidéo gardée |
| GET | `/api/personal` | Vidéos personnelles `[{ "id", "title", "date", "competition", "status", "size", "originalName", "uploadedAt" }]`, `status` valant `CONVERTING`, `READY` ou `FAILED` |
| POST | `/api/personal` | Upload multipart : `file` (.mp4/.mov/.m4v, 4 Go max), `title`, `date` (AAAA-MM-JJ), `competition` (facultatif). 201 tout de suite, la conversion suit en arrière-plan. 400 si invalide, 413 si trop gros |
| GET | `/api/personal/{id}/thumbnail` | Vignette d'une vidéo personnelle prête |
| DELETE | `/api/personal/{id}` | Supprime la vidéo et tous ses fichiers |
| GET | `/api/storage` | Espace disque en octets : `{ "dailyBytes", "keptBytes", "personalBytes", "diskTotal", "diskFree" }` |
| GET | `/api/videos/{date}/thumbnail` | Vignette JPEG (image du milieu, 320 px de large) : créée par ffmpeg à la première demande puis gardée dans `DATA_DIR/vignettes`. 503 si ffmpeg échoue |
| DELETE | `/api/videos/{date}` | Supprime `{date}.mp4` : 204 si supprimé, 404 si absent, 400 si `date` n'est pas une date `AAAA-MM-JJ` valide |

Le serveur a un CPU faible : ffmpeg tourne via `nice -n 19` et une seule
vignette est créée à la fois. Les vignettes des vidéos purgées sont effacées
au listage suivant. L'image Docker du backend embarque ffmpeg.

### Vidéos personnelles

Ajoutées depuis la page (ex : combats de judo filmés à l'iPhone), rangées dans
`DATA_DIR/perso`, hors de `/var/lib/motion` : la purge ne peut pas les
atteindre. Le fichier reçu est écrit au fil de l'eau dans `perso/.upload`, puis
converti **en arrière-plan, une vidéo à la fois** : HEVC (iPhone) → H.264
1080p max, sur un seul cœur et en priorité minimale ; une vidéo déjà en H.264
est seulement remise au format MP4 (quelques secondes). Une conversion
interrompue par un redémarrage reprend au démarrage suivant.

Astuce iPhone : Réglages → Appareil photo → Formats → « Le plus compatible »
filme directement en H.264, ce qui évite la conversion.

Les fichiers dont le nom n'est pas une date valide (`notes.mp4`,
`2026-02-30.mp4`, `.part`…) sont ignorés. Le paramètre `date` est validé
strictement (chiffres et tirets uniquement, date réelle) **avant** de
construire le chemin : aucun parcours de répertoire (`../`) n'est possible.

## 3. Frontend (Vue 3)

```bash
cd frontend
npm install
npm run dev
```

Démarre sur `http://localhost:5179`. L'API est appelée sur le même hôte que
la page : port 8086 en HTTP, 8386 en HTTPS (Tailscale). Le lien « Retour au
portail » pointe vers le portail-foyer (8185 en HTTP, 8285 en HTTPS).

En dev avec Vite, la lecture des vidéos ne fonctionne pas (aucun nginx
devant `/videos/`) : la liste et la suppression, elles, fonctionnent.

## 4. Docker (frontend + nginx)

`frontend/Dockerfile` est multi-stage : build Vite avec Node, puis image
nginx qui sert l'appli (`frontend/nginx.conf`) et les vidéos. Il reste à
monter le dossier des vidéos sur `/usr/share/nginx/videos/` :

```bash
docker build -t camera-foyer-frontend frontend
docker run -d -p 8186:80 \
  -v /var/lib/motion/jours:/usr/share/nginx/videos:ro \
  -v /var/lib/camera-foyer/gardees:/usr/share/nginx/gardees:ro \
  -v /var/lib/camera-foyer/perso:/usr/share/nginx/perso:ro \
  camera-foyer-frontend
```

Le backend, lui, monte les deux dossiers en lecture-écriture :

```bash
docker build -t camera-foyer-backend backend
docker run -d -p 8086:8086 \
  -v /var/lib/motion/jours:/var/lib/motion/jours \
  -v /var/lib/camera-foyer:/var/lib/camera-foyer \
  camera-foyer-backend
```

Le volume peut être en lecture seule côté nginx : c'est le backend qui
supprime les fichiers. Il doit donc avoir accès en écriture au même dossier.

## Structure du repo

```
camera-foyer/
├── backend/    Spring Boot (Java 21, Maven, sans base de données)
└── frontend/   Vue 3 + Vite, Dockerfile nginx (sert aussi /videos/)
```
