import { inject } from 'vue'

export function useEdu() {
  return inject('edu')
}

export function labelOf(options, value, fallback = '—') {
  const hit = (options || []).find(item => item.value === value)
  return hit ? hit.label : (value || fallback)
}

export function dateTimeLocal(value = new Date()) {
  const date = value instanceof Date ? value : new Date(value)
  if (Number.isNaN(date.getTime())) {
    return ''
  }
  const pad = number => String(number).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}`
}

export function dateLocal(days = 0) {
  const date = new Date()
  date.setDate(date.getDate() + days)
  const pad = number => String(number).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`
}

export function schoolYearsOf(terms = []) {
  const years = new Set()
  terms.forEach(item => {
    const match = String(item.value || item.term || '').match(/^(\d{4})-(\d{4})-[12]$/)
    if (match) {
      years.add(`${match[1]}-${match[2]}`)
    }
  })
  return [...years].sort().reverse()
}

export function uniqueOptions(rows = [], key, labelKey = key) {
  const map = new Map()
  rows.forEach(row => {
    if (row?.[key] && !map.has(row[key])) {
      map.set(row[key], row[labelKey] || row[key])
    }
  })
  return [...map.entries()].map(([value, label]) => ({ value, label }))
}
