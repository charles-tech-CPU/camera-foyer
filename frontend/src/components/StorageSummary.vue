<template>
  <section class="storage">
    <div v-if="storage" class="storage-line">
      💾 <strong>{{ formatSize(used) }}</strong> de vidéos
      <span class="storage-detail">
        (caméra {{ formatSize(storage.dailyBytes) }} · gardées {{ formatSize(storage.keptBytes) }}
        · personnelles {{ formatSize(storage.personalBytes) }})
      </span>
      — disque : {{ formatSize(storage.diskFree) }} libres sur {{ formatSize(storage.diskTotal) }}
      <div class="storage-gauge" :title="`${usedPercent} % du disque utilisé`">
        <div class="storage-gauge-fill" :class="{ full: usedPercent >= 90 }" :style="{ width: `${usedPercent}%` }"></div>
      </div>
    </div>
    <div v-if="oldest" class="storage-line">
      🕒 La plus ancienne vidéo de la caméra ({{ formatDate(oldest.date) }}) :
      {{ purgeLabel(oldest.purgeDate).toLowerCase() }}.
    </div>
  </section>
</template>

<script setup>
import { computed } from 'vue'
import { formatDate, formatSize, purgeLabel } from '../format'

const props = defineProps({
  // { dailyBytes, keptBytes, personalBytes, diskTotal, diskFree } ou null tant que non charge
  storage: { type: Object, default: null },
  // Videos du jour, de la plus recente a la plus ancienne
  videos: { type: Array, required: true }
})

const used = computed(() => props.storage.dailyBytes + props.storage.keptBytes + props.storage.personalBytes)
const usedPercent = computed(() => {
  const { diskTotal, diskFree } = props.storage
  return diskTotal > 0 ? Math.round(((diskTotal - diskFree) / diskTotal) * 100) : 0
})
const oldest = computed(() => props.videos.at(-1))
</script>
