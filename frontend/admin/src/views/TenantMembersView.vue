<script setup>
import { computed, onMounted, ref } from 'vue'
import { api } from '../api'
import { session } from '../store'
import AdminShell from '../components/AdminShell.vue'

// 租户成员与角色授权：管理端修改 tenant_membership.roles，
// 变更后 IAM 自增令牌版本，成员旧令牌失效，重新登录后按新权限渲染菜单与按钮。
const tenants = ref([])
const tenantId = ref('')
const members = ref([])
const tenantRoles = ref([])
const loading = ref(false)
const saving = ref(false)
const error = ref('')
const notice = ref('')
const editing = ref(null)
const roleInput = ref('')

const currentTenant = computed(() => tenants.value.find(item => item.tenantId === tenantId.value))
const knownRoles = computed(() => {
  const codes = new Set(members.value.flatMap(member => member.roles || []))
  tenantRoles.value.forEach(role => codes.add(role.roleCode))
  ;['TENANT_ADMIN', 'EMPLOYEE', 'FINANCE_MANAGER', 'HR_MANAGER'].forEach(code => codes.add(code))
  return [...codes].sort()
})

function normalizeError(e) {
  return `${e.code ? `[${e.code}] ` : ''}${e.message}`
}

async function loadTenants() {
  try {
    tenants.value = await api.tenants(session.token)
    const preferred = tenants.value.find(item => item.tenantCode === 'qa-cross-01')
      || tenants.value.find(item => item.tenantCode === 'demo')
      || tenants.value[0]
    if (preferred) {
      tenantId.value = preferred.tenantId
      await loadMembers()
    }
  } catch (e) {
    error.value = normalizeError(e)
  }
}

async function loadMembers() {
  if (!tenantId.value) {
    return
  }
  loading.value = true
  error.value = ''
  notice.value = ''
  try {
    const data = await api.tenantMembers(session.token, tenantId.value)
    members.value = data.members || []
    tenantRoles.value = data.tenantRoles || []
  } catch (e) {
    members.value = []
    tenantRoles.value = []
    error.value = normalizeError(e)
  } finally {
    loading.value = false
  }
}

function editRoles(member) {
  editing.value = { ...member, selected: [...(member.roles || [])] }
  roleInput.value = ''
  error.value = ''
  notice.value = ''
}

function toggleRole(code) {
  const list = editing.value.selected
  const index = list.indexOf(code)
  if (index >= 0) {
    list.splice(index, 1)
  } else {
    list.push(code)
  }
}

function addRole() {
  const code = roleInput.value.trim().toUpperCase()
  if (!code) {
    return
  }
  if (!editing.value.selected.includes(code)) {
    editing.value.selected.push(code)
  }
  roleInput.value = ''
}

async function saveRoles() {
  if (!editing.value || saving.value) {
    return
  }
  saving.value = true
  error.value = ''
  notice.value = ''
  try {
    const result = await api.assignTenantRoles(
      session.token,
      tenantId.value,
      editing.value.userId,
      editing.value.selected
    )
    notice.value = `已更新 ${editing.value.displayName}（${editing.value.username}）的角色：`
      + `${(result.before || []).join('、') || '—'} → ${(result.roles || []).join('、')}；`
      + `${result.permissions?.length || 0} 个权限点生效，旧令牌已失效`
    editing.value = null
    await loadMembers()
  } catch (e) {
    error.value = normalizeError(e)
  } finally {
    saving.value = false
  }
}

onMounted(loadTenants)
</script>

<template>
  <AdminShell
    title="租户成员与角色"
    subtitle="租户成员角色存放在 tenant_membership.roles；授权变更后令牌版本自增，成员需重新登录后按新权限渲染菜单与按钮"
  >
    <template #actions>
      <button class="btn" type="button" @click="loadMembers">刷新成员</button>
    </template>

    <section class="card">
      <div class="form-grid">
        <div class="field">
          <label>租户</label>
          <select v-model="tenantId" data-testid="tenant-select" @change="loadMembers">
            <option v-for="item in tenants" :key="item.tenantId" :value="item.tenantId">
              {{ item.tenantName }}（{{ item.tenantCode }}）
            </option>
          </select>
        </div>
      </div>
      <p class="muted" style="font-size: 12px;">
        当前租户 {{ currentTenant?.tenantName || '—' }} · {{ currentTenant?.planCode || '—' }} ·
        成员 {{ members.length }} 人，套件角色 {{ tenantRoles.length }} 个
      </p>
    </section>

    <div v-if="error" class="notice-box">{{ error }}</div>
    <div v-if="notice" class="pill" style="margin-bottom: 12px;">{{ notice }}</div>

    <section v-if="loading" class="card muted">正在加载租户成员…</section>
    <section v-else-if="!members.length" class="card muted">该租户暂无成员</section>
    <section v-else class="card">
      <table>
        <thead>
          <tr>
            <th style="width: 160px;">账号</th>
            <th style="width: 160px;">姓名</th>
            <th style="width: 110px;">状态</th>
            <th>角色</th>
            <th style="width: 120px;">操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="member in members" :key="member.userId" :data-user="member.username">
            <td class="mono">{{ member.username }}</td>
            <td>{{ member.displayName }}</td>
            <td><span class="pill" :class="{ gray: member.status !== 'ACTIVE' }">{{ member.status }}</span></td>
            <td>
              <span v-for="role in member.roles" :key="role" class="pill" style="margin-right: 6px;">{{ role }}</span>
              <span v-if="!member.roles?.length" class="muted">—</span>
            </td>
            <td>
              <button class="btn small" type="button" @click="editRoles(member)">授权角色</button>
            </td>
          </tr>
        </tbody>
      </table>
    </section>

    <section v-if="editing" class="card" data-testid="role-editor">
      <div class="section-head-row">
        <h2 style="font-size: 15px;">角色授权 · {{ editing.displayName }}（{{ editing.username }}）</h2>
        <button class="btn small" type="button" @click="editing = null">取消</button>
      </div>
      <p class="muted" style="font-size: 12px; margin: 6px 0 10px;">
        勾选目标角色；租户角色优先列在下方，平台控制台角色不允许授予租户成员。
      </p>
      <div style="display: flex; flex-wrap: wrap; gap: 10px; margin-bottom: 12px;">
        <label v-for="code in knownRoles" :key="code" class="check-inline">
          <input
            type="checkbox"
            :data-role="code"
            :checked="editing.selected.includes(code)"
            @change="toggleRole(code)"
          />
          {{ code }}
        </label>
      </div>
      <div class="field" style="max-width: 360px;">
        <label>追加角色编码</label>
        <div style="display: flex; gap: 8px;">
          <input v-model="roleInput" placeholder="如 EXPENSE_FINANCE" data-testid="role-input" @keyup.enter="addRole" />
          <button class="btn small" type="button" @click="addRole">加入</button>
        </div>
      </div>
      <div style="margin-top: 12px; display: flex; gap: 8px; align-items: center;">
        <button class="btn primary" type="button" :disabled="saving" data-testid="save-roles" @click="saveRoles">
          {{ saving ? '提交中…' : '保存角色' }}
        </button>
        <span class="muted" style="font-size: 12px;">当前选择：{{ editing.selected.join('、') || '（空）' }}</span>
      </div>
    </section>
  </AdminShell>
</template>
