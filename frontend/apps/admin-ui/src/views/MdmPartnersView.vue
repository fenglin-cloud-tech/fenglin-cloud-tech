<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { PageHeader, GapNotice, ID_COLUMN_WIDTH } from '@fenglin/ui-admin'
import {
  mdmApi,
  type MdmAliasView,
  type MdmPartnerCandidate,
  type MdmPartnerCreateResult,
  type MdmPartnerView,
  type MdmResolveView,
} from '@fenglin/api-client'
import { describeError } from '@/utils/error'

const rows = ref<MdmPartnerView[]>([])
const loading = ref(false)
const error = ref('')
const query = reactive({
  keyword: '',
  status: '',
  page: 1,
  size: 20,
})
const hasNext = ref(false)

const createVisible = ref(false)
const creating = ref(false)
const createError = ref('')
const candidates = ref<MdmPartnerCandidate[]>([])
const createForm = reactive({
  name: '',
  short_name: '',
  unified_credit_code: '',
  legal_rep: '',
  contact_name: '',
  contact_phone: '',
  contact_email: '',
  partner_type: 'BOTH',
  source_domain: 'PLATFORM',
  source_ref: '',
  remark: '',
})

const detailVisible = ref(false)
const detailLoading = ref(false)
const detail = ref<MdmPartnerView | null>(null)
const aliases = ref<MdmAliasView[]>([])
const resolved = ref<MdmResolveView | null>(null)

const mergeVisible = ref(false)
const merging = ref(false)
const mergeError = ref('')
const lastMergeId = ref('')
const mergeForm = reactive({ source_id: '', target_id: '', reason: '' })

const revokeVisible = ref(false)
const revoking = ref(false)
const revokeError = ref('')
const revokeForm = reactive({ merge_id: '' })

const statusOptions = [
  { value: 'ENABLED', label: '启用' },
  { value: 'DISABLED', label: '停用' },
  { value: 'DRAFT', label: '草稿' },
  { value: 'MERGED', label: '已合并' },
]
const typeOptions = [
  { value: 'CUSTOMER', label: '客户' },
  { value: 'SUPPLIER', label: '供应商' },
  { value: 'BOTH', label: '客户兼供应商' },
]
const domainOptions = ['PLATFORM', 'CRM', 'FINANCE', 'SERVICE', 'LEGAL']

function statusLabel(value: string) {
  return statusOptions.find((o) => o.value === value)?.label || value
}
function statusTagType(value: string) {
  if (value === 'ENABLED') return 'success'
  if (value === 'MERGED') return 'info'
  if (value === 'DISABLED') return 'danger'
  return 'warning'
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    const result = await mdmApi.partners.list(query)
    rows.value = result
    hasNext.value = result.length >= query.size
  } catch (err) {
    error.value = describeError(err)
  } finally {
    loading.value = false
  }
}

function search() {
  query.page = 1
  void load()
}
function reset() {
  query.keyword = ''
  query.status = ''
  query.page = 1
  void load()
}
function prevPage() {
  if (query.page <= 1) return
  query.page -= 1
  void load()
}
function nextPage() {
  if (!hasNext.value) return
  query.page += 1
  void load()
}

function openCreate() {
  Object.assign(createForm, {
    name: '',
    short_name: '',
    unified_credit_code: '',
    legal_rep: '',
    contact_name: '',
    contact_phone: '',
    contact_email: '',
    partner_type: 'BOTH',
    source_domain: 'PLATFORM',
    source_ref: '',
    remark: '',
  })
  candidates.value = []
  createError.value = ''
  createVisible.value = true
}

async function submitCreate() {
  if (!createForm.name.trim()) {
    createError.value = '单位名称为必填项'
    return
  }
  creating.value = true
  createError.value = ''
  candidates.value = []
  try {
    const sourceRef = createForm.source_ref.trim() || `PLATFORM-${Date.now()}`
    const result: MdmPartnerCreateResult = await mdmApi.partners.create({
      name: createForm.name.trim(),
      short_name: createForm.short_name || undefined,
      unified_credit_code: createForm.unified_credit_code || undefined,
      legal_rep: createForm.legal_rep || undefined,
      contact_name: createForm.contact_name || undefined,
      contact_phone: createForm.contact_phone || undefined,
      contact_email: createForm.contact_email || undefined,
      partner_type: createForm.partner_type || undefined,
      source_domain: createForm.source_domain,
      source_ref: sourceRef,
      remark: createForm.remark || undefined,
    })
    if (result.duplicated) {
      candidates.value = result.candidates || []
      createError.value = `名称归一化后与已有单位重复（${result.partner.partner_code} ${result.partner.name}），请复用或由平台裁决合并，未写入新记录。`
      return
    }
    ElMessage.success(`已创建 ${result.partner.partner_code}`)
    createVisible.value = false
    await load()
  } catch (err) {
    createError.value = describeError(err)
  } finally {
    creating.value = false
  }
}

async function openDetail(row: MdmPartnerView) {
  detailVisible.value = true
  detailLoading.value = true
  detail.value = null
  aliases.value = []
  resolved.value = null
  try {
    detail.value = await mdmApi.partners.get(row.id)
    aliases.value = await mdmApi.partners.aliases(row.id)
    resolved.value = await mdmApi.partners.resolve(row.id)
  } catch (err) {
    ElMessage.warning(describeError(err))
  } finally {
    detailLoading.value = false
  }
}

async function toggleStatus(row: MdmPartnerView) {
  try {
    if (row.status === 'ENABLED') {
      await mdmApi.partners.disable(row.id)
      ElMessage.success('已停用')
    } else {
      await mdmApi.partners.enable(row.id)
      ElMessage.success('已启用')
    }
    await load()
  } catch (err) {
    ElMessage.error(describeError(err))
  }
}

function openMerge(row?: MdmPartnerView) {
  mergeForm.source_id = row ? String(row.id) : ''
  mergeForm.target_id = ''
  mergeForm.reason = ''
  lastMergeId.value = ''
  mergeError.value = ''
  mergeVisible.value = true
}

async function submitMerge() {
  if (!mergeForm.source_id || !mergeForm.target_id) {
    mergeError.value = '源单位 ID 与目标单位 ID 均为必填'
    return
  }
  merging.value = true
  mergeError.value = ''
  try {
    const result = await mdmApi.partners.merge({
      source_id: mergeForm.source_id,
      target_id: mergeForm.target_id,
      reason: mergeForm.reason || undefined,
    })
    lastMergeId.value = String(result.id)
    ElMessage.success(`合并成功，合并单号 ${result.id}`)
    await load()
  } catch (err) {
    mergeError.value = describeError(err)
  } finally {
    merging.value = false
  }
}

function openRevoke(mergeId?: string) {
  revokeForm.merge_id = mergeId || ''
  revokeError.value = ''
  revokeVisible.value = true
}

async function submitRevoke() {
  if (!revokeForm.merge_id) {
    revokeError.value = '合并单号必填'
    return
  }
  revoking.value = true
  revokeError.value = ''
  try {
    await mdmApi.partners.revoke(revokeForm.merge_id)
    ElMessage.success('已撤销合并')
    revokeVisible.value = false
    lastMergeId.value = ''
    if (mergeVisible.value) mergeVisible.value = false
    await load()
  } catch (err) {
    revokeError.value = describeError(err)
  } finally {
    revoking.value = false
  }
}

onMounted(load)
</script>

<template>
  <div>
    <PageHeader
      module="平台 · 主数据 MDM"
      title="往来单位主数据"
      description="统一维护客户/供应商主数据：查询、新增、停启用、合并与撤销。业务域只引用 partner_id，旧字段与旧接口保持不变。"
    >
      <template #actions>
        <el-button v-perm="'platform:mdm:partner:manage'" type="primary" @click="openCreate">新增单位</el-button>
        <el-button v-perm="'platform:mdm:partner:merge'" @click="openMerge()">按单号撤销合并</el-button>
        <el-button :loading="loading" @click="load">刷新</el-button>
      </template>
    </PageHeader>

    <GapNotice
      :items="[
        '合并裁决仅平台管理员可用；租户管理员可新增与停启用，但不可合并。',
        '本页不提供名称近似度阈值配置，疑似重复候选由后端返回，人工判断。',
        '列表接口不分页总数，翻页以每页返回条数判断是否还有下一页。',
      ]"
    />

    <div class="fl-card">
      <div class="fl-toolbar">
        <el-input
          v-model="query.keyword"
          placeholder="名称 / 统一社会信用代码"
          clearable
          style="width: 240px"
          @keyup.enter="search"
        />
        <el-select v-model="query.status" placeholder="全部状态" clearable style="width: 140px">
          <el-option v-for="opt in statusOptions" :key="opt.value" :label="opt.label" :value="opt.value" />
        </el-select>
        <el-button type="primary" plain @click="search">查询</el-button>
        <el-button @click="reset">重置</el-button>
      </div>

      <el-alert v-if="error" type="error" :closable="false" show-icon :title="error" style="margin-bottom: 12px" />

      <el-table :data="rows" v-loading="loading" border stripe>
        <el-table-column prop="partner_code" label="单位编码" width="130" />
        <el-table-column prop="name" label="单位名称" min-width="200" show-overflow-tooltip />
        <el-table-column prop="short_name" label="简称" width="120" show-overflow-tooltip />
        <el-table-column prop="unified_credit_code" label="统一社会信用代码" width="190" show-overflow-tooltip />
        <el-table-column prop="partner_type" label="类型" width="120">
          <template #default="{ row }">
            {{ typeOptions.find((o) => o.value === row.partner_type)?.label || row.partner_type }}
          </template>
        </el-table-column>
        <el-table-column prop="status" label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="statusTagType(row.status)" size="small">{{ statusLabel(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="source_domain" label="来源域" width="100" />
        <el-table-column prop="source_ref" label="来源引用" width="140" show-overflow-tooltip />
        <el-table-column prop="merged_into" label="合并至" :width="ID_COLUMN_WIDTH" show-overflow-tooltip />
        <el-table-column label="创建时间" width="160">
          <template #default="{ row }">
            {{ row.created_at ? new Date(row.created_at).toLocaleString() : '-' }}
          </template>
        </el-table-column>
        <el-table-column label="操作" width="190" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(row)">详情</el-button>
            <el-button
              v-perm="'platform:mdm:partner:manage'"
              link
              :type="row.status === 'ENABLED' ? 'danger' : 'success'"
              :disabled="row.status === 'MERGED'"
              @click="toggleStatus(row)"
            >
              {{ row.status === 'ENABLED' ? '停用' : '启用' }}
            </el-button>
            <el-button
              v-perm="'platform:mdm:partner:merge'"
              link
              type="warning"
              :disabled="row.status === 'MERGED'"
              @click="openMerge(row)"
            >
              合并
            </el-button>
          </template>
        </el-table-column>
      </el-table>

      <div class="pager">
        <span class="fl-muted">第 {{ query.page }} 页 · 本页 {{ rows.length }} 条</span>
        <el-button size="small" :disabled="query.page <= 1" @click="prevPage">上一页</el-button>
        <el-button size="small" :disabled="!hasNext" @click="nextPage">下一页</el-button>
      </div>
    </div>

    <el-dialog v-model="createVisible" title="新增往来单位" width="620px">
      <el-alert v-if="createError" type="error" :closable="false" show-icon :title="createError" style="margin-bottom: 12px" />
      <el-table v-if="candidates.length" :data="candidates" size="small" border style="margin-bottom: 12px">
        <el-table-column prop="partner_code" label="已有编码" width="120" />
        <el-table-column prop="name" label="已有名称" min-width="160" />
        <el-table-column prop="status" label="状态" width="90" />
      </el-table>
      <el-form label-width="120px">
        <el-form-item label="单位名称" required>
          <el-input v-model="createForm.name" maxlength="256" />
        </el-form-item>
        <el-form-item label="简称">
          <el-input v-model="createForm.short_name" maxlength="128" />
        </el-form-item>
        <el-form-item label="统一社会信用代码">
          <el-input v-model="createForm.unified_credit_code" maxlength="32" />
        </el-form-item>
        <el-form-item label="单位类型">
          <el-select v-model="createForm.partner_type" style="width: 100%">
            <el-option v-for="opt in typeOptions" :key="opt.value" :label="opt.label" :value="opt.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="来源域" required>
          <el-select v-model="createForm.source_domain" style="width: 100%">
            <el-option v-for="domain in domainOptions" :key="domain" :label="domain" :value="domain" />
          </el-select>
        </el-form-item>
        <el-form-item label="来源引用">
          <el-input v-model="createForm.source_ref" maxlength="128" placeholder="留空自动生成 PLATFORM-时间戳" />
        </el-form-item>
        <el-form-item label="法定代表人">
          <el-input v-model="createForm.legal_rep" maxlength="64" />
        </el-form-item>
        <el-form-item label="联系人">
          <el-input v-model="createForm.contact_name" maxlength="64" />
        </el-form-item>
        <el-form-item label="联系电话">
          <el-input v-model="createForm.contact_phone" maxlength="32" />
        </el-form-item>
        <el-form-item label="联系邮箱">
          <el-input v-model="createForm.contact_email" maxlength="128" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="createForm.remark" type="textarea" :rows="2" maxlength="512" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button type="primary" :loading="creating" @click="submitCreate">提交</el-button>
      </template>
    </el-dialog>

    <el-drawer v-model="detailVisible" title="往来单位详情" size="700px">
      <div v-loading="detailLoading">
        <template v-if="detail">
          <el-descriptions :column="2" border size="small">
            <el-descriptions-item label="单位编码">{{ detail.partner_code }}</el-descriptions-item>
            <el-descriptions-item label="名称">{{ detail.name }}</el-descriptions-item>
            <el-descriptions-item label="简称">{{ detail.short_name || '-' }}</el-descriptions-item>
            <el-descriptions-item label="统一社会信用代码">{{ detail.unified_credit_code || '-' }}</el-descriptions-item>
            <el-descriptions-item label="类型">{{ detail.partner_type }}</el-descriptions-item>
            <el-descriptions-item label="状态">{{ statusLabel(detail.status) }}</el-descriptions-item>
            <el-descriptions-item label="来源域">{{ detail.source_domain }}</el-descriptions-item>
            <el-descriptions-item label="来源引用">{{ detail.source_ref }}</el-descriptions-item>
            <el-descriptions-item label="归一化名称">{{ detail.normalized_name || '-' }}</el-descriptions-item>
            <el-descriptions-item label="合并至">{{ detail.merged_into || '-' }}</el-descriptions-item>
            <el-descriptions-item label="有效 ID" :span="2">
              {{ resolved ? `${resolved.partner_id}（${resolved.merged ? '已沿合并映射跳转' : '未合并'}）` : '-' }}
            </el-descriptions-item>
          </el-descriptions>

          <h3 class="section-title">别名 / 曾用名（{{ aliases.length }}）</h3>
          <el-table :data="aliases" size="small" border>
            <el-table-column prop="alias_type" label="类型" width="120" />
            <el-table-column prop="alias_value" label="值" min-width="200" />
            <el-table-column prop="active" label="有效" width="90">
              <template #default="{ row }">
                <el-tag :type="row.active ? 'success' : 'info'" size="small">{{ row.active ? '是' : '否' }}</el-tag>
              </template>
            </el-table-column>
          </el-table>

          <div class="actions">
            <el-button v-perm="'platform:mdm:partner:manage'" size="small" @click="toggleStatus(detail)">
              {{ detail.status === 'ENABLED' ? '停用' : '启用' }}
            </el-button>
            <el-button v-perm="'platform:mdm:partner:merge'" size="small" type="warning" @click="openMerge(detail)">
              合并此单位
            </el-button>
          </div>
        </template>
      </div>
    </el-drawer>

    <el-dialog v-model="mergeVisible" title="合并往来单位" width="520px">
      <el-alert
        type="info"
        :closable="false"
        show-icon
        title="合并只置标记与别名，不改业务外键；可撤销。"
        style="margin-bottom: 12px"
      />
      <el-alert v-if="mergeError" type="error" :closable="false" show-icon :title="mergeError" style="margin-bottom: 12px" />
      <el-form label-width="110px">
        <el-form-item label="源单位 ID" required>
          <el-input v-model="mergeForm.source_id" placeholder="被合并单位 ID" />
        </el-form-item>
        <el-form-item label="目标单位 ID" required>
          <el-input v-model="mergeForm.target_id" placeholder="保留单位 ID" />
        </el-form-item>
        <el-form-item label="合并原因">
          <el-input v-model="mergeForm.reason" type="textarea" :rows="2" maxlength="512" />
        </el-form-item>
      </el-form>
      <el-alert v-if="lastMergeId" type="success" :closable="false" show-icon style="margin-top: 8px">
        合并单号 {{ lastMergeId }}
        <el-button link type="primary" @click="openRevoke(lastMergeId)">撤销本次合并</el-button>
      </el-alert>
      <template #footer>
        <el-button @click="mergeVisible = false">关闭</el-button>
        <el-button type="primary" :loading="merging" @click="submitMerge">确认合并</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="revokeVisible" title="撤销合并" width="460px">
      <el-alert v-if="revokeError" type="error" :closable="false" show-icon :title="revokeError" style="margin-bottom: 12px" />
      <el-form label-width="100px">
        <el-form-item label="合并单号" required>
          <el-input v-model="revokeForm.merge_id" placeholder="合并返回的 id" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="revokeVisible = false">取消</el-button>
        <el-button type="primary" :loading="revoking" @click="submitRevoke">确认撤销</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.pager {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 8px;
  margin-top: 16px;
}
.section-title {
  margin: 20px 0 10px;
  font-size: 13px;
  color: #17202e;
}
.actions {
  display: flex;
  gap: 8px;
  margin-top: 16px;
}
</style>
