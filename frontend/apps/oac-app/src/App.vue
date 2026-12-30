<script setup>
import { sidebar, toggleSidebar } from '../../../shared/design/sidebar.js'
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import AppHeader from './components/AppHeader.vue'
import HomeView from './components/HomeView.vue'
import AnnouncementView from './components/AnnouncementView.vue'
import DocumentView from './components/DocumentView.vue'
import MeetingView from './components/MeetingView.vue'
import ScheduleView from './components/ScheduleView.vue'
import TaskView from './components/TaskView.vue'
import ArchiveView from './components/ArchiveView.vue'
import KnowledgeView from './components/KnowledgeView.vue'
import AdminView from './components/AdminView.vue'
import { createApi, isMockEnabled, persistMockEnabled } from './api'
import {
  MEETING_ROOMS,
  NAV_GROUPS,
  PERSONAS,
  TASK_ACTIONS
} from './constants'
import {
  createPermissionSet,
  findPersona,
  granted,
  permissionSummary,
  personaByPermissions
} from './permissions'
import { addDays, todayISO, weekDates } from './format'
import { USERS } from './mock/data'

const props = defineProps({
  token: { type: String, default: '' },
  apiBase: { type: String, default: '' },
  tenantId: { type: String, default: '' },
  tenantName: { type: String, default: '' },
  userName: { type: String, default: '' },
  employeeId: { type: String, default: '' },
  permissions: { type: Array, default: () => [] },
  roles: { type: Array, default: () => [] },
  mock: { type: null, default: null }
})

const PAGE_META = {
  home: {
    kicker: 'COLLABORATION OVERVIEW',
    title: '协同首页',
    desc: '公告、待办、今日会议与我的任务统一呈现，进入协同办公即可完成信息确认与协作推进。'
  },
  announcements: {
    kicker: 'ANNOUNCEMENT CENTER',
    title: '公告中心',
    desc: '发布公司通知与制度公告，跟踪阅读情况与已读回执；撤回留痕，重要公告置顶呈现。'
  },
  documents: {
    kicker: 'DOCUMENT LIBRARY',
    title: '文档库',
    desc: '按目录沉淀制度、纪要与项目资料，支持版本管理、全文检索与全员/部门/私有权限标识。'
  },
  meetings: {
    kicker: 'MEETING & ROOM',
    title: '会议室与预约',
    desc: '按月查看会议日历，预约会议室并跟踪参会人回执；会议结束后在同一处记录并同步纪要。'
  },
  schedules: {
    kicker: 'MY CALENDAR',
    title: '日程',
    desc: '以周视图查看个人与团队日程，区分会议、评审、专注时间与外出，避免时间冲突。'
  },
  tasks: {
    kicker: 'TASK COLLABORATION',
    title: '任务',
    desc: '我的任务与团队任务按看板或列表呈现，支持状态流转、评论协作与截止时间跟踪。'
  },
  archive: {
    kicker: 'ARCHIVE MANAGEMENT',
    title: '档案管理',
    desc: '按档案分类管理案卷与卷内文件，跟踪保管期限与到期提醒，办理借阅申请、审批与归还并保留访问日志。'
  },
  knowledge: {
    kicker: 'KNOWLEDGE BASE',
    title: '知识库',
    desc: '按知识空间与分类沉淀制度、研发与交付经验，支持全文检索、版本历史、评论、附件元数据与发布审核。'
  },
  admin: {
    kicker: 'ADMINISTRATIVE SERVICES',
    title: '行政服务',
    desc: '用车申请与派车归还、办公用品领用与库存、食堂订餐、宿舍分配、行政费用申请与行政服务台统一办理，申请、审批与资源维护按权限分离。'
  }
}

function readParam(key) {
  if (typeof window === 'undefined') {
    return ''
  }
  try {
    return new URLSearchParams(window.location.search).get(key) || ''
  } catch {
    return ''
  }
}

function errorText(error, fallback) {
  return error?.message || fallback
}

const basePermissions = computed(() =>
  (Array.isArray(props.permissions) ? props.permissions : []).filter(Boolean))

const mockEnabled = ref(
  typeof props.mock === 'boolean' ? props.mock : isMockEnabled(Boolean(props.token)))

const personaLocked = basePermissions.value.some(item => item.startsWith('oac:'))
const personaKey = ref(
  personaLocked ? personaByPermissions(basePermissions.value).key : mockEnabled.value ? 'admin' : '')

const initialPersona = readParam('persona')
if (mockEnabled.value && PERSONAS.some(item => item.key === initialPersona)) {
  personaKey.value = initialPersona
}

const effectivePermissions = computed(() => {
  if (mockEnabled.value && personaKey.value) {
    return findPersona(personaKey.value).permissions
  }
  return basePermissions.value
})

const permissionSet = computed(() => createPermissionSet(effectivePermissions.value))
const canWrite = computed(() => permissionSummary(effectivePermissions.value))

const navGroups = computed(() =>
  NAV_GROUPS.map(group => ({
    ...group,
    tabs: group.tabs.filter(tab => granted(permissionSet.value, tab.permission))
  })).filter(group => group.tabs.length))

const allowedTabs = computed(() => navGroups.value.flatMap(group => group.tabs.map(tab => tab.key)))
// 任一页签可访问即不视为整体拒绝；无任何 oac:* 读权限时才展示 403 说明
const denied = computed(() => allowedTabs.value.length === 0)
const initialTab = readParam('tab')
const activeTab = ref(
  allowedTabs.value.includes(initialTab)
    ? initialTab
    : (allowedTabs.value.includes('home') ? 'home' : (allowedTabs.value[0] || 'home')))

const currentPage = computed(() => PAGE_META[activeTab.value] || PAGE_META.home)
const viewLabel = computed(() => {
  if (denied.value) {
    return ''
  }
  return mockEnabled.value && personaKey.value ? `${findPersona(personaKey.value).label}` : ''
})

const client = computed(() => createApi({
  token: props.token,
  apiBase: props.apiBase,
  mock: mockEnabled.value
}))

const home = reactive({ data: null, loading: false, error: '' })
const announcements = reactive({
  items: [], total: 0, page: 1, size: 8, loading: false, error: '',
  filters: { keyword: '', status: 'ALL', category: 'ALL' },
  selected: null, detailLoading: false, detailError: '',
  actionLoading: false, actionError: '', actionNotice: ''
})
const documents = reactive({
  folders: [], items: [], total: 0, loading: false, error: '',
  filters: { keyword: '', folderId: 'ALL', permission: '' },
  selected: null, detailLoading: false, detailError: '',
  actionLoading: false, actionError: '', actionNotice: ''
})
const meetings = reactive({
  items: [], month: (readParam('month') || todayISO().slice(0, 7)),
  selectedDate: readParam('date') || todayISO(),
  rooms: [],
  selected: null, loading: false, error: '', detailLoading: false, detailError: '',
  actionLoading: false, actionError: '', actionNotice: ''
})

// 真实模式下会议室以租户配置为准，演示模式沿用演示会议室
const roomOptions = computed(() =>
  (meetings.rooms.length ? meetings.rooms : MEETING_ROOMS))
const schedules = reactive({
  scope: readParam('scope') === 'team' ? 'team' : 'mine',
  weekAnchor: readParam('week') || todayISO(),
  items: [], loading: false, error: '',
  actionLoading: false, actionError: '', actionNotice: ''
})
const tasks = reactive({
  scope: readParam('scope') === 'team' ? 'team' : 'mine',
  view: readParam('view') === 'list' ? 'list' : 'board',
  filters: { status: 'ALL', keyword: '' },
  items: [], loading: false, error: '',
  selected: null, detailLoading: false, detailError: '',
  actionLoading: false, actionError: '', actionNotice: ''
})
const archive = reactive({
  categories: [], items: [], total: 0, loading: false, error: '',
  filters: {
    keyword: '',
    categoryId: 'ALL',
    retention: 'ALL',
    retentionStatus: 'ALL',
    status: 'ALL'
  },
  selected: null, detailLoading: false, detailError: '',
  borrows: [], borrowFilter: 'ALL', borrowsLoading: false, borrowsError: '',
  actionLoading: false, actionError: '', actionNotice: ''
})
const knowledge = reactive({
  spaces: [], items: [], total: 0, loading: false, error: '',
  filters: {
    keyword: '',
    spaceId: 'ALL',
    categoryId: 'ALL',
    status: 'ALL',
    visibility: 'ALL',
    sort: 'updated'
  },
  selected: null, detailLoading: false, detailError: '',
  actionLoading: false, actionError: '', actionNotice: ''
})

// 参会人候选：演示模式取演示通讯录，真实模式从已加载会议中聚合去重
const people = computed(() => {
  if (mockEnabled.value) {
    return USERS
  }
  const map = new Map()
  if (props.userName) {
    map.set(props.employeeId || props.userName, {
      id: props.employeeId || props.userName,
      name: props.userName,
      department: props.tenantName || ''
    })
  }
  meetings.items.forEach(item => {
    (item.participants || []).forEach(person => {
      if (!map.has(person.id)) {
        map.set(person.id, person)
      }
    })
  })
  return Array.from(map.values())
})

const toast = ref('')
let toastTimer = null

function showToast(text) {
  toast.value = text
  clearTimeout(toastTimer)
  toastTimer = setTimeout(() => {
    toast.value = ''
  }, 3600)
}

function clearActionState(block) {
  block.actionError = ''
  block.actionNotice = ''
}

function monthRange(month) {
  const [year, value] = String(month).split('-').map(Number)
  const start = `${year}-${String(value).padStart(2, '0')}-01`
  const lastDay = new Date(year, value, 0).getDate()
  return { from: start, to: `${year}-${String(value).padStart(2, '0')}-${lastDay}` }
}

async function loadHome() {
  home.loading = true
  home.error = ''
  try {
    home.data = await client.value.overview()
  } catch (error) {
    home.data = null
    home.error = errorText(error, '协同首页加载失败')
  } finally {
    home.loading = false
  }
}

async function selectAnnouncement(id) {
  if (!id) {
    announcements.selected = null
    return
  }
  announcements.detailLoading = true
  announcements.detailError = ''
  try {
    announcements.selected = await client.value.announcement(id)
  } catch (error) {
    announcements.selected = null
    announcements.detailError = errorText(error, '公告详情加载失败')
  } finally {
    announcements.detailLoading = false
  }
}

async function loadAnnouncements(page = announcements.page, selectId = '') {
  announcements.loading = true
  announcements.error = ''
  clearActionState(announcements)
  try {
    const data = await client.value.announcements({
      ...announcements.filters,
      page,
      size: announcements.size
    })
    announcements.items = data.items
    announcements.total = data.total
    announcements.page = data.page
    const target = selectId
      || (announcements.selected && data.items.some(item => item.id === announcements.selected.id)
        ? announcements.selected.id
        : data.items[0]?.id)
    if (target) {
      await selectAnnouncement(target)
    } else {
      announcements.selected = null
    }
  } catch (error) {
    announcements.items = []
    announcements.total = 0
    announcements.selected = null
    announcements.error = errorText(error, '公告列表加载失败')
  } finally {
    announcements.loading = false
  }
}

async function selectDocument(id) {
  if (!id) {
    documents.selected = null
    return
  }
  documents.detailLoading = true
  documents.detailError = ''
  try {
    documents.selected = await client.value.document(id)
  } catch (error) {
    documents.selected = null
    documents.detailError = errorText(error, '文档详情加载失败')
  } finally {
    documents.detailLoading = false
  }
}

async function loadDocuments(selectId = '') {
  documents.loading = true
  documents.error = ''
  clearActionState(documents)
  try {
    const [folders, data] = await Promise.all([
      client.value.folders(),
      client.value.documents({ ...documents.filters, page: 1, size: 100 })
    ])
    documents.folders = folders
    documents.items = data.items
    documents.total = data.total
    const target = selectId
      || (documents.selected && data.items.some(item => item.id === documents.selected.id)
        ? documents.selected.id
        : data.items[0]?.id)
    if (target) {
      await selectDocument(target)
    } else {
      documents.selected = null
    }
  } catch (error) {
    documents.items = []
    documents.total = 0
    documents.selected = null
    documents.error = errorText(error, '文档库加载失败')
  } finally {
    documents.loading = false
  }
}

async function selectMeeting(id) {
  if (!id) {
    meetings.selected = null
    return
  }
  meetings.detailLoading = true
  meetings.detailError = ''
  try {
    const detail = await client.value.meeting(id)
    meetings.selected = detail
    if (detail?.startAt) {
      meetings.selectedDate = String(detail.startAt).slice(0, 10)
      meetings.month = meetings.selectedDate.slice(0, 7)
    }
  } catch (error) {
    meetings.selected = null
    meetings.detailError = errorText(error, '会议详情加载失败')
  } finally {
    meetings.detailLoading = false
  }
}

async function loadMeetings(selectId = '') {
  meetings.loading = true
  meetings.error = ''
  clearActionState(meetings)
  try {
    const range = monthRange(meetings.month)
    const [rooms, data] = await Promise.all([
      client.value.meetingRooms(),
      client.value.meetings(range)
    ])
    meetings.rooms = rooms || []
    meetings.items = data.items
    if (selectId) {
      await selectMeeting(selectId)
      return
    }
    const stillThere = meetings.selected
      && data.items.some(item => item.id === meetings.selected.id)
    if (stillThere) {
      return
    }
    const onDay = data.items.find(item => String(item.startAt).slice(0, 10) === meetings.selectedDate)
    if (onDay) {
      await selectMeeting(onDay.id)
    } else {
      meetings.selected = null
    }
  } catch (error) {
    meetings.items = []
    meetings.selected = null
    meetings.error = errorText(error, '会议日历加载失败')
  } finally {
    meetings.loading = false
  }
}

async function loadSchedules() {
  schedules.loading = true
  schedules.error = ''
  clearActionState(schedules)
  try {
    const days = weekDates(schedules.weekAnchor)
    const data = await client.value.schedules({
      scope: schedules.scope,
      from: days[0],
      to: days[6]
    })
    schedules.items = data.items
  } catch (error) {
    schedules.items = []
    schedules.error = errorText(error, '日程加载失败')
  } finally {
    schedules.loading = false
  }
}

async function selectTask(id) {
  if (!id) {
    tasks.selected = null
    return
  }
  tasks.detailLoading = true
  tasks.detailError = ''
  try {
    tasks.selected = await client.value.task(id)
  } catch (error) {
    tasks.selected = null
    tasks.detailError = errorText(error, '任务详情加载失败')
  } finally {
    tasks.detailLoading = false
  }
}

async function loadTasks(selectId = '') {
  tasks.loading = true
  tasks.error = ''
  clearActionState(tasks)
  try {
    const data = await client.value.tasks({
      scope: tasks.scope,
      status: tasks.filters.status,
      keyword: tasks.filters.keyword
    })
    tasks.items = data.items
    if (selectId) {
      await selectTask(selectId)
    } else if (tasks.selected && !data.items.some(item => item.id === tasks.selected.id)) {
      tasks.selected = null
    }
  } catch (error) {
    tasks.items = []
    tasks.selected = null
    tasks.error = errorText(error, '任务加载失败')
  } finally {
    tasks.loading = false
  }
}

async function selectArchive(id) {
  if (!id) {
    archive.selected = null
    return
  }
  archive.detailLoading = true
  archive.detailError = ''
  try {
    archive.selected = await client.value.archive(id)
  } catch (error) {
    archive.selected = null
    archive.detailError = errorText(error, '案卷详情加载失败')
  } finally {
    archive.detailLoading = false
  }
}

async function loadArchiveBorrows(status = archive.borrowFilter) {
  archive.borrowFilter = status
  archive.borrowsLoading = true
  archive.borrowsError = ''
  try {
    const data = await client.value.archiveBorrows({ status })
    archive.borrows = data.items
  } catch (error) {
    archive.borrows = []
    archive.borrowsError = errorText(error, '借阅台账加载失败')
  } finally {
    archive.borrowsLoading = false
  }
}

async function loadArchive(selectId = '') {
  archive.loading = true
  archive.error = ''
  clearActionState(archive)
  try {
    const [categories, data] = await Promise.all([
      client.value.archiveCategories(),
      client.value.archives({ ...archive.filters, page: 1, size: 100 })
    ])
    archive.categories = categories
    archive.items = data.items
    archive.total = data.total
    await loadArchiveBorrows(archive.borrowFilter)
    const target = selectId
      || (archive.selected && data.items.some(item => item.id === archive.selected.id)
        ? archive.selected.id
        : data.items[0]?.id)
    if (target) {
      await selectArchive(target)
    } else {
      archive.selected = null
    }
  } catch (error) {
    archive.items = []
    archive.total = 0
    archive.selected = null
    archive.error = errorText(error, '档案列表加载失败')
  } finally {
    archive.loading = false
  }
}

function searchArchives(filters) {
  archive.filters = { ...filters }
  loadArchive()
}

async function applyArchiveBorrow(payload) {
  archive.actionLoading = true
  clearActionState(archive)
  try {
    const created = await client.value.createArchiveBorrow(payload)
    await loadArchiveBorrows(archive.borrowFilter)
    await selectArchive(archive.selected?.id)
    archive.actionNotice = `借阅申请 ${created.code || created.volumeTitle} 已提交，等待档案管理员审批`
    showToast(archive.actionNotice)
  } catch (error) {
    archive.actionError = errorText(error, '借阅申请提交失败')
  } finally {
    archive.actionLoading = false
  }
}

async function reviewArchiveBorrow({ id, approved, comment }) {
  archive.actionLoading = true
  clearActionState(archive)
  try {
    const updated = await client.value.reviewArchiveBorrow({ id, approved, comment })
    await loadArchiveBorrows(archive.borrowFilter)
    await selectArchive(archive.selected?.id)
    archive.actionNotice = updated.status === 'APPROVED'
      ? `借阅申请 ${updated.code || updated.volumeTitle} 已通过，应于 ${updated.dueAt} 前归还`
      : `借阅申请 ${updated.code || updated.volumeTitle} 已驳回`
    showToast(archive.actionNotice)
  } catch (error) {
    archive.actionError = errorText(error, '借阅审批失败')
  } finally {
    archive.actionLoading = false
  }
}

async function returnArchiveBorrow(id) {
  archive.actionLoading = true
  clearActionState(archive)
  try {
    const updated = await client.value.returnArchiveBorrow(id)
    await loadArchiveBorrows(archive.borrowFilter)
    await selectArchive(archive.selected?.id)
    archive.actionNotice = `借阅记录 ${updated.code || updated.volumeTitle} 已登记归还，访问日志已留痕`
    showToast(archive.actionNotice)
  } catch (error) {
    archive.actionError = errorText(error, '归还登记失败')
  } finally {
    archive.actionLoading = false
  }
}

async function registerArchiveVersion({ id, note }) {
  archive.actionLoading = true
  clearActionState(archive)
  try {
    const updated = await client.value.registerArchiveVersion({ id, note })
    archive.selected = updated
    await loadArchive(id)
    archive.actionNotice = `案卷已登记新版本 ${updated.versions?.[0]?.version || ''}，访问日志已留痕`
    showToast(archive.actionNotice)
  } catch (error) {
    archive.actionError = errorText(error, '案卷版本登记失败')
  } finally {
    archive.actionLoading = false
  }
}

async function archiveArchiveRecord(id) {
  archive.actionLoading = true
  clearActionState(archive)
  try {
    const updated = await client.value.archiveRecord(id)
    await loadArchive(id)
    archive.actionNotice = `档案 ${updated.code || updated.id} 已归档，保管期至 ${updated.retentionEndAt || '按保管年限'}`
    showToast(archive.actionNotice)
  } catch (error) {
    archive.actionError = errorText(error, '档案归档失败')
  } finally {
    archive.actionLoading = false
  }
}

async function selectKnowledge(id) {
  if (!id) {
    knowledge.selected = null
    return
  }
  knowledge.detailLoading = true
  knowledge.detailError = ''
  try {
    knowledge.selected = await client.value.knowledgeArticle(id)
  } catch (error) {
    knowledge.selected = null
    knowledge.detailError = errorText(error, '文章详情加载失败')
  } finally {
    knowledge.detailLoading = false
  }
}

async function loadKnowledge(selectId = '') {
  knowledge.loading = true
  knowledge.error = ''
  clearActionState(knowledge)
  try {
    const [spaces, data] = await Promise.all([
      client.value.knowledgeSpaces(),
      client.value.knowledgeArticles({ ...knowledge.filters, page: 1, size: 100 })
    ])
    knowledge.spaces = spaces
    knowledge.items = data.items
    knowledge.total = data.total
    const target = selectId
      || (knowledge.selected && data.items.some(item => item.id === knowledge.selected.id)
        ? knowledge.selected.id
        : data.items[0]?.id)
    if (target) {
      await selectKnowledge(target)
    } else {
      knowledge.selected = null
    }
  } catch (error) {
    knowledge.items = []
    knowledge.total = 0
    knowledge.selected = null
    knowledge.error = errorText(error, '知识库加载失败')
  } finally {
    knowledge.loading = false
  }
}

function searchKnowledge(filters) {
  knowledge.filters = { ...filters }
  loadKnowledge()
}

async function createKnowledgeArticle(payload) {
  knowledge.actionLoading = true
  clearActionState(knowledge)
  try {
    const created = await client.value.createKnowledgeArticle(payload)
    await loadKnowledge(created.id)
    knowledge.actionNotice = `文章「${created.title}」已保存为草稿，提交审核后可发布`
    showToast(knowledge.actionNotice)
  } catch (error) {
    knowledge.actionError = errorText(error, '文章创建失败')
  } finally {
    knowledge.actionLoading = false
  }
}

async function updateKnowledgeArticle(payload) {
  knowledge.actionLoading = true
  clearActionState(knowledge)
  try {
    const updated = await client.value.updateKnowledgeArticle(payload.id, payload)
    await loadKnowledge(updated.id)
    knowledge.actionNotice = `已保存 ${updated.version}，文章回到草稿状态，需重新提交审核`
    showToast(knowledge.actionNotice)
  } catch (error) {
    knowledge.actionError = errorText(error, '文章保存失败')
  } finally {
    knowledge.actionLoading = false
  }
}

async function submitKnowledgeReview(id) {
  knowledge.actionLoading = true
  clearActionState(knowledge)
  try {
    const updated = await client.value.submitKnowledgeArticle(id)
    knowledge.selected = updated
    await loadKnowledge(id)
    knowledge.actionNotice = '文章已提交审核，审核通过后按可见性范围发布'
    showToast(knowledge.actionNotice)
  } catch (error) {
    knowledge.actionError = errorText(error, '提交审核失败')
  } finally {
    knowledge.actionLoading = false
  }
}

async function reviewKnowledgeArticle({ id, approved, comment }) {
  knowledge.actionLoading = true
  clearActionState(knowledge)
  try {
    const updated = await client.value.reviewKnowledgeArticle({ id, approved, comment })
    knowledge.selected = updated
    await loadKnowledge(id)
    knowledge.actionNotice = approved
      ? `文章「${updated.title}」已审核通过并发布`
      : `文章「${updated.title}」已驳回，作者可修改后重新提交`
    showToast(knowledge.actionNotice)
  } catch (error) {
    knowledge.actionError = errorText(error, '文章审核失败')
  } finally {
    knowledge.actionLoading = false
  }
}

async function addKnowledgeComment({ id, content }) {
  knowledge.actionLoading = true
  clearActionState(knowledge)
  try {
    knowledge.selected = await client.value.addKnowledgeComment({ id, content })
    await loadKnowledge(id)
    knowledge.actionNotice = '评论已发布'
    showToast(knowledge.actionNotice)
  } catch (error) {
    knowledge.actionError = errorText(error, '评论发布失败')
  } finally {
    knowledge.actionLoading = false
  }
}

function loadTab(key, targetId = '') {
  if (key === 'home') {
    return loadHome()
  }
  if (key === 'announcements') {
    return loadAnnouncements(1, targetId)
  }
  if (key === 'documents') {
    return loadDocuments(targetId)
  }
  if (key === 'meetings') {
    return loadMeetings(targetId)
  }
  if (key === 'schedules') {
    return loadSchedules()
  }
  if (key === 'tasks') {
    return loadTasks(targetId)
  }
  if (key === 'archive') {
    return loadArchive(targetId)
  }
  if (key === 'knowledge') {
    return loadKnowledge(targetId)
  }
  return Promise.resolve()
}

function switchTab(key) {
  if (!allowedTabs.value.includes(key) || key === activeTab.value) {
    return
  }
  activeTab.value = key
  loadTab(key)
}

async function openFromHome({ tab, id }) {
  if (!allowedTabs.value.includes(tab)) {
    return
  }
  activeTab.value = tab
  await loadTab(tab, id)
}

function refreshCurrent() {
  if (denied.value) {
    return
  }
  loadTab(activeTab.value)
}

function searchAnnouncements(filters) {
  announcements.filters = { ...filters }
  loadAnnouncements(1)
}

function changeAnnouncementPage(page) {
  loadAnnouncements(page)
}

async function publishAnnouncement(payload) {
  announcements.actionLoading = true
  clearActionState(announcements)
  try {
    const created = await client.value.createAnnouncement(payload)
    await loadAnnouncements(1, created.id)
    announcements.actionNotice = payload.publish
      ? `公告「${created.title}」已发布，成员阅读后自动回执`
      : `公告「${created.title}」已存为草稿，可在列表中继续发布`
    showToast(announcements.actionNotice)
    if (activeTab.value === 'home') {
      loadHome()
    }
  } catch (error) {
    announcements.actionError = errorText(error, '公告发布失败')
  } finally {
    announcements.actionLoading = false
  }
}

async function withdrawAnnouncement(id) {
  announcements.actionLoading = true
  clearActionState(announcements)
  try {
    const updated = await client.value.withdrawAnnouncement(id)
    announcements.selected = updated
    await loadAnnouncements(announcements.page, id)
    announcements.actionNotice = '公告已撤回，已阅读成员仍保留回执记录'
    showToast(announcements.actionNotice)
  } catch (error) {
    announcements.actionError = errorText(error, '公告撤回失败')
  } finally {
    announcements.actionLoading = false
  }
}

async function markAnnouncementRead(id) {
  clearActionState(announcements)
  try {
    const updated = await client.value.markAnnouncementRead(id)
    announcements.selected = updated
    announcements.actionNotice = '已记录阅读回执'
    loadHome()
  } catch (error) {
    announcements.actionError = errorText(error, '回执记录失败')
  }
}

function searchDocuments(filters) {
  documents.filters = { ...filters }
  loadDocuments()
}

async function createDocument(payload) {
  documents.actionLoading = true
  clearActionState(documents)
  try {
    const created = await client.value.createDocument(payload)
    await loadDocuments(created.id)
    documents.actionNotice = `文档「${created.name}」已创建，版本 ${created.version}`
    showToast(documents.actionNotice)
  } catch (error) {
    documents.actionError = errorText(error, '文档创建失败')
  } finally {
    documents.actionLoading = false
  }
}

async function uploadDocumentVersion({ id, note }) {
  documents.actionLoading = true
  clearActionState(documents)
  try {
    const updated = await client.value.uploadDocumentVersion(id, { note })
    documents.selected = updated
    await loadDocuments(id)
    documents.actionNotice = `已上传版本 ${updated.version}`
    showToast(documents.actionNotice)
  } catch (error) {
    documents.actionError = errorText(error, '版本上传失败')
  } finally {
    documents.actionLoading = false
  }
}

function changeMeetingMonth(offset) {
  const [year, month] = meetings.month.split('-').map(Number)
  const date = new Date(year, month - 1 + offset, 1)
  meetings.month = `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}`
  loadMeetings()
}

function changeMeetingDate(date) {
  meetings.selectedDate = date
  meetings.month = date.slice(0, 7)
  loadMeetings()
}

async function bookMeeting(payload) {
  meetings.actionLoading = true
  clearActionState(meetings)
  try {
    const created = await client.value.createMeeting(payload)
    meetings.month = String(created.startAt).slice(0, 7)
    meetings.selectedDate = String(created.startAt).slice(0, 10)
    await loadMeetings(created.id)
    meetings.actionNotice = '会议已预约，参会人将收到待回复提醒'
    showToast(meetings.actionNotice)
  } catch (error) {
    meetings.actionError = errorText(error, '会议预约失败')
  } finally {
    meetings.actionLoading = false
  }
}

async function saveMeetingMinutes({ id, minutes }) {
  meetings.actionLoading = true
  clearActionState(meetings)
  try {
    const updated = await client.value.saveMeetingMinutes(id, minutes)
    meetings.selected = updated
    await loadMeetings(id)
    meetings.actionNotice = '会议纪要已保存并同步参会人'
    showToast(meetings.actionNotice)
  } catch (error) {
    meetings.actionError = errorText(error, '会议纪要保存失败')
  } finally {
    meetings.actionLoading = false
  }
}

function changeScheduleScope(scope) {
  if (scope === schedules.scope) {
    return
  }
  schedules.scope = scope
  loadSchedules()
}

function changeScheduleWeek(offset) {
  schedules.weekAnchor = offset === 0
    ? todayISO()
    : addDays(schedules.weekAnchor || todayISO(), offset * 7)
  loadSchedules()
}

async function createSchedule(payload) {
  schedules.actionLoading = true
  clearActionState(schedules)
  try {
    await client.value.createSchedule(payload)
    schedules.weekAnchor = payload.date
    await loadSchedules()
    schedules.actionNotice = '日程已创建'
    showToast(schedules.actionNotice)
  } catch (error) {
    schedules.actionError = errorText(error, '日程创建失败')
  } finally {
    schedules.actionLoading = false
  }
}

function changeTaskScope(scope) {
  if (scope === tasks.scope) {
    return
  }
  tasks.scope = scope
  loadTasks()
}

function changeTaskView(view) {
  tasks.view = view
}

function searchTasks(filters) {
  tasks.filters = { ...filters }
  loadTasks()
}

async function changeTaskStatus({ id, action }) {
  tasks.actionLoading = true
  clearActionState(tasks)
  try {
    const updated = await client.value.changeTaskStatus(id, action)
    tasks.selected = updated
    await loadTasks()
    const label = TASK_ACTIONS.find(item => item.value === action)?.label || '状态更新'
    tasks.actionNotice = `任务已${label}`
    showToast(tasks.actionNotice)
  } catch (error) {
    tasks.actionError = errorText(error, '任务状态更新失败')
  } finally {
    tasks.actionLoading = false
  }
}

async function addTaskComment({ id, content }) {
  tasks.actionLoading = true
  clearActionState(tasks)
  try {
    tasks.selected = await client.value.addTaskComment(id, content)
    await loadTasks()
    tasks.actionNotice = '评论已发布'
    showToast(tasks.actionNotice)
  } catch (error) {
    tasks.actionError = errorText(error, '评论发布失败')
  } finally {
    tasks.actionLoading = false
  }
}

async function createTask(payload) {
  tasks.actionLoading = true
  clearActionState(tasks)
  try {
    const created = await client.value.createTask(payload)
    await loadTasks(created.id)
    tasks.actionNotice = `任务 ${created.code} 已创建`
    showToast(tasks.actionNotice)
  } catch (error) {
    tasks.actionError = errorText(error, '任务创建失败')
  } finally {
    tasks.actionLoading = false
  }
}

function resetState() {
  home.data = null
  home.error = ''
  announcements.items = []
  announcements.total = 0
  announcements.page = 1
  announcements.selected = null
  announcements.error = ''
  documents.folders = []
  documents.items = []
  documents.total = 0
  documents.selected = null
  documents.error = ''
  meetings.items = []
  meetings.selected = null
  meetings.error = ''
  schedules.items = []
  schedules.error = ''
  tasks.items = []
  tasks.selected = null
  tasks.error = ''
  archive.categories = []
  archive.items = []
  archive.total = 0
  archive.selected = null
  archive.error = ''
  archive.borrows = []
  archive.borrowsError = ''
  knowledge.spaces = []
  knowledge.items = []
  knowledge.total = 0
  knowledge.selected = null
  knowledge.error = ''
}

async function toggleMock() {
  mockEnabled.value = !mockEnabled.value
  persistMockEnabled(mockEnabled.value)
  resetState()
  if (!allowedTabs.value.includes(activeTab.value)) {
    activeTab.value = allowedTabs.value[0] || 'home'
  }
  if (denied.value) {
    return
  }
  await loadTab(activeTab.value)
  showToast(mockEnabled.value
    ? '已切换到演示数据'
    : '已切换到真实接口 /api/oac/**，请确认网关与协同服务已就绪')
}

async function changePersona(key) {
  personaKey.value = key
  resetState()
  if (!allowedTabs.value.includes(activeTab.value)) {
    activeTab.value = allowedTabs.value[0] || 'home'
  }
  await loadTab(activeTab.value)
  showToast(`已切换到「${findPersona(key).label}」（演示）`)
}

const initialSelection = {
  announcement: readParam('announcement'),
  document: readParam('document'),
  meeting: readParam('meeting'),
  task: readParam('task'),
  archive: readParam('archive'),
  knowledge: readParam('knowledge')
}

onMounted(async () => {
  if (denied.value) {
    return
  }
  if (activeTab.value === 'home') {
    await loadHome()
    return
  }
  const target = initialSelection[activeTab.value.replace(/s$/, '')] || ''
  await loadTab(activeTab.value, target)
})

onBeforeUnmount(() => {
  clearTimeout(toastTimer)
})
</script>

<template>
  <div class="oac-app">
    <AppHeader
      :tenant-name="tenantName"
      :user-name="userName"
      :mock="mockEnabled"
      :persona="personaKey || 'admin'"
      :view-label="viewLabel"
      :show-persona="mockEnabled && !denied"
      :unread="home.data?.stats?.unreadAnnouncements || 0"
      @toggle-mock="toggleMock"
      @persona-change="changePersona"
    />

    <div v-if="denied" class="oac-main oac-denied">
      <div class="oac-card">
        <span class="oac-kicker">ACCESS DENIED</span>
        <h2>无协同办公访问权限</h2>
        <p class="oac-muted">
          当前账号未获得协同办公任一页签的读权限。查看公告、文档、会议、日程与任务需
          <code>oac:read</code>；查看档案管理需 <code>oac:archive:read</code>；
          查看知识库需 <code>oac:knowledge:read</code>；进入行政服务需
          <code>oac:admin:read</code>（可由 <code>oac:admin:*</code> 通配授予）。
          请联系租户管理员在角色中授予丰麟云协同·协同办公权限。
        </p>
        <button class="oac-btn primary" type="button" @click="refreshCurrent">重新检查权限</button>
      </div>
    </div>

    <div v-else class="oac-shell">
      <aside class="oac-side" aria-label="协同办公导航" :class="{ 'fl-side--collapsed': sidebar.collapsed }">
        <button
          class="fl-side__toggle"
          type="button"
          :aria-expanded="String(!sidebar.collapsed)"
          :aria-label="sidebar.collapsed ? '展开侧栏' : '折叠侧栏'"
          :title="sidebar.collapsed ? '展开侧栏' : '折叠侧栏'"
          @click="toggleSidebar"
        >
          <span aria-hidden="true">{{ sidebar.collapsed ? '»' : '«' }}</span>
          <span v-if="!sidebar.collapsed">收起</span>
        </button>

        <div v-for="group in navGroups" :key="group.key" class="oac-nav-group">
          <span class="oac-nav-label">{{ group.label }}</span>
          <button
            v-for="tab in group.tabs"
            :key="tab.key"
            class="oac-nav-item"
            :class="{ active: activeTab === tab.key }"
            type="button"
            @click="switchTab(tab.key)"
          >
            <span class="oac-nav-icon" aria-hidden="true">{{ tab.icon }}</span>
            {{ tab.label }}
          </button>
        </div>
        <div class="oac-side-foot">
          <strong>协同办公 · 微应用</strong>
          租户 {{ tenantName || '—' }}<br />
          权限 {{ effectivePermissions.length }} 项 · {{ mockEnabled ? '演示数据' : '真实接口' }}
        </div>
      </aside>

      <main class="oac-main">
        <header class="oac-page-head">
          <div>
            <div class="oac-page-title">
              <span class="oac-kicker">{{ currentPage.kicker }}</span>
              <h1>{{ currentPage.title }}</h1>
            </div>
            <p class="oac-page-desc">{{ currentPage.desc }}</p>
          </div>
          <div class="oac-page-actions">
            <span class="oac-muted oac-page-date">{{ todayISO() }} · 租户级隔离</span>
            <button class="oac-btn small" type="button" @click="refreshCurrent">刷新</button>
          </div>
        </header>

        <HomeView
          v-if="activeTab === 'home'"
          :overview="home.data"
          :loading="home.loading"
          :error="home.error"
          :user-name="userName"
          :can-write="canWrite"
          @retry="loadHome"
          @navigate="switchTab"
          @open="openFromHome"
        />

        <AnnouncementView
          v-else-if="activeTab === 'announcements'"
          :items="announcements.items"
          :total="announcements.total"
          :page="announcements.page"
          :size="announcements.size"
          :loading="announcements.loading"
          :error="announcements.error"
          :filters="announcements.filters"
          :selected="announcements.selected"
          :detail-loading="announcements.detailLoading"
          :detail-error="announcements.detailError"
          :can-write="canWrite.announcement"
          :action-loading="announcements.actionLoading"
          :action-error="announcements.actionError"
          :action-notice="announcements.actionNotice"
          :user-name="userName"
          @search="searchAnnouncements"
          @select="selectAnnouncement"
          @page-change="changeAnnouncementPage"
          @retry="loadAnnouncements(announcements.page)"
          @publish="publishAnnouncement"
          @withdraw="withdrawAnnouncement"
          @mark-read="markAnnouncementRead"
        />

        <DocumentView
          v-else-if="activeTab === 'documents'"
          :folders="documents.folders"
          :items="documents.items"
          :total="documents.total"
          :loading="documents.loading"
          :error="documents.error"
          :filters="documents.filters"
          :selected="documents.selected"
          :detail-loading="documents.detailLoading"
          :detail-error="documents.detailError"
          :can-write="canWrite.document"
          :action-loading="documents.actionLoading"
          :action-error="documents.actionError"
          :action-notice="documents.actionNotice"
          @search="searchDocuments"
          @select="selectDocument"
          @retry="loadDocuments()"
          @create="createDocument"
          @upload-version="uploadDocumentVersion"
        />

        <MeetingView
          v-else-if="activeTab === 'meetings'"
          :meetings="meetings.items"
          :month="meetings.month"
          :selected-date="meetings.selectedDate"
          :selected="meetings.selected"
          :loading="meetings.loading"
          :error="meetings.error"
          :detail-loading="meetings.detailLoading"
          :detail-error="meetings.detailError"
          :can-write="canWrite.meeting"
          :action-loading="meetings.actionLoading"
          :action-error="meetings.actionError"
          :action-notice="meetings.actionNotice"
          :rooms="roomOptions"
          :users="people"
          @month-change="changeMeetingMonth"
          @date-change="changeMeetingDate"
          @select="selectMeeting"
          @book="bookMeeting"
          @save-minutes="saveMeetingMinutes"
          @retry="loadMeetings()"
        />

        <ScheduleView
          v-else-if="activeTab === 'schedules'"
          :scope="schedules.scope"
          :week-anchor="schedules.weekAnchor"
          :schedules="schedules.items"
          :loading="schedules.loading"
          :error="schedules.error"
          :can-write="canWrite.meeting"
          :action-loading="schedules.actionLoading"
          :action-error="schedules.actionError"
          :action-notice="schedules.actionNotice"
          @scope-change="changeScheduleScope"
          @week-change="changeScheduleWeek"
          @create="createSchedule"
          @retry="loadSchedules"
        />

        <TaskView
          v-else-if="activeTab === 'tasks'"
          :scope="tasks.scope"
          :view="tasks.view"
          :items="tasks.items"
          :filters="tasks.filters"
          :selected="tasks.selected"
          :loading="tasks.loading"
          :error="tasks.error"
          :detail-loading="tasks.detailLoading"
          :detail-error="tasks.detailError"
          :can-write="canWrite.task"
          :action-loading="tasks.actionLoading"
          :action-error="tasks.actionError"
          :action-notice="tasks.actionNotice"
          @scope-change="changeTaskScope"
          @view-change="changeTaskView"
          @select="selectTask"
          @status-change="changeTaskStatus"
          @comment="addTaskComment"
          @create="createTask"
          @search="searchTasks"
          @retry="loadTasks()"
          @close="tasks.selected = null"
        />

        <ArchiveView
          v-else-if="activeTab === 'archive'"
          :categories="archive.categories"
          :items="archive.items"
          :total="archive.total"
          :loading="archive.loading"
          :error="archive.error"
          :filters="archive.filters"
          :selected="archive.selected"
          :detail-loading="archive.detailLoading"
          :detail-error="archive.detailError"
          :borrows="archive.borrows"
          :borrow-filter="archive.borrowFilter"
          :borrows-loading="archive.borrowsLoading"
          :borrows-error="archive.borrowsError"
          :can-write="canWrite.archiveWrite"
          :can-approve="canWrite.archiveApprove"
          :user-id="employeeId"
          :action-loading="archive.actionLoading"
          :action-error="archive.actionError"
          :action-notice="archive.actionNotice"
          @search="searchArchives"
          @select="selectArchive"
          @retry="loadArchive()"
          @reload-borrows="loadArchiveBorrows"
          @apply-borrow="applyArchiveBorrow"
          @review-borrow="reviewArchiveBorrow"
          @return-borrow="returnArchiveBorrow"
          @register-version="registerArchiveVersion"
          @archive-record="archiveArchiveRecord"
        />

        <KnowledgeView
          v-else-if="activeTab === 'knowledge'"
          :spaces="knowledge.spaces"
          :items="knowledge.items"
          :total="knowledge.total"
          :loading="knowledge.loading"
          :error="knowledge.error"
          :filters="knowledge.filters"
          :selected="knowledge.selected"
          :detail-loading="knowledge.detailLoading"
          :detail-error="knowledge.detailError"
          :can-write="canWrite.knowledgeWrite"
          :can-review="canWrite.knowledgeReview"
          :action-loading="knowledge.actionLoading"
          :action-error="knowledge.actionError"
          :action-notice="knowledge.actionNotice"
          @search="searchKnowledge"
          @select="selectKnowledge"
          @retry="loadKnowledge()"
          @create="createKnowledgeArticle"
          @update="updateKnowledgeArticle"
          @submit-review="submitKnowledgeReview"
          @review="reviewKnowledgeArticle"
          @comment="addKnowledgeComment"
        />

        <AdminView
          v-else-if="activeTab === 'admin'"
          :client="client"
          :permissions="effectivePermissions"
          :user-name="userName"
          :employee-id="employeeId"
          @notify="showToast"
        />
      </main>
    </div>

    <div v-if="toast" class="oac-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
