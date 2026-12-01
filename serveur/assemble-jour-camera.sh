#!/bin/bash
# Assemble tous les clips Motion d'une journee en un seul fichier video, et ecrit a cote la
# liste des clips (heure de debut, position dans la video) : c'est la timeline des mouvements
# affichee par camera-foyer.
# Usage : assemble-jour-camera.sh [AAAAMMJJ]  (par defaut : hier)
# Installe dans /usr/local/bin, lance par le cron root a 00:15 (voir serveur/README.md).

SOURCE_DIR="/var/lib/motion"
OUTPUT_DIR="/var/lib/motion/jours"
TMP_LIST="/tmp/motion-concat-list.txt"

# Point decimal dans les nombres du JSON, quelle que soit la langue du systeme
export LC_ALL=C

JOUR="${1:-$(date -d 'yesterday' +%Y%m%d)}"
JOUR_FORMATE=$(date -d "$JOUR" +%Y-%m-%d)
VIDEO="$OUTPUT_DIR/${JOUR_FORMATE}.mp4"
TIMELINE="$OUTPUT_DIR/${JOUR_FORMATE}.json"

mkdir -p "$OUTPUT_DIR"

# Clips nommes par Motion %t-%v-%Y%m%d%H%M%S.mkv (camera-evenement-debut), tries par heure de debut
FICHIERS=$(find "$SOURCE_DIR" -maxdepth 1 -name "0-*-${JOUR}*.mkv" | sort -t'-' -k3)

if [ -z "$FICHIERS" ]; then
    echo "Aucun clip trouvé pour le $JOUR_FORMATE, rien à faire."
    exit 0
fi

# Duree d'un clip en secondes. Si l'en-tete ne la donne pas, horodatage du dernier paquet video.
duree_clip() {
    local d
    d=$(ffprobe -v error -show_entries format=duration -of csv=p=0 "$1" 2>/dev/null)
    if ! [[ "$d" =~ ^[0-9]+(\.[0-9]+)?$ ]]; then
        d=$(ffprobe -v error -select_streams v:0 -show_entries packet=pts_time -of csv=p=0 "$1" 2>/dev/null \
            | grep -E '^[0-9]+(\.[0-9]+)?$' | sort -g | tail -1)
    fi
    [[ "$d" =~ ^[0-9]+(\.[0-9]+)?$ ]] && echo "$d" || echo 0
}

# Timeline, calculee AVANT l'assemblage (les clips sont supprimes ensuite). Avec le concat de
# ffmpeg, chaque clip commence dans la video la ou le precedent finit : position = somme des
# durees precedentes.
TMP_TIMELINE="$TIMELINE.tmp"
{
    printf '{"date":"%s","clips":[' "$JOUR_FORMATE"
    OFFSET=0
    SEP=""
    while IFS= read -r CLIP; do
        NOM=$(basename "$CLIP" .mkv)            # ex: 0-234-20261130053823
        EVENEMENT=$(echo "$NOM" | cut -d'-' -f2)
        HORODATAGE=$(echo "$NOM" | cut -d'-' -f3)
        DEBUT="${HORODATAGE:8:2}:${HORODATAGE:10:2}:${HORODATAGE:12:2}"
        DUREE=$(duree_clip "$CLIP")
        printf '%s{"event":%d,"start":"%s","offset":%.3f,"duration":%.3f}' \
            "$SEP" "$((10#$EVENEMENT))" "$DEBUT" "$OFFSET" "$DUREE"
        OFFSET=$(awk -v a="$OFFSET" -v b="$DUREE" 'BEGIN { printf "%.3f", a + b }')
        SEP=","
    done <<< "$FICHIERS"
    printf ']}\n'
} > "$TMP_TIMELINE"

echo "$FICHIERS" | sed "s/^/file '/;s/$/'/" > "$TMP_LIST"

ffmpeg -y -f concat -safe 0 -i "$TMP_LIST" -c copy "$VIDEO"

if [ $? -eq 0 ]; then
    echo "Vidéo du $JOUR_FORMATE créée : $VIDEO"
    # Renommage atomique : l'appli ne lit jamais un JSON a moitie ecrit. Meme date que la video
    # pour que la purge (find -mtime) les supprime la meme nuit.
    mv -f "$TMP_TIMELINE" "$TIMELINE"
    touch -r "$VIDEO" "$TIMELINE"
    echo "Timeline du $JOUR_FORMATE créée : $TIMELINE"
    echo "$FICHIERS" | xargs rm -f
    echo "Clips bruts d'origine supprimés."
else
    rm -f "$TMP_TIMELINE"
    echo "ERREUR lors de l'assemblage, les clips bruts sont conservés."
fi

rm -f "$TMP_LIST"
