// "AAAA-MM-JJ" -> Date a minuit en heure LOCALE (jamais new Date('AAAA-MM-JJ'), interprete en
// UTC et qui peut afficher la veille).
export function parseDate(iso) {
  const [y, m, d] = iso.split('-').map(Number)
  return new Date(y, m - 1, d)
}

// "AAAA-MM-JJ" -> "jeudi 9 octobre 2026"
export function formatDate(iso) {
  return parseDate(iso).toLocaleDateString('fr-FR', {
    weekday: 'long', day: 'numeric', month: 'long', year: 'numeric'
  })
}

const UNITS = ['octets', 'Ko', 'Mo', 'Go', 'To']

export function formatSize(bytes) {
  let value = bytes
  let unit = 0
  while (value >= 1024 && unit < UNITS.length - 1) {
    value /= 1024
    unit++
  }
  const digits = unit === 0 || value >= 100 ? 0 : 1
  return `${value.toLocaleString('fr-FR', { maximumFractionDigits: digits })} ${UNITS[unit]}`
}

// Jours entiers entre aujourd'hui et la date donnee (negatif si elle est passee)
export function daysUntil(iso) {
  const today = new Date()
  today.setHours(0, 0, 0, 0)
  return Math.round((parseDate(iso) - today) / 86400000)
}

// purgeDate = dernier jour ou la video est encore disponible ; le cron passe la nuit suivante (00:30)
export function purgeLabel(purgeDate) {
  const days = daysUntil(purgeDate)
  if (days < 0) {
    return 'Suppression automatique imminente'
  }
  if (days === 0) {
    return 'Supprimée automatiquement cette nuit'
  }
  return `Supprimée automatiquement dans ${days} jour${days > 1 ? 's' : ''} (la nuit après le ${formatDate(purgeDate)})`
}
