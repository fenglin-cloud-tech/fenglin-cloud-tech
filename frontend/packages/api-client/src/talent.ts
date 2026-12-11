import type { PageResult } from '@fenglin/shared'
import { del, download, get, post, put, request } from './http'

/** 云才（Talent）接口。字段为后端 SNAKE_CASE 原样返回。 */
export type TalentId = string | number

export interface TalentNameRef {
  id: TalentId
  name: string
}

export interface TalentOrgNode {
  id: TalentId
  org_code: string
  org_name: string
  parent_id?: TalentId
  level: number
  org_type: string
  leader_id?: TalentId
  children?: TalentOrgNode[]
}

export interface TalentOrgDetail {
  id: TalentId
  org_code: string
  org_name: string
  parent_id?: TalentId
  path: string
  level: number
  org_type: string
  leader?: TalentNameRef
  employee_count: number
  status: string
}

export interface TalentPosition {
  id: TalentId
  position_code: string
  position_name: string
  job_family: string
  job_sequence: string
  headcount: number
  org_id?: TalentId
  status: string
}

export interface TalentGrade {
  id: TalentId
  grade_code: string
  grade_name: string
  sequence: string
  grade_level: number
  band_min?: number
  band_max?: number
}

export interface TalentProbation {
  id: TalentId
  employee_id: TalentId
  employee_name: string
  emp_no: string
  end_date?: string
  prob_status: string
  evaluation?: string
  version: number
}

export interface TalentEmployeeListItem {
  id: TalentId
  emp_no: string
  name: string
  org?: TalentNameRef
  position?: string
  grade?: string
  emp_status: string
  hire_date?: string
  masked_phone: string
  pii_status?: string
}

export interface TalentEmployeeDetail {
  id: TalentId
  emp_no: string
  name: string
  gender: string
  birth_date?: string
  masked_phone: string
  masked_id_card: string
  email?: string
  org?: TalentNameRef
  position?: TalentNameRef
  grade?: TalentNameRef
  manager?: TalentNameRef
  employment_type: string
  hire_date?: string
  formal_date?: string
  emp_status: string
  work_location?: string
  version?: number
  pii_status?: string
}

export interface TalentRequisition {
  id: TalentId
  req_no: string
  position_name: string
  org_name: string
  headcount: number
  req_status: string
  owner?: TalentNameRef
  created_at?: string
}

export interface TalentCandidate {
  id: TalentId
  name: string
  source: string
  cand_status: string
  experience_years?: number
  current_company?: string
  masked_phone: string
  created_at?: string
}

export interface TalentCandidateTagCount {
  tag: string
  count: number
}

/** 候选人标签字典项：scope=PLATFORM 为平台内置只读，TENANT 为租户自维护。 */
export interface TalentCandidateTag {
  id: TalentId
  code: string
  name: string
  color?: string
  category?: string
  scope: 'PLATFORM' | 'TENANT' | string
  status: string
  sort_no: number
  usage_count: number
}

export interface TalentMyInterview {
  id: TalentId
  candidate_name: string
  position_name: string
  round_no: number
  scheduled_at?: string
  mode: string
  int_status: string
}

export interface TalentOffer {
  id: TalentId
  candidate_id: TalentId
  candidate_name: string
  requisition_id: TalentId
  req_no: string
  position_name?: string
  base_salary?: number
  bonus?: number
  offer_date?: string
  expect_join_date?: string
  offer_status: string
  created_at?: string
}

export interface TalentApplication {
  id: TalentId
  candidate_id: TalentId
  candidate_name: string
  requisition_id: TalentId
  req_no: string
  position_name?: string
  stage: string
  app_status: string
  created_at?: string
}

export interface TalentInterview {
  id: TalentId
  application_id: TalentId
  candidate_name: string
  position_name?: string
  round_no: number
  interviewer_id?: TalentId
  interviewer_name?: string
  scheduled_at?: string
  duration_min?: number
  mode: string
  int_status: string
  result?: string
}

export interface TalentHeadcountReport {
  total: number
  by_status: Record<string, number>
  by_org: Array<{ org_id: TalentId; org_name: string; count: number }>
  by_employment_type: Record<string, number>
  avg_tenure_months?: number
}

// ---------- 考勤 / 假期 ----------

export interface TalentAttendanceRecord {
  id: TalentId
  employee_id: TalentId
  work_date: string
  clock_in_at?: string
  clock_out_at?: string
  source?: string
  att_status: string
  work_minutes: number
  late_minutes: number
  early_minutes: number
  exception_note?: string
  shift_id?: TalentId
  rule_id?: TalentId
  scheduled_start?: string
  scheduled_end?: string
  version?: number
}

export interface TalentWorkShift {
  id: TalentId
  code: string
  name: string
  work_start: string
  work_end: string
  cross_day: boolean
  break_minutes: number
  late_grace_minutes: number
  early_grace_minutes: number
  status: string
  version?: number
}

export interface TalentAttendanceRule {
  id: TalentId
  code: string
  name: string
  standard_work_minutes: number
  late_grace_minutes: number
  early_grace_minutes: number
  missing_card_policy: string
  makeup_limit_monthly: number
  effective_from?: string
  effective_to?: string
  status: string
  version?: number
}

export interface TalentShiftAssignment {
  id: TalentId
  employee_id: TalentId
  employee_name?: string
  shift_id: TalentId
  shift_code?: string
  shift_name?: string
  schedule_date: string
  dept_id?: TalentId
  status: string
  remark?: string
  version?: number
}

export interface TalentAttendanceSummary {
  normal_days: number
  late_days: number
  early_days: number
  late_early_days: number
  missing_days: number
  absent_days: number
  work_minutes: number
  late_minutes: number
  early_minutes: number
}

export interface TalentLeaveType {
  id: TalentId
  type_code: string
  type_name: string
  annual_quota_days?: number
  paid: boolean
}

export interface TalentLeaveBalance {
  id: TalentId
  leave_type_id: TalentId
  type_code: string
  type_name: string
  year: number
  total_days: number
  used_days: number
  available_days: number
  version?: number
}

export interface TalentLeaveRequest {
  id: TalentId
  request_no: string
  employee_id: TalentId
  employee_name: string
  leave_type_name: string
  start_date: string
  end_date: string
  days: number
  lr_status: string
  approve_opinion?: string
  created_at?: string
}

export interface TalentLeaveRequestResult {
  id: TalentId
  request_no: string
  lr_status: string
  process_instance_id?: string
  used_days?: number
}

// ---------- 薪酬 ----------

export interface TalentPayPeriod {
  id: TalentId
  period_code: string
  start_date: string
  end_date: string
  pay_date?: string
  period_status: string
  employee_count: number
  gross_total?: number
  net_total?: number
  amount_masked?: boolean
  version?: number
}

export interface TalentPayItem {
  id: TalentId
  item_code: string
  item_name: string
  item_type: 'EARNING' | 'DEDUCTION' | string
  calc_type: 'FIXED' | 'PERCENT' | string
  amount?: number
  taxable: boolean
  sort_no: number
  item_status: string
  version?: number
  amount_masked?: boolean
}

export interface TalentPayrollRecord {
  id: TalentId
  period_id: TalentId
  employee_id: TalentId
  employee_name: string
  base_salary?: number
  earning_total?: number
  deduction_total?: number
  gross_pay?: number
  net_pay?: number
  tax_amount?: number
  rec_status: string
  amount_masked?: boolean
}

export interface TalentPayslip {
  id: TalentId
  slip_no: string
  period_id: TalentId
  period_code: string
  employee_count: number
  gross_total?: number
  net_total?: number
  slip_status: string
  process_instance_id?: string
  approve_opinion?: string
  created_at?: string
  amount_masked?: boolean
}

export interface TalentPayslipSubmitResult {
  id: TalentId
  slip_no: string
  slip_status: string
  period_id: TalentId
  process_instance_id?: string
  employee_count: number
  net_total?: number
  amount_masked?: boolean
}

export interface TalentBankAccount {
  id: TalentId
  employee_id: TalentId
  employee_name: string
  account_name: string
  bank_name: string
  account_no_masked: string
  status: string
}

export interface TalentPayBatchItem {
  id: TalentId
  employee_id: TalentId
  employee_name: string
  bank_name?: string
  account_no_masked?: string
  gross_pay?: number
  tax_amount?: number
  other_deduction?: number
  net_pay?: number
  item_status: string
  failure_reason?: string
}

export interface TalentPayBatch {
  id: TalentId
  batch_no: string
  slip_id: TalentId
  period_id: TalentId
  period_code: string
  batch_status: string
  employee_count: number
  gross_total?: number
  tax_total?: number
  other_deduction_total?: number
  net_total?: number
  bank_code?: string
  file_name?: string
  file_sha256?: string
  voucher_id?: TalentId
  voucher_status?: string
  receipt_ref?: string
  receipt_date?: string
  items?: TalentPayBatchItem[]
  amount_masked?: boolean
}

export interface TalentPayBatchReceiptResult {
  id: TalentId
  batch_status: string
  success_count: number
  failed_count: number
}

export interface TalentVoucherDraft {
  batch_id: TalentId
  voucher_id?: TalentId
  voucher_no?: string
  voucher_status?: string
}

/** 员工自助薪资单：employee_id 仅来自登录令牌，页面不可指定。 */
export interface TalentMyPayslip {
  id: TalentId
  period_id: TalentId
  period_code: string
  pay_date?: string
  employee_id: TalentId
  employee_name: string
  base_salary?: number
  earning_total?: number
  deduction_total?: number
  gross_pay?: number
  net_pay?: number
  rec_status: string
  amount_masked: boolean
}

export interface TalentMyPayslipPeriod {
  id: TalentId
  period_code: string
  start_date: string
  end_date: string
  pay_date?: string
}

// ---------- 绩效 ----------

export interface TalentPerfCycle {
  id: TalentId
  cycle_code: string
  cycle_name: string
  cycle_type: string
  start_date: string
  end_date: string
  cycle_status: string
  evaluation_count: number
  avg_score?: number
  version?: number
}

export interface TalentPerfGoal {
  id: TalentId
  cycle_id: TalentId
  employee_id: TalentId
  employee_name: string
  goal_name: string
  goal_desc?: string
  weight?: number
  measure_type: string
  target_value?: string
  goal_status: string
  approve_opinion?: string
  created_at?: string
}

export interface TalentPerfEvaluation {
  id: TalentId
  cycle_id: TalentId
  employee_id: TalentId
  employee_name: string
  evaluator_id?: TalentId
  review_type: string
  score?: number
  grade?: string
  eval_status: string
  process_instance_id?: string
  approve_opinion?: string
  created_at?: string
}

export interface TalentPerfEvaluationSubmitResult {
  id: TalentId
  eval_status: string
  cycle_id: TalentId
  process_instance_id?: string
  score?: number
  grade?: string
}

export interface TalentPerfResult {
  id: TalentId
  cycle_id: TalentId
  employee_id: TalentId
  employee_name: string
  final_score?: number
  grade?: string
  rank_no: number
  bonus_coefficient?: number
  result_status: string
  published_at?: string
}

export interface TalentPerfMy {
  employee_id: TalentId
  cycle?: TalentPerfCycle | null
  goals: TalentPerfGoal[]
  evaluations: TalentPerfEvaluation[]
  results: TalentPerfResult[]
}

// ---------- 入转调离单据 ----------

export interface TalentOnboardingView {
  id: TalentId
  employee_id: TalentId
  employee_name?: string
  offer_id?: TalentId
  onboard_date?: string
  ob_status: string
  checklist?: string
  mentor_id?: TalentId
  created_at?: string
}

export interface TalentTransferView {
  id: TalentId
  employee_id: TalentId
  employee_name?: string
  transfer_type: string
  before_json?: string
  after_json?: string
  effective_date?: string
  reason?: string
  tf_status: string
  created_at?: string
}

export interface TalentResignationView {
  id: TalentId
  employee_id: TalentId
  employee_name?: string
  resign_type: string
  apply_date?: string
  last_work_date?: string
  reason_category?: string
  handover_status?: string
  rs_status: string
  created_at?: string
}

// ---------- 培训 ----------

export interface TalentCourse {
  id: TalentId
  course_code: string
  title: string
  category?: string
  mode?: string
  duration_hours?: number
  credit?: number
  course_status: string
}

export interface TalentCourseCreateResult {
  id: TalentId
  course_status: string
}

export interface TalentCourseStatusResult {
  id: TalentId
  course_status: string
}

export interface TalentSessionCreateResult {
  id: TalentId
  session_status: string
}

export interface TalentTrainingSession {
  id: TalentId
  course_id: TalentId
  start_at?: number
  end_at?: number
  capacity: number
  enrolled: number
  enroll_deadline?: number
  venue?: string
  session_status: string
}

export interface TalentMyEnrollment {
  id: TalentId
  course_id: TalentId
  course_code?: string
  course_title?: string
  session_id?: TalentId
  start_at?: number
  end_at?: number
  venue?: string
  progress: number
  learn_status: string
  enroll_status: string
  score?: number
  completed_at?: number
  created_at?: number
}

export interface TalentEnrollmentResult {
  id: TalentId
  enroll_status: string
  waitlist?: boolean
  waitlist_no?: number
}

export interface TalentLearningProgressResult {
  id: TalentId
  progress: number
  learn_status: string
}

export interface TalentExamSubmitResult {
  score: string
  passed: boolean
  learn_status: string
}

export interface TalentCertificate {
  id: TalentId
  cert_no: string
  cert_name: string
  issue_date?: string
  expire_date?: string
}

// ---------- 内部机会（活水） ----------

export interface TalentMarketItem {
  demand_id: TalentId
  demand_no: string
  org_name: string
  position_name: string
  skills?: unknown
  headcount: number
  expected_date?: string
  match_score?: number
}

export interface TalentFlowApplyResult {
  id: TalentId
  flow_status: string
}

export interface TalentFlowApplication {
  id: TalentId
  demand_no: string
  employee_name: string
  apply_type: string
  flow_status: string
  created_at?: string
}

export interface TalentEmployeeSkill {
  skill_id: TalentId
  skill_name: string
  self_level?: number
  cert_level?: number
  years?: number
  last_used_at?: string
  verified_by?: TalentId
}

export const talentApi = {
  orgs: {
    tree(params: { rootId?: TalentId; depth?: number; includeDisabled?: boolean } = {}) {
      return get<TalentOrgNode[]>('/api/talent/v1/orgs/tree', params)
    },
    detail(id: TalentId) {
      return get<TalentOrgDetail>(`/api/talent/v1/orgs/${id}`)
    },
    create(body: {
      parent_id?: TalentId
      org_code: string
      org_name: string
      org_type?: string
      leader_id?: TalentId
      sort_no?: number
    }) {
      return post<{ id: TalentId; org_code: string; path: string; level: number }>('/api/talent/v1/orgs', body)
    },
    update(id: TalentId, body: {
      org_name?: string
      leader_id?: TalentId
      sort_no?: number
      status?: string
      version?: number
    }) {
      return put<{ id: TalentId; updated_at?: string }>(`/api/talent/v1/orgs/${id}`, body)
    },
    move(id: TalentId, targetParentId?: TalentId) {
      return post<{ id: TalentId; path: string; level: number }>(`/api/talent/v1/orgs/${id}/move`, {
        target_parent_id: targetParentId,
      })
    },
    remove(id: TalentId) {
      return request<{ id: TalentId; status: string }>(`/api/talent/v1/orgs/${id}`, { method: 'DELETE' })
    },
  },

  positions: {
    list(params: { status?: string; keyword?: string; page?: number; size?: number } = {}) {
      return get<PageResult<TalentPosition>>('/api/talent/v1/positions', params)
    },
    create(body: {
      position_code: string
      position_name: string
      org_id?: TalentId
      job_family?: string
      job_sequence?: string
      headcount?: number
      description?: string
    }) {
      return post<{ id: TalentId; position_code: string }>('/api/talent/v1/positions', body)
    },
  },

  grades: {
    list() {
      return get<TalentGrade[]>('/api/talent/v1/grades')
    },
    create(body: {
      grade_code: string
      grade_name: string
      sequence: string
      grade_level: number
      band_min?: number
      band_max?: number
    }) {
      return post<{ id: TalentId; grade_code: string }>('/api/talent/v1/grades', body)
    },
    update(id: TalentId, body: {
      grade_name: string
      sequence: string
      grade_level: number
      band_min?: number
      band_max?: number
    }) {
      return put<{ id: TalentId; grade_code: string }>(`/api/talent/v1/grades/${id}`, body)
    },
  },

  employees: {
    list(params: {
      orgId?: TalentId
      includeSubOrg?: boolean
      empStatus?: string
      keyword?: string
      page?: number
      size?: number
    } = {}) {
      return get<PageResult<TalentEmployeeListItem>>('/api/talent/v1/employees', params)
    },
    detail(id: TalentId) {
      return get<TalentEmployeeDetail>(`/api/talent/v1/employees/${id}`)
    },
    /** 员工自助：本人档案，服务端按账号绑定的员工收敛。 */
    myProfile() {
      return get<TalentEmployeeDetail>('/api/talent/v1/employees/my')
    },
    create(body: {
      emp_no: string
      name: string
      gender?: string
      birth_date?: string
      phone?: string
      id_card?: string
      email?: string
      org_id?: TalentId
      position_id?: TalentId
      grade_id?: TalentId
      manager_id?: TalentId
      employment_type?: string
      hire_date?: string
      work_location?: string
    }) {
      return post<{ id: TalentId; emp_no: string; emp_status: string }>('/api/talent/v1/employees', body)
    },
    update(id: TalentId, body: {
      name?: string
      email?: string
      org_id?: TalentId
      position_id?: TalentId
      grade_id?: TalentId
      manager_id?: TalentId
      work_location?: string
      version?: number
    }) {
      return put<{ id: TalentId; updated_at?: string }>(`/api/talent/v1/employees/${id}`, body)
    },
    exportRoster(params: { orgId?: TalentId; includeSubOrg?: boolean; empStatus?: string } = {}) {
      const query = new URLSearchParams()
      Object.entries(params).forEach(([key, value]) => {
        if (value !== undefined && value !== null && value !== '') query.set(key, String(value))
      })
      const suffix = query.toString() ? `?${query.toString()}` : ''
      return download(`/api/talent/v1/employees/roster/export${suffix}`, 'roster.csv')
    },
    /** TAL-10：下载员工导入模板（xlsx）。 */
    importTemplate() {
      return download('/api/talent/v1/employees/import-template', 'employees-import-template.xlsx')
    },
    /** TAL-10：上传 Excel 导入员工，逐行返回结果。 */
    importExcel(file: File) {
      const form = new FormData()
      form.append('file', file)
      return request<{ total: number; success: number; failed: number; errors: Array<{ index: number; code: string; message: string }> }>(
        '/api/talent/v1/employees/import-excel',
        { method: 'POST', body: form },
      )
    },
  },

  recruit: {
    requisitions(params: { reqStatus?: string; orgId?: TalentId; ownerId?: TalentId; page?: number; size?: number } = {}) {
      return get<PageResult<TalentRequisition>>('/api/talent/v1/recruit/requisitions', params)
    },
    createRequisition(body: {
      position_id?: TalentId
      org_id?: TalentId
      headcount?: number
      salary_min?: number
      salary_max?: number
      urgency?: string
      reason_type?: string
      owner_id?: TalentId
      expect_date?: string
      description?: string
      requirements?: string
    }) {
      return post<{ id: TalentId; req_no: string; req_status: string }>('/api/talent/v1/recruit/requisitions', body)
    },
    submitRequisition(id: TalentId) {
      return post<{ id: TalentId; req_status: string; process_instance_id?: string }>(
        `/api/talent/v1/recruit/requisitions/${id}/submit`,
      )
    },
    candidates(params: {
      requisitionId?: TalentId
      candStatus?: string
      source?: string
      keyword?: string
      tag?: string
      page?: number
      size?: number
    } = {}) {
      return get<PageResult<TalentCandidate>>('/api/talent/v1/recruit/candidates', params)
    },
    candidateTags() {
      return get<TalentCandidateTagCount[]>('/api/talent/v1/recruit/candidates/tags')
    },
    tags(params: { keyword?: string; scope?: string; status?: string } = {}) {
      return get<TalentCandidateTag[]>('/api/talent/v1/recruit/tags', params)
    },
    createTag(body: {
      code: string
      name: string
      color?: string
      category?: string
      sort_no?: number
    }) {
      return post<{ id: TalentId; code: string; scope: string }>('/api/talent/v1/recruit/tags', body)
    },
    updateTag(id: TalentId, body: {
      name: string
      color?: string
      category?: string
      sort_no?: number
      status?: string
    }) {
      return put<{ id: TalentId; code: string; scope: string }>(`/api/talent/v1/recruit/tags/${id}`, body)
    },
    deleteTag(id: TalentId) {
      return del<{ id: TalentId; deleted: boolean }>(`/api/talent/v1/recruit/tags/${id}`)
    },
    createCandidate(body: {
      name: string
      phone?: string
      id_card?: string
      email?: string
      gender?: string
      birth_date?: string
      source?: string
      experience_years?: number
      current_company?: string
      expected_salary?: number
      tags?: string[]
    }) {
      return post<{ id: TalentId; cand_status: string; referral_hint: boolean }>(
        '/api/talent/v1/recruit/candidates',
        body,
      )
    },
    applications(params: {
      candidateId?: TalentId
      requisitionId?: TalentId
      stage?: string
      appStatus?: string
      page?: number
      size?: number
    } = {}) {
      return get<PageResult<TalentApplication>>('/api/talent/v1/recruit/applications', params)
    },
    createApplication(body: { candidate_id: TalentId; requisition_id: TalentId; stage?: string }) {
      return post<{ id: TalentId; app_status: string }>('/api/talent/v1/recruit/applications', body)
    },
    interviews(params: {
      applicationId?: TalentId
      interviewerId?: TalentId
      intStatus?: string
      page?: number
      size?: number
    } = {}) {
      return get<PageResult<TalentInterview>>('/api/talent/v1/recruit/interviews', params)
    },
    createInterview(body: {
      application_id: TalentId
      round_no?: number
      interviewer_id?: TalentId
      scheduled_at?: string
      duration_min?: number
      mode?: string
      location?: string
    }) {
      return post<{ id: TalentId; int_status: string }>('/api/talent/v1/recruit/interviews', body)
    },
    evaluateInterview(id: TalentId, body: {
      score?: number
      evaluation?: string
      result?: string
      version?: number
    }) {
      return post<{ id: TalentId; int_status: string; result: string }>(
        `/api/talent/v1/recruit/interviews/${id}/evaluate`,
        body,
      )
    },
    myInterviews() {
      return get<TalentMyInterview[]>('/api/talent/v1/recruit/interviews/my')
    },
    offers(params: { offerStatus?: string; page?: number; size?: number } = {}) {
      return get<PageResult<TalentOffer>>('/api/talent/v1/recruit/offers', params)
    },
    createOffer(body: {
      candidate_id: TalentId
      requisition_id: TalentId
      position_id: TalentId
      grade_id?: TalentId
      base_salary: number
      bonus?: number
      offer_date: string
      expect_join_date?: string
    }) {
      return post<{ id: TalentId; offer_status: string }>('/api/talent/v1/recruit/offers', body)
    },
    sendOffer(id: TalentId) {
      return post<{ id: TalentId; offer_status: string }>(`/api/talent/v1/recruit/offers/${id}/send`)
    },
    acceptOffer(id: TalentId) {
      return post<{ id: TalentId; offer_status: string }>(`/api/talent/v1/recruit/offers/${id}/accept`)
    },
  },

  lifecycle: {
    probations(params: { status?: string; keyword?: string; page?: number; size?: number } = {}) {
      return get<PageResult<TalentProbation>>('/api/talent/v1/probations', params)
    },
    onboardings(params: { status?: string; page?: number; size?: number } = {}) {
      return get<PageResult<TalentOnboardingView>>('/api/talent/v1/onboarding', params)
    },
    transfers(params: { status?: string; page?: number; size?: number } = {}) {
      return get<PageResult<TalentTransferView>>('/api/talent/v1/transfers', params)
    },
    resignations(params: { status?: string; page?: number; size?: number } = {}) {
      return get<PageResult<TalentResignationView>>('/api/talent/v1/resignations', params)
    },
    createOnboarding(body: {
      offer_id?: TalentId
      employee_id?: TalentId
      onboard_date?: string
      mentor_id?: TalentId
      checklist?: unknown
    }) {
      return post<{ id: TalentId; ob_status: string }>('/api/talent/v1/onboarding', body)
    },
    completeOnboarding(id: TalentId) {
      return post<{ id: TalentId; ob_status: string; employee_status: string }>(
        `/api/talent/v1/onboarding/${id}/complete`,
      )
    },
    evaluateProbation(id: TalentId, body: { evaluation?: string; result: string; extend_months?: number }) {
      return post<{ id: TalentId; prob_status: string }>(`/api/talent/v1/probation/${id}/evaluate`, body)
    },
    createTransfer(body: {
      employee_id: TalentId
      transfer_type: string
      after?: { org_id?: TalentId; position_id?: TalentId; grade_id?: TalentId; salary?: number }
      effective_date?: string
      reason?: string
    }) {
      return post<{ id: TalentId; tf_status: string; process_instance_id?: string }>(
        '/api/talent/v1/transfers',
        body,
      )
    },
    effectiveTransfer(id: TalentId) {
      return post<{ id: TalentId; tf_status: string; employee?: Record<string, TalentId> }>(
        `/api/talent/v1/transfers/${id}/effective`,
      )
    },
    approveTransfer(id: TalentId, body: { approved: boolean; opinion?: string }) {
      return post<{ id: TalentId; tf_status: string; employee?: Record<string, TalentId> }>(
        `/api/talent/v1/transfers/${id}/approval`,
        body,
      )
    },
    createResignation(body: {
      employee_id: TalentId
      resign_type: string
      apply_date?: string
      last_work_date?: string
      reason_category?: string
    }) {
      return post<{ id: TalentId; rs_status: string }>('/api/talent/v1/resignations', body)
    },
    approveResignation(id: TalentId, body: { approved: boolean; opinion?: string }) {
      return post<{ id: TalentId; rs_status: string }>(`/api/talent/v1/resignations/${id}/approve`, body)
    },
  },

  reports: {
    headcount(params: { orgId?: TalentId; includeSubOrg?: boolean } = {}) {
      return get<TalentHeadcountReport>('/api/talent/v1/reports/headcount', params)
    },
  },

  attendance: {
    clock(body: { clock_type?: string; source?: string } = {}) {
      return post<TalentAttendanceRecord>('/api/talent/v1/attendance/clock', body)
    },
    records(params: {
      employeeId?: TalentId
      from?: string
      to?: string
      status?: string
      page?: number
      size?: number
    } = {}) {
      return get<PageResult<TalentAttendanceRecord>>('/api/talent/v1/attendance/records', params)
    },
    summary(params: { month?: string; employeeId?: TalentId } = {}) {
      return get<TalentAttendanceSummary>('/api/talent/v1/attendance/summary', params)
    },
    exceptions(params: { from?: string; to?: string; page?: number; size?: number } = {}) {
      return get<PageResult<TalentAttendanceRecord>>('/api/talent/v1/attendance/exceptions', params)
    },
    handle(id: TalentId, body: { status: string; note?: string }) {
      return post<TalentAttendanceRecord>(`/api/talent/v1/attendance/records/${id}/handle`, body)
    },
    my(params: { month?: string } = {}) {
      return get<TalentAttendanceSummary>('/api/talent/v1/attendance/my', params)
    },
    /** 员工自助：本人考勤明细，服务端按登录用户收敛，不接受 employee_id 参数。 */
    myRecords(params: { from?: string; to?: string; status?: string; page?: number; size?: number } = {}) {
      return get<PageResult<TalentAttendanceRecord>>('/api/talent/v1/attendance/my/records', params)
    },
    shifts(params: { status?: string; keyword?: string } = {}) {
      return get<TalentWorkShift[]>('/api/talent/v1/attendance/shifts', params)
    },
    createShift(body: {
      code: string
      name: string
      work_start: string
      work_end: string
      cross_day?: boolean
      break_minutes?: number
      late_grace_minutes?: number
      early_grace_minutes?: number
      status?: string
    }) {
      return post<TalentWorkShift>('/api/talent/v1/attendance/shifts', body)
    },
    updateShift(id: TalentId, body: {
      code: string
      name: string
      work_start: string
      work_end: string
      cross_day?: boolean
      break_minutes?: number
      late_grace_minutes?: number
      early_grace_minutes?: number
      status?: string
      version?: number
    }) {
      return put<TalentWorkShift>(`/api/talent/v1/attendance/shifts/${id}`, body)
    },
    deleteShift(id: TalentId) {
      return request<void>(`/api/talent/v1/attendance/shifts/${id}`, { method: 'DELETE' })
    },
    rules(params: { status?: string } = {}) {
      return get<TalentAttendanceRule[]>('/api/talent/v1/attendance/rules', params)
    },
    createRule(body: {
      code: string
      name: string
      standard_work_minutes?: number
      late_grace_minutes?: number
      early_grace_minutes?: number
      missing_card_policy?: string
      makeup_limit_monthly?: number
      effective_from?: string
      effective_to?: string
      status?: string
    }) {
      return post<TalentAttendanceRule>('/api/talent/v1/attendance/rules', body)
    },
    updateRule(id: TalentId, body: {
      code: string
      name: string
      standard_work_minutes?: number
      late_grace_minutes?: number
      early_grace_minutes?: number
      missing_card_policy?: string
      makeup_limit_monthly?: number
      effective_from?: string
      effective_to?: string
      status?: string
      version?: number
    }) {
      return put<TalentAttendanceRule>(`/api/talent/v1/attendance/rules/${id}`, body)
    },
    deleteRule(id: TalentId) {
      return request<void>(`/api/talent/v1/attendance/rules/${id}`, { method: 'DELETE' })
    },
    schedules(params: { employeeId?: TalentId; from?: string; to?: string } = {}) {
      return get<TalentShiftAssignment[]>('/api/talent/v1/attendance/schedules', params)
    },
    createSchedule(body: {
      employee_id: TalentId
      shift_id: TalentId
      schedule_date: string
      dept_id?: TalentId
      remark?: string
    }) {
      return post<TalentShiftAssignment>('/api/talent/v1/attendance/schedules', body)
    },
    updateSchedule(id: TalentId, body: {
      shift_id: TalentId
      schedule_date: string
      dept_id?: TalentId
      status?: string
      remark?: string
      version?: number
    }) {
      return put<TalentShiftAssignment>(`/api/talent/v1/attendance/schedules/${id}`, body)
    },
    deleteSchedule(id: TalentId) {
      return request<void>(`/api/talent/v1/attendance/schedules/${id}`, { method: 'DELETE' })
    },
    /** 员工自助：本人排班，服务端按登录用户收敛。 */
    mySchedule(params: { from?: string; to?: string } = {}) {
      return get<TalentShiftAssignment[]>('/api/talent/v1/attendance/my/schedule', params)
    },
  },

  leave: {
    types() {
      return get<TalentLeaveType[]>('/api/talent/v1/leave/types')
    },
    balances(params: { employeeId?: TalentId; year?: number } = {}) {
      return get<TalentLeaveBalance[]>('/api/talent/v1/leave/balances', params)
    },
    myRequests(params: { status?: string; page?: number; size?: number } = {}) {
      return get<PageResult<TalentLeaveRequest>>('/api/talent/v1/leave/requests/my', params)
    },
    create(body: {
      employee_id?: TalentId
      leave_type_id: TalentId
      start_date: string
      end_date: string
      days?: number
      reason?: string
      idempotency_key?: string
    }) {
      return post<TalentLeaveRequestResult>('/api/talent/v1/leave/requests', body)
    },
    cancel(id: TalentId) {
      return post<TalentLeaveRequestResult>(`/api/talent/v1/leave/requests/${id}/cancel`)
    },
  },

  payroll: {
    items() {
      return get<TalentPayItem[]>('/api/talent/v1/payroll/items')
    },
    createItem(body: {
      item_code: string
      item_name: string
      item_type: 'EARNING' | 'DEDUCTION'
      calc_type?: 'FIXED' | 'PERCENT'
      amount: number
      taxable?: boolean
      sort_no?: number
      remark?: string
    }) {
      return post<TalentPayItem>('/api/talent/v1/payroll/items', body)
    },
    periods(params: { page?: number; size?: number } = {}) {
      return get<PageResult<TalentPayPeriod>>('/api/talent/v1/payroll/periods', params)
    },
    createPeriod(body: { period_code: string; start_date: string; end_date: string; pay_date?: string }) {
      return post<TalentPayPeriod>('/api/talent/v1/payroll/periods', body)
    },
    calculate(periodId: TalentId) {
      return post<TalentPayPeriod>(`/api/talent/v1/payroll/periods/${periodId}/calculate`)
    },
    records(periodId: TalentId, params: { page?: number; size?: number } = {}) {
      return get<PageResult<TalentPayrollRecord>>(`/api/talent/v1/payroll/periods/${periodId}/records`, params)
    },
    recordPdf(id: TalentId) {
      return download(`/api/talent/v1/payroll/records/${id}/pdf`, `payslip-${id}.pdf`)
    },
    submitSlip(periodId: TalentId) {
      return post<TalentPayslipSubmitResult>(`/api/talent/v1/payroll/periods/${periodId}/slip`)
    },
    slips(params: { page?: number; size?: number } = {}) {
      return get<PageResult<TalentPayslip>>('/api/talent/v1/payroll/slips', params)
    },
    slip(id: TalentId) {
      return get<TalentPayslip>(`/api/talent/v1/payroll/slips/${id}`)
    },
    approveSlip(id: TalentId, body: { approved: boolean; opinion?: string }) {
      return post<TalentPayslip>(`/api/talent/v1/payroll/slips/${id}/approval`, body)
    },
    paySlip(id: TalentId) {
      return post<TalentPayslip>(`/api/talent/v1/payroll/slips/${id}/pay`)
    },
    bankAccounts(params: { employeeId?: TalentId } = {}) {
      return get<TalentBankAccount[]>('/api/talent/v1/payroll/bank-accounts', params)
    },
    upsertBankAccount(body: { employee_id: TalentId; account_name: string; bank_name: string; account_no: string }) {
      return post<TalentBankAccount>('/api/talent/v1/payroll/bank-accounts', body)
    },
    batches(params: { page?: number; size?: number } = {}) {
      return get<PageResult<TalentPayBatch>>('/api/talent/v1/payroll/batches', params)
    },
    batch(id: TalentId) {
      return get<TalentPayBatch>(`/api/talent/v1/payroll/batches/${id}`)
    },
    createBatch(body: { slip_id: TalentId; bank_code?: string; remark?: string }) {
      return post<TalentPayBatch>('/api/talent/v1/payroll/batches', body)
    },
    exportBatch(id: TalentId) {
      return download(`/api/talent/v1/payroll/batches/${id}/export`, `pay-batch-${id}.csv`, { method: 'POST' })
    },
    registerReceipt(
      id: TalentId,
      body: {
        receipt_ref: string
        receipt_date?: string
        failures?: Array<{ employee_id: TalentId; reason?: string }>
      },
    ) {
      return post<TalentPayBatchReceiptResult>(`/api/talent/v1/payroll/batches/${id}/receipt`, body)
    },
    createVoucherDraft(id: TalentId) {
      return post<TalentVoucherDraft>(`/api/talent/v1/payroll/batches/${id}/voucher-draft`)
    },
    /** 员工自助：服务端按登录用户收敛，不接受 employee_id 参数。 */
    mySlips(params: { periodId?: TalentId; page?: number; size?: number } = {}) {
      return get<PageResult<TalentMyPayslip>>('/api/talent/v1/payroll/slips/my', params)
    },
    mySlipPeriods() {
      return get<TalentMyPayslipPeriod[]>('/api/talent/v1/payroll/slips/my/periods')
    },
    /** 员工自助工资条 PDF：仅本人记录，金额按权限脱敏。 */
    mySlipPdf(id: TalentId) {
      return download(`/api/talent/v1/payroll/slips/my/${id}/pdf`, `payslip-${id}.pdf`)
    },
  },

  performance: {
    cycles(params: { page?: number; size?: number } = {}) {
      return get<PageResult<TalentPerfCycle>>('/api/talent/v1/performance/cycles', params)
    },
    myCycles(params: { page?: number; size?: number } = {}) {
      return get<PageResult<TalentPerfCycle>>('/api/talent/v1/performance/my/cycles', params)
    },
    my(params: { cycle_id?: TalentId } = {}) {
      return get<TalentPerfMy>('/api/talent/v1/performance/my', params)
    },
    createCycle(body: {
      cycle_code: string
      cycle_name: string
      cycle_type?: string
      start_date: string
      end_date: string
    }) {
      return post<TalentPerfCycle>('/api/talent/v1/performance/cycles', body)
    },
    openGoals(id: TalentId) {
      return post<TalentPerfCycle>(`/api/talent/v1/performance/cycles/${id}/open-goals`)
    },
    startEvaluation(id: TalentId) {
      return post<TalentPerfCycle>(`/api/talent/v1/performance/cycles/${id}/start-evaluation`)
    },
    closeCycle(id: TalentId) {
      return post<TalentPerfCycle>(`/api/talent/v1/performance/cycles/${id}/close`)
    },
    goals(cycleId: TalentId, params: { page?: number; size?: number } = {}) {
      return get<PageResult<TalentPerfGoal>>(`/api/talent/v1/performance/cycles/${cycleId}/goals`, params)
    },
    createGoal(body: {
      cycle_id: TalentId
      employee_id: TalentId
      goal_name: string
      goal_desc?: string
      weight?: number
      measure_type?: string
      target_value?: string
    }) {
      return post<TalentPerfGoal>('/api/talent/v1/performance/goals', body)
    },
    submitGoal(id: TalentId) {
      return post<TalentPerfGoal>(`/api/talent/v1/performance/goals/${id}/submit`)
    },
    approveGoal(id: TalentId, body: { approved: boolean; opinion?: string }) {
      return post<TalentPerfGoal>(`/api/talent/v1/performance/goals/${id}/approval`, body)
    },
    evaluations(cycleId: TalentId, params: { page?: number; size?: number } = {}) {
      return get<PageResult<TalentPerfEvaluation>>(
        `/api/talent/v1/performance/cycles/${cycleId}/evaluations`,
        params,
      )
    },
    createEvaluation(body: {
      cycle_id: TalentId
      employee_id: TalentId
      evaluator_id?: TalentId
      review_type?: string
      score: number
      summary?: string
    }) {
      return post<TalentPerfEvaluation>('/api/talent/v1/performance/evaluations', body)
    },
    submitEvaluation(id: TalentId) {
      return post<TalentPerfEvaluationSubmitResult>(`/api/talent/v1/performance/evaluations/${id}/submit`)
    },
    approveEvaluation(id: TalentId, body: { approved: boolean; opinion?: string }) {
      return post<TalentPerfEvaluation>(`/api/talent/v1/performance/evaluations/${id}/approval`, body)
    },
    results(cycleId: TalentId, params: { page?: number; size?: number } = {}) {
      return get<PageResult<TalentPerfResult>>(`/api/talent/v1/performance/cycles/${cycleId}/results`, params)
    },
    calculateResults(cycleId: TalentId, params: { page?: number; size?: number } = {}) {
      return post<PageResult<TalentPerfResult>>(
        `/api/talent/v1/performance/cycles/${cycleId}/results/calculate`,
        params,
      )
    },
    publishResults(cycleId: TalentId, params: { page?: number; size?: number } = {}) {
      return post<PageResult<TalentPerfResult>>(
        `/api/talent/v1/performance/cycles/${cycleId}/results/publish`,
        params,
      )
    },
  },

  training: {
    courses(params: {
      category?: string
      mode?: string
      courseStatus?: string
      keyword?: string
      page?: number
      size?: number
    } = {}) {
      return get<PageResult<TalentCourse>>('/api/talent/v1/training/courses', params)
    },
    createCourse(body: {
      course_code: string
      title: string
      category?: string
      description?: string
      lecturer?: string
      mode: string
      duration_hours?: number
      credit?: number
      target_audience?: unknown
    }) {
      return post<TalentCourseCreateResult>('/api/talent/v1/training/courses', body)
    },
    publishCourse(id: TalentId) {
      return post<TalentCourseStatusResult>(`/api/talent/v1/training/courses/${id}/publish`)
    },
    offlineCourse(id: TalentId) {
      return post<TalentCourseStatusResult>(`/api/talent/v1/training/courses/${id}/offline`)
    },
    createSession(courseId: TalentId, body: {
      start_at: string
      end_at: string
      capacity: number
      enroll_deadline?: string
      venue?: string
    }) {
      return post<TalentSessionCreateResult>(`/api/talent/v1/training/courses/${courseId}/sessions`, body)
    },
    sessions(courseId: TalentId, params?: { sessionStatus?: string; page?: number; size?: number }) {
      return get<PageResult<TalentTrainingSession>>(`/api/talent/v1/training/courses/${courseId}/sessions`, params)
    },
    myEnrollments(params?: { enrollStatus?: string; page?: number; size?: number }) {
      return get<PageResult<TalentMyEnrollment>>('/api/talent/v1/training/my/enrollments', params)
    },
    enroll(body: { course_id: TalentId; session_id: TalentId; employee_id?: TalentId }) {
      return post<TalentEnrollmentResult>('/api/talent/v1/training/enrollments', body)
    },
    reportProgress(id: TalentId, body: { progress: number; study_seconds?: number; position?: string }) {
      return post<TalentLearningProgressResult>(`/api/talent/v1/training/learning/${id}/progress`, body)
    },
    submitExam(id: TalentId, body: { score?: string; answers?: unknown }) {
      return post<TalentExamSubmitResult>(`/api/talent/v1/training/exams/${id}/submit`, body)
    },
    certificates(params: { employeeId?: TalentId } = {}) {
      return get<TalentCertificate[]>('/api/talent/v1/training/certificates', params)
    },
  },

  flow: {
    market(params: { keyword?: string; orgId?: TalentId; skills?: string; page?: number; size?: number } = {}) {
      return get<PageResult<TalentMarketItem>>('/api/talent/v1/flow/market', params)
    },
    apply(body: { demand_id: TalentId; apply_type?: string; reason?: string; employee_id?: TalentId }) {
      return post<TalentFlowApplyResult>('/api/talent/v1/flow/applications', body)
    },
    applications(params: {
      employeeId?: TalentId
      demandId?: TalentId
      flowStatus?: string
      page?: number
      size?: number
    } = {}) {
      return get<PageResult<TalentFlowApplication>>('/api/talent/v1/flow/applications', params)
    },
    myApplications(params: { demandId?: TalentId; flowStatus?: string; page?: number; size?: number } = {}) {
      return get<PageResult<TalentFlowApplication>>('/api/talent/v1/flow/applications/my', params)
    },
  },

  skills: {
    employeeSkills(id: TalentId) {
      return get<TalentEmployeeSkill[]>(`/api/talent/v1/skills/employees/${id}`)
    },
    /** 员工自助：本人技能，服务端按账号绑定的员工收敛。 */
    myEmployeeSkills() {
      return get<TalentEmployeeSkill[]>('/api/talent/v1/skills/employees/my')
    },
  },
}
