<template>
  <section class="personal">
    <div class="section-header">
      <h2 class="section-title">🥋 Vidéos personnelles</h2>
      <button class="secondary" @click="showForm = !showForm">{{ showForm ? 'Annuler' : '➕ Ajouter une vidéo' }}</button>
    </div>
    <p class="section-hint">Vidéos ajoutées à la main : jamais supprimées automatiquement.</p>

    <form v-if="showForm" class="upload-form" @submit.prevent="send">
      <label>
        Fichier vidéo (.mp4, .mov, .m4v — 4 Go maximum)
        <input type="file" accept=".mp4,.mov,.m4v,video/mp4,video/quicktime,video/x-m4v" required :disabled="uploading" @change="pick">
      </label>
      <label>
        Titre
        <input v-model="form.title" type="text" maxlength="120" required placeholder="Ex : Combat 1 contre Lyon" :disabled="uploading">
      </label>
      <label>
        Date
        <input v-model="form.date" type="date" required :disabled="uploading">
      </label>
      <label>
        Compétition (facultatif : regroupe les vidéos)
        <input v-model="form.competition" type="text" maxlength="120" list="competitions" placeholder="Ex : Open de Lyon 2026" :disabled="uploading">
        <datalist id="competitions">
          <option v-for="name in competitions" :key="name" :value="name"></option>
        </datalist>
      </label>
      <div v-if="uploading" class="progress" :title="`${progress} %`">
        <div class="progress-fill" :style="{ width: `${progress}%` }"></div>
      </div>
      <p v-if="uploading" class="section-hint">Envoi en cours : {{ progress }} %. Gardez cette page ouverte.</p>
      <p v-if="formError" class="error">{{ formError }}</p>
      <div class="inline">
        <button type="submit" :disabled="uploading">⬆ Envoyer</button>
      </div>
    </form>

    <p v-if="videos.length === 0" class="empty-hint">Aucune vidéo personnelle pour le moment.</p>

    <div v-for="group in groups" :key="group.name" class="competition">
      <h3 class="competition-title">{{ group.name || 'Sans compétition' }}</h3>
      <ul class="video-list">
        <li v-for="video in group.videos" :key="video.id" class="video-row personal-row" :class="{ active: playingId === video.id }">
          <button class="thumb" :disabled="video.status !== 'READY'" :title="`Lire « ${video.title} »`" @click="$emit('play', video)">
            <img
              v-if="video.status === 'READY' && !brokenThumbs.has(video.id)"
              :src="api.thumbnailUrl('perso', video.id)"
              alt=""
              loading="lazy"
              @error="brokenThumbs.add(video.id)"
            >
            <span v-else class="thumb-placeholder">{{ video.status === 'CONVERTING' ? '⏳' : '🥋' }}</span>
          </button>
          <div class="video-info">
            <div class="video-date">{{ video.title }}</div>
            <div class="video-size">
              <span class="date-title">{{ formatDate(video.date) }}</span>
              <span v-if="video.status === 'READY'"> · {{ formatSize(video.size) }}</span>
            </div>
            <div v-if="video.status === 'CONVERTING'" class="video-purge">
              ⏳ Conversion en cours (peut prendre longtemps pour une vidéo d'iPhone)…
            </div>
            <div v-else-if="video.status === 'FAILED'" class="error">⚠ La conversion a échoué : supprimez puis renvoyez la vidéo.</div>
          </div>
          <div class="inline">
            <button :disabled="video.status !== 'READY'" @click="$emit('play', video)">▶ Lire</button>
            <a
              v-if="video.status === 'READY'"
              class="button secondary"
              :href="api.videoUrl('perso', video.id)"
              :download="downloadName(video)"
            >⬇ Télécharger</a>
            <button class="danger" :disabled="deleting === video.id" @click="remove(video)">🗑 Supprimer</button>
          </div>
        </li>
      </ul>
    </div>
  </section>
</template>

<script setup>
import { computed, onBeforeUnmount, reactive, ref, watch } from 'vue'
import api from '../services/api'
import { formatDate, formatSize } from '../format'

const props = defineProps({
  videos: { type: Array, required: true },
  playingId: { type: String, default: null }
})
const emit = defineEmits(['play', 'changed', 'stop'])

const MAX_SIZE = 4 * 1024 ** 3
const EXTENSIONS = ['mp4', 'mov', 'm4v']
// Une conversion dure des minutes, voire des heures : on revient voir toutes les 30 s
const POLL_MS = 30000

const showForm = ref(false)
const uploading = ref(false)
const progress = ref(0)
const formError = ref('')
const deleting = ref(null)
const brokenThumbs = reactive(new Set())
const form = reactive({ file: null, title: '', date: today(), competition: '' })

function today() {
  const d = new Date()
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}

// Groupes par competition, le plus recent d'abord (la liste recue est deja triee par date)
const groups = computed(() => {
  const byName = new Map()
  for (const video of props.videos) {
    const name = video.competition || ''
    if (!byName.has(name)) {
      byName.set(name, { name, videos: [] })
    }
    byName.get(name).videos.push(video)
  }
  return [...byName.values()]
})

const competitions = computed(() => [...new Set(props.videos.map(v => v.competition).filter(Boolean))].sort())

function pick(event) {
  const file = event.target.files[0] ?? null
  form.file = file
  formError.value = ''
  if (file && !form.title) {
    form.title = file.name.replace(/\.[^.]+$/, '')
  }
}

async function send() {
  formError.value = ''
  const file = form.file
  const extension = file?.name.split('.').pop().toLowerCase()
  if (!file || !EXTENSIONS.includes(extension)) {
    formError.value = 'Choisissez un fichier .mp4, .mov ou .m4v.'
    return
  }
  if (file.size > MAX_SIZE) {
    formError.value = `Fichier trop volumineux (${formatSize(file.size)}) : 4 Go maximum.`
    return
  }
  uploading.value = true
  progress.value = 0
  try {
    await api.uploadPersonal(file, form, p => { progress.value = p })
    Object.assign(form, { file: null, title: '', date: today() })
    showForm.value = false
    emit('changed')
  } catch (e) {
    formError.value = e.response?.data?.error ?? "L'envoi a échoué. Vérifiez la connexion et réessayez."
  } finally {
    uploading.value = false
  }
}

async function remove(video) {
  if (!window.confirm(`Supprimer définitivement la vidéo « ${video.title} » ?`)) {
    return
  }
  deleting.value = video.id
  emit('stop', video.id)
  try {
    await api.deletePersonal(video.id)
  } catch (e) {
    if (e.response?.status !== 404) {
      formError.value = `La suppression de « ${video.title} » a échoué.`
    }
  } finally {
    deleting.value = null
    emit('changed')
  }
}

function downloadName(video) {
  // Caracteres interdits dans un nom de fichier Windows remplaces
  return `${video.date} ${video.title}`.replace(/[\\/:*?"<>|]/g, '-') + '.mp4'
}

// Rafraichit la liste tant qu'une conversion est en cours
let timer = null
watch(
  () => props.videos.some(v => v.status === 'CONVERTING'),
  converting => {
    clearInterval(timer)
    timer = converting ? setInterval(() => emit('changed'), POLL_MS) : null
  },
  { immediate: true }
)
onBeforeUnmount(() => clearInterval(timer))
</script>
