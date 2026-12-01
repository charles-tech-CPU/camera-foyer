# Scripts du serveur

Ce qui tourne **sur le serveur, hors Docker**, versionné ici pour ne plus
exister seulement sur la machine.

| Fichier | Installé dans | Rôle |
|---|---|---|
| `assemble-jour-camera.sh` | `/usr/local/bin/` | Chaque nuit, assemble les clips Motion de la veille en `jours/AAAA-MM-JJ.mp4` et écrit `jours/AAAA-MM-JJ.json` (timeline des mouvements) |
| `crontab.txt` | crontab root | Assemblage à 00:15, purge à 00:30 |

## Installation / mise à jour

```bash
sudo cp serveur/assemble-jour-camera.sh /usr/local/bin/
sudo chmod 755 /usr/local/bin/assemble-jour-camera.sh
sudo crontab -e     # reprendre les deux lignes de crontab.txt
```

Le script utilise `ffmpeg` et `ffprobe`, déjà installés pour l'assemblage.

## Timeline

Motion découpe chaque détection en clips d'une minute au plus, nommés
`0-<événement>-<AAAAMMJJhhmmss>.mkv`. Avant l'assemblage, le script note pour
chaque clip son heure de début, sa durée (ffprobe) et sa position dans la vidéo
du jour (somme des durées précédentes, comme le fait le concat de ffmpeg) :

```json
{"date":"2026-11-30","clips":[{"event":234,"start":"05:38:23","offset":0.000,"duration":59.800}, …]}
```

Le backend regroupe les clips d'un même événement et l'appli affiche une frise
de 0 h à 24 h : un clic sur un repère saute au bon moment de la vidéo.

Les vidéos assemblées avant l'installation de cette version n'ont pas de
timeline (les clips d'origine sont déjà supprimés).

## Purge

`find -mtime +7` ne supprime qu'à partir de 8 jours pleins : la vidéo du jour J,
écrite à J+1 00:15, reste disponible jusqu'au jour J+8 inclus. La purge prend
aussi les `.json` des timelines, sinon ils s'accumuleraient.
