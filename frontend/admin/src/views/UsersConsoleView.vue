<script setup>
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { api } from '../api'
import { session, logout } from '../store'

const router = useRouter()
const users = ref([])
const keyword = ref('')
const error = ref('')
const notice = ref('')
const loading = ref(false)
const form = ref({ username: '', displayName: '', role: 'SYSTEM_ADMIN' })
const created = ref(null)

async function load() {
  loading.value = true
  error.value = ''
  try {
    users.value = await api.platformUsers(session.token, keyword.value)
  } catch (e) {
    error.value = e.message
  } finally {
    loading.value = false
  }
}

async function create() {
  error.value = ''
  notice.value = ''
  created.value = null
  try {
    created.value = await api.createPlatformUser(session.token, form.value)
    form.value = { username: '', displayName: '', role: 'SYSTEM_ADMIN' }
    await load()
  } catch (e) {
    error.value = e.message
  }
}

async function assign(user) {
  error.value = ''
  notice.value = ''
  const roles = (user.roles || []).join(',')
  const input = window.prompt('输入平台角色（逗号分隔）：SYSTEM_ADMIN,SECURITY_ADMIN,SECURITY_AUDITOR', roles)
  if (!input) return
  try {
    await api.assignRoles(session.token, user.userId, input.split(',').map(r => r.trim()).filter(Boolean))
    notice.value = `已更新 ${user.username} 的角色；其旧令牌已即时失效`
    await load()
  } catch (e) {
    error.value = e.message
  }
}

async function disable(user) {
  if (!window.confirm(`确认停用 ${user.username}？停用后其在线令牌立即失效。`)) return
  error.value = ''
  try {
    await api.disablePlatformUser(session.token, user.userId, '控制台停用')
    notice.value = `${user.username} 已停用`
    await load()
  } catch (e) {
    error.value = e.message
  }
}

function signOut() {
  logout()
  router.push('/login')
}

onMounted(load)
</script>

<template>
  <div>
    <header class="topbar">
      <div class="brand">丰麟云枢 · 用户与授权控制台</div>
      <div class="who">
        <span>{{ session.user?.displayName }}</span>
        <router-link to="/dashboard" style="color: #9fc3dd; font-size: 13px;">返回概览</router-link>
        <button class="btn ghost" @click="signOut">退出</button>
      </div>
    </header>

    <div class="page">
      <div class="page-head">
        <div>
          <h1 style="font-size: 22px;">用户与授权</h1>
          <p class="muted" style="font-size: 13px; margin-top: 8px;">
            仅系统管理员（SYSTEM_ADMIN）可访问。负责账号创建、启停与角色授予；不可查询审计数据。
          </p>
        </div>
        <span class="pill">SYSTEM_ADMIN</span>
      </div>

      <div class="error">{{ error }}</div>
      <div v-if="notice" class="pill" style="margin-bottom: 12px;">{{ notice }}</div>
      <div v-if="created" class="card" style="border-color: #f0c36d;">
        <h2 style="font-size: 15px;">账号已创建，激活令牌仅显示一次</h2>
        <p class="muted" style="font-size: 12px; margin: 8px 0;">
          账号 {{ created.username }}（{{ created.role }}）状态 {{ created.status }}；
          请通过可信渠道交付激活令牌，员工在 24 小时内完成首次口令设置。
        </p>
        <code style="word-break: break-all;">{{ created.activationToken }}</code>
      </div>

      <div class="card">
        <div style="display: flex; gap: 10px; align-items: end; flex-wrap: wrap;">
          <div class="field" style="flex: 1;"><label>账号</label><input v-model="form.username" placeholder="p4secadmin" /></div>
          <div class="field" style="flex: 1;"><label>姓名</label><input v-model="form.displayName" placeholder="安全管理员" /></div>
          <div class="field" style="flex: 1;">
            <label>初始角色</label>
            <select v-model="form.role">
              <option value="SYSTEM_ADMIN">系统管理员</option>
              <option value="SECURITY_ADMIN">安全管理员</option>
              <option value="SECURITY_AUDITOR">审计管理员</option>
            </select>
          </div>
          <button class="btn primary" @click="create">创建账号</button>
        </div>
      </div>

      <div class="card">
        <div style="display: flex; justify-content: space-between; align-items: center; margin-bottom: 12px;">
          <h2 style="font-size: 16px;">平台账号</h2>
          <div style="display: flex; gap: 8px;">
            <input v-model="keyword" placeholder="搜索账号/姓名" @keyup.enter="load" />
            <button class="btn ghost" @click="load">{{ loading ? '加载中…' : '刷新' }}</button>
          </div>
        </div>
        <table>
          <thead><tr><th>账号</th><th>姓名</th><th>角色</th><th>状态</th><th>操作</th></tr></thead>
          <tbody>
            <tr v-for="u in users" :key="u.userId">
              <td>{{ u.username }}</td>
              <td>{{ u.displayName }}</td>
              <td>{{ (u.roles || []).join(', ') }}</td>
              <td><span class="pill" :class="{ gray: u.status === 'ACTIVE' }">{{ u.status }}</span></td>
              <td style="display: flex; gap: 6px;">
                <button class="btn ghost" @click="assign(u)">改角色</button>
                <button class="btn ghost" @click="disable(u)">停用</button>
              </td>
            </tr>
            <tr v-if="!users.length && !loading">
              <td colspan="5" class="muted" style="text-align: center; padding: 22px;">暂无平台账号</td>
            </tr>
          </tbody>
        </table>
      </div>
    </div>
  </div>
</template>
