<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { GapNotice, PageHeader } from '@fenglin/ui-admin'
import { intelligenceApi, type AiRecord } from '@fenglin/api-client'
import { useAuthStore } from '@/stores/auth'
import { describeError } from '@/utils/error'

const auth = useAuthStore()
const canWrite = auth.can('ai:writing:use')
const canSummarize = auth.can('ai:summarize:use')
const canTranslate = auth.can('ai:translate:use')

const activeTab = ref('write')
const input = ref('')
const targetLang = ref('英文')
const loading = ref(false)
const error = ref('')
const result = ref<AiRecord | null>(null)
const resultText = ref('')
const degraded = ref(false)

const gapItems = [
  '文本能力依赖平台 AI 网关（chat 模型）；网关不可用时后端会直接返回错误，页面如实展示错误信息。',
  '每次生成结果按用户留痕，可在下方历史记录中回看、收藏或删除；数据按租户 RLS 隔离。',
  '三个能力分别需要 ai:writing:use、ai:summarize:use、ai:translate:use，无权限的标签页不会发起请求。',
]

const tabs = computed(() => [
  { name: 'write', label: '写作', allowed: canWrite, permission: 'ai:writing:use' },
  { name: 'summarize', label: '摘要', allowed: canSummarize, permission: 'ai:summarize:use' },
  { name: 'translate', label: '翻译', allowed: canTranslate, permission: 'ai:translate:use' },
])

const langOptions = reactive(['英文', '中文', '日文', '韩文', '法文', '德文'])

const currentTab = computed(() => tabs.value.find((item) => item.name === activeTab.value))

const canRun = computed(() => Boolean(currentTab.value?.allowed))

const placeholder = computed(() => {
  if (activeTab.value === 'write') return '输入要点、提纲或零散素材，生成正式文稿'
  if (activeTab.value === 'summarize') return '粘贴需要总结的长文本，保留关键数字与结论'
  return '粘贴需要翻译的文本'
})

function pickText(data: AiRecord): string {
  const candidates = [data.content, data.answer, data.result, data.text, data.output]
  const found = candidates.find((item) => typeof item === 'string' && item.trim().length > 0)
  if (found) return String(found)
  return ''
}

function switchTab(name: string) {
  if (activeTab.value === name) return
  activeTab.value = name
  result.value = null
  resultText.value = ''
  error.value = ''
  degraded.value = false
}

function clearAll() {
  input.value = ''
  result.value = null
  resultText.value = ''
  error.value = ''
  degraded.value = false
}

async function run() {
  if (!input.value.trim()) {
    ElMessage.warning('请输入文本内容')
    return
  }
  if (activeTab.value === 'translate' && !targetLang.value.trim()) {
    ElMessage.warning('请选择目标语言')
    return
  }
  loading.value = true
  error.value = ''
  result.value = null
  resultText.value = ''
  degraded.value = false
  try {
    let data: AiRecord
    if (activeTab.value === 'write') {
      data = await intelligenceApi.copilot.write({ text: input.value.trim() })
    } else if (activeTab.value === 'summarize') {
      data = await intelligenceApi.copilot.summarize({ text: input.value.trim() })
    } else {
      data = await intelligenceApi.copilot.translate({ text: input.value.trim(), target_lang: targetLang.value })
    }
    result.value = data
    resultText.value = pickText(data)
    degraded.value = Boolean(data.degraded)
    activeRecordId.value = data.record_id ?? null
    historyPage.value = 1
    loadHistory()
  } catch (err) {
    error.value = describeError(err)
  } finally {
    loading.value = false
  }
}

function copyResult() {
  if (!resultText.value) return
  navigator.clipboard
    .writeText(resultText.value)
    .then(() => ElMessage.success('已复制'))
    .catch(() => ElMessage.error('复制失败，请手动选择文本'))
}

// ---------- 历史记录与收藏 ----------
const historyLoading = ref(false)
const history = ref<AiRecord[]>([])
const historyTotal = ref(0)
const historyPage = ref(1)
const historySize = ref(10)
const historyMode = ref('')
const onlyFavorite = ref(false)
const activeRecordId = ref<string | number | null>(null)

const modeLabels: Record<string, string> = {
  WRITE: '写作',
  SUMMARIZE: '摘要',
  TRANSLATE: '翻译',
}

function modeTab(mode: string): string {
  return String(mode || '').toLowerCase()
}

function summaryText(value: unknown, max = 60): string {
  const text = String(value ?? '').replace(/\s+/g, ' ').trim()
  return text.length > max ? `${text.slice(0, max)}…` : text
}

function formatTime(value: unknown): string {
  if (!value) return '-'
  const date = new Date(String(value))
  return Number.isNaN(date.getTime()) ? String(value) : date.toLocaleString('zh-CN', { hour12: false })
}

async function loadHistory() {
  historyLoading.value = true
  try {
    const page = await intelligenceApi.copilot.textRecords({
      page: historyPage.value,
      size: historySize.value,
      ...(historyMode.value ? { mode: historyMode.value } : {}),
      ...(onlyFavorite.value ? { favorite: true } : {}),
    })
    history.value = page.records ?? []
    historyTotal.value = page.total ?? 0
  } catch (err) {
    ElMessage.error(describeError(err))
  } finally {
    historyLoading.value = false
  }
}

function searchHistory() {
  historyPage.value = 1
  loadHistory()
}

function viewRecord(row: AiRecord) {
  const tab = modeTab(String(row.mode))
  if (tabs.value.some((item) => item.name === tab && item.allowed)) {
    activeTab.value = tab
  }
  activeRecordId.value = row.id
  input.value = row.input_text ?? ''
  result.value = row
  resultText.value = pickText(row)
  degraded.value = Boolean(row.degraded)
  error.value = ''
  window.scrollTo({ top: 0, behavior: 'smooth' })
}

async function toggleFavorite(row: AiRecord) {
  try {
    const data = await intelligenceApi.copilot.favoriteTextRecord(row.id, !row.favorite)
    row.favorite = Boolean(data.favorite)
    ElMessage.success(data.favorite ? '已收藏' : '已取消收藏')
    if (onlyFavorite.value) loadHistory()
  } catch (err) {
    ElMessage.error(describeError(err))
  }
}

async function removeRecord(row: AiRecord) {
  try {
    await ElMessageBox.confirm('删除后该条历史记录不再展示，确认删除？', '删除历史记录', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  try {
    await intelligenceApi.copilot.deleteTextRecord(row.id)
    if (activeRecordId.value === row.id) {
      activeRecordId.value = null
    }
    ElMessage.success('已删除')
    loadHistory()
  } catch (err) {
    ElMessage.error(describeError(err))
  }
}

function onHistoryPageChange(page: number) {
  historyPage.value = page
  loadHistory()
}

onMounted(loadHistory)
</script>

<template>
  <div>
    <PageHeader
      module="丰麟云智"
      title="文本工具箱"
      description="写作、摘要与翻译；文本由 /copilot/text:* 接口调用平台 AI 网关生成。"
    >
      <template #actions>
        <el-button @click="clearAll">清空</el-button>
      </template>
    </PageHeader>

    <el-alert v-if="error" type="error" :closable="false" show-icon :title="error" style="margin-bottom: 12px" />
    <GapNotice :items="gapItems" />

    <el-card shadow="never">
      <el-tabs v-model="activeTab" @tab-change="(name: string | number) => switchTab(String(name))">
        <el-tab-pane v-for="tab in tabs" :key="tab.name" :name="tab.name" :label="tab.label">
          <el-alert
            v-if="!tab.allowed"
            type="info"
            :closable="false"
            show-icon
            :title="`缺少权限 ${tab.permission}，该能力不可用。`"
          />
          <template v-else>
            <el-form label-width="80px" size="small">
              <el-form-item v-if="tab.name === 'translate'" label="目标语言">
                <el-select v-model="targetLang" style="width: 200px">
                  <el-option v-for="lang in langOptions" :key="lang" :label="lang" :value="lang" />
                </el-select>
              </el-form-item>
              <el-form-item label="输入文本">
                <el-input
                  v-model="input"
                  type="textarea"
                  :rows="8"
                  maxlength="4000"
                  show-word-limit
                  :placeholder="placeholder"
                />
              </el-form-item>
              <el-form-item>
                <el-button type="primary" :loading="loading" :disabled="!canRun" @click="run">
                  {{ tab.name === 'write' ? '生成文稿' : tab.name === 'summarize' ? '生成摘要' : '开始翻译' }}
                </el-button>
              </el-form-item>
            </el-form>

            <el-divider content-position="left">处理结果</el-divider>
            <div v-loading="loading" class="result-box">
              <el-alert
                v-if="degraded"
                type="warning"
                :closable="false"
                show-icon
                title="平台 AI 网关返回降级结果（degraded=true），内容可能来自兜底策略。"
                style="margin-bottom: 8px"
              />
              <template v-if="resultText">
                <div class="result-text">{{ resultText }}</div>
                <div class="result-meta">
                  <span class="fl-muted">
                    {{ result?.mode || tab.name }} · 输入 token {{ result?.token_in ?? '-' }} · 输出 token
                    {{ result?.token_out ?? '-' }}
                  </span>
                  <el-button link type="primary" @click="copyResult">复制</el-button>
                </div>
              </template>
              <el-empty v-else-if="!loading" description="暂无结果，请在上方输入文本后执行" :image-size="70" />
            </div>
          </template>
        </el-tab-pane>
      </el-tabs>
    </el-card>

    <el-card shadow="never" style="margin-top: 12px">
      <template #header>
        <div class="history-header">
          <span>历史记录与收藏</span>
          <div class="history-filters">
            <el-select v-model="historyMode" size="small" style="width: 120px" @change="searchHistory">
              <el-option label="全部类型" value="" />
              <el-option label="写作" value="WRITE" />
              <el-option label="摘要" value="SUMMARIZE" />
              <el-option label="翻译" value="TRANSLATE" />
            </el-select>
            <el-switch
              v-model="onlyFavorite"
              size="small"
              active-text="仅看收藏"
              @change="searchHistory"
            />
            <el-button size="small" :loading="historyLoading" @click="loadHistory">刷新</el-button>
          </div>
        </div>
      </template>
      <el-table v-loading="historyLoading" :data="history" size="small" empty-text="暂无历史记录">
        <el-table-column label="时间" width="170">
          <template #default="{ row }">{{ formatTime(row.created_at) }}</template>
        </el-table-column>
        <el-table-column label="类型" width="80">
          <template #default="{ row }">
            <el-tag size="small">{{ modeLabels[row.mode] || row.mode }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="输入" min-width="180">
          <template #default="{ row }">{{ summaryText(row.input_text) }}</template>
        </el-table-column>
        <el-table-column label="输出" min-width="220">
          <template #default="{ row }">{{ summaryText(row.output_text, 90) }}</template>
        </el-table-column>
        <el-table-column label="收藏" width="70" align="center">
          <template #default="{ row }">
            <el-button
              link
              :type="row.favorite ? 'warning' : 'info'"
              @click="toggleFavorite(row)"
            >
              {{ row.favorite ? '★' : '☆' }}
            </el-button>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="130" align="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="viewRecord(row)">查看</el-button>
            <el-button link type="danger" @click="removeRecord(row)">删除</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination
        v-if="historyTotal > historySize"
        style="margin-top: 8px; justify-content: flex-end"
        layout="total, prev, pager, next"
        :total="historyTotal"
        :page-size="historySize"
        :current-page="historyPage"
        @current-change="onHistoryPageChange"
      />
    </el-card>
  </div>
</template>

<style scoped>
.result-box {
  min-height: 140px;
}
.result-text {
  padding: 12px;
  background: var(--el-fill-color-lighter);
  border-radius: 4px;
  font-size: 13px;
  line-height: 1.8;
  white-space: pre-wrap;
  word-break: break-word;
}
.result-meta {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-top: 8px;
}
.fl-muted {
  color: var(--fl-color-text-secondary);
  font-size: 12px;
}
.history-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}
.history-filters {
  display: flex;
  align-items: center;
  gap: 12px;
}
</style>
