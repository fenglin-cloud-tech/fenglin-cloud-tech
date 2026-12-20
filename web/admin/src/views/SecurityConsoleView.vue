<script setup>
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { api } from '../api'
import { session, logout } from '../store'

const router = useRouter()
const policies = ref([])
const keys = ref([])
const error = ref('')
const notice = ref('')
const editing = ref({})
const rotationReason = ref('')

async function load() {
  error.value = ''
  try {
    const [policyList, keyList] = await Promise.all([
      api.securityPolicies(session.token),
      api.securityKeys(session.token)
    ])
    policies.value = policyList
    keys.value = keyList
    editing.value = Object.fromEntries(policyList.map(p => [p.key, p.value]))
  } catch (e) {
    error.value = e.message
  }
}

async function save(policy) {
  error.value = ''
  notice.value = ''
  try {
    await api.updateSecurityPolicy(session.token, {
      key: policy.key,
      value: editing.value[policy.key],
      reason: '安全控制台调整'
    })
    notice.value = `已更新策略 ${policy.key}`
    await load()
  } catch (e) {
    error.value = e.message
  }
}

async function rotate() {
  if (!window.confirm('确认轮换 KMS 密钥？旧密钥保留为 RETIRED 仅用于解密历史密文。')) return
  error.value = ''
  notice.value = ''
  try {
    const key = await api.rotateSecurityKey(session.token, rotationReason.value || '控制台轮换')
    notice.value = `密钥已轮换到 ${key.keyId}`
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
      <div class="brand">丰麟云枢 · 密钥与策略控制台</div>
      <div class="who">
        <span>{{ session.user?.displayName }}</span>
        <router-link to="/dashboard" style="color: #9fc3dd; font-size: 13px;">返回概览</router-link>
        <button class="btn ghost" @click="signOut">退出</button>
      </div>
    </header>

    <div class="page">
      <div class="page-head">
        <div>
          <h1 style="font-size: 22px;">密钥与策略</h1>
          <p class="muted" style="font-size: 13px; margin-top: 8px;">
            仅安全管理员（SECURITY_ADMIN）可访问。负责 KMS 密钥轮换与平台安全策略；不可查询审计明细。
          </p>
        </div>
        <span class="pill">SECURITY_ADMIN</span>
      </div>

      <div class="error">{{ error }}</div>
      <div v-if="notice" class="pill" style="margin-bottom: 12px;">{{ notice }}</div>

      <div class="card">
        <h2 style="font-size: 16px; margin-bottom: 12px;">安全策略</h2>
        <table>
          <thead><tr><th>策略项</th><th>说明</th><th>当前值</th><th>操作</th></tr></thead>
          <tbody>
            <tr v-for="p in policies" :key="p.key">
              <td>{{ p.key }}</td>
              <td class="muted">{{ p.description }}</td>
              <td><input v-model="editing[p.key]" /></td>
              <td><button class="btn ghost" @click="save(p)">保存</button></td>
            </tr>
          </tbody>
        </table>
      </div>

      <div class="card">
        <div style="display: flex; justify-content: space-between; align-items: center; margin-bottom: 12px;">
          <h2 style="font-size: 16px;">KMS 密钥版本</h2>
          <div style="display: flex; gap: 8px;">
            <input v-model="rotationReason" placeholder="轮换原因（留审计）" />
            <button class="btn primary" @click="rotate">轮换密钥</button>
          </div>
        </div>
        <table>
          <thead><tr><th>KeyId</th><th>算法</th><th>状态</th><th>创建时间</th></tr></thead>
          <tbody>
            <tr v-for="k in keys" :key="k.keyId">
              <td>{{ k.keyId }}</td>
              <td>{{ k.algorithm }}</td>
              <td><span class="pill" :class="{ gray: !k.active }">{{ k.active ? 'ACTIVE' : k.status }}</span></td>
              <td class="muted">{{ k.createdAt?.replace('T', ' ').slice(0, 19) }}</td>
            </tr>
          </tbody>
        </table>
      </div>
    </div>
  </div>
</template>
