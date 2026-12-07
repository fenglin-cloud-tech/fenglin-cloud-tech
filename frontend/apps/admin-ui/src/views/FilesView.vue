<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { IdInput, PageHeader, GapNotice } from '@fenglin/ui-admin'
import {
  fileApi,
  type DownloadResult,
  type FilePolicyView,
  type FileQuotaView,
  type FileRecordItem,
  type PreviewResult,
  type UploadResult,
} from '@/api'
import { describeError } from '@/utils/error'

const activeTab = ref<'policy' | 'operations' | 'records'>('policy')

const policyLoading = ref(false)
const policySaving = ref(false)
const policyError = ref('')
const policy = reactive<FilePolicyView>({
  allowed_ext: [],
  max_size_mb: 20,
  watermark: { enabled: false, sec_level_from: 3 },
  storage_quota_gb: 100,
})
const allowedExtText = ref('')

const quota = ref<FileQuotaView | null>(null)
const quotaError = ref('')

const uploadFile = ref<File | null>(null)
const uploading = ref(false)
const uploadError = ref('')
const uploadResult = ref<UploadResult | null>(null)
const uploadMeta = reactive({ biz_type: '', biz_id: '', sec_level: 1 })

const fileId = ref<string | undefined>(undefined)
const previewing = ref(false)
const previewError = ref('')
const preview = ref<PreviewResult | null>(null)
const downloadResult = ref<DownloadResult | null>(null)
const versions = ref<Array<{ ver_no: number; size: number; md5: string; created_at?: string }>>([])
const versionLoading = ref(false)
const versionError = ref('')

async function loadPolicy() {
  policyLoading.value = true
  policyError.value = ''
  try {
    const result = await fileApi.getPolicy()
    Object.assign(policy, result)
    allowedExtText.value = (result.allowed_ext ?? []).join(',')
  } catch (err) {
    policyError.value = describeError(err)
  } finally {
    policyLoading.value = false
  }
}

async function loadQuota() {
  quotaError.value = ''
  try {
    quota.value = await fileApi.getQuota()
  } catch (err) {
    quotaError.value = describeError(err)
  }
}

async function savePolicy() {
  policySaving.value = true
  policyError.value = ''
  try {
    const result = await fileApi.updatePolicy({
      allowed_ext: allowedExtText.value.split(',').map((item) => item.trim()).filter(Boolean),
      max_size_mb: policy.max_size_mb,
      watermark: policy.watermark,
      storage_quota_gb: policy.storage_quota_gb,
    })
    Object.assign(policy, result)
    ElMessage.success('文件策略已保存')
  } catch (err) {
    policyError.value = describeError(err)
  } finally {
    policySaving.value = false
  }
}

function onFileChange(file: { raw?: File }) {
  uploadFile.value = file.raw ?? null
}

async function submitUpload() {
  if (!uploadFile.value) {
    uploadError.value = '请选择文件'
    return
  }
  uploading.value = true
  uploadError.value = ''
  uploadResult.value = null
  try {
    uploadResult.value = await fileApi.upload(uploadFile.value, {
      biz_type: uploadMeta.biz_type || undefined,
      biz_id: uploadMeta.biz_id || undefined,
      sec_level: uploadMeta.sec_level,
    })
    fileId.value = uploadResult.value.file_id
    ElMessage.success('上传成功')
  } catch (err) {
    uploadError.value = describeError(err)
  } finally {
    uploading.value = false
  }
}

async function doPreview() {
  if (!fileId.value) return
  previewing.value = true
  previewError.value = ''
  preview.value = null
  try {
    preview.value = await fileApi.preview(fileId.value)
  } catch (err) {
    previewError.value = describeError(err)
  } finally {
    previewing.value = false
  }
}

async function doDownload() {
  if (!fileId.value) return
  try {
    downloadResult.value = await fileApi.download(fileId.value)
    window.open(downloadResult.value.download_url, '_blank', 'noopener')
  } catch (err) {
    ElMessage.error(describeError(err))
  }
}

function openPreviewUrl() {
  if (preview.value?.preview_url) window.open(preview.value.preview_url, '_blank', 'noopener')
}

async function loadVersions() {
  if (!fileId.value) return
  versionLoading.value = true
  versionError.value = ''
  try {
    const result = await fileApi.versions(fileId.value)
    versions.value = result.records
  } catch (err) {
    versionError.value = describeError(err)
  } finally {
    versionLoading.value = false
  }
}

const recordsLoading = ref(false)
const recordsError = ref('')
const records = ref<FileRecordItem[]>([])
const recordsTotal = ref(0)
const recordQuery = reactive({
  page: 1,
  size: 20,
  keyword: '',
  ext: '',
  biz_type: '',
  status: '',
  virus_scan_status: '',
  uploader_id: '',
  created_from: '',
  created_to: '',
})

const scanDialogVisible = ref(false)
const scanSaving = ref(false)
const scanTarget = ref<FileRecordItem | null>(null)
const scanStatus = ref('CLEAN')
const scanRemark = ref('')

const SCAN_STATUS_LABEL: Record<string, string> = {
  UNSCANNED: '未扫描',
  CLEAN: '已扫描·安全',
  INFECTED: '发现威胁',
  SKIPPED: '已跳过',
}

function scanTagType(status: string) {
  if (status === 'CLEAN') return 'success'
  if (status === 'INFECTED') return 'danger'
  if (status === 'SKIPPED') return 'info'
  return 'warning'
}

async function loadRecords() {
  recordsLoading.value = true
  recordsError.value = ''
  try {
    const result = await fileApi.listRecords({
      page: recordQuery.page,
      size: recordQuery.size,
      keyword: recordQuery.keyword || undefined,
      ext: recordQuery.ext || undefined,
      biz_type: recordQuery.biz_type || undefined,
      status: recordQuery.status || undefined,
      virus_scan_status: recordQuery.virus_scan_status || undefined,
      uploader_id: recordQuery.uploader_id || undefined,
      created_from: recordQuery.created_from || undefined,
      created_to: recordQuery.created_to || undefined,
    })
    records.value = result.records
    recordsTotal.value = result.total
  } catch (err) {
    recordsError.value = describeError(err)
  } finally {
    recordsLoading.value = false
  }
}

function searchRecords() {
  recordQuery.page = 1
  loadRecords()
}

function resetRecordQuery() {
  recordQuery.keyword = ''
  recordQuery.ext = ''
  recordQuery.biz_type = ''
  recordQuery.status = ''
  recordQuery.virus_scan_status = ''
  recordQuery.uploader_id = ''
  recordQuery.created_from = ''
  recordQuery.created_to = ''
  recordQuery.page = 1
  loadRecords()
}

function openScanDialog(row: FileRecordItem) {
  scanTarget.value = row
  scanStatus.value = row.virus_scan_status || 'CLEAN'
  scanRemark.value = ''
  scanDialogVisible.value = true
}

async function submitScanStatus() {
  if (!scanTarget.value) return
  scanSaving.value = true
  try {
    await fileApi.markScanStatus(scanTarget.value.id, {
      status: scanStatus.value,
      remark: scanRemark.value || undefined,
    })
    ElMessage.success('扫描状态已更新')
    scanDialogVisible.value = false
    loadRecords()
  } catch (err) {
    ElMessage.error(describeError(err))
  } finally {
    scanSaving.value = false
  }
}

function formatBytes(bytes: number) {
  if (!bytes) return '0 B'
  const units = ['B', 'KB', 'MB', 'GB']
  let value = bytes
  let index = 0
  while (value >= 1024 && index < units.length - 1) {
    value /= 1024
    index += 1
  }
  return `${value.toFixed(index === 0 ? 0 : 1)} ${units[index]}`
}

onMounted(() => {
  loadPolicy()
  loadQuota()
  loadRecords()
})
</script>

<template>
  <div>
    <PageHeader module="文件中台 · A-19" title="文件中心" description="文件策略、上传、预览、下载与版本；MinIO 存储由后端适配。">
      <template #actions>
        <el-button :loading="policyLoading" @click="loadPolicy(); loadQuota()">刷新策略</el-button>
      </template>
    </PageHeader>

    <GapNotice
      :items="[
        '文件治理列表的租户维度由 RLS 固定为当前登录租户，不支持跨租户查询。',
        '外部病毒扫描服务未接入，扫描状态为人工标记结果；标记动作已写入审计事件 FILE_SCAN_STATUS_CHANGED。',
        '预览 URL / 下载 URL 为 15 分钟签名地址，高危密级水印当前仅返回文本，不做像素级渲染。',
        '存储配额字段单位为 GB，后端策略存于 hub_param 统一参数，无独立策略表。',
      ]"
    />

    <div class="fl-card">
      <el-tabs v-model="activeTab">
        <el-tab-pane label="文件策略" name="policy">
          <el-alert v-if="policyError" type="error" :closable="false" show-icon :title="policyError" style="margin-bottom: 12px" />
          <el-alert v-if="quotaError" type="error" :closable="false" show-icon :title="quotaError" style="margin-bottom: 12px" />
          <el-alert v-if="quota?.exceeded" type="warning" :closable="false" show-icon title="当前租户已超出存储配额，新上传将被拒绝" style="margin-bottom: 12px" />
          <el-descriptions v-if="quota" :column="3" border size="small" style="max-width: 640px; margin-bottom: 16px">
            <el-descriptions-item label="存储配额">{{ quota.storage_quota_gb > 0 ? `${quota.storage_quota_gb} GB` : '不限' }}</el-descriptions-item>
            <el-descriptions-item label="已用空间">{{ quota.used_gb }} GB</el-descriptions-item>
            <el-descriptions-item label="使用率">{{ quota.usage_ratio == null ? '-' : `${(quota.usage_ratio * 100).toFixed(2)}%` }}</el-descriptions-item>
          </el-descriptions>
          <el-form v-loading="policyLoading" label-width="150px" style="max-width: 640px">
            <el-form-item label="允许扩展名">
              <el-input v-model="allowedExtText" placeholder="逗号分隔，例如 pdf,docx,xlsx" />
            </el-form-item>
            <el-form-item label="单文件上限（MB）">
              <el-input-number v-model="policy.max_size_mb" :min="1" :max="2048" />
            </el-form-item>
            <el-form-item label="启用下载水印">
              <el-switch v-model="policy.watermark.enabled" />
            </el-form-item>
            <el-form-item label="水印起始密级">
              <el-input-number v-model="policy.watermark.sec_level_from" :min="1" :max="5" />
            </el-form-item>
            <el-form-item label="存储配额（GB）">
              <el-input-number v-model="policy.storage_quota_gb" :min="1" :max="100000" />
            </el-form-item>
            <el-form-item>
              <el-button type="primary" :loading="policySaving" @click="savePolicy">保存策略</el-button>
            </el-form-item>
          </el-form>
        </el-tab-pane>

        <el-tab-pane label="上传与文件操作" name="operations">
          <div class="fl-grid fl-grid--2">
            <div class="operation-block">
              <h4>上传文件</h4>
              <el-alert v-if="uploadError" type="error" :closable="false" show-icon :title="uploadError" style="margin-bottom: 12px" />
              <el-form label-width="110px">
                <el-form-item label="选择文件">
                  <el-upload :auto-upload="false" :limit="1" :on-change="onFileChange" :show-file-list="true">
                    <el-button>选择文件</el-button>
                  </el-upload>
                </el-form-item>
                <el-form-item label="业务类型"><el-input v-model="uploadMeta.biz_type" placeholder="可选" /></el-form-item>
                <el-form-item label="业务 ID"><el-input v-model="uploadMeta.biz_id" placeholder="可选" /></el-form-item>
                <el-form-item label="密级">
                  <el-input-number v-model="uploadMeta.sec_level" :min="1" :max="5" />
                </el-form-item>
                <el-form-item>
                  <el-button type="primary" :loading="uploading" @click="submitUpload">上传</el-button>
                </el-form-item>
              </el-form>
              <el-descriptions v-if="uploadResult" :column="1" border size="small">
                <el-descriptions-item label="file_id">{{ uploadResult.file_id }}</el-descriptions-item>
                <el-descriptions-item label="file_no">{{ uploadResult.file_no }}</el-descriptions-item>
                <el-descriptions-item label="status">{{ uploadResult.status }}</el-descriptions-item>
                <el-descriptions-item label="object_key"><span class="fl-mono">{{ uploadResult.object_key }}</span></el-descriptions-item>
              </el-descriptions>
            </div>

            <div class="operation-block">
              <h4>按 file_id 操作</h4>
              <div class="fl-toolbar">
                <IdInput v-model="fileId" placeholder="file_id" />
                <el-button :loading="previewing" @click="doPreview">预览</el-button>
                <el-button @click="doDownload">下载</el-button>
                <el-button :loading="versionLoading" @click="loadVersions">版本</el-button>
              </div>
              <el-alert v-if="previewError" type="error" :closable="false" show-icon :title="previewError" style="margin-bottom: 12px" />
              <div v-if="preview" class="preview-box">
                <p>类型：{{ preview.preview_type }}</p>
                <p class="fl-mono">{{ preview.preview_url }}</p>
                <p v-if="preview.watermark_text">水印文本：{{ preview.watermark_text }}</p>
                <el-button link type="primary" @click="openPreviewUrl">打开预览地址</el-button>
              </div>
              <div v-if="downloadResult" class="fl-muted" style="margin: 8px 0">
                下载地址已生成（水印：{{ downloadResult.watermark ? '是' : '否' }}）
              </div>
              <el-alert v-if="versionError" type="error" :closable="false" show-icon :title="versionError" style="margin: 12px 0" />
              <el-table v-if="versions.length" :data="versions" size="small" border>
                <el-table-column prop="ver_no" label="版本" width="80" />
                <el-table-column prop="size" label="大小(B)" width="110" />
                <el-table-column prop="md5" label="MD5" min-width="220" class-name="fl-mono" />
                <el-table-column label="创建时间" width="170">
                  <template #default="{ row }">{{ row.created_at ? new Date(row.created_at).toLocaleString() : '-' }}</template>
                </el-table-column>
              </el-table>
              <el-empty v-else-if="!versionLoading && !versionError" description="输入 file_id 后查询版本" :image-size="60" />
            </div>
          </div>
        </el-tab-pane>

        <el-tab-pane label="文件治理" name="records">
          <el-alert v-if="recordsError" type="error" :closable="false" show-icon :title="recordsError" style="margin-bottom: 12px" />
          <el-form :inline="true" class="fl-toolbar" style="margin-bottom: 12px">
            <el-form-item label="名称/编号"><el-input v-model="recordQuery.keyword" clearable style="width: 180px" placeholder="模糊匹配" /></el-form-item>
            <el-form-item label="扩展名"><el-input v-model="recordQuery.ext" clearable style="width: 100px" placeholder="pdf" /></el-form-item>
            <el-form-item label="业务类型"><el-input v-model="recordQuery.biz_type" clearable style="width: 120px" /></el-form-item>
            <el-form-item label="状态">
              <el-select v-model="recordQuery.status" clearable style="width: 130px">
                <el-option label="AVAILABLE" value="AVAILABLE" />
                <el-option label="UPLOADING" value="UPLOADING" />
                <el-option label="DELETED" value="DELETED" />
              </el-select>
            </el-form-item>
            <el-form-item label="扫描状态">
              <el-select v-model="recordQuery.virus_scan_status" clearable style="width: 150px">
                <el-option v-for="(label, value) in SCAN_STATUS_LABEL" :key="value" :label="label" :value="value" />
              </el-select>
            </el-form-item>
            <el-form-item label="上传人ID"><el-input v-model="recordQuery.uploader_id" clearable style="width: 140px" /></el-form-item>
            <el-form-item label="上传时间">
              <el-date-picker v-model="recordQuery.created_from" type="date" value-format="YYYY-MM-DD" placeholder="起始" style="width: 140px" />
              <span style="margin: 0 6px">至</span>
              <el-date-picker v-model="recordQuery.created_to" type="date" value-format="YYYY-MM-DD" placeholder="结束" style="width: 140px" />
            </el-form-item>
            <el-form-item>
              <el-button type="primary" :loading="recordsLoading" @click="searchRecords">查询</el-button>
              <el-button @click="resetRecordQuery">重置</el-button>
            </el-form-item>
          </el-form>

          <el-table v-loading="recordsLoading" :data="records" size="small" border>
            <el-table-column prop="file_no" label="文件编号" width="150" />
            <el-table-column prop="name" label="文件名" min-width="200" show-overflow-tooltip />
            <el-table-column prop="ext" label="扩展名" width="80" />
            <el-table-column label="大小" width="100">
              <template #default="{ row }">{{ formatBytes(row.size) }}</template>
            </el-table-column>
            <el-table-column prop="biz_type" label="业务类型" width="110" />
            <el-table-column prop="uploader_name" label="上传人" width="120" />
            <el-table-column label="密级" width="70">
              <template #default="{ row }">L{{ row.sec_level }}</template>
            </el-table-column>
            <el-table-column label="扫描状态" width="130">
              <template #default="{ row }">
                <el-tag :type="scanTagType(row.virus_scan_status)" size="small">
                  {{ SCAN_STATUS_LABEL[row.virus_scan_status] ?? row.virus_scan_status }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="上传时间" width="170">
              <template #default="{ row }">{{ row.created_at ? new Date(row.created_at).toLocaleString() : '-' }}</template>
            </el-table-column>
            <el-table-column label="操作" width="110" fixed="right">
              <template #default="{ row }">
                <el-button link type="primary" @click="openScanDialog(row)">标记扫描</el-button>
              </template>
            </el-table-column>
          </el-table>
          <el-empty v-if="!recordsLoading && !records.length" description="暂无文件记录" :image-size="60" />
          <el-pagination
            v-if="recordsTotal > 0"
            v-model:current-page="recordQuery.page"
            v-model:page-size="recordQuery.size"
            :total="recordsTotal"
            :page-sizes="[10, 20, 50, 100]"
            layout="total, sizes, prev, pager, next"
            style="margin-top: 12px; justify-content: flex-end"
            @current-change="loadRecords"
            @size-change="searchRecords"
          />
        </el-tab-pane>
      </el-tabs>
    </div>

    <el-dialog v-model="scanDialogVisible" title="人工标记扫描状态" width="420px">
      <el-form label-width="90px">
        <el-form-item label="文件">{{ scanTarget?.name }}</el-form-item>
        <el-form-item label="扫描状态">
          <el-select v-model="scanStatus" style="width: 100%">
            <el-option v-for="(label, value) in SCAN_STATUS_LABEL" :key="value" :label="label" :value="value" />
          </el-select>
        </el-form-item>
        <el-form-item label="备注"><el-input v-model="scanRemark" placeholder="可选，仅本次操作说明" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="scanDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="scanSaving" @click="submitScanStatus">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.operation-block {
  padding: 8px;
  border: 1px solid var(--fl-color-border);
  border-radius: var(--fl-radius-md);
}
.operation-block h4 {
  margin: 0 0 12px;
  font-size: 14px;
}
.preview-box {
  padding: 12px;
  background: #f8fafc;
  border-radius: var(--fl-radius-sm);
  word-break: break-all;
}
.preview-box p {
  margin: 4px 0;
  font-size: 12px;
}
</style>
