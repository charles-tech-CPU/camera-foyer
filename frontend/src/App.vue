<template>
  <header class="topbar">
    <div class="title-group">
      <a :href="PORTAL_URL" class="portal-link" title="Retour au portail du foyer">← Retour au portail</a>
      <h1>📹 Caméra Foyer</h1>
    </div>
    <button class="secondary" :disabled="loading" @click="load">↻ Actualiser</button>
  </header>

  <main>
    <section v-if="playing" class="player">
      <div class="player-header">
        <h2 class="date-title">
          {{ playing.title ?? formatDate(playing.id) }}<span v-if="playing.kind === 'gardees'"> · gardée</span>
        </h2>
        <button class="icon secondary" title="Fermer le lecteur" @click="playing = null">✕</button>
      </div>
      <!-- :key recree la balise a chaque changement de video (sinon certains navigateurs gardent l'ancienne) -->
      <video
        :key="playing.kind + playing.id"
        ref="videoEl"
        :src="api.videoUrl(playing.kind, playing.id)"
        controls
        autoplay
        preload="metadata"
      ></video>
      <MotionTimeline v-if="playing.kind !== 'perso'" :kind="playing.kind" :date="playing.id" :video="videoEl" @seek="seek" />
    </section>

    <StorageSummary :storage="storage" :videos="videos" />

    <p v-if="error" class="error">{{ error }}</p>
    <p v-if="loading && !loaded" class="empty-hint">Chargement…</p>

    <h2 class="section-title">Vidéos de la caméra</h2>
    <p v-if="!loading && !error && videos.length === 0" class="empty-hint">
      Aucune vidéo pour le moment. Les vidéos sont supprimées automatiquement après 8 jours, sauf celles que vous gardez.
    </p>
    <ul class="video-list">
      <VideoRow
        v-for="video in videos"
        :key="video.date"
        :video="video"
        kind="jours"
        :active="isPlaying('jours', video.date)"
        @play="play('jours', video.date)"
      >
        <button class="secondary" :disabled="busy === video.date" title="Ne jamais supprimer automatiquement cette vidéo" @click="keep(video.date)">
          📌 Garder
        </button>
        <button class="danger" :disabled="busy === video.date" @click="remove(video.date)">🗑 Supprimer</button>
      </VideoRow>
    </ul>

    <template v-if="kept.length > 0">
      <h2 class="section-title">📌 Vidéos gardées</h2>
      <p class="section-hint">Jamais supprimées automatiquement.</p>
      <ul class="video-list">
        <VideoRow
          v-for="video in kept"
          :key="video.date"
          :video="video"
          kind="gardees"
          :active="isPlaying('gardees', video.date)"
          @play="play('gardees', video.date)"
        >
          <button class="secondary" :disabled="busy === video.date" @click="unkeep(video.date)">Ne plus garder</button>
          <button class="danger" :disabled="busy === video.date" @click="removeKept(video.date)">🗑 Supprimer</button>
        </VideoRow>
      </ul>
    </template>

    <PersonalVideos
      v-if="loaded"
      :videos="personal"
      :playing-id="playing?.kind === 'perso' ? playing.id : null"
      @play="video => play('perso', video.id, video.title)"
      @stop="id => stopIfPlaying('perso', id)"
      @changed="load"
    />
  </main>
</template>

<script setup>
import { onMounted, ref } from 'vue'
import api from './services/api'
import { PORTAL_URL } from './portal'
import { formatDate } from './format'
import VideoRow from './components/VideoRow.vue'
import StorageSummary from './components/StorageSummary.vue'
import PersonalVideos from './components/PersonalVideos.vue'
import MotionTimeline from './components/MotionTimeline.vue'

const videos = ref([])
const kept = ref([])
const storage = ref(null)
const personal = ref([])
const loaded = ref(false)
// Balise <video> du lecteur, pour que la timeline puisse y sauter
const videoEl = ref(null)
// { kind: 'jours' | 'gardees' | 'perso', id: date ou identifiant, title (perso seulement) }
const playing = ref(null)
const busy = ref(null)
const loading = ref(false)
const error = ref('')

async function load() {
  loading.value = true
  error.value = ''
  try {
    const [daily, keptVideos, disk, personalVideos] = await Promise.all([
      api.getVideos(), api.getKept(), api.getStorage(), api.getPersonal()
    ])
    videos.value = daily
    kept.value = keptVideos
    storage.value = disk
    personal.value = personalVideos
    loaded.value = true
  } catch {
    error.value = 'Impossible de charger la liste des vidéos.'
  } finally {
    loading.value = false
  }
}

function play(kind, id, title = null) {
  playing.value = { kind, id, title }
  window.scrollTo({ top: 0, behavior: 'smooth' })
}

// Saut a un moment de la video (repere de la timeline), puis lecture
function seek(seconds) {
  if (videoEl.value) {
    videoEl.value.currentTime = seconds
    videoEl.value.play().catch(() => {})
  }
}

function isPlaying(kind, id) {
  return playing.value?.kind === kind && playing.value?.id === id
}

// Libere le fichier avant de le deplacer ou de le supprimer s'il est en cours de lecture
function stopIfPlaying(kind, id) {
  if (isPlaying(kind, id)) {
    playing.value = null
  }
}

// Execute une action sur une video, puis recharge les listes (la video change de section)
async function act(date, action, failure) {
  busy.value = date
  error.value = ''
  try {
    await action()
  } catch (e) {
    error.value = e.response?.data?.error ? `${failure} ${e.response.data.error}` : failure
  } finally {
    busy.value = null
  }
  await load()
}

function keep(date) {
  stopIfPlaying('jours', date)
  return act(date, () => api.keepVideo(date), `Impossible de garder la vidéo du ${formatDate(date)}.`)
}

function unkeep(date) {
  const msg = `Ne plus garder la vidéo du ${formatDate(date)} ?\n\n`
    + 'Elle redevient soumise à la suppression automatique. Si elle a plus de 8 jours, elle est supprimée tout de suite.'
  if (!window.confirm(msg)) {
    return
  }
  stopIfPlaying('gardees', date)
  return act(date, () => api.unkeepVideo(date), `Impossible de libérer la vidéo du ${formatDate(date)}.`)
}

async function remove(date) {
  if (!window.confirm(`Supprimer définitivement la vidéo du ${formatDate(date)} ?`)) {
    return
  }
  stopIfPlaying('jours', date)
  // 404 : deja supprimee (ex: purge automatique), le rechargement la retire de la liste
  await act(date, () => api.deleteVideo(date).catch(e => {
    if (e.response?.status !== 404) {
      throw e
    }
  }), `La suppression de la vidéo du ${formatDate(date)} a échoué.`)
}

// Confirmation renforcee : il faut taper SUPPRIMER pour effacer une video qu'on avait choisi de garder
async function removeKept(date) {
  const answer = window.prompt(
    `La vidéo du ${formatDate(date)} est une vidéo GARDÉE.\n\nPour la supprimer définitivement, tapez SUPPRIMER :`
  )
  if (answer?.trim().toUpperCase() !== 'SUPPRIMER') {
    return
  }
  stopIfPlaying('gardees', date)
  await act(date, () => api.deleteKept(date), `La suppression de la vidéo du ${formatDate(date)} a échoué.`)
}

onMounted(load)
</script>
