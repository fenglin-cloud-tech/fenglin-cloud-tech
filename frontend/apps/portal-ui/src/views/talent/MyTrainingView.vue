<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { PageHeader } from '@fenglin/ui-admin'
import {
  talentApi,
  type TalentCertificate,
  type TalentCourse,
  type TalentEnrollmentResult,
  type TalentId,
  type TalentMyEnrollment,
  type TalentTrainingSession,
} from '@fenglin/api-client'
import { describeError } from '@/utils/error'

const loading = ref(false)
const error = ref('')
const courses = ref<TalentCourse[]>([])
const total = ref(0)
const query = reactive({ keyword: '', page: 1, size: 10 })

const certificates = ref<TalentCertificate[]>([])
const certLoading = ref(false)
const certError = ref('')

const sessions = ref<TalentTrainingSession[]>([])
const sessionLoading = ref(false)

const myEnrollments = ref<TalentMyEnrollment[]>([])
const myTotal = ref(0)
const myLoading = ref(false)
const myError = ref('')
const myQuery = reactive({ page: 1, size: 10 })

const enrollVisible = ref(false)
const enrollSaving = ref(false)
const enrollError = ref('')
const enrollForm = reactive({ course_id: '' as TalentId | '', session_id: '' as TalentId | '' })
const enrollment = ref<TalentEnrollmentResult | null>(null)
const enrolledCourseTitle = ref('')

const progressVisible = ref(false)
const progressSaving = ref(false)
const progressError = ref('')
const progressForm = reactive({ learning_id: '', progress: 50, study_seconds: 0 })

const examVisible = ref(false)
const examSaving = ref(false)
const examError = ref('')
const examForm = reactive({ learning_id: '', score: '80' })

const modeLabels: Record<string, string> = {
  ONLINE: '线上',
  OFFLINE: '线下',
  BLENDED: '混合',
}

const courseStatusLabels: Record<string, string> = {
  DRAFT: '草稿',
  PUBLISHED: '已发布',
  OFFLINE: '已下架',
}

function label(map: Record<string, string>, value?: string) {
  return value ? map[value] ?? value : '-'
}

async function loadCourses() {
  loading.value = true
  error.value = ''
  try {
    const page = await talentApi.training.courses({
      keyword: query.keyword || undefined,
      courseStatus: 'PUBLISHED',
      page: query.page,
      size: query.size,
    })
    courses.value = page.records
    total.value = page.total
  } catch (err) {
    error.value = describeError(err)
  } finally {
    loading.value = false
  }
}

async function loadCertificates() {
  certLoading.value = true
  certError.value = ''
  try {
    certificates.value = await talentApi.training.certificates()
  } catch (err) {
    certError.value = describeError(err)
  } finally {
    certLoading.value = false
  }
}

async function loadMyEnrollments() {
  myLoading.value = true
  myError.value = ''
  try {
    const page = await talentApi.training.myEnrollments({ page: myQuery.page, size: myQuery.size })
    myEnrollments.value = page.records
    myTotal.value = page.total
  } catch (err) {
    myError.value = describeError(err)
  } finally {
    myLoading.value = false
  }
}

async function loadSessions(courseId: TalentId) {
  sessions.value = []
  sessionLoading.value = true
  try {
    const page = await talentApi.training.sessions(courseId, { page: 1, size: 50 })
    sessions.value = page.records
  } catch (err) {
    enrollError.value = describeError(err)
  } finally {
    sessionLoading.value = false
  }
}

function formatTime(millis?: number) {
  if (!millis) {
    return '-'
  }
  const date = new Date(millis)
  const pad = (value: number) => String(value).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())} ${pad(date.getHours())}:${pad(date.getMinutes())}`
}

function openEnroll(row: TalentCourse) {
  enrollForm.course_id = row.id
  enrollForm.session_id = ''
  enrolledCourseTitle.value = row.title
  enrollError.value = ''
  enrollVisible.value = true
  void loadSessions(row.id)
}

async function submitEnroll() {
  if (!enrollForm.course_id || enrollForm.session_id === '') {
    enrollError.value = '课程与班次 ID 不能为空'
    return
  }
  enrollSaving.value = true
  enrollError.value = ''
  try {
    const result = await talentApi.training.enroll({
      course_id: enrollForm.course_id,
      session_id: enrollForm.session_id,
    })
    enrollment.value = result
    ElMessage.success(
      result.waitlist
        ? `已进入候补，候补位次 ${result.waitlist_no ?? '-'}`
        : `报名成功，学习记录 ID：${result.id}`,
    )
    enrollVisible.value = false
    void loadMyEnrollments()
  } catch (err) {
    enrollError.value = describeError(err)
  } finally {
    enrollSaving.value = false
  }
}

function openProgress(learningId?: TalentId) {
  progressForm.learning_id = String(learningId ?? enrollment.value?.id ?? '')
  progressForm.progress = 50
  progressForm.study_seconds = 0
  progressError.value = ''
  progressVisible.value = true
}

async function submitProgress() {
  if (!progressForm.learning_id.trim()) {
    progressError.value = '学习记录 ID 不能为空'
    return
  }
  if (progressForm.progress < 0 || progressForm.progress > 100) {
    progressError.value = '进度需在 0-100 之间'
    return
  }
  progressSaving.value = true
  progressError.value = ''
  try {
    const result = await talentApi.training.reportProgress(progressForm.learning_id.trim(), {
      progress: progressForm.progress,
      study_seconds: progressForm.study_seconds || undefined,
    })
    ElMessage.success(`进度已更新为 ${result.progress}%（${result.learn_status}）`)
    progressVisible.value = false
  } catch (err) {
    progressError.value = describeError(err)
  } finally {
    progressSaving.value = false
  }
}

function openExam(row: TalentMyEnrollment) {
  examForm.learning_id = String(row.id)
  examForm.score = '80'
  examError.value = ''
  examVisible.value = true
}

async function submitExam() {
  const score = Number(examForm.score)
  if (!examForm.learning_id.trim()) {
    examError.value = '学习记录 ID 不能为空'
    return
  }
  if (Number.isNaN(score) || score < 0 || score > 100) {
    examError.value = '成绩需在 0-100 之间'
    return
  }
  examSaving.value = true
  examError.value = ''
  try {
    const result = await talentApi.training.submitExam(examForm.learning_id.trim(), { score: examForm.score })
    ElMessage.success(`考试已提交，成绩 ${result.score}，${result.passed ? '已通过' : '未通过'}`)
    examVisible.value = false
    await loadMyEnrollments()
    await loadCertificates()
  } catch (err) {
    examError.value = describeError(err)
  } finally {
    examSaving.value = false
  }
}

onMounted(() => {
  void loadCourses()
  void loadCertificates()
  void loadMyEnrollments()
})
</script>

<template>
  <div>
    <PageHeader module="云才人才" title="培训与课程" description="查看已发布课程、报名班次、上报学习进度与查看证书。">
      <template #actions>
        <el-button :loading="loading || certLoading" @click="loadCourses(); loadCertificates()">刷新</el-button>
      </template>
    </PageHeader>

    <el-card v-if="enrollment" shadow="never" style="margin-bottom: 16px">
      <div class="fl-toolbar">
        <span>
          已报名《{{ enrolledCourseTitle }}》，学习记录 ID：<strong>{{ enrollment.id }}</strong>，状态：{{
            enrollment.enroll_status
          }}
        </span>
        <el-button type="primary" plain size="small" @click="openProgress">上报学习进度</el-button>
      </div>
    </el-card>

    <el-card shadow="never">
      <div class="fl-toolbar">
        <el-input
          v-model="query.keyword"
          placeholder="课程名称/编码"
          clearable
          style="width: 220px"
          @keyup.enter="query.page = 1; loadCourses()"
        />
        <el-button type="primary" plain @click="query.page = 1; loadCourses()">查询</el-button>
        <span class="fl-muted">共 {{ total }} 门已发布课程</span>
      </div>

      <el-alert v-if="error" type="error" :closable="false" show-icon :title="error" style="margin-bottom: 12px" />

      <el-table :data="courses" v-loading="loading" border stripe>
        <el-table-column prop="course_code" label="课程编码" width="160" />
        <el-table-column prop="title" label="课程名称" min-width="200" show-overflow-tooltip />
        <el-table-column prop="category" label="分类" width="120" />
        <el-table-column label="授课形式" width="100">
          <template #default="{ row }">{{ label(modeLabels, row.mode) }}</template>
        </el-table-column>
        <el-table-column label="课时" width="80">
          <template #default="{ row }">{{ row.duration_hours ?? '-' }}</template>
        </el-table-column>
        <el-table-column label="学分" width="80">
          <template #default="{ row }">{{ row.credit ?? '-' }}</template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag size="small" type="success">{{ label(courseStatusLabels, row.course_status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="120" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openEnroll(row)">报名</el-button>
          </template>
        </el-table-column>
      </el-table>

      <el-pagination
        v-model:current-page="query.page"
        :page-size="query.size"
        :total="total"
        layout="total, prev, pager, next"
        style="margin-top: 12px; justify-content: flex-end"
        @change="loadCourses"
      />
    </el-card>

    <el-card shadow="never" style="margin-top: 16px">
      <template #header>
        <div class="fl-toolbar">
          <span>我的报名与学习记录</span>
          <el-button size="small" :loading="myLoading" @click="loadMyEnrollments">刷新</el-button>
        </div>
      </template>
      <el-alert v-if="myError" type="error" :closable="false" show-icon :title="myError" style="margin-bottom: 12px" />
      <el-table :data="myEnrollments" v-loading="myLoading" border stripe size="small">
        <el-table-column label="课程" min-width="200" show-overflow-tooltip>
          <template #default="{ row }">
            {{ row.course_title || row.course_id }}
            <span class="fl-muted" v-if="row.course_code">（{{ row.course_code }}）</span>
          </template>
        </el-table-column>
        <el-table-column label="班次时间" width="300">
          <template #default="{ row }">{{ formatTime(row.start_at) }} ~ {{ formatTime(row.end_at) }}</template>
        </el-table-column>
        <el-table-column label="地点" width="120">
          <template #default="{ row }">{{ row.venue || '线上' }}</template>
        </el-table-column>
        <el-table-column label="报名状态" width="100">
          <template #default="{ row }">{{ row.enroll_status }}</template>
        </el-table-column>
        <el-table-column label="学习进度" width="120">
          <template #default="{ row }">{{ row.progress ?? 0 }}%</template>
        </el-table-column>
        <el-table-column label="成绩" width="80">
          <template #default="{ row }">{{ row.score ?? '-' }}</template>
        </el-table-column>
        <el-table-column label="操作" width="190" fixed="right">
          <template #default="{ row }">
            <el-button
              v-if="row.enroll_status === 'ENROLLED' || row.enroll_status === 'WAITLIST' || row.learn_status === 'LEARNING'"
              link
              type="primary"
              @click="openProgress(row.id)"
            >
              上报进度
            </el-button>
            <el-button
              v-if="row.enroll_status === 'ENROLLED' || row.learn_status === 'LEARNING'"
              link
              type="warning"
              @click="openExam(row)"
            >
              考试
            </el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-empty v-if="!myLoading && !myEnrollments.length" description="暂无报名记录" :image-size="64" />
      <el-pagination
        v-model:current-page="myQuery.page"
        :page-size="myQuery.size"
        :total="myTotal"
        layout="total, prev, pager, next"
        style="margin-top: 12px; justify-content: flex-end"
        @change="loadMyEnrollments"
      />
    </el-card>

    <el-card shadow="never" style="margin-top: 16px">
      <template #header>我的证书</template>
      <el-alert v-if="certError" type="error" :closable="false" show-icon :title="certError" style="margin-bottom: 12px" />
      <el-table v-if="certificates.length" :data="certificates" v-loading="certLoading" border stripe size="small">
        <el-table-column prop="cert_no" label="证书编号" width="200" />
        <el-table-column prop="cert_name" label="证书名称" min-width="200" />
        <el-table-column prop="issue_date" label="颁发日期" width="130" />
        <el-table-column prop="expire_date" label="有效期至" width="130" />
      </el-table>
      <el-empty v-else-if="!certError" description="暂无证书" :image-size="64" />
    </el-card>

    <el-dialog v-model="enrollVisible" title="课程报名" width="480px">
      <el-alert v-if="enrollError" type="error" :closable="false" show-icon :title="enrollError" style="margin-bottom: 12px" />
      <el-form label-width="90px">
        <el-form-item label="课程">
          <el-text>{{ enrolledCourseTitle }}</el-text>
        </el-form-item>
        <el-form-item label="班次" required>
          <el-select
            v-model="enrollForm.session_id"
            :loading="sessionLoading"
            placeholder="请选择班次"
            style="width: 100%"
          >
            <el-option
              v-for="item in sessions"
              :key="item.id"
              :label="`${formatTime(item.start_at)} ~ ${formatTime(item.end_at)}，${item.venue || '线上'}，已报 ${item.enrolled}/${item.capacity}`"
              :value="item.id"
            />
          </el-select>
          <span v-if="!sessionLoading && !sessions.length" class="fl-muted">该课程暂无可报名班次</span>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="enrollVisible = false">取消</el-button>
        <el-button type="primary" :loading="enrollSaving" @click="submitEnroll">报名</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="progressVisible" title="上报学习进度" width="460px">
      <el-alert
        v-if="progressError"
        type="error"
        :closable="false"
        show-icon
        :title="progressError"
        style="margin-bottom: 12px"
      />
      <el-form label-width="100px">
        <el-form-item label="学习记录 ID" required>
          <el-input v-model="progressForm.learning_id" />
        </el-form-item>
        <el-form-item label="进度(%)" required>
          <el-input-number v-model="progressForm.progress" :min="0" :max="100" style="width: 100%" />
        </el-form-item>
        <el-form-item label="学习时长(秒)">
          <el-input-number v-model="progressForm.study_seconds" :min="0" :step="60" style="width: 100%" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="progressVisible = false">取消</el-button>
        <el-button type="primary" :loading="progressSaving" @click="submitProgress">提交</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="examVisible" title="提交考试成绩" width="440px">
      <el-alert v-if="examError" type="error" :closable="false" show-icon :title="examError" style="margin-bottom: 12px" />
      <el-form label-width="100px">
        <el-form-item label="学习记录 ID" required>
          <el-input v-model="examForm.learning_id" disabled />
        </el-form-item>
        <el-form-item label="成绩(0-100)" required>
          <el-input v-model="examForm.score" placeholder="例如 80" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="examVisible = false">取消</el-button>
        <el-button type="primary" :loading="examSaving" @click="submitExam">提交</el-button>
      </template>
    </el-dialog>
  </div>
</template>
