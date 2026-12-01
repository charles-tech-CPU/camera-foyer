import axios from 'axios'

// Ports du backend : HTTP en LAN (http://<ip>), HTTPS via Tailscale
// (https://serveur-foyer.tail0af124.ts.net).
const PORT_BACKEND_HTTP = 8086
const PORT_BACKEND_HTTPS = 8386

// L'API suit le protocole de la page : une page HTTPS qui appelle une API HTTP est
// bloquee par le navigateur ("contenu mixte").
const BASE_URL = window.location.protocol === 'https:'
  ? `https://${window.location.hostname}:${PORT_BACKEND_HTTPS}/api`
  : `http://${window.location.hostname}:${PORT_BACKEND_HTTP}/api`
const client = axios.create({ baseURL: BASE_URL })

// Par categorie : route de l'API et chemin nginx des fichiers
const CATEGORIES = {
  jours: { api: 'videos', files: 'videos' },
  gardees: { api: 'kept', files: 'gardees' },
  perso: { api: 'personal', files: 'perso' }
}

export default {
  // [{ date: 'AAAA-MM-JJ', size: <octets>, purgeDate: 'AAAA-MM-JJ' }], de la plus recente a la plus ancienne
  getVideos() {
    return client.get('/videos').then(r => r.data)
  },
  deleteVideo(date) {
    return client.delete(`/videos/${date}`)
  },
  // Deplace la video dans les videos gardees (jamais purgees)
  keepVideo(date) {
    return client.post(`/videos/${date}/keep`)
  },
  // [{ date, size }] des videos gardees
  getKept() {
    return client.get('/kept').then(r => r.data)
  },
  // { deleted: true } si la video, trop ancienne, a ete supprimee au lieu d'etre remise dans les videos du jour
  unkeepVideo(date) {
    return client.post(`/kept/${date}/unkeep`).then(r => r.data)
  },
  deleteKept(date) {
    return client.delete(`/kept/${date}`)
  },
  // [{ id, title, date, competition, status: CONVERTING | READY | FAILED, size, ... }]
  getPersonal() {
    return client.get('/personal').then(r => r.data)
  },
  // Envoi d'une video perso ; onProgress(pourcentage) suit l'envoi. La conversion se fait ensuite
  // en arriere-plan sur le serveur.
  uploadPersonal(file, { title, date, competition }, onProgress) {
    const data = new FormData()
    data.append('file', file)
    data.append('title', title)
    data.append('date', date)
    data.append('competition', competition ?? '')
    return client.post('/personal', data, {
      timeout: 0,
      onUploadProgress: e => onProgress(e.total ? Math.round((e.loaded / e.total) * 100) : 0)
    }).then(r => r.data)
  },
  deletePersonal(id) {
    return client.delete(`/personal/${id}`)
  },
  // { dailyBytes, keptBytes, personalBytes, diskTotal, diskFree } en octets
  getStorage() {
    return client.get('/storage').then(r => r.data)
  },
  // { available, events: [{ start: 'HH:MM:SS', end, offset: <s dans la video>, duration: <s> }] }
  getTimeline(kind, date) {
    return client.get(`/${CATEGORIES[kind].api}/${date}/timeline`).then(r => r.data)
  },
  // Vignette JPEG creee par le backend (ffmpeg) a la premiere demande, puis gardee en cache
  // id : date AAAA-MM-JJ (jours, gardees) ou identifiant (perso)
  thumbnailUrl(kind, id) {
    return `${BASE_URL}/${CATEGORIES[kind].api}/${id}/thumbnail`
  },
  // Fichier servi directement par nginx (meme origine que la page), pas par le backend :
  // nginx gere les requetes Range, indispensables pour avancer/reculer dans la video.
  videoUrl(kind, id) {
    return `/${CATEGORIES[kind].files}/${id}.mp4`
  }
}
