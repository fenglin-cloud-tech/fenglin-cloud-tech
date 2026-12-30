<script setup>
import { computed, ref } from 'vue'
import StatusState from './StatusState.vue'

const props = defineProps({
  items: { type: Array, default: () => [] },
  departments: { type: Array, default: () => [] },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  canViewDetail: { type: Boolean, default: true }
})

const emit = defineEmits(['retry', 'view'])

const keyword = ref('')
const departmentId = ref('')

const filtered = computed(() => {
  const text = keyword.value.trim().toLowerCase()
  return props.items.filter(item => {
    if (item.status === 'OFFBOARDED') {
      return false
    }
    if (departmentId.value) {
      // 真实接口的通讯录条目只带部门名称，按 id 或名称任一匹配
      const target = props.departments.find(dept => dept.id === departmentId.value)
      const matched = item.departmentId
        ? item.departmentId === departmentId.value
        : item.departmentName === (target?.name || '')
      if (!matched) {
        return false
      }
    }
    if (!text) {
      return true
    }
    return `${item.name} ${item.phone} ${item.email} ${item.positionName} ${item.departmentName || ''}`
      .toLowerCase()
      .includes(text)
  })
})

const groups = computed(() => {
  const map = new Map()
  filtered.value.forEach(item => {
    const key = item.departmentName || '未分配部门'
    if (!map.has(key)) {
      map.set(key, [])
    }
    map.get(key).push(item)
  })
  return [...map.entries()].map(([name, members]) => ({ name, members }))
})

function reset() {
  keyword.value = ''
  departmentId.value = ''
}
</script>

<template>
  <section class="hcm-directory">
    <div class="hcm-card hcm-toolbar">
      <div class="hcm-directory-filter">
        <label class="hcm-field hcm-compact">
          <span>搜索</span>
          <input
            v-model="keyword"
            type="search"
            placeholder="姓名 / 手机号 / 邮箱 / 岗位"
            aria-label="搜索通讯录"
          />
        </label>
        <label class="hcm-field hcm-compact">
          <span>部门</span>
          <select v-model="departmentId" aria-label="按部门筛选通讯录">
            <option value="">全部部门</option>
            <option v-for="item in departments" :key="item.id" :value="item.id">
              {{ '　'.repeat(item.depth) }}{{ item.name }}
            </option>
          </select>
        </label>
        <button class="hcm-btn" type="button" @click="reset">重置</button>
      </div>
    </div>

    <StatusState v-if="loading" state="loading" title="正在加载通讯录…" />
    <StatusState
      v-else-if="error"
      state="error"
      title="通讯录加载失败"
      :description="error"
      @retry="emit('retry')"
    />
    <StatusState
      v-else-if="!groups.length"
      state="empty"
      title="没有匹配的同事"
      description="尝试更换关键词或部门筛选。"
    >
      <template #action>
        <button class="hcm-btn" type="button" @click="reset">清空筛选</button>
      </template>
    </StatusState>

    <template v-else>
      <section v-for="group in groups" :key="group.name" class="hcm-dir-group">
        <div class="hcm-card-head">
          <h3>{{ group.name }}</h3>
          <span class="hcm-muted">{{ group.members.length }} 人</span>
        </div>
        <div class="hcm-dir-grid">
          <article v-for="item in group.members" :key="item.id" class="hcm-dir-card">
            <div class="hcm-person">
              <span class="hcm-avatar" aria-hidden="true">{{ item.name.charAt(0) }}</span>
              <div>
                <div class="hcm-cell-main">{{ item.name }}</div>
                <div class="hcm-muted hcm-cell-sub">{{ item.positionName }}</div>
              </div>
            </div>
            <dl class="hcm-dir-kv">
              <dt>手机</dt><dd>{{ item.phone }}</dd>
              <dt>邮箱</dt><dd class="hcm-ellipsis">{{ item.email }}</dd>
              <dt>工号</dt><dd>{{ item.employeeNo }}</dd>
            </dl>
            <button
              v-if="canViewDetail"
              class="hcm-btn small"
              type="button"
              @click="emit('view', item.id)"
            >
              查看档案
            </button>
          </article>
        </div>
      </section>
    </template>
  </section>
</template>
