<template>
  <div class="timeline">
    <p v-if="timeline && !timeline.available" class="section-hint">
      Pas de repères de mouvement pour cette journée (vidéo assemblée avant la mise en place de la timeline).
    </p>
    <p v-else-if="timeline && timeline.events.length === 0" class="section-hint">Aucun mouvement détecté ce jour-là.</p>
    <template v-else-if="timeline">
      <div class="timeline-head">
        <span>{{ timeline.events.length }} moment{{ timeline.events.length > 1 ? 's' : '' }} de mouvement</span>
        <span v-if="filmedAt" class="timeline-now">Heure filmée : <strong>{{ filmedAt }}</strong></span>
      </div>
      <!-- Frise de la journee, de 0 h a 24 h : chaque repere est place a son heure reelle -->
      <div class="timeline-bar">
        <span v-for="h in HOURS" :key="h" class="timeline-tick" :style="{ left: `${(h / 24) * 100}%` }">{{ h }}h</span>
        <button
          v-for="(event, i) in timeline.events"
          :key="i"
          class="timeline-mark"
          :class="{ current: i === currentIndex }"
          :style="markStyle(event)"
          :title="`${event.start} → ${event.end}`"
          :aria-label="`Aller au mouvement de ${event.start}`"
          @click="jump(event)"
        ></button>
      </div>
      <div class="timeline-events">
        <button
          v-for="(event, i) in timeline.events"
          :key="i"
          class="secondary timeline-chip"
          :class="{ current: i === currentIndex }"
          @click="jump(event)"
        >
          {{ event.start.slice(0, 5) }} <span class="timeline-chip-length">{{ formatLength(event.duration) }}</span>
        </button>
      </div>
    </template>
  </div>
</template>

<script setup>
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import api from '../services/api'

const props = defineProps({
  kind: { type: String, required: true },
  date: { type: String, required: true },
  // Balise <video> du lecteur
  video: { type: Object, default: null }
})

const emit = defineEmits(['seek'])

const HOURS = [0, 3, 6, 9, 12, 15, 18, 21]
const DAY = 86400

const timeline = ref(null)
const currentTime = ref(0)

watch(
  () => [props.kind, props.date],
  async ([kind, date]) => {
    timeline.value = null
    try {
      timeline.value = await api.getTimeline(kind, date)
    } catch {
      timeline.value = { available: false, events: [] }
    }
  },
  { immediate: true }
)

function onTime() {
  currentTime.value = props.video?.currentTime ?? 0
}

watch(
  () => props.video,
  (video, previous) => {
    previous?.removeEventListener('timeupdate', onTime)
    video?.addEventListener('timeupdate', onTime)
  },
  { immediate: true }
)
onBeforeUnmount(() => props.video?.removeEventListener('timeupdate', onTime))

function seconds(hhmmss) {
  const [h, m, s] = hhmmss.split(':').map(Number)
  return h * 3600 + m * 60 + s
}

function markStyle(event) {
  const start = seconds(event.start)
  // Un evenement qui deborde apres minuit s'arrete au bout de la frise
  const end = Math.min(DAY, start + event.duration)
  return { left: `${(start / DAY) * 100}%`, width: `${((end - start) / DAY) * 100}%` }
}

const currentIndex = computed(() => timeline.value?.events.findIndex(
  e => currentTime.value >= e.offset && currentTime.value < e.offset + e.duration
) ?? -1)

// Heure reelle du passage en cours de lecture
const filmedAt = computed(() => {
  const event = timeline.value?.events[currentIndex.value]
  if (!event) {
    return null
  }
  const total = (seconds(event.start) + Math.floor(currentTime.value - event.offset)) % DAY
  return [Math.floor(total / 3600), Math.floor((total % 3600) / 60), total % 60]
    .map(n => String(n).padStart(2, '0')).join(':')
})

// Le lecteur (App) deplace la video : un composant ne modifie pas ce qu'il recoit en propriete
function jump(event) {
  emit('seek', event.offset)
}

function formatLength(duration) {
  const s = Math.round(duration)
  return s < 60 ? `${s} s` : `${Math.floor(s / 60)} min${s % 60 ? ` ${String(s % 60).padStart(2, '0')}` : ''}`
}
</script>
