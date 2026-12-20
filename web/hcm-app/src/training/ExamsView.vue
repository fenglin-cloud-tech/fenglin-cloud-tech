<script setup>
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import StatusState from '../components/StatusState.vue'
import { EXAM_STATUSES, QUESTION_TYPES, QUESTION_TYPE_MAP, examStatusMeta } from './constants'

const props = defineProps({
  client: { type: Object, required: true },
  canWrite: { type: Boolean, default: false }
})

const emit = defineEmits(['changed'])

const data = reactive({ items: [], loading: true, error: '', summary: {} })
const filters = reactive({ status: 'ALL' })
const bank = reactive({
  open: false,
  exam: null,
  items: [],
  loading: false,
  error: '',
  notice: '',
  formOpen: false,
  form: null,
  formError: '',
  busy: false
})
const toast = ref('')
let toastTimer = null

const hasItems = computed(() => data.items.length > 0)

function flash(text) {
  toast.value = text
  clearTimeout(toastTimer)
  toastTimer = setTimeout(() => {
    toast.value = ''
  }, 3800)
}

async function load() {
  data.loading = true
  data.error = ''
  try {
    const result = await props.client.trainingExams({ status: filters.status })
    data.items = result?.items || []
    data.summary = result?.summary || {}
  } catch (e) {
    data.error = e.message || '考试与题库加载失败'
  } finally {
    data.loading = false
  }
}

async function openBank(exam) {
  bank.open = true
  bank.exam = exam
  bank.items = []
  bank.loading = true
  bank.error = ''
  bank.notice = ''
  bank.formOpen = false
  try {
    const result = await props.client.trainingExamQuestions(exam.id)
    bank.items = result?.items || []
    // 真实契约没有题库查询接口：空态时说明原因，避免误判为加载失败
    bank.notice = result?.exam
      ? ''
      : '当前接口契约未提供题库查询接口，新增试题提交后不会在列表中回显，发布考试时按题量组卷。'
  } catch (e) {
    bank.error = e.message || '题库加载失败'
  } finally {
    bank.loading = false
  }
}

function blankQuestion() {
  return {
    type: 'SINGLE',
    stem: '',
    options: [
      { key: 'A', text: '' },
      { key: 'B', text: '' },
      { key: 'C', text: '' },
      { key: 'D', text: '' }
    ],
    answer: '',
    score: 5,
    analysis: ''
  }
}

function openQuestionForm() {
  bank.form = blankQuestion()
  bank.formError = ''
  bank.formOpen = true
}

async function saveQuestion() {
  bank.formError = ''
  if (!bank.form.stem.trim()) {
    bank.formError = '请填写题干'
    return
  }
  if (!bank.form.answer.trim()) {
    bank.formError = '请设置正确答案'
    return
  }
  if (bank.form.options.some(option => !option.text.trim())) {
    bank.formError = '请补全全部选项内容'
    return
  }
  bank.busy = true
  try {
    await props.client.createTrainingQuestion(bank.exam.id, {
      ...bank.form,
      stem: bank.form.stem.trim(),
      score: Number(bank.form.score) || 0
    })
    bank.formOpen = false
    flash('试题已加入题库')
    emit('changed', '试题已新增')
    const result = await props.client.trainingExamQuestions(bank.exam.id)
    bank.items = result?.items || []
    await load()
  } catch (e) {
    bank.formError = e.message || '试题保存失败'
  } finally {
    bank.busy = false
  }
}

onMounted(load)
onBeforeUnmount(() => clearTimeout(toastTimer))
</script>

<template>
  <div class="hcm-training-exams">
    <section class="hcm-kpi-row five">
      <div class="hcm-kpi">
        <span>考试总数</span>
        <b>{{ data.summary.total || data.items.length }}</b>
      </div>
      <div class="hcm-kpi">
        <span>已发布</span>
        <b>{{ data.summary.published || 0 }}</b>
      </div>
      <div class="hcm-kpi">
        <span>草稿</span>
        <b>{{ data.summary.draft || 0 }}</b>
      </div>
      <div class="hcm-kpi">
        <span>题库题量</span>
        <b>{{ data.summary.questions || 0 }}</b>
      </div>
      <div class="hcm-kpi">
        <span>平均通过率</span>
        <b>{{ data.summary.avgPassRate || 0 }}%</b>
      </div>
    </section>

    <section class="hcm-card hcm-toolbar">
      <div class="recruit-inline-filters">
        <label class="hcm-field">
          <span>考试状态</span>
          <select v-model="filters.status" aria-label="按考试状态筛选" @change="load">
            <option value="ALL">全部状态</option>
            <option v-for="item in EXAM_STATUSES" :key="item.value" :value="item.value">{{ item.label }}</option>
          </select>
        </label>
      </div>
      <div class="hcm-toolbar-right">
        <button class="hcm-btn small" type="button" @click="load">刷新</button>
      </div>
    </section>

    <StatusState v-if="data.loading" state="loading" title="正在加载考试与题库…" />
    <StatusState v-else-if="data.error" state="error" title="考试与题库加载失败" :description="data.error" @retry="load" />
    <StatusState v-else-if="!hasItems" state="empty" title="暂无考试" description="在课程结业时创建考试并维护题库，学员完成后自动记录成绩。" />

    <section v-else class="hcm-card hcm-table-wrap">
      <table class="hcm-table">
        <thead>
          <tr>
            <th>考试</th>
            <th>关联课程</th>
            <th class="right">题量</th>
            <th class="right">总分</th>
            <th class="right">及格分</th>
            <th class="right">参考人数</th>
            <th class="right">通过率</th>
            <th>状态</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="exam in data.items" :key="exam.id">
            <td>
              <p class="hcm-cell-main">{{ exam.title }}</p>
              <p class="hcm-muted hcm-cell-sub">时长 {{ exam.duration }} 分钟 · 更新 {{ exam.updatedAt }}</p>
            </td>
            <td>{{ exam.courseTitle }}</td>
            <td class="right">{{ exam.questionCount }}</td>
            <td class="right">{{ exam.totalScore }}</td>
            <td class="right">{{ exam.passScore }}</td>
            <td class="right">{{ exam.participants }}</td>
            <td class="right">{{ exam.passRate }}%</td>
            <td>
              <span class="hcm-badge" :class="`tone-${examStatusMeta(exam.status).tone}`">
                {{ examStatusMeta(exam.status).label }}
              </span>
            </td>
            <td>
              <button class="hcm-btn small ghost" type="button" @click="openBank(exam)">题库</button>
            </td>
          </tr>
        </tbody>
      </table>
    </section>

    <div v-if="bank.open" class="hcm-mask" @click.self="bank.open = false">
      <div class="hcm-modal wide" role="dialog" aria-modal="true" aria-label="考试题库">
        <div class="hcm-modal-head">
          <div>
            <h3>{{ bank.exam?.title }} · 题库</h3>
            <p class="hcm-modal-sub hcm-muted">
              共 {{ bank.items.length }} 题 · 总分 {{ bank.exam?.totalScore }} · 及格 {{ bank.exam?.passScore }}
            </p>
          </div>
          <button class="hcm-icon-btn" type="button" aria-label="关闭" @click="bank.open = false">×</button>
        </div>
        <div class="hcm-modal-body">
          <div class="hcm-actions" style="justify-content: flex-end; margin-bottom: 10px;">
            <button
              class="hcm-btn small"
              type="button"
              :disabled="!canWrite"
              :title="canWrite ? '' : '缺少 hcm:training:write 权限'"
              @click="openQuestionForm"
            >
              新增试题
            </button>
          </div>

          <StatusState v-if="bank.loading" state="loading" title="正在加载题库…" />
          <StatusState v-else-if="bank.error" state="error" title="题库加载失败" :description="bank.error" />
          <StatusState v-else-if="!bank.items.length" state="empty" title="题库为空" description="新增试题后，考试发布时将按题量随机组卷。" />
          <p v-if="bank.notice" class="hcm-perm-hint">{{ bank.notice }}</p>

          <ol v-else class="hcm-training-question-list">
            <li v-for="(question, index) in bank.items" :key="question.id">
              <div class="hcm-training-question-head">
                <span class="hcm-badge tone-info">{{ QUESTION_TYPE_MAP[question.type] || question.type }}</span>
                <span class="hcm-muted">第 {{ index + 1 }} 题 · {{ question.score }} 分</span>
              </div>
              <p class="hcm-cell-main">{{ question.stem }}</p>
              <div class="hcm-training-options">
                <span v-for="option in question.options" :key="option.key" :class="{ correct: question.answer.includes(option.key) }">
                  {{ option.key }}. {{ option.text }}
                </span>
              </div>
              <p class="hcm-muted hcm-cell-sub">正确答案：{{ question.answer }} · 解析：{{ question.analysis || '暂无' }}</p>
            </li>
          </ol>

          <div v-if="bank.formOpen" class="hcm-training-question-form">
            <h4>新增试题</h4>
            <div class="hcm-form-grid">
              <label class="hcm-field">
                <span>题型</span>
                <select v-model="bank.form.type">
                  <option v-for="item in QUESTION_TYPES" :key="item.value" :value="item.value">{{ item.label }}</option>
                </select>
              </label>
              <label class="hcm-field">
                <span>分值</span>
                <input v-model.number="bank.form.score" type="number" min="1" max="100" />
              </label>
              <label class="hcm-field" style="grid-column: span 2;">
                <span>题干 *</span>
                <textarea v-model="bank.form.stem" rows="2" placeholder="如：等保三级对敏感数据存储的要求是？" />
              </label>
              <label v-for="option in bank.form.options" :key="option.key" class="hcm-field">
                <span>选项 {{ option.key }}</span>
                <input v-model="option.text" type="text" :placeholder="`选项 ${option.key} 内容`" />
              </label>
              <label class="hcm-field" style="grid-column: span 2;">
                <span>正确答案 *</span>
                <input v-model="bank.form.answer" type="text" placeholder="单选填 A，多选填 ABD" />
              </label>
              <label class="hcm-field" style="grid-column: span 2;">
                <span>解析</span>
                <textarea v-model="bank.form.analysis" rows="2" placeholder="说明答案依据" />
              </label>
            </div>
            <p v-if="bank.formError" class="hcm-form-error">{{ bank.formError }}</p>
            <div class="hcm-actions" style="justify-content: flex-end; margin-top: 10px;">
              <button class="hcm-btn ghost small" type="button" @click="bank.formOpen = false">取消</button>
              <button class="hcm-btn primary small" type="button" :disabled="bank.busy" @click="saveQuestion">
                {{ bank.busy ? '保存中…' : '保存试题' }}
              </button>
            </div>
          </div>
        </div>
        <div class="hcm-modal-foot">
          <button class="hcm-btn ghost" type="button" @click="bank.open = false">关闭</button>
        </div>
      </div>
    </div>

    <div v-if="toast" class="hcm-toast" role="status" aria-live="polite">{{ toast }}</div>
  </div>
</template>
