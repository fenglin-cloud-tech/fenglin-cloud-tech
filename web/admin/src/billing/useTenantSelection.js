import { onMounted, ref, watch } from 'vue'
import { api } from '../api'
import { session } from '../store'

const STORAGE_KEY = 'fl.admin.billing.tenant'

// 订阅/用量/账单/发票页共用租户上下文，保证跨页切换时保持一致
export function useTenantSelection() {
  const tenants = ref([])
  const tenantId = ref('')
  const loading = ref(false)
  const error = ref('')

  try {
    tenantId.value = window.localStorage.getItem(STORAGE_KEY) || ''
  } catch {
    tenantId.value = ''
  }

  async function loadTenants({ ensure = true } = {}) {
    loading.value = true
    error.value = ''
    try {
      tenants.value = (await api.tenants(session.token)) || []
      const exists = tenants.value.some(tenant => tenant.tenantId === tenantId.value)
      if (ensure && !exists && tenants.value.length) {
        tenantId.value = tenants.value[0].tenantId
      }
    } catch (e) {
      error.value = e.message || '租户列表加载失败'
    } finally {
      loading.value = false
    }
  }

  watch(tenantId, value => {
    try {
      if (value) {
        window.localStorage.setItem(STORAGE_KEY, value)
      }
    } catch {
      // 忽略隐私模式下的存储失败
    }
  })

  onMounted(loadTenants)

  return { tenants, tenantId, loading, error, loadTenants }
}
