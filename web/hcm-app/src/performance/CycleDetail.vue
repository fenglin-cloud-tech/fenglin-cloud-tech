<script setup>
import { computed } from 'vue'
import StatusState from '../components/StatusState.vue'
import { cycleStatusMeta, cycleTypeLabel, gradeMeta, resultStatusMeta } from './constants'

const props = defineProps({
  detail: { type: Object, default: null },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  canClose: { type: Boolean, default: false }
})

const emit = defineEmits(['close', 'retry', 'close-cycle', 'select-cycle'])

const cycle = computed(() => props.detail?.cycle || null)
const distribution = computed(() => props.detail?.distribution || [])
const results = computed(() => props.detail?.results || [])
const goals = computed(() => props.detail?.goals || [])
const maxRatio = computed(() => Math.max(1, ...distribution.value.map(item => item.ratio || 0)))
</script>

<template>
  <div class="hcm-mask" @click.self="emit('close')">
    <div class="hcm-modal wide" role="dialog" aria-modal="true" aria-label="绩效周期详情">
      <div class="hcm-modal-head">
        <div>
          <h3>{{ cycle?.name || '绩效周期详情' }}</h3>
          <p class="hcm-modal-sub hcm-muted">
            <span>{{ cycle?.code }} · {{ cycleTypeLabel(cycle?.type) }}</span>
            <span v-if="cycle" class="hcm-badge" :class="`tone-${cycleStatusMeta(cycle.status).tone}`">{{ cycleStatusMeta(cycle.status).label }}</span>
            <span>{{ cycle?.periodStart }} 至 {{ cycle?.periodEnd }}</span>
          </p>
        </div>
        <button class="hcm-icon-btn" type="button" aria-label="关闭" @click="emit('close')">×</button>
      </div>

      <div class="hcm-modal-body">
        <StatusState v-if="loading" state="loading" title="正在加载周期详情…" />
        <StatusState v-else-if="error" state="error" title="周期详情加载失败" :description="error" @retry="emit('retry')" />
        <template v-else-if="cycle">
          <p class="hcm-detail-text">{{ cycle.description }}</p>

          <section class="hcm-kpi-row five">
            <div class="hcm-kpi">
              <span>参与人数</span>
              <b>{{ cycle.participants }}</b>
            </div>
            <div class="hcm-kpi">
              <span>目标数量</span>
              <b>{{ cycle.stats?.goalCount || goals.length }}</b>
            </div>
            <div class="hcm-kpi">
              <span>平均进度</span>
              <b>{{ cycle.stats?.avgProgress || 0 }}%</b>
            </div>
            <div class="hcm-kpi">
              <span>评价完成</span>
              <b>{{ cycle.stats?.reviewSubmitted || 0 }}/{{ cycle.stats?.reviewTotal || 0 }}</b>
            </div>
            <div class="hcm-kpi">
              <span>结果校准</span>
              <b>{{ cycle.stats?.calibrated || 0 }}/{{ cycle.stats?.resultTotal || 0 }}</b>
            </div>
          </section>

          <section class="hcm-detail-block">
            <h4>阶段进度</h4>
            <ol class="hcm-phase-rail">
              <li v-for="phase in cycle.phases" :key="phase.key" :class="`is-${(phase.status || 'PENDING').toLowerCase()}`">
                <span class="hcm-phase-dot" aria-hidden="true"></span>
                <div>
                  <b>{{ phase.label }}</b>
                  <p class="hcm-muted">{{ phase.start }} ~ {{ phase.end }}</p>
                </div>
                <span class="hcm-badge" :class="phase.status === 'DONE' ? 'tone-ok' : phase.status === 'ACTIVE' ? 'tone-info' : 'tone-gray'">
                  {{ phase.status === 'DONE' ? '已完成' : phase.status === 'ACTIVE' ? '进行中' : '未开始' }}
                </span>
              </li>
            </ol>
          </section>

          <section class="hcm-detail-block">
            <h4>结果分布</h4>
            <div class="hcm-distribution">
              <div v-for="item in distribution" :key="item.grade" class="hcm-distribution-row">
                <span class="hcm-distribution-label">{{ item.label }}</span>
                <div class="hcm-distribution-bar">
                  <span :style="{ width: `${Math.max(4, (item.ratio / maxRatio) * 100)}%` }"></span>
                </div>
                <span class="hcm-muted">{{ item.count }} 人 · {{ item.ratio }}%</span>
              </div>
            </div>
          </section>

          <section class="hcm-detail-block">
            <h4>校准结果</h4>
            <div v-if="!results.length" class="hcm-empty-line hcm-muted">暂无校准结果</div>
            <div v-else class="hcm-table-wrap">
              <table class="hcm-table">
                <thead>
                  <tr>
                    <th>员工</th>
                    <th>部门</th>
                    <th>自评</th>
                    <th>上级评</th>
                    <th>互评</th>
                    <th>终评</th>
                    <th>等级</th>
                    <th>状态</th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="row in results" :key="row.id">
                    <td>{{ row.employeeName }}</td>
                    <td>{{ row.departmentName }}</td>
                    <td>{{ row.selfScore || '—' }}</td>
                    <td>{{ row.managerScore || '—' }}</td>
                    <td>{{ row.peerScore || '—' }}</td>
                    <td><b>{{ row.finalScore }}</b></td>
                    <td>
                      <span class="hcm-badge" :class="`tone-${gradeMeta(row.calibratedGrade || row.grade).tone}`">
                        {{ gradeMeta(row.calibratedGrade || row.grade).label }}
                      </span>
                    </td>
                    <td>
                      <span class="hcm-badge" :class="`tone-${resultStatusMeta(row.status).tone}`">{{ resultStatusMeta(row.status).label }}</span>
                    </td>
                  </tr>
                </tbody>
              </table>
            </div>
          </section>
        </template>
      </div>

      <div class="hcm-modal-foot">
        <span v-if="!canClose" class="hcm-muted hcm-foot-hint">周期关闭已禁用：缺少 hcm:perf:close 权限</span>
        <button class="hcm-btn ghost" type="button" @click="emit('select-cycle', cycle?.id)">查看目标与评价</button>
        <button
          v-if="cycle && cycle.status !== 'CLOSED'"
          class="hcm-btn primary"
          type="button"
          :disabled="!canClose"
          @click="emit('close-cycle', cycle)"
        >
          关闭周期并发布结果
        </button>
        <button class="hcm-btn ghost" type="button" @click="emit('close')">关闭</button>
      </div>
    </div>
  </div>
</template>
