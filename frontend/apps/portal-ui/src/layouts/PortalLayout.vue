<script setup lang="ts">
/**
 * 门户壳层：左侧业务域导航 + 顶栏面包屑/菜单搜索 + 内容区，对齐参考站布局。
 * 导航项仍按后端权限码收敛，实时站内信、改密、退出等原有能力保持不变。
 */
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch, type Component } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElNotification } from 'element-plus'
import {
  ArrowDown,
  Aim,
  AlarmClock,
  Bell,
  Box,
  Briefcase,
  Calendar,
  ChatDotRound,
  Clock,
  Cpu,
  DataAnalysis,
  Document,
  Expand,
  Finished,
  Flag,
  Fold,
  Grid,
  Menu,
  Money,
  Promotion,
  Reading,
  Search,
  Service,
  Share,
  Stamp,
  Tickets,
  TrendCharts,
  User,
  UserFilled,
  VideoCamera,
  Warning,
} from '@element-plus/icons-vue'
import { useAuthStore } from '@/stores/auth'
import { authApi } from '@fenglin/api-client'
import { useStationMessageSocket } from '@fenglin/ui-admin'

interface NavItem {
  path: string
  title: string
  icon: Component
  perm: string | string[]
}

interface NavGroup {
  key: string
  label: string
  icon: Component
  items: NavItem[]
}

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const permissionVisible = ref(false)
const passwordVisible = ref(false)
const passwordSaving = ref(false)
const passwordForm = ref({ oldPassword: '', newPassword: '', confirmPassword: '' })

const collapsed = ref(false)
const mobileOpen = ref(false)
const menuQuery = ref('')
const menuFocused = ref(false)
const menuInput = ref<HTMLInputElement | null>(null)
const sidebarNav = ref<HTMLElement | null>(null)

// 员工门户站内信实时通道：与管理端共用票据与 /ws/messages，登出或卸载时自动断开
useStationMessageSocket({
  userId: () => auth.userId,
  clientType: 'PORTAL',
  onMessage: (payload) => {
    const title = typeof payload.title === 'string' ? payload.title : ''
    const content = typeof payload.content === 'string' ? payload.content : ''
    ElNotification({
      title: title || '新站内信',
      message: content || title || '您有一条新消息',
      type: 'info',
      duration: 6000,
    })
  },
})

const overviewItems: NavItem[] = [{ path: '/overview', title: '我的工作台', icon: Grid, perm: '' }]

const crmItems: NavItem[] = [
  { path: '/my-leads', title: '我的线索', icon: Aim, perm: 'crm:lead:self:view' },
  { path: '/my-customers', title: '我的客户', icon: UserFilled, perm: 'crm:customer:self:view' },
  { path: '/my-opportunities', title: '我的商机', icon: TrendCharts, perm: 'crm:opportunity:self:view' },
  { path: '/my-quotations', title: '我的报价/合同', icon: Tickets, perm: 'crm:quotation:self:view' },
  { path: '/payment-reminders', title: '回款提醒', icon: AlarmClock, perm: 'crm:payment:self:view' },
]

const collabItems: NavItem[] = [
  { path: '/messages', title: '消息', icon: ChatDotRound, perm: 'biz:collab:im:self:chat' },
  { path: '/docs', title: '文档', icon: Document, perm: 'biz:collab:doc:self:read' },
  { path: '/my-schedule', title: '我的日程', icon: Calendar, perm: 'biz:collab:calendar:self:read' },
  { path: '/meetings', title: '会议邀请', icon: VideoCamera, perm: 'biz:collab:meeting:join' },
  { path: '/approvals', title: '审批', icon: Stamp, perm: 'biz:collab:approval:read' },
  { path: '/notifications', title: '通知中心', icon: Bell, perm: 'biz:collab:workbench:personal' },
]

const talentItems: NavItem[] = [
  { path: '/my-okr', title: '我的 OKR', icon: Flag, perm: 'biz:collab:okr:self:read' },
  { path: '/my-profile', title: '我的档案', icon: User, perm: 'talent:self:profile:view' },
  {
    path: '/my-attendance',
    title: '我的考勤与请假',
    icon: Clock,
    perm: ['talent:self:attendance:view', 'talent:attendance:view'],
  },
  { path: '/my-payslip', title: '我的薪酬单', icon: Money, perm: 'talent:self:payroll:view' },
  { path: '/my-performance', title: '我的绩效', icon: TrendCharts, perm: 'talent:self:performance:view' },
  { path: '/my-training', title: '培训与课程', icon: Reading, perm: 'talent:course:list' },
  { path: '/internal-opportunities', title: '内部机会', icon: Promotion, perm: 'biz:talent:flow:market' },
]

const financeItems: NavItem[] = [
  { path: '/my-expenses', title: '我的报销', icon: Tickets, perm: 'biz:finance:expense:submit' },
  { path: '/my-timesheets', title: '我的工时', icon: Clock, perm: 'biz:finance:timesheet:submit' },
  { path: '/my-carbon', title: '碳活动填报', icon: Flag, perm: 'biz:finance:carbon:submit' },
]

const rndItems: NavItem[] = [
  { path: '/my-rnd-tasks', title: '我的任务', icon: Finished, perm: 'biz:devops:task:self:view' },
  { path: '/my-rnd-worklogs', title: '工时填报', icon: Clock, perm: 'biz:devops:worklog:self:view' },
  { path: '/my-rnd-defects', title: '缺陷提报', icon: Warning, perm: 'biz:devops:defect:self:view' },
  { path: '/my-rnd-contribution', title: '我的贡献', icon: TrendCharts, perm: 'biz:devops:contribution:self:view' },
]

const serviceItems: NavItem[] = [
  { path: '/my-service-tickets', title: '我的工单', icon: Tickets, perm: 'biz:service:self:view' },
  { path: '/service-catalog', title: '服务申请', icon: Grid, perm: 'service:catalog:view' },
  { path: '/service-kb', title: '知识库', icon: Reading, perm: 'service:kb:view' },
  { path: '/my-service-assets', title: '我的资产', icon: Box, perm: 'service:asset:self:view' },
]

const intelligenceItems: NavItem[] = [
  { path: '/ai-workbench', title: '智能工作台', icon: Grid, perm: 'ai:chat:use' },
  { path: '/ai-copilot', title: 'AI Copilot', icon: ChatDotRound, perm: 'ai:chat:use' },
  { path: '/ai-search', title: '知识搜索', icon: Search, perm: 'ai:search:query' },
  { path: '/ai-kg', title: '知识图谱', icon: Share, perm: 'ai:kg:query' },
  { path: '/ai-tools', title: '文本工具箱', icon: Document, perm: 'ai:writing:use' },
  { path: '/ai-agents', title: '智能体', icon: Cpu, perm: 'ai:agent:run' },
  { path: '/ai-dashboards', title: '数据看板', icon: DataAnalysis, perm: 'ai:bi:view' },
  { path: '/ai-insights', title: '洞察与问数', icon: TrendCharts, perm: 'ai:bi:view' },
]

const legalItems: NavItem[] = [
  { path: '/legal', title: '法务工作台', icon: Grid, perm: 'legal:contract:view:self' },
  { path: '/my-contracts', title: '我的合同', icon: Document, perm: 'legal:contract:view:self' },
  { path: '/my-sign-tasks', title: '我的签署任务', icon: Finished, perm: 'legal:sign:self:execute' },
  { path: '/my-seal-applications', title: '用印申请', icon: Stamp, perm: 'legal:seal:apply' },
  { path: '/my-data-release', title: '数据放行申请', icon: Share, perm: 'legal:dlp:release:view' },
  { path: '/my-evidence', title: '我的存证', icon: Warning, perm: 'legal:evidence:view' },
]

// 菜单按后端权限点收敛：未授权项不展示，避免前端伪造可访问入口。
const navGroups = computed<NavGroup[]>(() => {
  const filter = (items: NavItem[]) => items.filter((item) => !item.perm || auth.can(item.perm))
  return [
    { key: 'overview', label: '总览', icon: Grid, items: filter(overviewItems) },
    { key: 'crm', label: '域A 客户与增长', icon: Briefcase, items: filter(crmItems) },
    { key: 'collab', label: '域B 协作与办公', icon: ChatDotRound, items: filter(collabItems) },
    { key: 'talent', label: '域C 组织与人才', icon: User, items: filter(talentItems) },
    { key: 'finance', label: '域D 财务与经营', icon: Money, items: filter(financeItems) },
    { key: 'rnd', label: '域E 研发效能', icon: Finished, items: filter(rndItems) },
    { key: 'service', label: '域F 服务与运营', icon: Service, items: filter(serviceItems) },
    { key: 'legal', label: '域G 法务与风控', icon: Stamp, items: filter(legalItems) },
    { key: 'intelligence', label: '域H 智能与洞察', icon: Cpu, items: filter(intelligenceItems) },
  ].filter((group) => group.items.length > 0)
})

const allNavItems = computed(() =>
  navGroups.value.flatMap((group) => group.items.map((item) => ({ ...item, group: group.label }))),
)
const activeGroup = computed(() => navGroups.value.find((group) => group.items.some((item) => item.path === route.path)))
const activeMenu = computed(() => route.path)
const currentTitle = computed(() => String(route.meta.title ?? '员工门户'))
const currentSubtitle = computed(() => {
  const subtitles: Record<string, string> = {
    'my-leads': '查看分配给您的线索，跟进转化状态与最近动态。',
    'my-customers': '负责人为当前账号的客户全景与联系记录。',
    'my-opportunities': '推进中的商机、阶段与预计成交金额。',
    'my-quotations': '您负责的报价与合同，含审批状态与金额。',
    'payment-reminders': '近 30 天到期或已逾期的回款计划。',
  }
  return subtitles[String(route.name)] ?? ''
})
// 这些页面的视图内没有 PageHeader，页头标题由布局补位；其余页面标题由 PageHeader 承担。
const LAYOUT_TITLED_ROUTES = new Set(['my-leads', 'my-customers', 'my-opportunities', 'my-quotations', 'payment-reminders'])
const layoutTitle = computed(() => (LAYOUT_TITLED_ROUTES.has(String(route.name)) ? currentTitle.value : ''))

const searchResults = computed(() => {
  const keyword = menuQuery.value.trim().toLowerCase()
  if (!keyword) return allNavItems.value.slice(0, 8)
  return allNavItems.value
    .filter((item) => item.title.toLowerCase().includes(keyword) || item.group.toLowerCase().includes(keyword))
    .slice(0, 8)
})

function openMenu() {
  menuFocused.value = true
}
function closeMenu() {
  menuFocused.value = false
  menuQuery.value = ''
}
function goMenu(path: string) {
  router.push(path)
  closeMenu()
  mobileOpen.value = false
  menuInput.value?.blur()
}
function onMenuEnter() {
  if (searchResults.value[0]) goMenu(searchResults.value[0].path)
}
function onGlobalKeydown(event: KeyboardEvent) {
  if ((event.ctrlKey || event.metaKey) && event.key.toLowerCase() === 'k') {
    event.preventDefault()
    menuInput.value?.focus()
    openMenu()
  }
  if (event.key === 'Escape') closeMenu()
}
function scrollActiveIntoView() {
  sidebarNav.value?.querySelector<HTMLElement>('.nav-item.is-active')?.scrollIntoView({ block: 'nearest' })
}
watch(
  () => route.path,
  () => nextTick(scrollActiveIntoView),
)
onMounted(() => {
  window.addEventListener('keydown', onGlobalKeydown)
  nextTick(scrollActiveIntoView)
})
onBeforeUnmount(() => window.removeEventListener('keydown', onGlobalKeydown))

async function handleLogout() {
  await auth.logout()
  ElMessage.success('已退出登录')
  router.replace({ name: 'login' })
}

async function submitPasswordChange() {
  const form = passwordForm.value
  if (!form.oldPassword) {
    ElMessage.warning('请输入旧口令')
    return
  }
  if (form.newPassword.length < 12) {
    ElMessage.warning('新口令至少 12 位，且需包含大写、小写、数字和符号')
    return
  }
  if (form.newPassword !== form.confirmPassword) {
    ElMessage.warning('两次输入的新口令不一致')
    return
  }
  passwordSaving.value = true
  try {
    await authApi.changePassword({
      old_password: form.oldPassword,
      new_password: form.newPassword,
    })
    ElMessage.success('口令已修改，请使用新口令重新登录')
    passwordVisible.value = false
    passwordForm.value = { oldPassword: '', newPassword: '', confirmPassword: '' }
    // PLAT-22：改密后当前 access token 立即失效，主动退出并回到登录页
    await auth.logout()
    await router.replace('/login')
  } catch (err) {
    const error = err as { status?: number; message?: string }
    if (error.status === 401) {
      ElMessage.error('旧口令错误')
    } else if (error.status === 400) {
      ElMessage.error(error.message || '新口令不符合强度要求，或与旧口令相同')
    } else {
      ElMessage.error(error.message || '修改口令失败')
    }
  } finally {
    passwordSaving.value = false
  }
}
</script>

<template>
  <div class="portal-shell" :class="{ 'is-collapsed': collapsed, 'is-mobile-open': mobileOpen }">
    <div v-if="mobileOpen" class="sidebar-mask" @click="mobileOpen = false" />

    <aside class="portal-sidebar">
      <div class="sidebar-brand">
        <span class="brand-mark">丰</span>
        <div class="brand-copy">
          <strong>丰麟云枢</strong>
          <small>员工门户</small>
        </div>
      </div>

      <nav ref="sidebarNav" class="sidebar-nav" aria-label="主导航">
        <div v-for="group in navGroups" :key="group.key" class="nav-group">
          <p class="nav-group__label">
            <el-icon><component :is="group.icon" /></el-icon>
            <span>{{ group.label }}</span>
          </p>
          <router-link
            v-for="item in group.items"
            :key="item.path"
            :to="item.path"
            class="nav-item"
            :class="{ 'is-active': activeMenu === item.path }"
            :title="item.title"
            @click="mobileOpen = false"
          >
            <el-icon class="nav-item__icon"><component :is="item.icon" /></el-icon>
            <span class="nav-item__text">{{ item.title }}</span>
          </router-link>
        </div>
      </nav>

      <div class="sidebar-footer">
        <button class="collapse-btn" type="button" @click="collapsed = !collapsed">
          <el-icon><component :is="collapsed ? Expand : Fold" /></el-icon>
          <span>{{ collapsed ? '展开导航' : '收起导航' }}</span>
        </button>
      </div>
    </aside>

    <div class="portal-body">
      <header class="portal-header">
        <button class="mobile-toggle" type="button" aria-label="打开导航" @click="mobileOpen = !mobileOpen">
          <el-icon><Menu /></el-icon>
        </button>
        <nav class="crumb" aria-label="面包屑">
          <router-link to="/overview" class="crumb__link">首页</router-link>
          <span class="crumb__sep">/</span>
          <span class="crumb__group">{{ activeGroup?.label || '总览' }}</span>
          <span class="crumb__sep">/</span>
          <span class="crumb__current">{{ currentTitle }}</span>
        </nav>

        <div class="header-search" :class="{ 'is-open': menuFocused }">
          <el-icon class="header-search__icon"><Search /></el-icon>
          <input
            ref="menuInput"
            v-model="menuQuery"
            type="text"
            placeholder="搜索菜单..."
            aria-label="搜索菜单"
            @focus="openMenu"
            @keydown.enter.prevent="onMenuEnter"
          />
          <kbd>Ctrl K</kbd>
          <div v-if="menuFocused" class="search-pop">
            <p v-if="!searchResults.length" class="search-pop__empty">没有匹配的菜单</p>
            <button
              v-for="item in searchResults"
              :key="item.path"
              type="button"
              class="search-pop__item"
              @mousedown.prevent="goMenu(item.path)"
            >
              <el-icon><component :is="item.icon" /></el-icon>
              <span class="search-pop__title">{{ item.title }}</span>
              <span class="search-pop__group">{{ item.group }}</span>
            </button>
          </div>
        </div>

        <div class="header-right">
          <button class="perm-btn" type="button" @click="permissionVisible = true">
            权限 {{ auth.permissions.length }}
          </button>
          <el-dropdown trigger="click">
            <span class="user-chip">
              <el-avatar :size="28">{{ auth.displayName.slice(0, 1) }}</el-avatar>
              <span class="user-chip__name">{{ auth.displayName }}</span>
              <el-icon class="user-chip__arrow"><ArrowDown /></el-icon>
            </span>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item disabled>租户：{{ auth.user?.tenant_code || auth.user?.tenant_id || '-' }}</el-dropdown-item>
                <el-dropdown-item disabled>账号：{{ auth.user?.username || '-' }}</el-dropdown-item>
                <el-dropdown-item divided @click="passwordVisible = true">修改密码</el-dropdown-item>
                <el-dropdown-item @click="handleLogout">退出登录</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>
      </header>

      <main class="portal-main">
        <div class="page-wrap">
          <template v-if="layoutTitle">
            <h1 class="portal-page-title">{{ layoutTitle }}</h1>
            <p v-if="currentSubtitle" class="portal-page-subtitle">{{ currentSubtitle }}</p>
          </template>
          <router-view />
        </div>
      </main>
    </div>

    <el-drawer v-model="permissionVisible" title="当前账号权限" size="440px">
      <el-descriptions :column="1" border size="small">
        <el-descriptions-item label="用户">{{ auth.user?.username }} / {{ auth.user?.real_name || '-' }}</el-descriptions-item>
        <el-descriptions-item label="租户">{{ auth.user?.tenant_code || auth.user?.tenant_id }}</el-descriptions-item>
        <el-descriptions-item label="角色">{{ (auth.user?.roles || []).join('，') || '-' }}</el-descriptions-item>
      </el-descriptions>
      <div class="perm-tags">
        <el-tag v-for="code in auth.permissions" :key="code" size="small" effect="plain">{{ code }}</el-tag>
        <span v-if="auth.permissions.length === 0" class="fl-muted">令牌未返回权限码</span>
      </div>
      <p class="fl-muted">菜单与按钮均按后端权限码收敛；无权限时操作会返回后端真实 403 错误，前端不伪造数据。</p>
    </el-drawer>

    <el-dialog v-model="passwordVisible" title="修改密码" width="440px">
      <el-form label-width="96px">
        <el-form-item label="旧口令">
          <el-input v-model="passwordForm.oldPassword" type="password" show-password autocomplete="current-password" />
        </el-form-item>
        <el-form-item label="新口令">
          <el-input v-model="passwordForm.newPassword" type="password" show-password autocomplete="new-password" />
        </el-form-item>
        <el-form-item label="确认新口令">
          <el-input v-model="passwordForm.confirmPassword" type="password" show-password autocomplete="new-password" />
        </el-form-item>
      </el-form>
      <p class="fl-muted">新口令至少 12 位，需包含大写、小写、数字和符号；修改成功后，其他设备上的登录会话会失效。</p>
      <template #footer>
        <el-button @click="passwordVisible = false">取消</el-button>
        <el-button type="primary" :loading="passwordSaving" @click="submitPasswordChange">确认修改</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.portal-shell {
  display: flex;
  min-height: 100vh;
  background: var(--fl-color-bg);
}

/* ---------- 侧边栏 ---------- */
.portal-sidebar {
  position: sticky;
  top: 0;
  display: flex;
  flex-direction: column;
  flex-shrink: 0;
  width: 208px;
  height: 100vh;
  background: #ffffff;
  border-right: 1px solid var(--fl-color-border);
  transition: width 0.24s ease;
  z-index: 30;
}
.sidebar-brand {
  display: flex;
  align-items: center;
  gap: 10px;
  height: 64px;
  padding: 0 16px;
  border-bottom: 1px solid var(--fl-color-line-soft);
  flex-shrink: 0;
  overflow: hidden;
}
.brand-mark {
  display: grid;
  place-items: center;
  width: 30px;
  height: 30px;
  border-radius: 7px;
  background: linear-gradient(135deg, #1a73e8 0%, #0d47a1 100%);
  color: #fff;
  font-size: 15px;
  font-weight: 700;
  box-shadow: var(--fl-shadow-brand);
  flex-shrink: 0;
}
.brand-copy {
  display: flex;
  flex-direction: column;
  min-width: 0;
  white-space: nowrap;
}
.brand-copy strong {
  color: var(--fl-color-text-primary);
  font-size: 14px;
  font-weight: 700;
  letter-spacing: 0.02em;
  line-height: 1.25;
}
.brand-copy small {
  color: var(--fl-color-text-tertiary);
  font-size: 11px;
  line-height: 1.3;
}
.sidebar-nav {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  overflow-x: hidden;
  padding: 12px 10px 8px;
}
.nav-group + .nav-group {
  margin-top: 14px;
}
.nav-group__label {
  display: flex;
  align-items: center;
  gap: 6px;
  margin: 0 0 6px;
  padding: 0 8px;
  color: var(--fl-color-text-secondary);
  font-size: 11px;
  font-weight: 600;
  letter-spacing: 0.02em;
  white-space: nowrap;
}
.nav-group__label .el-icon {
  color: rgba(29, 117, 231, 0.75);
  font-size: 13px;
}
.nav-item {
  position: relative;
  display: flex;
  align-items: center;
  gap: 10px;
  min-height: 40px;
  padding: 8px 10px;
  border-radius: 8px;
  color: rgba(26, 26, 26, 0.82);
  font-size: 14px;
  font-weight: 500;
  text-decoration: none;
  white-space: nowrap;
  transition:
    background 0.18s ease,
    color 0.18s ease,
    transform 0.18s ease;
}
.nav-item:hover {
  background: #f5f5f5;
  color: var(--fl-color-text-primary);
  transform: translateX(1px);
}
.nav-item.is-active {
  background: rgba(29, 117, 231, 0.1);
  color: var(--fl-color-primary);
  font-weight: 600;
}
.nav-item.is-active::before {
  content: '';
  position: absolute;
  left: 0;
  top: 50%;
  width: 3px;
  height: 20px;
  border-radius: 999px;
  background: var(--fl-color-primary);
  transform: translateY(-50%);
}
.nav-item__icon {
  font-size: 16px;
  flex-shrink: 0;
}
.sidebar-footer {
  flex-shrink: 0;
  padding: 10px;
  border-top: 1px solid var(--fl-color-line-soft);
  background: #ffffff;
}
.collapse-btn {
  display: flex;
  align-items: center;
  gap: 10px;
  width: 100%;
  height: 36px;
  padding: 0 10px;
  border: 0;
  border-radius: 8px;
  background: transparent;
  color: var(--fl-color-text-secondary);
  font-size: 12px;
  font-weight: 500;
  cursor: pointer;
  white-space: nowrap;
  transition: background 0.18s ease;
}
.collapse-btn:hover {
  background: #f5f5f5;
  color: var(--fl-color-text-primary);
}

/* ---------- 折叠态 ---------- */
.is-collapsed .portal-sidebar {
  width: 64px;
}
.is-collapsed .brand-copy,
.is-collapsed .nav-group__label span,
.is-collapsed .nav-item__text,
.is-collapsed .collapse-btn span {
  display: none;
}
.is-collapsed .sidebar-brand {
  justify-content: center;
  padding: 0;
}
.is-collapsed .nav-group__label {
  justify-content: center;
  padding: 0;
  margin-bottom: 4px;
}
.is-collapsed .nav-item {
  justify-content: center;
  padding: 8px 0;
}
.is-collapsed .nav-item.is-active::before {
  left: 0;
}
.is-collapsed .sidebar-footer {
  padding: 10px 8px;
}
.is-collapsed .collapse-btn {
  justify-content: center;
  padding: 0;
}

/* ---------- 右侧主体 ---------- */
.portal-body {
  display: flex;
  flex-direction: column;
  flex: 1;
  min-width: 0;
}
.portal-header {
  position: sticky;
  top: 0;
  z-index: 20;
  display: flex;
  align-items: center;
  gap: 16px;
  height: 64px;
  padding: 0 24px;
  background: rgba(255, 255, 255, 0.96);
  border-bottom: 1px solid var(--fl-color-border);
  backdrop-filter: blur(10px);
  flex-shrink: 0;
}
.mobile-toggle {
  display: none;
  align-items: center;
  justify-content: center;
  width: 34px;
  height: 34px;
  border: 1px solid var(--fl-color-border);
  border-radius: 6px;
  background: #fff;
  color: var(--fl-color-text-secondary);
  cursor: pointer;
}
.crumb {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
  flex: 1;
  color: var(--fl-color-text-tertiary);
  font-size: 14px;
  white-space: nowrap;
  overflow: hidden;
}
.crumb__link {
  color: var(--fl-color-text-tertiary);
  text-decoration: none;
  flex-shrink: 0;
}
.crumb__link:hover {
  color: var(--fl-color-primary);
}
.crumb__sep {
  color: #c4c4c4;
  flex-shrink: 0;
}
.crumb__group {
  color: var(--fl-color-text-secondary);
  flex-shrink: 0;
}
.crumb__current {
  color: var(--fl-color-text-primary);
  font-weight: 500;
  overflow: hidden;
  text-overflow: ellipsis;
}

/* ---------- 菜单搜索 ---------- */
.header-search {
  position: relative;
  display: flex;
  align-items: center;
  gap: 6px;
  width: 224px;
  height: 32px;
  padding: 0 10px;
  border: 1px solid var(--fl-color-border);
  border-radius: 6px;
  background: #ffffff;
  color: var(--fl-color-text-tertiary);
  flex-shrink: 0;
  transition: border-color 0.18s ease, box-shadow 0.18s ease;
}
.header-search:focus-within {
  border-color: var(--fl-color-primary);
  box-shadow: 0 0 0 3px rgba(29, 117, 231, 0.1);
}
.header-search__icon {
  font-size: 14px;
  flex-shrink: 0;
}
.header-search input {
  width: 100%;
  min-width: 0;
  border: 0;
  outline: 0;
  background: transparent;
  color: var(--fl-color-text-primary);
  font-family: inherit;
  font-size: 12px;
}
.header-search input::placeholder {
  color: #9e9e9e;
}
.header-search kbd {
  padding: 1px 5px;
  border-radius: 4px;
  background: #f5f5f5;
  color: var(--fl-color-text-tertiary);
  font-family: inherit;
  font-size: 10px;
  white-space: nowrap;
  flex-shrink: 0;
}
.search-pop {
  position: absolute;
  top: calc(100% + 6px);
  right: 0;
  width: 300px;
  padding: 6px;
  border: 1px solid #ececec;
  border-radius: 10px;
  background: #fff;
  box-shadow: var(--fl-shadow-float);
  z-index: 40;
}
.search-pop__empty {
  margin: 0;
  padding: 10px 12px;
  color: var(--fl-color-text-tertiary);
  font-size: 12px;
}
.search-pop__item {
  display: flex;
  align-items: center;
  gap: 8px;
  width: 100%;
  padding: 8px 10px;
  border: 0;
  border-radius: 6px;
  background: transparent;
  color: var(--fl-color-text-primary);
  font-family: inherit;
  font-size: 13px;
  text-align: left;
  cursor: pointer;
}
.search-pop__item:hover {
  background: #f0f8ff;
  color: var(--fl-color-primary);
}
.search-pop__title {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.search-pop__group {
  color: var(--fl-color-text-tertiary);
  font-size: 10px;
  white-space: nowrap;
}

/* ---------- 顶栏右侧 ---------- */
.header-right {
  display: flex;
  align-items: center;
  gap: 12px;
  flex-shrink: 0;
}
.perm-btn {
  height: 28px;
  padding: 0 9px;
  border: 1px solid var(--fl-color-border);
  border-radius: 6px;
  background: #fff;
  color: var(--fl-color-text-secondary);
  font-family: inherit;
  font-size: 11px;
  cursor: pointer;
  transition: border-color 0.18s ease, color 0.18s ease;
}
.perm-btn:hover {
  border-color: var(--fl-color-primary);
  color: var(--fl-color-primary);
}
.user-chip {
  display: flex;
  align-items: center;
  gap: 8px;
  height: 36px;
  padding: 0 4px;
  cursor: pointer;
  color: var(--fl-color-text-primary);
  font-size: 14px;
  outline: none;
}
.user-chip :deep(.el-avatar) {
  background: var(--fl-color-primary-soft);
  color: var(--fl-color-primary);
  font-weight: 600;
}
.user-chip__name {
  max-width: 112px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.user-chip__arrow {
  color: var(--fl-color-text-tertiary);
  font-size: 12px;
}

/* ---------- 内容区 ---------- */
.portal-main {
  flex: 1;
  min-width: 0;
  padding: 24px;
  background: var(--fl-color-bg);
}
.page-wrap {
  width: 100%;
  min-width: 0;
}
.portal-page-title {
  margin: 0 0 6px;
  color: var(--fl-color-heading);
  font-size: 24px;
  font-weight: 600;
  line-height: 1.3;
  letter-spacing: 0.01em;
}
.portal-page-subtitle {
  margin: 0 0 20px;
  color: var(--fl-color-text-secondary);
  font-size: 14px;
  line-height: 1.6;
}
.perm-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin: 16px 0;
}
.sidebar-mask {
  display: none;
}

@media (max-width: 1100px) {
  .header-search {
    width: 180px;
  }
  .user-chip__name {
    display: none;
  }
}

@media (max-width: 900px) {
  .portal-sidebar {
    position: fixed;
    left: 0;
    top: 0;
    bottom: 0;
    transform: translateX(-100%);
    transition: transform 0.24s ease;
    box-shadow: 18px 0 40px -24px rgba(0, 0, 0, 0.35);
  }
  .is-mobile-open .portal-sidebar {
    transform: translateX(0);
  }
  .sidebar-mask {
    display: block;
    position: fixed;
    inset: 0;
    z-index: 25;
    background: rgba(0, 0, 0, 0.35);
  }
  .mobile-toggle {
    display: inline-flex;
  }
  .portal-header {
    padding: 0 16px;
    gap: 10px;
  }
  .crumb__group,
  .crumb__group + .crumb__sep {
    display: none;
  }
  .portal-main {
    padding: 18px 16px 32px;
  }
  .portal-page-title {
    font-size: 22px;
  }
}

@media (max-width: 640px) {
  .header-search {
    display: none;
  }
  .perm-btn {
    display: none;
  }
  .crumb {
    font-size: 13px;
  }
}
</style>
