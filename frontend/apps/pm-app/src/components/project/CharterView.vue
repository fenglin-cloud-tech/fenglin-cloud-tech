<script setup>
import { reactive, watch } from 'vue'
import StatusState from '../StatusState.vue'
import { dateText, percent } from '../../format'

const props = defineProps({
  project: { type: Object, default: null },
  charter: { type: Object, default: null },
  loading: { type: Boolean, default: false },
  error: { type: String, default: '' },
  saving: { type: Boolean, default: false },
  canEdit: { type: Boolean, default: false }
})

const emit = defineEmits(['retry', 'save'])

const form = reactive({
  customer: '',
  manager: '',
  objective: '',
  scope: '',
  acceptance: '',
  deliverablesText: ''
})

function fill(source) {
  form.customer = source?.customer || ''
  form.manager = source?.manager || ''
  form.objective = source?.objective || ''
  form.scope = source?.scope || ''
  form.acceptance = source?.acceptance || ''
  form.deliverablesText = (source?.deliverables || []).join('\n')
}

watch(
  () => props.charter,
  value => fill(value || props.project),
  { immediate: true, deep: true }
)

function save() {
  emit('save', {
    customer: form.customer,
    manager: form.manager,
    objective: form.objective,
    scope: form.scope,
    acceptance: form.acceptance,
    deliverables: form.deliverablesText.split('\n').map(item => item.trim()).filter(Boolean),
    members: props.charter?.members || props.project?.members || []
  })
}
</script>

<template>
  <section>
    <StatusState v-if="loading" state="loading" title="正在加载项目章程…" />
    <StatusState
      v-else-if="error"
      state="error"
      title="项目章程加载失败"
      :description="error"
      @retry="emit('retry')"
    />
    <template v-else-if="project">
      <div class="pm-card">
        <div class="pm-card-head">
          <div>
            <h4>{{ project.name }} · 项目章程</h4>
            <span class="pm-muted">
              <span class="pm-cell-no">{{ project.no }}</span> · 更新于 {{ dateText(charter?.updatedAt || project.updatedAt) }}
            </span>
          </div>
          <div class="pm-actions">
            <span v-if="!canEdit" class="pm-muted" style="font-size: 11px;">无章程编辑权限 pm:project:write</span>
            <button v-if="canEdit" class="pm-btn small primary" type="button" :disabled="saving" @click="save">
              {{ saving ? '保存中…' : '保存章程' }}
            </button>
          </div>
        </div>

        <div class="pm-form-grid">
          <label class="pm-field">
            <span class="pm-field-label">客户 / 委托方</span>
            <input v-model="form.customer" class="pm-input" :disabled="!canEdit" aria-label="章程客户" />
          </label>
          <label class="pm-field">
            <span class="pm-field-label">项目经理</span>
            <input v-model="form.manager" class="pm-input" :disabled="!canEdit" aria-label="章程项目经理" />
          </label>
          <label class="pm-field is-span-2">
            <span class="pm-field-label">项目目标</span>
            <textarea v-model="form.objective" class="pm-textarea" rows="3" :disabled="!canEdit" aria-label="项目目标"></textarea>
          </label>
          <label class="pm-field is-span-2">
            <span class="pm-field-label">范围说明</span>
            <textarea v-model="form.scope" class="pm-textarea" rows="3" :disabled="!canEdit" aria-label="范围说明"></textarea>
          </label>
          <label class="pm-field is-span-2">
            <span class="pm-field-label">交付物清单（每行一项）</span>
            <textarea v-model="form.deliverablesText" class="pm-textarea" rows="4" :disabled="!canEdit" aria-label="交付物清单"></textarea>
          </label>
          <label class="pm-field is-span-2">
            <span class="pm-field-label">验收标准</span>
            <textarea v-model="form.acceptance" class="pm-textarea" rows="3" :disabled="!canEdit" aria-label="验收标准"></textarea>
          </label>
        </div>
      </div>

      <div class="pm-card">
        <div class="pm-card-head"><h4>项目团队</h4><span class="pm-muted">来自资源计划</span></div>
        <div class="pm-table-wrap">
          <table class="pm-table">
            <thead>
              <tr><th>成员</th><th>项目角色</th><th class="is-right">投入比例</th></tr>
            </thead>
            <tbody>
              <tr v-for="member in (charter?.members || project.members || [])" :key="`${member.name}-${member.role}`">
                <td><span class="pm-cell-main">{{ member.name }}</span></td>
                <td>{{ member.role || '—' }}</td>
                <td class="is-right"><span class="pm-num">{{ percent(member.allocation, 0) }}</span></td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>
    </template>
  </section>
</template>
