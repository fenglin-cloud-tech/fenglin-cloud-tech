<script setup>
import { computed, ref } from 'vue'
import StatusState from '../StatusState.vue'
import StatusBadge from '../StatusBadge.vue'
import { ACCESS_RESULTS } from '../../constants'

const props = defineProps({
  permissions: { type: Array, default: () => [] },
  records: { type: Array, default: () => [] },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' }
})

const emit = defineEmits(['retry'])

const statusFilter = ref('ALL')
const resultFilter = ref('ALL')
const keyword = ref('')

const ACCESS_STATUS = {
  ACTIVE: { label: '有效', tone: 'ok' },
  EXPIRING: { label: '即将到期', tone: 'warn' },
  EXPIRED: { label: '已过期', tone: 'danger' },
  SUSPENDED: { label: '已暂停', tone: 'gray' }
}

const SUBJECT_TYPES = {
  EMPLOYEE: '员工',
  CONTRACTOR: '承包商',
  VISITOR: '访客'
}

const filteredPermissions = computed(() => {
  const text = keyword.value.trim().toLowerCase()
  return props.permissions.filter(item => {
    if (statusFilter.value !== 'ALL' && item.status !== statusFilter.value) {
      return false
    }
    if (!text) {
      return true
    }
    return [item.subject, item.department, item.scope, item.doorGroups]
      .join(' ')
      .toLowerCase()
      .includes(text)
  })
})

const filteredRecords = computed(() => {
  const text = keyword.value.trim().toLowerCase()
  return props.records.filter(item => {
    if (resultFilter.value !== 'ALL' && item.result !== resultFilter.value) {
      return false
    }
    if (!text) {
      return true
    }
    return [item.person, item.door, item.buildingName, item.credential]
      .join(' ')
      .toLowerCase()
      .includes(text)
  })
})

const deniedCount = computed(() => props.records.filter(item => item.result === 'DENIED').length)
const expiringCount = computed(
  () => props.permissions.filter(item => ['EXPIRING', 'EXPIRED'].includes(item.status)).length
)

function permMeta(item) {
  return ACCESS_STATUS[item.status] || { label: item.status, tone: 'gray' }
}

function resultMeta(item) {
  const meta = ACCESS_RESULTS.find(entry => entry.value === item.result)
  return meta || { label: item.result, tone: 'gray' }
}
</script>

<template>
  <StatusState v-if="error" state="error" title="门禁与通行加载失败" :description="error" @retry="emit('retry')" />

  <div v-else class="eam-access-layout">
    <section class="eam-card">
      <header class="eam-card-head">
        <div>
          <h2>门禁权限</h2>
          <span class="eam-head-note">
            有效 {{ permissions.filter(item => item.status === 'ACTIVE').length }} 项 · 待处理到期
            {{ expiringCount }} 项
          </span>
        </div>
        <div class="eam-filters">
          <label class="eam-field">
            <span class="eam-field-label">状态</span>
            <select v-model="statusFilter" class="eam-select">
              <option value="ALL">全部状态</option>
              <option value="ACTIVE">有效</option>
              <option value="EXPIRING">即将到期</option>
              <option value="EXPIRED">已过期</option>
              <option value="SUSPENDED">已暂停</option>
            </select>
          </label>
          <div class="eam-search">
            <input v-model="keyword" class="eam-input" type="search" placeholder="人员 / 部门 / 门组" />
          </div>
        </div>
      </header>

      <div class="eam-card-body" style="padding: 0;">
        <StatusState v-if="loading && !permissions.length" state="loading" title="正在加载门禁权限…" />
        <StatusState
          v-else-if="!filteredPermissions.length"
          state="empty"
          title="暂无匹配的门禁权限"
          description="调整状态或关键词后重试。"
        />
        <div v-else style="overflow-x: auto;">
          <table class="eam-table" aria-label="门禁权限">
            <thead>
              <tr>
                <th style="width: 160px;">对象</th>
                <th>授权范围</th>
                <th>门组</th>
                <th style="width: 168px;">有效期</th>
                <th style="width: 100px;">凭证</th>
                <th style="width: 96px;">状态</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in filteredPermissions" :key="item.id">
                <td>
                  <div class="eam-cell-main">
                    <strong>{{ item.subject }}</strong>
                    <span class="eam-cell-sub">
                      {{ SUBJECT_TYPES[item.subjectType] || item.subjectType }} · {{ item.department || '—' }}
                    </span>
                  </div>
                </td>
                <td>
                  <div class="eam-cell-main">
                    <span>{{ item.scope }}</span>
                    <span class="eam-cell-sub">{{ item.buildingName }}</span>
                  </div>
                </td>
                <td>{{ item.doorGroups }}</td>
                <td class="eam-num">{{ item.validFrom }} ~ {{ item.validTo }}</td>
                <td>{{ item.credential }}</td>
                <td>
                  <StatusBadge :label="permMeta(item).label" :tone="permMeta(item).tone" />
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>
    </section>

    <section class="eam-card">
      <header class="eam-card-head">
        <div>
          <h2>通行记录</h2>
          <span class="eam-head-note">
            今日 {{ records.length }} 条 · 拒绝 {{ deniedCount }} 条
          </span>
        </div>
        <div class="eam-filters">
          <label class="eam-field">
            <span class="eam-field-label">结果</span>
            <select v-model="resultFilter" class="eam-select">
              <option value="ALL">全部结果</option>
              <option value="PASS">通行</option>
              <option value="DENIED">拒绝</option>
            </select>
          </label>
        </div>
      </header>

      <div class="eam-card-body" style="padding: 0;">
        <StatusState v-if="loading && !records.length" state="loading" title="正在加载通行记录…" />
        <StatusState
          v-else-if="!filteredRecords.length"
          state="empty"
          title="暂无匹配的通行记录"
          description="调整结果或关键词后重试。"
        />
        <div v-else style="overflow-x: auto;">
          <table class="eam-table" aria-label="通行记录">
            <thead>
              <tr>
                <th style="width: 150px;">时间</th>
                <th style="width: 170px;">通行人</th>
                <th>门禁点</th>
                <th style="width: 70px;">方向</th>
                <th style="width: 82px;">结果</th>
                <th style="width: 90px;">凭证</th>
                <th>说明</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in filteredRecords" :key="item.id">
                <td class="eam-num">{{ item.at }}</td>
                <td>
                  <div class="eam-cell-main">
                    <strong>{{ item.person }}</strong>
                    <span class="eam-cell-sub">{{ SUBJECT_TYPES[item.subjectType] || item.subjectType }}</span>
                  </div>
                </td>
                <td>
                  <div class="eam-cell-main">
                    <span>{{ item.door }}</span>
                    <span class="eam-cell-sub">{{ item.buildingName }}</span>
                  </div>
                </td>
                <td>{{ item.direction === 'IN' ? '进入' : '离开' }}</td>
                <td>
                  <StatusBadge :label="resultMeta(item).label" :tone="resultMeta(item).tone" />
                </td>
                <td>{{ item.credential }}</td>
                <td :class="{ 'eam-danger-text': item.reason }">{{ item.reason || '—' }}</td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>
    </section>
  </div>
</template>
