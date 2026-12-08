import { ApiError, del, download, get, post, postForm, put, request } from './http'
import type {
  AlertRuleItem,
  AlertRuleView,
  AnalyticsResponse,
  AuditExportTaskView,
  AuditLogView,
  ChainVerifyResult,
  CreateRoleRequest,
  CreateTenantRequest,
  CreateTenantResult,
  CreateUserRequest,
  CreateUserResult,
  CreateOrgRequest,
  DashboardData,
  DatasetQueryResult,
  DefinitionView,
  DeployDefinitionRequest,
  DuplicateCheckResult,
  CreateGatewayRouteRequest,
  FilePolicyRequest,
  FilePolicyView,
  FileQuotaView,
  FileRecordItem,
  FileRecordQuery,
  FileScanStatusRequest,
  GatewayRouteView,
  GatewayRuleRequest,
  GatewayRuleView,
  UpdateGatewayRouteRequest,
  IndexSummaryView,
  IndexTaskView,
  IamDataScope,
  IamDataScopeRequest,
  IamFieldPermission,
  IamFieldPermissionRequest,
  IamOrgMember,
  IamPosition,
  IamPositionRequest,
  LoginRequest,
  LoginStartResult,
  LowcodeAppView,
  LowcodeAppUpdateRequest,
  LowcodeRecordView,
  LowcodeSubmitResult,
  LowcodeVersionView,
  MenuNode,
  MfaEnrollmentView,
  MfaRecoveryCodesView,
  MfaStatusView,
  MessageChannelRequest,
  MessageChannelView,
  MessageListResult,
  MetricCreateRequest,
  MetricView,
  MonitorStatsResult,
  MoveOrgRequest,
  OpenApiCallLogView,
  OpenApiKeyResponse,
  OpenAppCreateResponse,
  OrgNode,
  PageResult,
  PermissionNode,
  PreferenceView,
  PreviewResult,
  RoleView,
  TemplateRequest,
  TemplateView,
  TenantView,
  TokenPayload,
  UpdateTenantStatusRequest,
  UpdateOrgRequest,
  UpdateUserRequest,
  UploadResult,
  UserInfo,
  UserView,
  VersionListResult,
  WorkflowPendingTask,
  WorkflowHandleRequest,
  WorkflowHandleResult,
  WorkflowDefinitionDetail,
  WorkflowDraftRequest,
  WorkflowInstanceDetail,
  WorkflowStartRequest,
  WorkflowStartResult,
  WorkflowValidationRequest,
  WorkflowValidationResult,
  DownloadResult,
  AiModelView,
  AiPromptView,
  AiMeteringResult,
  AiModeValidateResult,
  PortalAppView,
  PortalAppDetail,
  AdminAppView,
  PortalApiDocView,
  PortalKeyView,
  PortalQuotaRequestView,
  PortalQuotaView,
  PortalScopeView,
  SandboxCallResult,
  LeadView,
  LeadDetailView,
  LeadCreateRequest,
  LeadAssignRequest,
  LeadConvertRequest,
  LeadConvertResult,
  CustomerView,
  CustomerDetailView,
  CustomerCreateRequest,
  CustomerOwnerRequest,
  ContactView,
  ContactCreateRequest,
  OpportunityView,
  OpportunityCreateRequest,
  StageChangeRequest,
  StageLogView,
  PipelineView,
  QuotationView,
  QuotationListItemView,
  QuotationCreateRequest,
  QuotationSubmitResult,
  QuotationConvertRequest,
  ContractView,
  ContractListItemView,
  ContractCreateRequest,
  ContractAmendRequest,
  ContractRenewRequest,
  ContractChangeView,
  CrmId,
  PaymentRegisterRequest,
  PaymentRecordView,
  OverduePlanView,
  OverdueSummary,
  PaymentReminderView,
  CollectionFlagRequest,
  ActivityView,
  ActivityCreateRequest,
  PlatformPackageView,
  PlatformMeteringView,
  PlatformBillView,
  GeneratePlatformBillRequest,
  RegisterPlatformBillPaymentRequest,
  UpdateBillInvoiceStatusRequest,
} from './types'

export const authApi = {
  login(body: LoginRequest) {
    return request<TokenPayload>('/api/hub/v1/sso/login', {
      method: 'POST',
      body: JSON.stringify(body),
      skipAuth: true,
    })
  },
  /** OPEN-06 P2-1：识别 401 响应中的二步验证/强制绑定挑战，供登录页分流。 */
  async loginMfaAware(body: LoginRequest): Promise<LoginStartResult> {
    let response: Response
    try {
      response = await fetch('/api/hub/v1/sso/login', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(body),
      })
    } catch (error) {
      throw new ApiError(`网络请求失败：${(error as Error).message}`, 'NETWORK_ERROR', 0)
    }
    const payload = await response.json().catch(() => null) as
      | { code?: string; message?: string; data?: Record<string, unknown>; request_id?: string }
      | null
    const data = payload?.data
    if (response.ok && payload?.code === '0' && data?.access_token) {
      return { kind: 'token', token: data as unknown as TokenPayload }
    }
    if (response.status === 401 && (payload?.code === '0001003' || payload?.code === '0001005')
      && typeof data?.mfa_token === 'string') {
      return {
        kind: 'mfa',
        mfaToken: data.mfa_token,
        enrollmentRequired: payload.code === '0001005' || Boolean(data.enrollment_required),
        expiresIn: Number(data.expires_in ?? 300),
      }
    }
    throw new ApiError(payload?.message || `登录失败（HTTP ${response.status}）`,
      payload?.code || 'LOGIN_FAILED', response.status, payload?.request_id)
  },
  mfaStatus() {
    return get<MfaStatusView>('/api/hub/v1/sso/mfa:status')
  },
  /** token 为空时使用当前登录令牌；强制绑定场景传 enroll token。 */
  mfaEnroll(token?: string) {
    return request<MfaEnrollmentView>('/api/hub/v1/sso/mfa/totp:enroll', {
      method: 'POST',
      headers: token ? { Authorization: `Bearer ${token}` } : undefined,
    })
  },
  mfaConfirm(code: string, token?: string) {
    return request<MfaRecoveryCodesView>('/api/hub/v1/sso/mfa/totp:confirm', {
      method: 'POST',
      headers: token ? { Authorization: `Bearer ${token}` } : undefined,
      body: JSON.stringify({ code }),
    })
  },
  mfaVerify(mfaToken: string, code: string, method: 'TOTP' | 'RECOVERY_CODE' = 'TOTP') {
    return request<TokenPayload>('/api/hub/v1/sso/mfa:verify', {
      method: 'POST',
      body: JSON.stringify({ mfa_token: mfaToken, code, method }),
      skipAuth: true,
    })
  },
  mfaDisable(code: string, method: 'TOTP' | 'RECOVERY_CODE' = 'TOTP') {
    return post<{ disabled: boolean }>('/api/hub/v1/sso/mfa:toggle', { code, method })
  },
  mfaRegenerateRecoveryCodes(code: string, method: 'TOTP' | 'RECOVERY_CODE' = 'TOTP') {
    return post<MfaRecoveryCodesView>('/api/hub/v1/sso/mfa/recovery-codes:regenerate', { code, method })
  },
  userinfo() {
    return get<UserInfo>('/api/hub/v1/sso/userinfo')
  },
  /** OPEN-06：平台身份切换到目标租户，返回 30 分钟只读 access token（不返回 refresh） */
  switchTenant(body: { target_tenant_id: string | number; reason?: string }) {
    return post<TokenPayload>('/api/hub/v1/sso/tenant:switch', body)
  },
  /** 显式切回 home 租户：用 home refresh token 换回正常令牌 */
  refresh(refreshToken: string) {
    return request<TokenPayload>('/api/hub/v1/sso/token:refresh', {
      method: 'POST',
      body: JSON.stringify({ refresh_token: refreshToken }),
      skipAuth: true,
    })
  },
  changePassword(body: { old_password: string; new_password: string }) {
    return post<{ changed: boolean; revoked_sessions: number }>('/api/hub/v1/sso/password/change', body)
  },
  /** PLAT-22 忘记密码（匿名）；SMTP 未配置时 channel=UNAVAILABLE，需联系管理员 */
  forgotPassword(body: { tenant_code: string; username: string }) {
    return request<{ channel: 'EMAIL' | 'UNAVAILABLE'; message: string }>('/api/hub/v1/sso/password/forgot', {
      method: 'POST',
      body: JSON.stringify(body),
      skipAuth: true,
    })
  },
  /** PLAT-22 一次性令牌重置口令（匿名），成功后旧 access token 全部失效 */
  resetPassword(body: { token: string; new_password: string }) {
    return request<{ reset: boolean }>('/api/hub/v1/sso/password/reset', {
      method: 'POST',
      body: JSON.stringify(body),
      skipAuth: true,
    })
  },
  logout(idTokenHint?: string) {
    return post<unknown>('/api/hub/v1/sso/logout', {
      id_token_hint: idTokenHint,
      all_sessions: false,
    }).catch(() => undefined)
  },
}

export const tenantApi = {
  list(params: { status?: string; keyword?: string; page?: number; size?: number }) {
    return get<PageResult<TenantView>>('/api/hub/v1/admin/tenants', params)
  },
  get(id: string | number) {
    return get<TenantView>(`/api/hub/v1/admin/tenants/${id}`)
  },
  current() {
    return get<TenantView>('/api/hub/v1/admin/tenants/current')
  },
  create(body: CreateTenantRequest) {
    return post<CreateTenantResult>('/api/hub/v1/admin/tenants', body)
  },
  updateStatus(id: string | number, body: UpdateTenantStatusRequest) {
    return post<TenantView>(`/api/hub/v1/admin/tenants/${id}/status`, body)
  },
}

export const iamApi = {
  listUsers(params: { keyword?: string; status?: string; page?: number; size?: number }) {
    return get<PageResult<UserView>>('/api/hub/v1/admin/users', params)
  },
  createUser(body: CreateUserRequest) {
    return post<CreateUserResult>('/api/hub/v1/admin/users', body)
  },
  updateUser(userId: string | number, body: UpdateUserRequest) {
    return put<UserView>(`/api/hub/v1/admin/users/${userId}`, body)
  },
  /** PLAT-22 管理员生成一次性重置链接（无 SMTP 时的兜底，需线下转交） */
  createPasswordResetLink(userId: string | number) {
    return post<{ token: string; reset_url: string; expires_at: string }>(
      `/api/hub/v1/admin/users/${userId}/password-reset-link`,
    )
  },
  /** OPEN-06 P2-1：管理员重置普通用户 MFA（需 tenant:iam:user:mfa:reset）。 */
  resetUserMfa(userId: string | number) {
    return post<{ reset: boolean }>(`/api/hub/v1/admin/users/${userId}/mfa:reset`)
  },
  orgTree() {
    return get<OrgNode[]>('/api/hub/v1/admin/orgs/tree')
  },
  createOrg(body: CreateOrgRequest) {
    return post<OrgNode>('/api/hub/v1/admin/orgs', body)
  },
  updateOrg(orgId: string | number, body: UpdateOrgRequest) {
    return put<OrgNode>(`/api/hub/v1/admin/orgs/${orgId}`, body)
  },
  moveOrg(orgId: string | number, body: MoveOrgRequest) {
    return put<OrgNode>(`/api/hub/v1/admin/orgs/${orgId}/move`, body)
  },
  deleteOrg(orgId: string | number) {
    return request<void>(`/api/hub/v1/admin/orgs/${orgId}`, { method: 'DELETE' })
  },
  addOrgMember(orgId: string | number, userId: string | number) {
    return post<unknown>(`/api/hub/v1/admin/orgs/${orgId}/members`, { user_id: userId })
  },
  removeOrgMember(orgId: string | number, userId: string | number) {
    return request<void>(`/api/hub/v1/admin/orgs/${orgId}/members/${userId}`, { method: 'DELETE' })
  },
  /** B3：组织成员列表（含角色与是否主组织） */
  listOrgMembers(orgId: string | number, params: { keyword?: string; page?: number; size?: number } = {}) {
    return get<PageResult<IamOrgMember>>(`/api/hub/v1/admin/orgs/${orgId}/members`, params)
  },
  /** B3：岗位 CRUD */
  listPositions(params: { keyword?: string; status?: string; page?: number; size?: number } = {}) {
    return get<PageResult<IamPosition>>('/api/hub/v1/admin/positions', params)
  },
  createPosition(body: IamPositionRequest) {
    return post<IamPosition>('/api/hub/v1/admin/positions', body)
  },
  updatePosition(positionId: string | number, body: IamPositionRequest) {
    return put<IamPosition>(`/api/hub/v1/admin/positions/${positionId}`, body)
  },
  deletePosition(positionId: string | number) {
    return request<void>(`/api/hub/v1/admin/positions/${positionId}`, { method: 'DELETE' })
  },
  /** B3：数据权限（按主体 + 资源 upsert） */
  listDataScopes(params: { subjectType?: string; subjectId?: string | number; resourceType?: string } = {}) {
    return get<IamDataScope[]>('/api/hub/v1/admin/data-scopes', params)
  },
  upsertDataScope(body: IamDataScopeRequest) {
    return put<IamDataScope>('/api/hub/v1/admin/data-scopes', body)
  },
  deleteDataScope(id: string | number) {
    return request<void>(`/api/hub/v1/admin/data-scopes/${id}`, { method: 'DELETE' })
  },
  /** B3：字段权限（按主体 + 资源全量替换） */
  listFieldPermissions(params: { subjectType?: string; subjectId?: string | number; resourceType?: string } = {}) {
    return get<IamFieldPermission[]>('/api/hub/v1/admin/field-permissions', params)
  },
  replaceFieldPermissions(body: IamFieldPermissionRequest) {
    return put<IamFieldPermission[]>('/api/hub/v1/admin/field-permissions', body)
  },
  deleteFieldPermission(id: string | number) {
    return request<void>(`/api/hub/v1/admin/field-permissions/${id}`, { method: 'DELETE' })
  },
  assignRoles(userId: string | number, roleIds: Array<string | number>) {
    return put<UserView>(`/api/hub/v1/admin/users/${userId}/roles`, {
      items: roleIds.map((roleId) => ({ role_id: roleId })),
    })
  },
  listRoles(params: { page?: number; size?: number } = {}) {
    return get<PageResult<RoleView>>('/api/hub/v1/admin/roles', params)
  },
  createRole(body: CreateRoleRequest) {
    return post<RoleView>('/api/hub/v1/admin/roles', body)
  },
  grantPermissions(roleId: string | number, permissionCodes: string[]) {
    return put<RoleView>(`/api/hub/v1/admin/roles/${roleId}/permissions`, { permission_codes: permissionCodes })
  },
  permissionTree() {
    return get<{ nodes: PermissionNode[] }>('/api/hub/v1/admin/permissions/tree')
  },
  menus(clientType = 'ADMIN') {
    return get<MenuNode[]>('/api/hub/v1/admin/menus', { clientType })
  },
}

export const workflowApi = {
  list(params: { category?: string; status?: string; page?: number; size?: number }) {
    return get<PageResult<DefinitionView>>('/api/hub/v1/admin/workflow/definitions', params)
  },
  deploy(body: DeployDefinitionRequest) {
    return post<DefinitionView>('/api/hub/v1/admin/workflow/definitions', body)
  },
  saveDraft(body: WorkflowDraftRequest) {
    return post<WorkflowDefinitionDetail>('/api/hub/v1/admin/workflow/definitions/draft', body)
  },
  draft(processKey: string) {
    return get<WorkflowDefinitionDetail | null>('/api/hub/v1/admin/workflow/definitions/draft', { process_key: processKey })
  },
  validate(body: WorkflowValidationRequest) {
    return post<WorkflowValidationResult>('/api/hub/v1/admin/workflow/definitions/validate', body)
  },
  versions(processKey: string) {
    return get<DefinitionView[]>(`/api/hub/v1/admin/workflow/definitions/${encodeURIComponent(processKey)}/versions`)
  },
  rollback(definitionId: string | number) {
    return post<DefinitionView>(`/api/hub/v1/admin/workflow/definitions/${definitionId}:rollback`)
  },
  start(body: WorkflowStartRequest) {
    return post<WorkflowStartResult>('/api/hub/v1/workflow/instances', body)
  },
  instanceDetail(instanceId: string | number) {
    return get<WorkflowInstanceDetail>(`/api/hub/v1/workflow/instances/${instanceId}`)
  },
  terminate(instanceId: string | number, reason?: string) {
    return post<{ instance_id: string; status: string; result: string }>(
      `/api/hub/v1/workflow/instances/${instanceId}:terminate`,
      { reason },
    )
  },
  stats(params: { from?: string; to?: string } = {}) {
    return get<MonitorStatsResult>('/api/hub/v1/admin/workflow/monitor/stats', params)
  },
  pending(params: { domain?: string; urgent?: boolean; page?: number; size?: number } = {}) {
    return get<PageResult<WorkflowPendingTask>>('/api/hub/v1/workflow/pending', params)
  },
  pendingByInstance(instanceNo: string) {
    return get<WorkflowPendingTask[]>(`/api/hub/v1/workflow/instances/by-no/${instanceNo}/pending-tasks`)
  },
  handle(taskId: string, body: WorkflowHandleRequest) {
    return post<WorkflowHandleResult>(`/api/hub/v1/workflow/tasks/${taskId}:handle`, body)
  },
}

export const messageApi = {
  listTemplates() {
    return get<TemplateView[]>('/api/hub/v1/admin/message/templates')
  },
  upsertTemplate(body: TemplateRequest) {
    return post<TemplateView>('/api/hub/v1/admin/message/templates', body)
  },
  toggleTemplate(code: string, enabled: boolean) {
    return post<TemplateView>(
      `/api/hub/v1/admin/message/templates/${encodeURIComponent(code)}/toggle?enabled=${enabled}`,
    )
  },
  deleteTemplate(code: string) {
    return request<unknown>(`/api/hub/v1/admin/message/templates/${encodeURIComponent(code)}`, {
      method: 'DELETE',
    })
  },
  channels() {
    return get<MessageChannelView[]>('/api/hub/v1/admin/message/channels')
  },
  saveChannel(body: MessageChannelRequest) {
    return post<MessageChannelView>('/api/hub/v1/admin/message/channels', body)
  },
  toggleChannel(id: string | number, enabled: boolean) {
    return post<MessageChannelView>(`/api/hub/v1/admin/message/channels/${id}/toggle?enabled=${enabled}`)
  },
  deleteChannel(id: string | number) {
    return request<unknown>(`/api/hub/v1/admin/message/channels/${id}`, { method: 'DELETE' })
  },
  list(params: { status?: string; channel?: string; page?: number; size?: number }) {
    return get<MessageListResult>('/api/hub/v1/messages', params)
  },
  /**
   * 站内信 WebSocket 握手票据：一次性、60 秒过期，避免在 WS query 里裸传身份。
   * 必须声明端别，服务端会与登录身份携带的端别比对，不一致拒绝取票。
   */
  wsTicket(clientType: 'ADMIN' | 'PORTAL') {
    return post<{ ticket: string; expires_in: number }>('/api/hub/v1/messages/ws-ticket', {
      client_type: clientType,
    })
  },
  read(id: string | number) {
    return post<unknown>(`/api/hub/v1/messages/${id}:read`)
  },
  preferences() {
    return get<PreferenceView[]>('/api/hub/v1/messages/preferences')
  },
  updatePreferences(items: PreferenceView[]) {
    return put<PreferenceView[]>('/api/hub/v1/messages/preferences', {
      items: items.map((item) => ({
        event_type: item.event_type,
        channels: item.channels,
        quiet_hours: { from: item.quiet_hours_from, to: item.quiet_hours_to },
      })),
    })
  },
}

export const fileApi = {
  getPolicy() {
    return get<FilePolicyView>('/api/hub/v1/admin/file/policies')
  },
  updatePolicy(body: FilePolicyRequest) {
    return put<FilePolicyView>('/api/hub/v1/admin/file/policies', body)
  },
  getQuota() {
    return get<FileQuotaView>('/api/hub/v1/admin/file/quota')
  },
  upload(file: File, meta: { biz_type?: string; biz_id?: string; sec_level?: number; md5?: string }) {
    const form = new FormData()
    form.append('file', file)
    if (meta.biz_type) form.append('bizType', meta.biz_type)
    if (meta.biz_id) form.append('bizId', meta.biz_id)
    if (meta.sec_level !== undefined) form.append('secLevel', String(meta.sec_level))
    if (meta.md5) form.append('md5', meta.md5)
    return postForm<UploadResult>('/api/hub/v1/files', form)
  },
  preview(id: string | number) {
    return get<PreviewResult>(`/api/hub/v1/files/${id}/preview`)
  },
  download(id: string | number, version?: number) {
    return get<DownloadResult>(`/api/hub/v1/files/${id}/download`, { version })
  },
  versions(id: string | number) {
    return get<VersionListResult>(`/api/hub/v1/files/${id}/versions`)
  },
  listRecords(params: FileRecordQuery) {
    return get<PageResult<FileRecordItem>>('/api/hub/v1/admin/file/records', params as Record<string, unknown>)
  },
  markScanStatus(id: string | number, body: FileScanStatusRequest) {
    return put<FileRecordItem>(`/api/hub/v1/admin/file/records/${id}/scan-status`, body)
  },
}

export const auditApi = {
  list(params: {
    event_type?: string
    operator_id?: string | number
    target_type?: string
    target_id?: string
    request_id?: string
    result?: string
    from?: string
    to?: string
    page?: number
    size?: number
  }) {
    return get<PageResult<AuditLogView>>('/api/hub/v1/admin/audits', params)
  },
  get(id: string | number) {
    return get<AuditLogView>(`/api/hub/v1/admin/audits/${id}`)
  },
  verifyChain(params: { tenant_id?: string | number; from?: string; to?: string } = {}) {
    return get<ChainVerifyResult>('/api/hub/v1/admin/audits/chain/verify', params)
  },
  export(body: { from?: string; to?: string; event_type?: string; format?: string }) {
    return post<AuditExportTaskView>('/api/hub/v1/admin/audit/logs:export', body)
  },
  exportTask(taskId: string | number) {
    return get<AuditExportTaskView>(`/api/hub/v1/admin/audit/export-tasks/${taskId}`)
  },
  downloadExport(taskId: string | number) {
    return download(`/api/hub/v1/admin/audit/export-tasks/${taskId}/download`, `audit-${taskId}.csv`)
  },
  myRecords(params: { from?: string; to?: string; page?: number; size?: number }) {
    return get<PageResult<AuditLogView>>('/api/hub/v1/audit/my-records', params)
  },
  alertRules() {
    return get<AlertRuleView[]>('/api/hub/v1/admin/audit/alert-rules')
  },
  updateAlertRules(items: AlertRuleItem[]) {
    return put<AlertRuleView[]>('/api/hub/v1/admin/audit/alert-rules', { items })
  },
}

export const searchApi = {
  createIndexTask(body: { index_name: string; task_type: string }) {
    return post<IndexTaskView>('/api/hub/v1/admin/search/index-tasks', body)
  },
  getIndexTask(taskId: string | number) {
    return get<IndexTaskView>(`/api/hub/v1/admin/search/index-tasks/${taskId}`)
  },
  indexes() {
    return get<IndexSummaryView[]>('/api/hub/v1/admin/search/indexes')
  },
  deleteIndex(indexName: string) {
    return request<Record<string, unknown>>(`/api/hub/v1/admin/search/indexes/${encodeURIComponent(indexName)}`, {
      method: 'DELETE',
    })
  },
  rebuildIndex(indexName: string) {
    return post<IndexTaskView>(`/api/hub/v1/admin/search/indexes/${encodeURIComponent(indexName)}/rebuild`)
  },
  analytics(params: { type?: string; from?: string; to?: string }) {
    return get<AnalyticsResponse>('/api/hub/v1/admin/search/analytics', params)
  },
  query(body: { query: string; domains?: string[]; mode?: string; page?: number; size?: number }) {
    return post<unknown>('/api/hub/v1/search/query', body)
  },
}

export const openApi = {
  createApp(body: { name: string; owner_type?: string; scopes?: string[]; redirect_uris?: string[] }) {
    return post<OpenAppCreateResponse>('/api/hub/v1/admin/openapi/apps', body)
  },
  reviewApp(id: string | number, body: { action: string; reason?: string }) {
    return post<unknown>(`/api/hub/v1/admin/openapi/apps/${id}:review`, body)
  },
  apps(params: { status?: string; review_status?: string; page?: number; size?: number } = {}) {
    return get<PageResult<AdminAppView>>('/api/hub/v1/admin/openapi/apps', {
      status: params.status,
      reviewStatus: params.review_status,
      page: params.page,
      size: params.size,
    })
  },
  issueKey(id: string | number, body: { action?: string; grace_hours?: number } = {}) {
    return post<OpenApiKeyResponse>(`/api/hub/v1/admin/openapi/apps/${id}/keys`, body)
  },
  upsertQuota(body: {
    app_id: string | number
    items: Array<{ api_path: string; qps_limit?: number; daily_limit?: number }>
  }) {
    return put<unknown>('/api/hub/v1/admin/openapi/quotas', body)
  },
  callLogs(params: {
    app_id?: string | number
    api_path?: string
    status?: number
    from?: string
    to?: string
    page?: number
    size?: number
  }) {
    return get<PageResult<OpenApiCallLogView>>('/api/hub/v1/admin/openapi/call-logs', params)
  },
  quotaRequests(params: { status?: string; page?: number; size?: number } = {}) {
    return get<PageResult<PortalQuotaRequestView>>('/api/hub/v1/admin/openapi/quota-requests', params)
  },
  reviewQuotaRequest(id: string | number, body: { action: 'APPROVE' | 'REJECT'; comment?: string }) {
    return post<PortalQuotaRequestView>(`/api/hub/v1/admin/openapi/quota-requests/${id}/review`, body)
  },
}

export const openApiPortal = {
  apps() {
    return get<PortalAppView[]>('/openapi/portal/apps')
  },
  createApp(body: { name: string; owner_type?: string; scopes?: string[]; redirect_uris?: string[] }) {
    return post<OpenAppCreateResponse>('/openapi/portal/apps', body)
  },
  appDetail(id: string | number) {
    return get<PortalAppDetail>(`/openapi/portal/apps/${id}`)
  },
  resubmitApp(id: string | number) {
    return post<PortalAppDetail>(`/openapi/portal/apps/${id}:resubmit`)
  },
  updateCallback(id: string | number, body: { redirect_uris: string[] }) {
    return put<PortalAppDetail>(`/openapi/portal/apps/${id}/callback`, body)
  },
  scopes(params: { domain?: string; app_id?: string | number } = {}) {
    return get<PortalScopeView[]>('/openapi/portal/scopes', params)
  },
  updateScopes(id: string | number, body: { scopes: string[] }) {
    return put<PortalAppDetail>(`/openapi/portal/apps/${id}/scopes`, body)
  },
  keys(id: string | number) {
    return get<PortalKeyView[]>(`/openapi/portal/apps/${id}/keys`)
  },
  issueKey(id: string | number, body: { action?: string; grace_hours?: number } = {}) {
    return post<OpenApiKeyResponse>(`/openapi/portal/apps/${id}/keys`, body)
  },
  callLogs(id: string | number, params: {
    api_path?: string
    status?: number
    from?: string
    to?: string
    page?: number
    size?: number
  } = {}) {
    return get<PageResult<OpenApiCallLogView>>(`/openapi/portal/apps/${id}/call-logs`, params)
  },
  callLogsExport(id: string | number, params: { api_path?: string; status?: number; from?: string; to?: string } = {}) {
    const query = new URLSearchParams()
    if (params.api_path) query.set('api_path', params.api_path)
    if (params.status != null) query.set('status', String(params.status))
    if (params.from) query.set('from', params.from)
    if (params.to) query.set('to', params.to)
    const suffix = query.toString() ? `?${query.toString()}` : ''
    return download(`/openapi/portal/apps/${id}/call-logs/export${suffix}`, `call-logs-${id}.csv`)
  },
  quotas(id: string | number) {
    return get<PortalQuotaView[]>(`/openapi/portal/apps/${id}/quotas`)
  },
  applyQuota(body: {
    app_id: string | number
    api_path: string
    qps_limit?: number
    daily_limit?: number
    reason: string
  }) {
    return post<PortalQuotaRequestView>('/openapi/portal/quotas/requests', body)
  },
  quotaRequests(params: { page?: number; size?: number } = {}) {
    return get<PageResult<PortalQuotaRequestView>>('/openapi/portal/quotas/requests', params)
  },
  apiDocs(params: { domain?: string; app_id?: string | number } = {}) {
    return get<PortalApiDocView[]>('/openapi/portal/api-docs', params)
  },
  sandbox(id: string | number, body: { api_code: string; body?: string }) {
    return post<SandboxCallResult>(`/openapi/portal/apps/${id}/sandbox`, body)
  },
}

/** 云销 CRM（全部经网关 /api/crm/v1，权限由网关注入 X-Permissions）。 */
export const crmApi = {
  leads: {
    list(params: { status?: string; owner_id?: string | number; keyword?: string; page?: number; size?: number }) {
      return get<PageResult<LeadView>>('/api/crm/v1/leads', params)
    },
    detail(id: CrmId) {
      return get<LeadDetailView>(`/api/crm/v1/leads/${id}`)
    },
    my(params: { status?: string; keyword?: string; page?: number; size?: number } = {}) {
      return get<PageResult<LeadView>>('/api/crm/v1/leads/my', params)
    },
    myDetail(id: CrmId) {
      return get<LeadDetailView>(`/api/crm/v1/leads/my/${id}`)
    },
    create(body: LeadCreateRequest) {
      return post<LeadView>('/api/crm/v1/leads', body)
    },
    assign(id: CrmId, body: LeadAssignRequest) {
      return post<LeadView>(`/api/crm/v1/leads/${id}/assign`, body)
    },
    convert(id: CrmId, body: LeadConvertRequest = {}) {
      return post<LeadConvertResult>(`/api/crm/v1/leads/${id}/convert`, body)
    },
  },
  customers: {
    list(params: {
      keyword?: string
      owner_id?: string | number
      segment?: string
      status?: string
      page?: number
      size?: number
    }) {
      return get<PageResult<CustomerView>>('/api/crm/v1/customers', params)
    },
    detail(id: CrmId) {
      return get<CustomerDetailView>(`/api/crm/v1/customers/${id}`)
    },
    my(params: { keyword?: string; segment?: string; status?: string; page?: number; size?: number } = {}) {
      return get<PageResult<CustomerView>>('/api/crm/v1/customers/my', params)
    },
    myDetail(id: CrmId) {
      return get<CustomerDetailView>(`/api/crm/v1/customers/my/${id}`)
    },
    create(body: CustomerCreateRequest) {
      return post<CustomerView>('/api/crm/v1/customers', body)
    },
    checkDuplicate(body: { name?: string; mobile?: string; email?: string }) {
      return post<DuplicateCheckResult>('/api/crm/v1/customers/check-duplicate', body)
    },
    changeOwner(id: CrmId, body: CustomerOwnerRequest) {
      return request<CustomerView>(`/api/crm/v1/customers/${id}/owner`, {
        method: 'PATCH',
        body: JSON.stringify(body),
      })
    },
    contacts(id: CrmId) {
      return get<ContactView[]>(`/api/crm/v1/customers/${id}/contacts`)
    },
    createContact(body: ContactCreateRequest) {
      return post<ContactView>('/api/crm/v1/contacts', body)
    },
    contracts(id: CrmId) {
      return get<ContractView[]>(`/api/crm/v1/customers/${id}/contracts`)
    },
  },
  opportunities: {
    list(params: {
      stage?: string
      status?: string
      customer_id?: CrmId
      owner_id?: string | number
      page?: number
      size?: number
    }) {
      return get<PageResult<OpportunityView>>('/api/crm/v1/opportunities', params)
    },
    detail(id: CrmId) {
      return get<OpportunityView>(`/api/crm/v1/opportunities/${id}`)
    },
    my(params: { stage?: string; status?: string; customer_id?: CrmId; page?: number; size?: number } = {}) {
      return get<PageResult<OpportunityView>>('/api/crm/v1/opportunities/my', params)
    },
    myDetail(id: CrmId) {
      return get<OpportunityView>(`/api/crm/v1/opportunities/my/${id}`)
    },
    myStageLogs(id: CrmId) {
      return get<StageLogView[]>(`/api/crm/v1/opportunities/my/${id}/stage-logs`)
    },
    create(body: OpportunityCreateRequest) {
      return post<OpportunityView>('/api/crm/v1/opportunities', body)
    },
    changeStage(id: CrmId, body: StageChangeRequest) {
      return request<OpportunityView>(`/api/crm/v1/opportunities/${id}/stage`, {
        method: 'PATCH',
        body: JSON.stringify(body),
      })
    },
    stageLogs(id: CrmId) {
      return get<StageLogView[]>(`/api/crm/v1/opportunities/${id}/stage-logs`)
    },
    pipeline() {
      return get<PipelineView>('/api/crm/v1/opportunities/pipeline')
    },
  },
  quotations: {
    list(params: {
      status?: string
      owner_id?: string | number
      customer_id?: CrmId
      keyword?: string
      page?: number
      size?: number
    }) {
      return get<PageResult<QuotationListItemView>>('/api/crm/v1/quotations', params)
    },
    detail(id: CrmId) {
      return get<QuotationView>(`/api/crm/v1/quotations/${id}`)
    },
    my(params: { status?: string; customer_id?: CrmId; keyword?: string; page?: number; size?: number } = {}) {
      return get<PageResult<QuotationListItemView>>('/api/crm/v1/quotations/my', params)
    },
    myDetail(id: CrmId) {
      return get<QuotationView>(`/api/crm/v1/quotations/my/${id}`)
    },
    create(body: QuotationCreateRequest) {
      return post<QuotationView>('/api/crm/v1/quotations', body)
    },
    submit(id: CrmId, body: { comment?: string } = {}) {
      return post<QuotationSubmitResult>(`/api/crm/v1/quotations/${id}/submit`, body)
    },
    convertToContract(id: CrmId, body: QuotationConvertRequest) {
      return post<ContractView>(`/api/crm/v1/quotations/${id}/convert-to-contract`, body)
    },
  },
  contracts: {
    list(params: {
      status?: string
      owner_id?: string | number
      customer_id?: CrmId
      keyword?: string
      page?: number
      size?: number
    }) {
      return get<PageResult<ContractListItemView>>('/api/crm/v1/contracts', params)
    },
    detail(id: CrmId) {
      return get<ContractView>(`/api/crm/v1/contracts/${id}`)
    },
    my(params: { status?: string; customer_id?: CrmId; keyword?: string; page?: number; size?: number } = {}) {
      return get<PageResult<ContractListItemView>>('/api/crm/v1/contracts/my', params)
    },
    myDetail(id: CrmId) {
      return get<ContractView>(`/api/crm/v1/contracts/my/${id}`)
    },
    myChanges(id: CrmId) {
      return get<ContractChangeView[]>(`/api/crm/v1/contracts/my/${id}/changes`)
    },
    create(body: ContractCreateRequest) {
      return post<ContractView>('/api/crm/v1/contracts', body)
    },
    amend(id: CrmId, body: ContractAmendRequest) {
      return post<ContractView>(`/api/crm/v1/contracts/${id}/changes`, body)
    },
    changes(id: CrmId) {
      return get<ContractChangeView[]>(`/api/crm/v1/contracts/${id}/changes`)
    },
    renew(id: CrmId, body: ContractRenewRequest) {
      return post<ContractView>(`/api/crm/v1/contracts/${id}/renew`, body)
    },
  },
  payments: {
    register(contractId: CrmId, body: PaymentRegisterRequest) {
      return post<PaymentRecordView>(`/api/crm/v1/contracts/${contractId}/payments`, body)
    },
    records(contractId: CrmId) {
      return get<PaymentRecordView[]>(`/api/crm/v1/contracts/${contractId}/payments`)
    },
    overdue(params: { customerId?: CrmId; page?: number; size?: number }) {
      return get<PageResult<OverduePlanView>>('/api/crm/v1/payment-plans/overdue', params)
    },
    overdueSummary(params: { customerId?: CrmId } = {}) {
      return get<OverdueSummary>('/api/crm/v1/payment-plans/overdue/summary', params)
    },
    reminders(params: { owner_id?: string | number; upcoming_days?: number; page?: number; size?: number }) {
      return get<PageResult<PaymentReminderView>>('/api/crm/v1/payment-plans/reminders', params)
    },
    myReminders(params: { upcoming_days?: number; page?: number; size?: number } = {}) {
      return get<PageResult<PaymentReminderView>>('/api/crm/v1/payment-plans/reminders/my', params)
    },
    markCollection(planId: CrmId, body: CollectionFlagRequest) {
      return request<void>(`/api/crm/v1/payment-plans/${planId}/collection`, {
        method: 'PATCH',
        body: JSON.stringify(body),
      })
    },
  },
  activities: {
    list(params: { biz_type: string; biz_id: CrmId; limit?: number }) {
      return get<ActivityView[]>('/api/crm/v1/activities', params)
    },
    create(body: ActivityCreateRequest) {
      return post<ActivityView>('/api/crm/v1/activities', body)
    },
  },
}

export const reportApi = {
  listMetrics(params: { category?: string; status?: string; page?: number; size?: number }) {
    return get<PageResult<MetricView>>('/api/hub/v1/admin/metrics', params)
  },
  createMetric(body: MetricCreateRequest) {
    return post<MetricView>('/api/hub/v1/admin/metrics', body)
  },
  queryDataset(id: string | number, body: { dimensions?: string[]; measures?: string[]; filters?: unknown[]; limit?: number }) {
    return post<DatasetQueryResult>(`/api/hub/v1/report/datasets/${id}/query`, body)
  },
  dashboardData(id: string | number, body: { chart_ids?: (string | number)[]; params?: Record<string, unknown> }) {
    return post<DashboardData>(`/api/hub/v1/report/dashboards/${id}/data`, body)
  },
  exportReport(body: { report_id: string | number; format: string }) {
    return post<{ file_id: string; download_url: string; watermark: boolean; format: string }>(
      '/api/hub/v1/report:export',
      body,
    )
  },
}

export const lowcodeApi = {
  list(params: { env?: string; status?: string; page?: number; size?: number }) {
    return get<PageResult<LowcodeAppView>>('/api/hub/v1/admin/lowcode/apps', params)
  },
  create(body: {
    code: string
    name: string
    app_type: string
    schema?: unknown
    data_model?: unknown
    env?: string
  }) {
    return post<LowcodeAppView>('/api/hub/v1/admin/lowcode/apps', body)
  },
  update(id: string | number, body: LowcodeAppUpdateRequest) {
    return put<LowcodeAppView>(`/api/hub/v1/admin/lowcode/apps/${id}`, body)
  },
  submitData(code: string, data: Record<string, unknown>, idempotencyKey?: string) {
    const headers: Record<string, string> = {}
    if (idempotencyKey) headers['Idempotency-Key'] = idempotencyKey
    return request<LowcodeSubmitResult>(`/api/hub/v1/lowcode/apps/${encodeURIComponent(code)}/data`, {
      method: 'POST',
      headers,
      body: JSON.stringify({ data }),
    })
  },
  records(code: string, params: { page?: number; size?: number } = {}) {
    return get<PageResult<LowcodeRecordView>>(`/api/hub/v1/lowcode/apps/${encodeURIComponent(code)}/data`, params)
  },
  publish(id: string | number) {
    return post<{ app_id: string; env: string; status: string; process_instance_id?: string; version_no: number }>(
      `/api/hub/v1/admin/lowcode/apps/${id}:publish`,
    )
  },
  versions(id: string | number) {
    return get<LowcodeVersionView[]>(`/api/hub/v1/admin/lowcode/apps/${id}/versions`)
  },
  rollback(id: string | number, versionNo: number) {
    return post<LowcodeAppView>(`/api/hub/v1/admin/lowcode/apps/${id}:rollback`, { version_no: versionNo })
  },
}

export const aiApi = {
  listModels(params?: { modelType?: string; providerType?: string; page?: number; size?: number }) {
    return get<PageResult<AiModelView>>('/api/hub/v1/admin/ai/models', params)
  },
  createModel(body: {
    code: string
    provider_type: string
    model_type: string
    endpoint: string
    api_key: string
    routing_weight?: number
  }) {
    return post<AiModelView>('/api/hub/v1/admin/ai/models', body)
  },
  createPrompt(body: {
    code: string
    name: string
    scene: string
    system_prompt?: string
    user_prompt?: string
    variables?: string[]
  }) {
    return post<AiPromptView>('/api/hub/v1/admin/ai/prompts', body)
  },
  listPrompts(params?: { scene?: string; page?: number; size?: number }) {
    return get<PageResult<AiPromptView>>('/api/hub/v1/admin/ai/prompts', params)
  },
  listGrants(hostProduct?: string) {
    return get<{ items?: Array<Record<string, unknown>> }>(
      '/api/hub/v1/admin/ai/capability-grants',
      { hostProduct },
    )
  },
  putGrants(body: {
    items: Array<{
      host_product: string
      capability: string
      enabled?: boolean
      quota_qps?: number
      quota_token_month?: number
      billing_mode?: string
    }>
  }) {
    return put<unknown>('/api/hub/v1/admin/ai/capability-grants', body)
  },
  metering(params: { mode?: string; host_product?: string; from?: string; to?: string }) {
    return get<AiMeteringResult>('/api/hub/v1/admin/ai/metering', params)
  },
  validateMode() {
    return post<AiModeValidateResult>('/api/hub/v1/admin/ai/mode:validate')
  },
}

/** 平台租户运营：套餐、计量、账单、缴费与 CSV 导出。 */
export const platformBillingApi = {
  packages() {
    return get<PlatformPackageView[]>('/api/hub/v1/admin/packages')
  },
  metering(params: {
    tenantId: string | number
    metricCode?: string
    from?: string
    to?: string
    page?: number
    size?: number
  }) {
    return get<PageResult<PlatformMeteringView>>('/api/hub/v1/admin/metering', params)
  },
  bills(params: {
    tenantId: string | number
    period?: string
    status?: string
    page?: number
    size?: number
  }) {
    return get<PageResult<PlatformBillView>>('/api/hub/v1/admin/billings', params)
  },
  bill(id: string | number, tenantId: string | number) {
    return get<PlatformBillView>(`/api/hub/v1/admin/billings/${id}`, { tenantId })
  },
  generate(body: GeneratePlatformBillRequest) {
    return post<PlatformBillView>('/api/hub/v1/admin/billings:generate', body)
  },
  registerPayment(id: string | number, body: RegisterPlatformBillPaymentRequest) {
    return post<PlatformBillView>(`/api/hub/v1/admin/billings/${id}/payments`, body)
  },
  updateInvoiceStatus(id: string | number, body: UpdateBillInvoiceStatusRequest) {
    return post<PlatformBillView>(`/api/hub/v1/admin/billings/${id}/invoice-status`, body)
  },
  exportBills(params: { tenantId: string | number; period?: string; status?: string }) {
    const query = new URLSearchParams()
    query.set('tenantId', String(params.tenantId))
    if (params.period) query.set('period', params.period)
    if (params.status) query.set('status', params.status)
    return download(`/api/hub/v1/admin/billings:export?${query.toString()}`, 'billings.csv')
  },
}

export const gatewayApi = {
  health() {
    return get<{ status: string; components?: Record<string, unknown> }>('/actuator/health')
  },
  routes() {
    return get<GatewayRouteView[]>('/api/hub/v1/admin/gateway/routes')
  },
  createRoute(body: CreateGatewayRouteRequest) {
    return post<GatewayRouteView>('/api/hub/v1/admin/gateway/routes', body)
  },
  updateRoute(id: string, body: UpdateGatewayRouteRequest) {
    return put<GatewayRouteView>(`/api/hub/v1/admin/gateway/routes/${id}`, body)
  },
  deleteRoute(id: string) {
    return del<GatewayRouteView>(`/api/hub/v1/admin/gateway/routes/${id}`)
  },
  publishRoute(id: string) {
    return post<GatewayRouteView>(`/api/hub/v1/admin/gateway/routes/${id}/publish`)
  },
  rollbackRoute(id: string) {
    return post<GatewayRouteView>(`/api/hub/v1/admin/gateway/routes/${id}/rollback`)
  },
  rules() {
    return get<GatewayRuleView[]>('/api/hub/v1/admin/gateway/rules')
  },
  createRule(body: GatewayRuleRequest) {
    return post<GatewayRuleView>('/api/hub/v1/admin/gateway/rules', body)
  },
  updateRule(id: string, body: GatewayRuleRequest) {
    return put<GatewayRuleView>(`/api/hub/v1/admin/gateway/rules/${id}`, body)
  },
  deleteRule(id: string) {
    return del<GatewayRuleView>(`/api/hub/v1/admin/gateway/rules/${id}`)
  },
}

export * from './http'
export * from './types'
