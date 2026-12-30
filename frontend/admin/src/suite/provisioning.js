// 租户开通请求构造与校验：字段严格对齐 docs/design/04-接口与错误码.md §2.1.1，
// 不添加契约之外的字段（可选单元的勾选只用于开通计划展示，见 SuiteProvisioningView 说明）。

export const TENANT_CODE_PATTERN = /^[a-z0-9_-]{4,32}$/
export const EMAIL_PATTERN = /^[^@\s]+@[^@\s]+\.[^@\s]+$/
export const MOBILE_PATTERN = /^\+?[1-9]\d{6,14}$/

export function validateProvisionForm(form) {
  const errors = []
  if (!TENANT_CODE_PATTERN.test(String(form.tenantCode || '').trim())) {
    errors.push('租户编码需为 4-32 位小写字母、数字、下划线或中划线')
  }
  const tenantName = String(form.tenantName || '').trim()
  if (tenantName.length < 2 || tenantName.length > 200) {
    errors.push('企业名称需为 2-200 个字符')
  }
  if (!form.planCode) {
    errors.push('请选择套餐')
  }
  if (!Array.isArray(form.suiteCodes) || !form.suiteCodes.length) {
    errors.push('至少选择一个行业套件')
  }
  const admin = form.admin || {}
  if (!admin.username || String(admin.username).trim().length < 4) {
    errors.push('管理员登录名至少 4 位')
  }
  if (!String(admin.displayName || '').trim()) {
    errors.push('请填写管理员姓名')
  }
  if (admin.mobile && !MOBILE_PATTERN.test(String(admin.mobile).trim())) {
    errors.push('管理员手机号需为 E.164 格式，如 +8613800138000')
  }
  if (admin.email && !EMAIL_PATTERN.test(String(admin.email).trim())) {
    errors.push('管理员邮箱格式不正确')
  }
  if (form.sampleData && !form.confirmSampleData) {
    errors.push('写入示例数据需要二次确认（confirmSampleData）')
  }
  if (form.trialDays !== '' && form.trialDays !== null && form.trialDays !== undefined) {
    const trialDays = Number(form.trialDays)
    if (!Number.isInteger(trialDays) || trialDays < 0 || trialDays > 30) {
      errors.push('试用天数需为 0-30 的整数')
    }
  }
  if (form.seatQuota !== '' && form.seatQuota !== null && form.seatQuota !== undefined) {
    const seatQuota = Number(form.seatQuota)
    if (!Number.isInteger(seatQuota) || seatQuota <= 0) {
      errors.push('席位数需为正整数')
    }
  }
  return errors
}

// 只输出 04 §2.1.1 定义的字段
export function buildProvisionRequest(form) {
  const request = {
    tenantCode: String(form.tenantCode || '').trim(),
    tenantName: String(form.tenantName || '').trim(),
    industryCode: form.industryCode,
    planCode: form.planCode,
    suiteCodes: [...(form.suiteCodes || [])],
    isolationLevel: Number(form.isolationLevel ?? 0),
    admin: {
      username: String(form.admin?.username || '').trim(),
      displayName: String(form.admin?.displayName || '').trim()
    },
    sampleData: Boolean(form.sampleData),
    options: {
      timezone: form.timezone || 'Asia/Shanghai',
      currency: form.currency || 'CNY',
      locale: form.locale || 'zh-CN'
    }
  }
  if (form.planVersion) {
    request.planVersion = Number(form.planVersion)
  }
  if (form.seatQuota !== '' && form.seatQuota !== null && form.seatQuota !== undefined) {
    request.seatQuota = Number(form.seatQuota)
  }
  if (form.trialDays !== '' && form.trialDays !== null && form.trialDays !== undefined) {
    request.trialDays = Number(form.trialDays)
  }
  const admin = form.admin || {}
  if (String(admin.mobile || '').trim()) {
    request.admin.mobile = String(admin.mobile).trim()
  }
  if (String(admin.email || '').trim()) {
    request.admin.email = String(admin.email).trim()
  }
  if (request.sampleData) {
    // 04 §2.1.1：sampleData=true 需 confirmSampleData=true
    request.confirmSampleData = Boolean(form.confirmSampleData)
  }
  return request
}

export const STEP_STATUS_LABELS = {
  PENDING: '待执行',
  RUNNING: '执行中',
  DONE: '已完成',
  FAILED: '失败',
  SKIPPED: '已跳过'
}
