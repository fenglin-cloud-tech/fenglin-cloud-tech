// 动态主数据：校区、学期、年级、院系、专业、教师与教室
// 来源优先级：工作台注入 props > 后端 bootstrap（演示数据层）> 业务数据聚合；
// 组件不得写死具体校区、学年或年级。

import { naturalCompare, termOfDate, termRange, termLabel, termIndex } from './format'

function toOptionList(values) {
  const map = new Map()
  ;(Array.isArray(values) ? values : []).forEach(item => {
    if (!item) {
      return
    }
    if (typeof item === 'string') {
      if (!map.has(item)) {
        map.set(item, { value: item, label: item })
      }
      return
    }
    const value = item.campusId || item.departmentId || item.majorCode || item.teacherId
      || item.roomId || item.term || item.grade || item.value || item.id
    const label = item.name || item.label || item.termLabel || item.value || value
    if (value && !map.has(value)) {
      // 保留主数据附加字段（院系归属、教室容量等），供表单联动使用
      map.set(value, { ...item, value, label })
    }
  })
  return [...map.values()]
}

function normalizeTermOptions(values, anchor) {
  const map = new Map()
  ;(Array.isArray(values) ? values : []).forEach(item => {
    if (!item) {
      return
    }
    if (typeof item === 'string') {
      map.set(item, termLabel(item))
      return
    }
    const term = item.term || item.value
    if (term) {
      map.set(term, item.label || item.termLabel || termLabel(term))
    }
  })
  // 始终补齐当前学期前后的连续学期，保证新学期切换不依赖代码发版
  termRange(anchor, 3, 2).forEach(term => {
    if (!map.has(term)) {
      map.set(term, termLabel(term))
    }
  })
  return [...map.entries()]
    .filter(([term]) => termIndex(term) !== null)
    .sort((a, b) => termIndex(b[0]) - termIndex(a[0]))
    .map(([value, label]) => ({ value, label }))
}

/** 工作台未注入主数据时 props 会给出空数组；空数组不应遮蔽后端 bootstrap 字典 */
function firstFilled(...lists) {
  const hit = lists.find(list => Array.isArray(list) && list.length > 0)
  return hit || []
}

export function createMeta(props = {}, bootstrap = null) {
  const injected = props || {}
  const remote = bootstrap || {}
  const currentTerm = injected.currentTerm || remote.currentTerm || termOfDate()
  return {
    currentTerm,
    campuses: toOptionList(firstFilled(injected.campuses, remote.campuses)),
    departments: toOptionList(firstFilled(injected.departments, remote.departments)),
    majors: toOptionList(firstFilled(injected.majors, remote.majors)),
    terms: normalizeTermOptions(firstFilled(injected.terms, remote.terms), currentTerm),
    grades: toOptionList(firstFilled(injected.grades, remote.grades)),
    teachers: toOptionList(firstFilled(injected.teachers, remote.teachers)),
    rooms: toOptionList(firstFilled(injected.rooms, remote.rooms)),
    sources: {
      campuses: firstFilled(injected.campuses).length ? 'props'
        : firstFilled(remote.campuses).length ? 'remote' : 'records',
      terms: firstFilled(injected.terms).length ? 'props'
        : firstFilled(remote.terms).length ? 'remote' : 'derived'
    }
  }
}

function addOption(list, value, label) {
  if (!value) {
    return
  }
  if (!list.some(item => item.value === value)) {
    list.push({ value, label: label || value })
  }
}

/**
 * 将业务记录中出现的主数据补进字典：真实接口未提供组织接口时，
 * 仍能依据已返回数据生成筛选器，而不是写死选项。
 */
export function absorbMeta(meta, records = {}) {
  const lists = {
    campuses: meta.campuses,
    departments: meta.departments,
    majors: meta.majors,
    grades: meta.grades,
    teachers: meta.teachers,
    rooms: meta.rooms
  }
  const pairing = [
    ['campuses', 'campusId', 'campusName'],
    ['departments', 'departmentId', 'departmentName'],
    ['majors', 'majorCode', 'majorName'],
    ['grades', 'grade', 'grade'],
    ['teachers', 'teacherId', 'teacherName'],
    ['rooms', 'roomId', 'roomName']
  ]
  Object.entries(records).forEach(([bucket, rows]) => {
    if (!Array.isArray(rows)) {
      return
    }
    rows.forEach(row => {
      if (!row || typeof row !== 'object') {
        return
      }
      pairing.forEach(([listKey, idKey, labelKey]) => {
        const id = row[idKey]
        if (!id) {
          return
        }
        const label = row[labelKey]
        addOption(lists[listKey], id, label && label !== id ? label : undefined)
      })
    })
  })
  lists.campuses.sort((a, b) => naturalCompare(a.label, b.label))
  lists.departments.sort((a, b) => naturalCompare(a.label, b.label))
  lists.majors.sort((a, b) => naturalCompare(a.label, b.label))
  lists.grades.sort((a, b) => naturalCompare(b.value, a.value))
  lists.teachers.sort((a, b) => naturalCompare(a.label, b.label))
  lists.rooms.sort((a, b) => naturalCompare(a.label, b.label))
  return meta
}

export function optionLabelOf(options, value) {
  const hit = (options || []).find(item => item.value === value)
  return hit ? hit.label : value || '—'
}

export function campusName(meta, campusId) {
  return optionLabelOf(meta.campuses, campusId)
}

export function majorName(meta, majorCode) {
  return optionLabelOf(meta.majors, majorCode)
}

export function departmentName(meta, departmentId) {
  return optionLabelOf(meta.departments, departmentId)
}

export function teacherName(meta, teacherId) {
  return optionLabelOf(meta.teachers, teacherId)
}

export function roomName(meta, roomId) {
  return optionLabelOf(meta.rooms, roomId)
}

/** 只保留有值的查询参数；「全部」占位值不进入契约请求 */
export function compactQuery(params = {}, allPlaceholder = 'ALL') {
  const query = {}
  Object.entries(params).forEach(([key, value]) => {
    if (value === undefined || value === null || value === '' || value === allPlaceholder) {
      return
    }
    query[key] = value
  })
  return query
}

export function uniqueBy(list, key) {
  const map = new Map()
  ;(Array.isArray(list) ? list : []).forEach(item => {
    if (item && item[key] !== undefined && !map.has(item[key])) {
      map.set(item[key], item)
    }
  })
  return [...map.values()]
}
