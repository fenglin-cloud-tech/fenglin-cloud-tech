import type { MenuNode, PageResult, TokenPayload, UserInfo } from '@fenglin/shared'

export type { MenuNode, PageResult, TokenPayload, UserInfo }

export interface LoginRequest {
  tenant_code: string
  username: string
  password: string
  client_type: string
}

/** OPEN-06 P2-1：登录返回令牌，或需要完成的 MFA 步骤。 */
export type LoginStartResult =
  | { kind: 'token'; token: TokenPayload }
  | { kind: 'mfa'; mfaToken: string; enrollmentRequired: boolean; expiresIn: number }

export interface MfaEnrollmentView {
  secret: string
  otpauth_uri: string
  issuer?: string
  account?: string
}

export interface MfaStatusView {
  enabled: boolean
  recovery_codes_remaining: number
  confirmed_at?: string
}

export interface MfaRecoveryCodesView {
  recovery_codes: string[]
}

export interface TenantView {
  id: string
  code: string
  name: string
  status: string
  contact_name?: string
  expire_at?: string
  created_at?: string
}

export interface CreateTenantRequest {
  name: string
  code?: string
  contact_name?: string
  expire_at?: string
  package_code?: string
  trial_days?: number
  admin_username: string
  admin_mobile?: string
  admin_password?: string
}

export interface CreateTenantResult {
  tenant_id: string
  code: string
  status: string
  initial_password?: string
}

export interface UpdateTenantStatusRequest {
  action: string
  reason?: string
}

export interface UserView {
  user_id: string
  username: string
  employee_no?: string
  real_name?: string
  nickname?: string
  mobile?: string
  email?: string
  primary_org_id?: string
  primary_position_id?: string
  employee_id?: string
  status: string
  roles: string[]
  version?: number
}

export interface UpdateUserRequest {
  nickname?: string
  mobile?: string
  email?: string
  primary_org_id?: string
  status?: string
  employee_no?: string
  employee_id?: string
  unbind_employee_id?: boolean
  version?: number
}

export interface CreateUserRequest {
  real_name: string
  username: string
  employee_no?: string
  mobile: string
  email?: string
  primary_org_id: string
  primary_position_id?: string
  role_ids?: string[]
  password?: string
}

export interface CreateUserResult {
  user_id: string
  employee_no?: string
  status: string
  initial_password?: string
}

export interface OrgNode {
  id: string
  parent_id?: string
  name: string
  org_type: string
  leader_id?: string
  sort: number
  status: string
  path_code?: string
  member_count?: number
  children?: OrgNode[]
}

export interface CreateOrgRequest {
  parent_id?: string | null
  name: string
  org_type: string
  sort?: number
  leader_id?: string
}

export interface UpdateOrgRequest {
  name?: string
  sort?: number
  leader_id?: string
  status?: string
  version?: number
}

export interface MoveOrgRequest {
  parent_id?: string | null
}

export interface RoleView {
  role_id: string
  code: string
  name: string
  role_type: string
  data_scope?: string
  status: string
  permission_codes: string[]
}

export interface CreateRoleRequest {
  code: string
  name: string
  role_type?: string
  /** 保留字段：后端接受但不参与鉴权，前端表单不再提交 */
  data_scope?: string
  parent_id?: string
}

// ---------------------------------------------------------------- B3 IAM 扩展

export interface IamPosition {
  id: string
  code: string
  name: string
  rank?: string
  org_id?: string | null
  status: string
  member_count: number
}

export interface IamPositionRequest {
  code?: string
  name?: string
  rank?: string
  org_id?: string | null
  status?: string
}

export interface IamDataScope {
  id: string
  subject_type: string
  subject_id: string
  resource_type: string
  scope_type: string
  custom_dept_ids?: string
  rule_expr?: string
}

export interface IamDataScopeRequest {
  subject_type: 'ROLE' | 'USER'
  subject_id: string
  resource_type: string
  scope_type: 'ALL' | 'DEPT_AND_CHILD' | 'DEPT' | 'SELF' | 'CUSTOM'
  custom_dept_ids?: string
  rule_expr?: string
}

export interface IamFieldPermission {
  id: string
  subject_type: string
  subject_id: string
  resource_type: string
  field_name: string
  access: 'HIDDEN' | 'READONLY' | 'READ' | 'WRITE'
}

export interface IamFieldPermissionRequest {
  subject_type: 'ROLE' | 'USER'
  subject_id: string
  resource_type: string
  fields: { field_name: string; access: IamFieldPermission['access'] }[]
}

export interface IamOrgMember {
  user_id: string
  username: string
  employee_no?: string
  real_name?: string
  status: string
  primary: boolean
  roles: string[]
}

export interface PermissionNode {
  code: string
  name: string
  type: string
  domain?: string
  parent_code?: string
  children?: PermissionNode[]
}

export interface DefinitionView {
  definition_id: string
  process_key: string
  name: string
  category?: string
  def_version: number
  status: string
  form_key?: string
  created_at?: string
}

export interface DeployDefinitionRequest {
  process_key: string
  name: string
  category?: string
  bpmn_xml: string
  form_key?: string
}

export interface MonitorStatsResult {
  running: number
  completed: number
  timeout: number
  avg_duration_minutes: number
  by_node: Array<{ node_key: string; avg_minutes: number; count: number }>
}

export interface WorkflowDraftRequest {
  process_key: string
  name?: string
  category?: string
  bpmn_xml: string
  form_key?: string
}

export interface WorkflowDefinitionDetail extends DefinitionView {
  bpmn_xml: string
  updated_at?: string
}

export interface WorkflowValidationRequest {
  process_key: string
  bpmn_xml: string
}

export interface WorkflowValidationResult {
  valid: boolean
  errors: string[]
  warnings: string[]
  node_count: number
  sequence_flow_count: number
}

export interface WorkflowStartRequest {
  process_key: string
  business_key?: string
  business_type?: string
  title?: string
  form_data?: Record<string, unknown>
}

export interface WorkflowStartResult {
  instance_id: string
  instance_no: string
  status: string
  first_task_id?: string
}

export interface WorkflowInstanceNode {
  node_key: string
  node_name?: string
  status: string
  handler_id?: string
  handler?: string
  comment?: string
  handled_at?: string
}

export interface WorkflowInstanceDetail {
  instance_id: string
  instance_no: string
  process_key: string
  def_version: number
  status: string
  result?: string
  title?: string
  business_key?: string
  business_type?: string
  initiator_id?: string
  started_at?: string
  ended_at?: string
  nodes: WorkflowInstanceNode[]
}

export interface WorkflowPendingTask {
  task_id: string
  instance_id: string
  instance_no: string
  title: string
  node_key?: string
  node_name?: string
  initiator_id?: string
  initiator?: string
  due_at?: string
  urgent: boolean
}

export interface WorkflowHandleRequest {
  action: 'APPROVE' | 'REJECT' | 'TRANSFER' | 'ADD_SIGN' | 'DELEGATE'
  comment?: string
  assignee_id?: string
}

export interface WorkflowHandleResult {
  task_id: string
  status: string
  instance_status: string
  next_task_ids?: string[]
}

export interface TemplateView {
  code: string
  name: string
  channel: string
  title_tpl?: string
  content_tpl?: string
  variables?: string
  locale?: string
  status: string
}

export interface TemplateRequest {
  code: string
  name: string
  channel: string
  title_tpl?: string
  content_tpl?: string
  variables?: string[]
  locale?: string
  status?: string
}

export interface MessageView {
  message_id: string
  message_no: string
  channel: string
  template_code?: string
  title: string
  content: string
  biz_type?: string
  biz_id?: string
  status: string
  sent_at?: string
  read_at?: string
  created_at?: string
}

export interface MessageChannelView {
  id: string
  channel_type: string
  name: string
  config?: string
  enabled: boolean
  is_default: boolean
  remark?: string
  adapter_status?: 'READY' | 'NOT_CONFIGURED' | 'NOT_IMPLEMENTED' | string
  missing_config?: string[]
}

export interface MessageChannelRequest {
  id?: string
  channel_type: string
  name: string
  config?: Record<string, unknown>
  enabled?: boolean
  is_default?: boolean
  remark?: string
}

export interface MessageListResult {
  records: MessageView[]
  unread_count: number
  page: number
  size: number
  total: number
}

export interface PreferenceView {
  event_type: string
  channels: string[]
  quiet_hours_from?: string
  quiet_hours_to?: string
}

export interface FilePolicyView {
  allowed_ext: string[]
  max_size_mb: number
  watermark: { enabled: boolean; sec_level_from: number }
  storage_quota_gb: number
}

export interface FileQuotaView {
  storage_quota_gb: number
  used_bytes: number
  used_gb: string
  usage_ratio: number | null
  exceeded: boolean
}

export interface FileRecordItem {
  id: string
  file_no: string
  name: string
  ext?: string
  size: number
  md5: string
  biz_type?: string
  biz_id?: string
  sec_level: number
  status: string
  virus_scan_status: string
  virus_scanned_at?: string
  uploader_name?: string
  created_by?: string
  created_at?: string
}

export interface FileRecordQuery {
  page?: number
  size?: number
  keyword?: string
  ext?: string
  biz_type?: string
  status?: string
  virus_scan_status?: string
  uploader_id?: string
  created_from?: string
  created_to?: string
}

export interface FileScanStatusRequest {
  status: string
  remark?: string
}

export interface FilePolicyRequest {
  allowed_ext: string[]
  max_size_mb: number
  watermark: { enabled: boolean; sec_level_from: number }
  storage_quota_gb: number
}

export interface UploadResult {
  file_id: string
  file_no: string
  status: string
  object_key: string
}

export interface PreviewResult {
  preview_type: string
  preview_url: string
  watermark_text?: string
}

export interface DownloadResult {
  download_url: string
  watermark: boolean
}

export interface VersionListResult {
  records: Array<{ ver_no: number; size: number; md5: string; created_by?: string; created_at?: string }>
}

export interface AuditLogView {
  log_id: string
  tenant_id: string
  log_no: string
  event_type: string
  module: string
  action: string
  operator_id?: string
  operator_name?: string
  target_type?: string
  target_id?: string
  request_id?: string
  trace_id?: string
  client_type?: string
  result: string
  risk_level?: string
  detail?: unknown
  occurred_at?: string
}

export interface AuditExportTaskView {
  task_id: string
  task_no: string
  format: string
  event_type?: string
  from?: string
  to?: string
  status: string
  row_count?: number
  error_msg?: string
  created_at?: string
}

export interface AlertRuleView {
  id: string
  code: string
  event_type: string
  threshold: number
  receiver_role: string
  channels: string[]
  enabled: boolean
}

export interface AlertRuleItem {
  code: string
  event_type: string
  threshold: number
  receiver_role: string
  channels: string[]
}

export interface ChainVerifyResult {
  tenant_id: string
  checked: number
  audit_log_count: number
  unchained_count: number
  valid: boolean
  /** PASS=完整；UNVERIFIABLE=仅基线前存在不可验证区间（非篡改）；FAIL=基线后缺口/断链/哈希不符 */
  status: 'PASS' | 'UNVERIFIABLE' | 'FAIL'
  broken_seq?: number
  broken_log_id?: string
  gap_from_log_id?: string
  gap_to_log_id?: string
  baseline_log_id?: string
  message?: string
}

export interface IndexTaskView {
  task_id: string
  index_name: string
  task_type: string
  status: string
  doc_count?: number
  error_msg?: string
}

export interface IndexSummaryView {
  index_name: string
  physical_name: string
  health?: string
  status?: string
  docs_count?: number | null
  store_size?: string
  creation_date?: string
}

export interface AnalyticsResponse {
  type: string
  items: Array<{ keyword: string; count: number }>
  /** 检索总次数（口径：hub_search_query_log 同区间全量） */
  total: number
  /** 零结果次数（hit_count = 0） */
  zero_count: number
  /** 零结果占比（百分比，保留 1 位小数） */
  zero_rate: number
}

export interface OpenAppCreateResponse {
  app_id: string
  code: string
  review_status: string
}

export interface OpenApiKeyResponse {
  app_key: string
  app_secret: string
  issued_at?: string
  secret_fingerprint?: string
}

export interface OpenApiCallLogView {
  id: string
  app_id: string
  app_key: string
  api_path: string
  method: string
  http_status: number
  biz_code?: string
  latency_ms?: number
  request_id?: string
  called_at?: string
}

export interface MetricView {
  id: string
  code: string
  name: string
  metric_type: string
  formula: string
  unit?: string
  grain?: string
  dimensions?: string[]
  lineage?: unknown
  status: string
}

export interface MetricCreateRequest {
  code: string
  name: string
  metric_type: string
  formula: string
  unit?: string
  grain?: string
  dimensions?: string[]
  lineage?: Record<string, unknown>
}

export interface DatasetQueryResult {
  columns: string[]
  rows: Array<Array<unknown>>
}

export interface DashboardData {
  charts: Array<{ chart_id: string; columns: string[]; rows: Array<Array<unknown>>; degraded: boolean; error_code?: string }>
  degraded: boolean
}

export interface LowcodeAppView {
  id: string
  code: string
  name: string
  app_type: string
  schema?: unknown
  data_model?: unknown
  env: string
  status: string
  published_at?: string
  latest_version: number
}

export interface LowcodeVersionView {
  id: string
  version_no: number
  status: string
  process_instance_id?: string
  published_at?: string
  schema?: unknown
}

export interface LowcodeAppUpdateRequest {
  name?: string
  app_type?: string
  env?: string
  schema: unknown
  data_model?: unknown
}

export interface LowcodeSubmitResult {
  record_id: string
  record_no: string
  status: string
}

export interface LowcodeRecordView {
  id: string
  record_no: string
  data: Record<string, unknown>
  status: string
  submitted_by?: string
  created_at?: string
}

export interface AiModelView {
  id: string
  code: string
  provider_type: string
  model_type: string
  endpoint: string
  api_key_fingerprint: string
  routing_weight: number
}

export interface AiPromptView {
  id: string
  code: string
  prompt_version: number
  name: string
  scene: string
  system_prompt?: string
  user_prompt?: string
  variables?: string[]
  status: string
}

export interface AiMeteringResult {
  records: Array<{
    host_product: string
    capability: string
    mode: string
    call_count: number
    token_in: number
    token_out: number
    cost: number
    stat_date: string
  }>
}

export interface AiModeValidateResult {
  mode: string
  consistent: boolean
  issues: string[]
}

// ---------- 开放平台开发者门户（HUB-API-1001/1003/1004/1005/1006） ----------

export interface PortalAppView {
  app_id: string
  code: string
  name: string
  status: string
  review_status: string
  call_today: number
  quota_daily?: number | null
  review_comment?: string | null
  reviewed_at?: string | null
}

export interface AdminAppView {
  app_id: string
  code: string
  name: string
  owner_type: string
  review_status: string
  status: string
  created_at?: string
  review_comment?: string | null
  reviewed_at?: string | null
}

export interface PortalAppDetail {
  app_id: string
  code: string
  name: string
  owner_type: string
  review_status: string
  status: string
  scopes: string[]
  redirect_uris: string[]
  created_at?: string
  call_today: number
  quota_daily?: number | null
  review_comment?: string | null
  reviewed_at?: string | null
}

/** 密钥列表：AppSecret 仅返回掩码，明文只在签发响应中出现一次。 */
export interface PortalKeyView {
  id: string
  app_key: string
  secret_masked: string
  secret_fingerprint?: string
  status: string
  expire_at?: string
  created_at?: string
}

export interface PortalQuotaView {
  app_id: string
  api_path: string
  qps_limit?: number | null
  daily_limit?: number | null
  used_today: number
  used_date?: string | null
  current_qps?: number | null
  limit_status: 'NORMAL' | 'WARNING' | 'EXCEEDED'
}

/** OPEN-03：配额自助申请单（门户“我的申请”与平台审批共用）。 */
export interface PortalQuotaRequestView {
  id: string
  app_id: string
  api_path: string
  requested_qps?: number | null
  requested_daily?: number | null
  reason: string
  status: 'PENDING' | 'APPROVED' | 'REJECTED' | 'CANCELLED'
  applied_by: string
  decided_by?: string | null
  decided_at?: string | null
  decision_comment?: string | null
  created_at?: string | null
}

export interface PortalScopeView {
  code: string
  name: string
  domain: string
  subscribed: boolean
}

/** 平台已发布的开放接口文档；subscribed 表示当前应用是否已订阅 required_scope。 */
export interface PortalApiDocView {
  code: string
  method: string
  path: string
  name: string
  domain: string
  summary?: string
  description?: string
  required_scope?: string | null
  request_schema?: string | null
  response_schema?: string | null
  sample_request?: string | null
  sample_response?: string | null
  sandbox_enabled: boolean
  subscribed: boolean
}

/** 沙箱调用结果：只回显签名要素与响应，不含 AppSecret。 */
export interface SandboxCallResult {
  api_code: string
  method: string
  path: string
  app_key: string
  signature: string
  nonce: string
  timestamp: number
  request_id: string
  http_status: number
  latency_ms: number
  response_body: string
  body_truncated: boolean
}

// ---------- 云销 CRM（/api/crm/v1） ----------

/**
 * 雪花 ID 在前端一律用字符串承载：19 位超过 Number.MAX_SAFE_INTEGER，
 * 任何 number 化都会截断末位。后端统一按字符串序列化（Long → string）。
 * 规范见《丰麟云枢 · 平台总体规范与统一标准》5.6。
 */
export type SnowflakeId = string

/**
 * CRM 主键仅允许字符串，禁止 number 赋值（TS 编译期拦截）。
 * 前端不应对该值做数值运算，仅透传或展示。
 */
export type CrmId = SnowflakeId

export interface LeadView {
  lead_id: CrmId
  lead_no: string
  name: string
  contact_name?: string
  mobile_masked?: string
  email?: string
  industry?: string
  region_code?: string
  source?: string
  score: number
  grade?: string
  status: string
  owner_id?: string
  dept_id?: string
  last_activity_at?: string
  converted_customer_id?: CrmId
  created_at?: string
}

export interface LeadDetailView {
  lead: LeadView
  activities: ActivityView[]
}

export interface LeadCreateRequest {
  name: string
  contact_name?: string
  mobile?: string
  email?: string
  industry?: string
  region_code?: string
  source?: string
  owner_id?: string
  grade?: string
  remark?: string
}

export interface LeadAssignRequest {
  owner_id?: string
  dept_id?: string
  reason?: string
}

export interface LeadConvertRequest {
  create_customer?: boolean
  create_contact?: boolean
  create_opportunity?: boolean
  opportunity_name?: string
  amount?: number
  stage?: string
}

export interface LeadConvertResult {
  lead_id: CrmId
  customer_id: CrmId
  contact_id?: CrmId
  opportunity_id?: CrmId
  opportunity_no?: string
}

export interface CustomerView {
  customer_id: CrmId
  customer_no: string
  name: string
  short_name?: string
  uscc?: string
  industry?: string
  scale?: string
  region_code?: string
  grade?: string
  segment?: string
  owner_id?: string
  csm_id?: string
  dept_id?: string
  mobile_masked?: string
  annual_revenue?: number
  arr?: number
  status: string
  created_at?: string
}

export interface DuplicateMatch {
  id: CrmId | number
  no: string
  name: string
  mobile_masked?: string
}

export interface DuplicateCheckResult {
  exact_matches: DuplicateMatch[]
  fuzzy_matches: DuplicateMatch[]
}

export interface ContactView {
  contact_id: CrmId
  customer_id: CrmId
  name: string
  position?: string
  role_type?: string
  mobile_masked?: string
  email?: string
  wechat?: string
  influence: number
  is_key: boolean
}

export interface CustomerDetailView {
  customer: CustomerView
  contacts: ContactView[]
  opportunities: OpportunityView[]
  activities: ActivityView[]
}

export interface CustomerCreateRequest {
  name: string
  short_name?: string
  uscc?: string
  industry?: string
  scale?: string
  region_code?: string
  grade?: string
  segment?: string
  owner_id?: string
  csm_id?: string
  mobile?: string
  annual_revenue?: number
  arr?: number
  remark?: string
  source_lead_id?: CrmId
}

export interface CustomerOwnerRequest {
  owner_id?: string
  reason?: string
}

export interface ContactCreateRequest {
  customer_id: CrmId
  name: string
  position?: string
  role_type?: string
  mobile?: string
  email?: string
  wechat?: string
  influence?: number
  is_key?: boolean
}

export interface OpportunityView {
  opportunity_id: CrmId
  opportunity_no: string
  name: string
  customer_id: CrmId
  stage: string
  win_rate?: number
  amount?: number
  weighted_amount?: number
  expected_close_date?: string
  owner_id?: string
  status: string
  next_step?: string
  lost_reason?: string
  created_at?: string
}

export interface OpportunityCreateRequest {
  name: string
  customer_id: CrmId
  amount?: number
  stage?: string
  expected_close_date?: string
  source?: string
  next_step?: string
  win_rate?: number
  owner_id?: string
}

export interface StageChangeRequest {
  to_stage: string
  opinion?: string
  amount?: number
  expected_close_date?: string
  lost_reason?: string
  next_step?: string
}

export interface StageLogView {
  from_stage?: string
  to_stage: string
  amount_snapshot?: number
  changed_by?: number
  changed_at?: string
  opinion?: string
}

export interface PipelineStage {
  stage: string
  count: number
  amount?: number
  weighted_amount?: number
}

export interface PipelineView {
  stages: PipelineStage[]
  total_weighted_amount?: number
  open_count: number
}

export interface QuotationItemRequest {
  product_code: string
  product_name?: string
  unit?: string
  quantity: number
  unit_price: number
  discount_rate?: number
}

export interface QuotationItemView extends QuotationItemRequest {
  line_no: number
  amount?: number
}

export interface QuotationCreateRequest {
  opportunity_id?: CrmId
  customer_id: CrmId
  tax_rate?: number
  valid_until?: string
  remark?: string
  items: QuotationItemRequest[]
}

export interface QuotationView {
  quotation_id: CrmId
  quotation_no: string
  opportunity_id?: CrmId
  customer_id: CrmId
  version_no: number
  total_amount?: number
  discount_rate?: number
  tax_rate?: number
  valid_until?: string
  status: string
  approve_instance_id?: string
  items: QuotationItemView[]
  created_at?: string
}

export interface QuotationListItemView {
  quotation_id: CrmId
  quotation_no: string
  opportunity_id?: CrmId
  customer_id: CrmId
  customer_name?: string
  version_no: number
  total_amount?: number
  status: string
  approve_instance_id?: string
  owner_id?: string
  created_at?: string
}

export interface QuotationSubmitResult {
  quotation_id: CrmId
  status: string
  approve_instance_id?: string
  approval_required: boolean
}

export interface PaymentPlanRequest {
  period_no?: number
  due_date: string
  amount: number
}

export interface PaymentPlanView {
  plan_id: CrmId
  period_no: number
  due_date?: string
  amount?: number
  paid_amount?: number
  remaining_amount?: number
  status: string
  overdue_days: number
  collection_flag?: string
  collection_note?: string
}

export interface ContractCreateRequest {
  customer_id: CrmId
  sla_level?: string
  service_package?: string
  amount?: number
  start_date: string
  end_date: string
  payment_plans?: PaymentPlanRequest[]
}

export interface ContractView {
  contract_id: CrmId
  contract_no: string
  customer_id: CrmId
  sla_level?: string
  service_package?: string
  amount?: number
  start_date?: string
  end_date?: string
  status: string
  payment_plans: PaymentPlanView[]
  created_at?: string
}

export interface ContractListItemView {
  contract_id: CrmId
  contract_no: string
  customer_id: CrmId
  customer_name?: string
  sla_level?: string
  service_package?: string
  amount?: number
  start_date?: string
  end_date?: string
  status: string
  owner_id?: string
  created_at?: string
}

export interface ContractAmendRequest {
  amount?: number
  sla_level?: string
  service_package?: string
  end_date?: string
  reason?: string
  payment_plans?: PaymentPlanRequest[]
}

export interface ContractRenewRequest {
  start_date: string
  end_date: string
  amount?: number
  sla_level?: string
  service_package?: string
  reason?: string
  payment_plans?: PaymentPlanRequest[]
}

export interface ContractChangeView {
  change_id: CrmId
  change_no: string
  contract_id: CrmId
  change_type: string
  before_amount?: number
  after_amount?: number
  before_start_date?: string
  before_end_date?: string
  after_start_date?: string
  after_end_date?: string
  reason?: string
  new_contract_id?: CrmId
  status: string
  created_at?: string
}

export interface QuotationConvertRequest {
  sla_level?: string
  service_package?: string
  start_date: string
  end_date: string
  reason?: string
  payment_plans?: PaymentPlanRequest[]
}

export interface PaymentRegisterRequest {
  plan_id?: CrmId
  amount: number
  received_date?: string
  method?: string
  voucher_no?: string
  remark?: string
}

export interface PaymentRecordView {
  payment_id: CrmId
  contract_id: CrmId
  plan_id: CrmId
  amount?: number
  received_date?: string
  method?: string
  voucher_no?: string
  remark?: string
  status: string
  created_at?: string
}

export interface OverduePlanView {
  plan_id: CrmId
  contract_id: CrmId
  contract_no: string
  customer_id: CrmId
  customer_name?: string
  period_no: number
  due_date?: string
  amount?: number
  paid_amount?: number
  remaining_amount?: number
  overdue_days: number
  collection_flag?: string
  collection_note?: string
}

export interface PaymentReminderView extends OverduePlanView {
  state: string
}

/** 逾期账龄桶：bucket=1-30/31-60/61-90/90+。 */
export interface OverdueAgingBucket {
  bucket: string
  plan_count: number
  amount?: number
}

/** 逾期客户 TOP N。 */
export interface OverdueCustomer {
  customer_id: CrmId
  customer_name?: string
  plan_count: number
  amount?: number
}

/** 逾期催收汇总。 */
export interface OverdueSummary {
  total_remaining?: number
  plan_count: number
  contract_count: number
  customer_count: number
  buckets: OverdueAgingBucket[]
  top_customers: OverdueCustomer[]
}

export interface CollectionFlagRequest {
  collection_flag: string
  note?: string
}

export interface ActivityView {
  activity_id: CrmId
  biz_type: string
  biz_id: CrmId
  activity_type: string
  subject?: string
  content?: string
  duration_min?: number
  result?: string
  next_plan?: string
  occurred_at?: string
  owner_id?: string
}

export interface ActivityCreateRequest {
  biz_type: string
  biz_id: CrmId
  activity_type: string
  subject?: string
  content?: string
  duration_min?: number
  result?: string
  next_plan?: string
  occurred_at?: string
}

// ---------- 平台计费域（套餐/计量/账单/缴费） ----------

export interface PlatformPackageItemView {
  id: string
  item_code: string
  item_name: string
  quota: number
  unit: string
  unit_price: number
}

export interface PlatformPackageView {
  id: string
  code: string
  name: string
  description?: string
  status: string
  price_month: number
  price_year: number
  currency: string
  items: PlatformPackageItemView[]
}

export interface PlatformMeteringView {
  id: string
  tenant_id: string
  metric_code: string
  quantity: number
  source_type?: string
  source_id?: string
  occurred_at?: string
}

export interface PlatformBillItemView {
  id: string
  item_code: string
  item_name: string
  quantity: number
  unit_price: number
  amount: number
}

export interface PlatformBillPaymentView {
  id: string
  payment_no: string
  amount: number
  method: string
  paid_at?: string
  remark?: string
  created_at?: string
}

export interface PlatformBillView {
  id: string
  tenant_id: string
  bill_no: string
  period: string
  period_start: string
  period_end: string
  status: string
  amount: number
  paid_amount: number
  outstanding_amount: number
  currency: string
  due_at?: string
  paid_at?: string
  invoice_status: string
  created_at?: string
  items: PlatformBillItemView[]
  payments: PlatformBillPaymentView[]
}

export interface GeneratePlatformBillRequest {
  tenant_id: string | number
  period: string
  force?: boolean
}

export interface RegisterPlatformBillPaymentRequest {
  tenant_id: string | number
  amount: number
  method?: string
  paid_at?: string
  remark?: string
}

export interface UpdateBillInvoiceStatusRequest {
  tenant_id: string | number
  invoice_status: string
}

export interface GatewayRoutePredicate {
  name: string
  args: Record<string, string>
}

export interface GatewayRouteFilter {
  name: string
  args: Record<string, string>
}

export interface GatewayRouteView {
  id: string
  route_id: string
  uri: string
  predicates: GatewayRoutePredicate[]
  filters: GatewayRouteFilter[]
  sort_order: number
  enabled: boolean
  status: 'DRAFT' | 'PUBLISHED'
  dirty: boolean
  published_uri?: string
  published_version?: number
  published_at?: string
  published_by?: string
}

export interface CreateGatewayRouteRequest {
  route_id: string
  uri: string
  predicates?: GatewayRoutePredicate[]
  filters?: GatewayRouteFilter[]
  sort_order?: number
  enabled?: boolean
}

export interface UpdateGatewayRouteRequest {
  uri: string
  predicates?: GatewayRoutePredicate[]
  filters?: GatewayRouteFilter[]
  sort_order?: number
  enabled?: boolean
}

export interface GatewayRuleView {
  id: string
  rule_type: 'GRAY' | 'RATE_LIMIT'
  route_id?: string
  match_header?: string
  match_value?: string
  target_uri?: string
  match_path?: string
  method?: string
  qps?: number
  weight: number
  enabled: boolean
}

export interface GatewayRuleRequest {
  rule_type: 'GRAY' | 'RATE_LIMIT'
  route_id?: string
  match_header?: string
  match_value?: string
  target_uri?: string
  match_path?: string
  method?: string
  qps?: number
  weight?: number
  enabled?: boolean
}
