import { describe, expect, it, vi } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/vue'
import IssueView from '../audit/IssueView.vue'
import { createPermissionSet } from '../../permissions'
import { GRC_PERMISSIONS } from '../../constants'

const issues = [
  {
    id: 'ai_001',
    issueNo: 'AI-2026-001',
    title: '供应商银行账户变更缺少书面确认',
    source: 'AUDIT',
    sourceLabel: '审计发现',
    severity: 'HIGH',
    severityLabel: '重大',
    department: '财务共享中心',
    owner: '李思',
    dueDate: '2027-01-10',
    status: 'RECTIFYING',
    statusLabel: '整改中',
    progress: 60,
    rectification: '补充确认函并增加双人复核',
    verifier: '陈稽核',
    linkedPlan: 'AP-2026-001'
  }
]

function setup(
  permissions = [
    GRC_PERMISSIONS.AUDIT_READ,
    GRC_PERMISSIONS.AUDIT_WRITE,
    GRC_PERMISSIONS.AUDIT_EXECUTE
  ]
) {
  const permissionSet = createPermissionSet(permissions)
  const client = {
    auditIssues: vi.fn().mockResolvedValue({ items: issues, total: 1, summary: null }),
    rectifyAuditIssue: vi.fn().mockResolvedValue({ ...issues[0], progress: 100, status: 'PENDING_VERIFY' })
  }
  const utils = render(IssueView, {
    props: { permissionSet },
    global: {
      provide: { grc: { client, permissionSet, showToast: vi.fn(), userName: '陈稽核' } }
    }
  })
  return { ...utils, client }
}

describe('审计问题与整改跟踪', () => {
  it('展示问题、整改措施与进度', async () => {
    setup()
    expect(await screen.findByText('供应商银行账户变更缺少书面确认')).toBeInTheDocument()
    expect(screen.getAllByText('整改中').length).toBeGreaterThan(0)
    expect(screen.getByText(/整改措施：补充确认函/)).toBeInTheDocument()
    expect(screen.getByText('60%')).toBeInTheDocument()
  })

  it('有办理权限时可打开整改弹窗并提交进度', async () => {
    const { client } = setup()
    await screen.findByText('供应商银行账户变更缺少书面确认')
    await fireEvent.click(screen.getByRole('button', { name: '更新整改' }))
    expect(screen.getByRole('dialog', { name: '更新整改跟踪' })).toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: '保存整改' }))
    expect(client.rectifyAuditIssue).toHaveBeenCalledWith('ai_001', {
      progress: 60,
      rectification: '补充确认函并增加双人复核'
    })
  })

  it('无办理权限时整改按钮禁用并说明', async () => {
    setup([GRC_PERMISSIONS.AUDIT_READ])
    await screen.findByText('供应商银行账户变更缺少书面确认')
    expect(screen.getByRole('button', { name: '更新整改' })).toBeDisabled()
    expect(screen.getByRole('note')).toBeInTheDocument()
  })
})
