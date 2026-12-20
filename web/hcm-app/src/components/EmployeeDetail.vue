<script setup>
import { computed } from 'vue'
import StatusBadge from './StatusBadge.vue'
import StatusState from './StatusState.vue'
import { MOVEMENT_LABELS } from '../constants'

const props = defineProps({
  detail: { type: Object, default: null },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  canWrite: { type: Boolean, default: false },
  canOffboard: { type: Boolean, default: false },
  selfMode: { type: Boolean, default: false }
})

const emit = defineEmits(['back', 'action', 'retry'])

const employee = computed(() => props.detail?.employee || null)
const employment = computed(() => props.detail?.employment || null)
const contract = computed(() => props.detail?.contract || null)
const timeline = computed(() => props.detail?.timeline || [])
const movements = computed(() => props.detail?.movements || [])
const iamAccount = computed(() => projectIamAccount(props.detail?.employee?.iamAccount))
const IAM_STATUS_LABELS = { PENDING: '待激活', ACTIVE: '已启用', DISABLED: '已停用' }

function projectIamAccount(account) {
  if (!account) {
    return null
  }
  return { ...account, statusLabel: IAM_STATUS_LABELS[account.status] || account.status || '' }
}

const canRegularize = computed(() =>
  props.canWrite && employee.value?.status === 'PROBATION'
)
const canTransfer = computed(() =>
  props.canWrite && employee.value && employee.value.status !== 'OFFBOARDED'
)
const canOffboardNow = computed(() =>
  props.canOffboard && employee.value && employee.value.status !== 'OFFBOARDED'
)
</script>

<template>
  <section class="hcm-detail">
    <StatusState v-if="loading" state="loading" title="正在加载员工档案…" />
    <StatusState
      v-else-if="error"
      state="error"
      title="员工档案加载失败"
      :description="error"
      @retry="emit('retry')"
    />

    <template v-else-if="detail">
      <div class="hcm-card hcm-detail-head">
        <div class="hcm-person hcm-person-lg">
          <span class="hcm-avatar xl" aria-hidden="true">{{ employee.name.charAt(0) }}</span>
          <div class="hcm-detail-title">
            <div class="hcm-name-line">
              <h3>{{ employee.name }}</h3>
              <StatusBadge :status="employee.status" />
            </div>
            <p class="hcm-muted">
              {{ employee.employeeNo }} · {{ employment.departmentPath }} · {{ employment.positionName }}
            </p>
            <div class="hcm-tags">
              <span class="hcm-tag">{{ employment.level }}</span>
              <span class="hcm-tag">{{ employment.employmentType }}</span>
              <span class="hcm-tag">{{ employment.workLocation }}</span>
              <span class="hcm-tag">司龄 {{ employment.tenureMonths }} 个月</span>
            </div>
          </div>
        </div>
        <div class="hcm-actions">
          <button
            v-if="canRegularize"
            class="hcm-btn small"
            type="button"
            @click="emit('action', 'regularize')"
          >
            办理转正
          </button>
          <button
            v-if="canTransfer"
            class="hcm-btn small"
            type="button"
            @click="emit('action', 'transfer')"
          >
            办理调岗
          </button>
          <button
            v-if="canOffboardNow"
            class="hcm-btn small danger"
            type="button"
            @click="emit('action', 'offboard')"
          >
            办理离职
          </button>
          <button v-if="!selfMode" class="hcm-btn small ghost" type="button" @click="emit('back')">
            返回花名册
          </button>
        </div>
      </div>

      <div class="hcm-grid-2">
        <div class="hcm-card">
          <div class="hcm-card-head"><h3>基本信息</h3></div>
          <dl class="hcm-kv">
            <dt>姓名</dt><dd>{{ employee.name }}</dd>
            <dt>性别</dt><dd>{{ employee.gender }}</dd>
            <dt>工号</dt><dd>{{ employee.employeeNo }}</dd>
            <dt>手机号</dt><dd>{{ employee.phone }}</dd>
            <dt>邮箱</dt><dd>{{ employee.email }}</dd>
            <dt>工作地点</dt><dd>{{ employee.workLocation }}</dd>
          </dl>
        </div>

        <div class="hcm-card">
          <div class="hcm-card-head"><h3>任职信息</h3></div>
          <dl class="hcm-kv">
            <dt>所属部门</dt><dd>{{ employment.departmentName }}</dd>
            <dt>部门层级</dt><dd>{{ employment.departmentPath }}</dd>
            <dt>岗位</dt><dd>{{ employment.positionName }}</dd>
            <dt>职级</dt><dd>{{ employment.level }}</dd>
            <dt>直属上级</dt><dd>{{ employment.managerName }}</dd>
            <dt>入职日期</dt><dd>{{ employment.hireDate }}</dd>
            <dt>转正日期</dt><dd>{{ employment.regularDate }}</dd>
            <dt>用工类型</dt><dd>{{ employment.employmentType }}</dd>
          </dl>
        </div>

        <div class="hcm-card">
          <div class="hcm-card-head"><h3>合同信息</h3></div>
          <dl class="hcm-kv">
            <dt>合同编号</dt><dd>{{ contract.contractNo }}</dd>
            <dt>合同类型</dt><dd>{{ contract.type }}</dd>
            <dt>合同开始</dt><dd>{{ contract.startDate }}</dd>
            <dt>合同结束</dt><dd>{{ contract.endDate }}</dd>
            <dt>签订次数</dt><dd>{{ contract.signCount }} 次</dd>
            <dt>合同状态</dt><dd>{{ contract.status }}</dd>
          </dl>
        </div>

        <div v-if="iamAccount" class="hcm-card">
          <div class="hcm-card-head"><h3>系统账号</h3></div>
          <dl class="hcm-kv">
            <dt>IAM 账号</dt><dd>{{ iamAccount.username }}</dd>
            <dt>账号状态</dt><dd>{{ iamAccount.statusLabel }}</dd>
          </dl>
        </div>

        <div class="hcm-card">
          <div class="hcm-card-head">
            <h3>员工时间线</h3>
            <span class="hcm-muted">{{ timeline.length }} 个节点</span>
          </div>
          <ol v-if="timeline.length" class="hcm-timeline">
            <li v-for="item in timeline" :key="item.id">
              <span class="hcm-timeline-dot" aria-hidden="true"></span>
              <div>
                <div class="hcm-timeline-title">{{ item.title }}</div>
                <div class="hcm-muted hcm-timeline-detail">{{ item.detail }}</div>
                <div class="hcm-muted hcm-timeline-meta">{{ item.at }} · {{ item.operator }}</div>
              </div>
            </li>
          </ol>
          <p v-else class="hcm-muted hcm-empty-line">暂无时间线记录。</p>
        </div>
      </div>

      <div class="hcm-card">
        <div class="hcm-card-head">
          <h3>入转调离记录</h3>
          <span class="hcm-muted">共 {{ movements.length }} 条</span>
        </div>
        <div v-if="movements.length" class="hcm-table-wrap">
          <table class="hcm-table">
            <thead>
              <tr>
                <th>类型</th>
                <th>生效日期</th>
                <th>部门变化</th>
                <th>岗位变化</th>
                <th>操作人</th>
                <th>说明</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="item in movements" :key="item.id">
                <td data-label="类型"><span class="hcm-tag">{{ MOVEMENT_LABELS[item.type] || item.type }}</span></td>
                <td data-label="生效日期">{{ item.effectiveDate }}</td>
                <td data-label="部门变化">{{ item.fromDepartment }} → {{ item.toDepartment }}</td>
                <td data-label="岗位变化">{{ item.fromPosition }} → {{ item.toPosition }}</td>
                <td data-label="操作人">{{ item.operator }}</td>
                <td data-label="说明">{{ item.remark }}</td>
              </tr>
            </tbody>
          </table>
        </div>
        <p v-else class="hcm-muted hcm-empty-line">暂无入转调离记录。</p>
      </div>
    </template>
  </section>
</template>
