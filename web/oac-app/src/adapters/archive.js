// 档案管理适配层
// 真实模式严格对齐 ecosystem/contracts/openapi/oac.yaml 的档案接口：
//   GET  /api/oac/archive-categories
//   GET  /api/oac/archives?categoryId&status&archiveLevel&securityLevel&keyword&page&size
//   GET  /api/oac/archives/{recordId}
//   POST /api/oac/archives/{recordId}/archive
//   GET  /api/oac/archives/{recordId}/versions
//   GET  /api/oac/archives/{recordId}/access-logs
//   GET  /api/oac/archive-borrows?status&recordId&borrowerId&page&size
//   POST /api/oac/archive-borrows { recordId, departmentId, reason, dueDate }
//   POST /api/oac/archive-borrows/{borrowId}/approve
//   POST /api/oac/archive-borrows/{borrowId}/reject { reason }
//   POST /api/oac/archive-borrows/{borrowId}/return
// 演示模式沿用 mockTransport 的 /api/oac/archive/** 路径与既有出参，仅做展示层映射。
import { BORROW_TYPE_MAP } from '../constants'
import {
  dateOnly,
  daysUntil,
  listOf,
  localIso,
  retentionStatusOf
} from './shared'

// 契约 retentionState（ACTIVE/EXPIRING/EXPIRED）→ 界面到期提醒口径
const RETENTION_STATE_MAP = {
  ACTIVE: 'NORMAL',
  EXPIRING: 'DUE_SOON',
  EXPIRED: 'EXPIRED'
}

function dayDiff(from, to) {
  if (!from || !to) {
    return 0
  }
  const start = new Date(`${String(from).slice(0, 10)}T00:00:00`).getTime()
  const end = new Date(`${String(to).slice(0, 10)}T00:00:00`).getTime()
  if (Number.isNaN(start) || Number.isNaN(end)) {
    return 0
  }
  return Math.round((end - start) / 86400000)
}

// 契约以 retentionYears 表达保管期限，界面按 5Y/10Y/30Y/PERMANENT 展示
function retentionCode(item) {
  if (item.retention || item.retentionPeriod) {
    return item.retention || item.retentionPeriod
  }
  const years = Number(item.retentionYears)
  return years > 0 ? `${years}Y` : 'PERMANENT'
}

function mapFile(file) {
  return {
    id: file.id,
    archiveNo: file.archiveNo || file.fileNo || '',
    title: file.title || file.fileName || '',
    docDate: dateOnly(file.docDate || file.archivedAt || file.createdAt),
    pageCount: Number(file.pageCount) || 0,
    size: Number(file.size ?? file.fileSize) || 0,
    format: file.format || file.fileType || 'PDF',
    securityLevel: file.securityLevel || 'INTERNAL',
    status: file.status || file.statusLabel || '文件',
    keywords: listOf(file.keywords)
  }
}

function mapVersion(version, currentVersion) {
  const versionNo = Number(version.versionNo) || 1
  return {
    version: version.version ? String(version.version) : `v${versionNo}`,
    note: version.note || version.changeNote || '',
    author: version.author || version.createdByName || version.createdBy || '',
    createdAt: localIso(version.createdAt),
    current: version.current === undefined
      ? (currentVersion ? versionNo === Number(currentVersion) : false)
      : Boolean(version.current)
  }
}

function mapLog(log) {
  return {
    id: log.id,
    at: localIso(log.at || log.occurredAt || log.createdAt),
    user: log.user || log.userName || '',
    // 契约同时给出枚举码与中文标签，界面展示中文标签
    action: log.actionLabel || log.action || log.operation || '查阅案卷',
    detail: log.detail || log.description || '',
    ip: log.ip || log.clientIp || ''
  }
}

export function mapVolume(item) {
  const endAt = dateOnly(item.retentionUntil || item.retentionEndAt || item.expireAt
    || item.retentionDeadline)
  const days = endAt ? daysUntil(endAt) : null
  const retentionStatus = item.retentionState
    ? (RETENTION_STATE_MAP[item.retentionState] || 'NORMAL')
    : retentionStatusOf(days)
  const archivedYear = item.archivedAt ? Number(String(item.archivedAt).slice(0, 4)) : 0
  return {
    id: item.id,
    code: item.code || item.archiveNo || item.volumeNo || '',
    title: item.title || '',
    categoryId: item.categoryId || item.category?.id || '',
    categoryName: item.categoryName || item.category?.name || '',
    year: Number(item.year) || archivedYear || 0,
    department: item.department || item.departmentName || item.departmentId || '',
    securityLevel: item.securityLevel || item.secretLevel || 'INTERNAL',
    retention: retentionCode(item),
    retentionEndAt: endAt,
    retentionStatus,
    daysToExpire: days,
    status: item.status || 'ARCHIVED',
    fileCount: Number(item.fileCount ?? listOf(item.files).length) || 0,
    pageCount: Number(item.pageCount) || 0,
    size: Number(item.size) || 0,
    custodian: item.custodian || item.custodianName || '',
    custodianId: item.custodianId || '',
    location: item.location || item.storageLocation || '',
    description: item.description || '',
    keywords: listOf(item.keywords || item.tags),
    updatedAt: localIso(item.updatedAt),
    createdAt: localIso(item.createdAt),
    files: listOf(item.files).map(mapFile)
  }
}

export function mapBorrow(item) {
  const submittedAt = localIso(item.requestedAt || item.submittedAt || item.createdAt)
  const dueAt = dateOnly(item.dueDate || item.dueAt)
  const days = Number(item.days) || (dueAt && submittedAt ? dayDiff(submittedAt, dueAt) : 0)
  return {
    id: item.id,
    code: item.code || item.borrowNo || '',
    volumeId: item.recordId || item.volumeId || '',
    volumeCode: item.archiveNo || item.volumeCode || '',
    volumeTitle: item.recordTitle || item.volumeTitle || item.volumeName || '',
    fileId: item.fileId || '',
    fileTitle: item.fileTitle || item.fileName || '',
    applicant: item.borrowerName || item.applicant || item.applicantName || '',
    applicantId: item.borrowerId || item.applicantId || '',
    department: item.department || item.departmentName || item.departmentId || '',
    purpose: item.reason || item.purpose || '',
    borrowType: item.borrowType || 'VIEW',
    status: item.status || 'PENDING',
    submittedAt,
    days,
    dueAt,
    approvedAt: localIso(item.approvedAt),
    approver: item.approverName || item.approver || '',
    approverId: item.approverId || '',
    comment: item.rejectReason || item.comment || item.approvalComment || '',
    returnedAt: localIso(item.returnedAt)
  }
}

function pageResult(page, mapper) {
  return {
    items: listOf(page?.items).map(mapper),
    total: Number(page?.total) || 0,
    page: Number(page?.page) || 1,
    size: Number(page?.size) || 20
  }
}

function dueDateAfter(days) {
  const total = Math.min(30, Math.max(1, Number(days) || 7))
  const date = new Date()
  date.setDate(date.getDate() + total)
  const pad = item => String(item).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`
}

export function createArchiveApi({ request, withQuery, mock = false }) {
  async function archiveDetail(id) {
    if (mock) {
      const [detail, versions, logs] = await Promise.all([
        request(`/api/oac/archive/volumes/${id}`),
        request(`/api/oac/archive/volumes/${id}/versions`).catch(() => []),
        request(`/api/oac/archive/volumes/${id}/access-logs`).catch(() => [])
      ])
      const mapped = mapVolume(detail)
      mapped.versions = listOf(versions).map(version => mapVersion(version))
      mapped.accessLogs = listOf(logs).map(mapLog)
      return mapped
    }
    // 真实模式：详情自带版本与当前版本号；卷内文件按 parentId 归属的 DOCUMENT 档案派生
    const [detail, logs, children] = await Promise.all([
      request(`/api/oac/archives/${id}`),
      request(`/api/oac/archives/${id}/access-logs`).catch(() => []),
      request(withQuery('/api/oac/archives', { archiveLevel: 'DOCUMENT', size: 100 }))
        .catch(() => null)
    ])
    const mapped = mapVolume(detail)
    mapped.versions = listOf(detail?.versions)
      .map(version => mapVersion(version, detail?.currentVersion))
    mapped.accessLogs = listOf(logs).map(mapLog)
    const files = listOf(children?.items)
      .filter(item => item.parentId === id)
      .map(mapFile)
    mapped.files = files
    mapped.fileCount = files.length
    return mapped
  }

  return {
    archiveCategories: async () => {
      if (mock) {
        const list = await request('/api/oac/archive/categories')
        return listOf(list).map(category => ({
          id: category.id,
          code: category.code || '',
          name: category.name || '',
          description: category.description || '',
          volumeCount: Number(category.volumeCount) || 0
        }))
      }
      // 契约分类出参不含卷数，按案卷列表口径聚合一次
      const [list, page] = await Promise.all([
        request('/api/oac/archive-categories'),
        request(withQuery('/api/oac/archives', {
          archiveLevel: 'CASE_FILE',
          page: 1,
          size: 100
        })).catch(() => null)
      ])
      const counts = listOf(page?.items).reduce((result, item) => {
        result[item.categoryId] = (result[item.categoryId] || 0) + 1
        return result
      }, {})
      return listOf(list).map(category => ({
        id: category.id,
        code: category.code || '',
        name: category.name || '',
        description: category.description || '',
        volumeCount: counts[category.id] || 0
      }))
    },

    archives: async (params = {}) => {
      if (mock) {
        const page = await request(withQuery('/api/oac/archive/volumes', {
          categoryId: params.categoryId === 'ALL' ? undefined : params.categoryId,
          keyword: params.keyword,
          retention: params.retention === 'ALL' ? undefined : params.retention,
          retentionStatus: params.retentionStatus === 'ALL' ? undefined : params.retentionStatus,
          status: params.status === 'ALL' ? undefined : params.status,
          page: params.page,
          size: params.size
        }))
        return pageResult(page, mapVolume)
      }
      const [page, documents] = await Promise.all([
        request(withQuery('/api/oac/archives', {
          categoryId: params.categoryId === 'ALL' ? undefined : params.categoryId,
          status: params.status === 'ALL' ? undefined : params.status,
          // 案卷目录只看案卷层级，卷内文件在详情中展开
          archiveLevel: 'CASE_FILE',
          keyword: params.keyword,
          page: params.page,
          size: params.size
        })),
        request(withQuery('/api/oac/archives', {
          archiveLevel: 'DOCUMENT',
          page: 1,
          size: 100
        })).catch(() => null)
      ])
      const fileCounts = listOf(documents?.items).reduce((result, item) => {
        if (item.parentId) {
          result[item.parentId] = (result[item.parentId] || 0) + 1
        }
        return result
      }, {})
      let items = listOf(page?.items).map(item => {
        const mapped = mapVolume(item)
        mapped.fileCount = fileCounts[item.id] || 0
        return mapped
      })
      let total = Number(page?.total) || 0
      // 契约未提供到期提醒筛选参数，按派生到期状态在本页结果内过滤
      if (params.retentionStatus && params.retentionStatus !== 'ALL') {
        items = items.filter(item => item.retentionStatus === params.retentionStatus)
        total = items.length
      }
      return {
        items,
        total,
        page: Number(page?.page) || 1,
        size: Number(page?.size) || 20
      }
    },

    archive: async id => archiveDetail(id),

    archiveBorrows: async (params = {}) => {
      if (mock) {
        const result = await request(withQuery('/api/oac/archive/borrows', {
          status: params.status === 'ALL' ? undefined : params.status,
          scope: params.scope,
          volumeId: params.volumeId
        }))
        const page = { items: result?.items || result, total: result?.total }
        const mapped = pageResult(page, mapBorrow)
        if (!mapped.total) {
          mapped.total = mapped.items.length
        }
        return mapped
      }
      const page = await request(withQuery('/api/oac/archive-borrows', {
        status: params.status === 'ALL' ? undefined : params.status,
        recordId: params.volumeId,
        page: 1,
        size: 100
      }))
      return pageResult(page, mapBorrow)
    },

    createArchiveBorrow: async body => {
      if (mock) {
        const created = await request('/api/oac/archive/borrows', {
          method: 'POST',
          body: {
            volumeId: body.volumeId,
            fileId: body.fileId || undefined,
            borrowType: body.borrowType,
            purpose: body.purpose,
            days: body.days
          }
        })
        return mapBorrow(created)
      }
      // 契约借阅申请字段为 recordId/reason/dueDate；借阅方式与卷内文件无对应字段，
      // 非“查阅”方式在用途中留痕，避免申请信息丢失
      const typeLabel = BORROW_TYPE_MAP[body.borrowType]?.label
      const reason = body.borrowType && body.borrowType !== 'VIEW' && typeLabel
        ? `【${typeLabel}】${body.purpose}`
        : body.purpose
      const created = await request('/api/oac/archive-borrows', {
        method: 'POST',
        body: {
          recordId: body.volumeId,
          reason,
          dueDate: dueDateAfter(body.days)
        }
      })
      return mapBorrow(created)
    },

    reviewArchiveBorrow: async ({ id, approved, comment }) => {
      if (mock) {
        const updated = await request(`/api/oac/archive/borrows/${id}/approve`, {
          method: 'POST',
          body: { approved, comment }
        })
        return mapBorrow(updated)
      }
      const updated = approved
        ? await request(`/api/oac/archive-borrows/${id}/approve`, { method: 'POST' })
        : await request(`/api/oac/archive-borrows/${id}/reject`, {
          method: 'POST',
          body: { reason: comment || '审批驳回' }
        })
      return mapBorrow(updated)
    },

    returnArchiveBorrow: async id => {
      const updated = await request(
        mock
          ? `/api/oac/archive/borrows/${id}/return`
          : `/api/oac/archive-borrows/${id}/return`,
        { method: 'POST' }
      )
      return mapBorrow(updated)
    },

    archiveRecord: async id => {
      if (mock) {
        const updated = await request(`/api/oac/archive/volumes/${id}`, { method: 'PATCH' })
        return mapVolume(updated)
      }
      return mapVolume(await request(`/api/oac/archives/${id}/archive`, { method: 'POST' }))
    },

    registerArchiveVersion: async ({ id, note }) => {
      if (mock) {
        await request(`/api/oac/archive/volumes/${id}/versions`, {
          method: 'POST',
          body: { note }
        })
        return archiveDetail(id)
      }
      // 契约无独立版本登记接口：以变更说明提交元数据更新，题名/说明变更时才升版
      const current = await request(`/api/oac/archives/${id}`)
      await request(`/api/oac/archives/${id}`, {
        method: 'PUT',
        body: {
          title: current.title,
          description: current.description || undefined,
          changeNote: note
        }
      })
      return archiveDetail(id)
    }
  }
}
