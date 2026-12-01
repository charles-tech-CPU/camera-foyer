<template>
  <li class="video-row" :class="{ active, kept: kind === 'gardees' }">
    <button class="thumb" :title="`Lire la vidéo du ${formatDate(video.date)}`" @click="$emit('play')">
      <!-- loading=lazy : le serveur cree les vignettes une par une, seulement celles affichees -->
      <img v-if="!broken" :src="api.thumbnailUrl(kind, video.date)" alt="" loading="lazy" @error="broken = true">
      <span v-else class="thumb-placeholder">📹</span>
    </button>
    <div class="video-info">
      <div class="video-date">{{ formatDate(video.date) }}</div>
      <div class="video-size">{{ formatSize(video.size) }}</div>
      <div v-if="video.purgeDate" class="video-purge">🕒 {{ purgeLabel(video.purgeDate) }}</div>
    </div>
    <div class="inline">
      <button @click="$emit('play')">▶ Lire</button>
      <!-- Meme origine que la page (nginx) : l'attribut download enregistre le fichier
           dans le dossier Telechargements du navigateur au lieu de l'ouvrir -->
      <a class="button secondary" :href="api.videoUrl(kind, video.date)" :download="`camera-${video.date}.mp4`">
        ⬇ Télécharger
      </a>
      <slot></slot>
    </div>
  </li>
</template>

<script setup>
import { ref } from 'vue'
import api from '../services/api'
import { formatDate, formatSize, purgeLabel } from '../format'

defineProps({
  video: { type: Object, required: true },
  // 'jours' (videos du jour, purgees) ou 'gardees'
  kind: { type: String, required: true },
  active: { type: Boolean, default: false }
})
defineEmits(['play'])

// Vignette en echec (ffmpeg indisponible, video illisible) : pictogramme a la place
const broken = ref(false)
</script>
