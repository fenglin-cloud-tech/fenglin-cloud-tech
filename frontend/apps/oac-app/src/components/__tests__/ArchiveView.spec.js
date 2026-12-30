import { describe, expect, it } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/vue'
import ArchiveView from '../ArchiveView.vue'

const categories = [
  { id: 'ac_hr', code: 'HR', name: '人力资源档案', volumeCount: 2 },
  { id: 'ac_legal', code: 'LEGAL', name: '法务与合同档案', volumeCount: 1 }
]

const volume = {
  id: 'ar_003',
  code: 'LEGAL·2023·HT-0311',
  title: '云枢平台私有化部署框架协议及补充协议',
  categoryId: 'ac_legal',
  categoryName: '法务与合同档案',
  year: 2023,
  department: '法务部',
  securityLevel: 'SECRET',
  retention: '30Y',
  retentionEndAt: '2027-01-05',
  retentionStatus: 'DUE_SOON',
  daysToExpire: 18,
  status: 'ACTIVE',
  fileCount: 3,
  pageCount: 142,
  size: 7025459,
  custodian: '温故',
  location: 'A 区 12F 机要档案室 · 柜 S-02',
  description: '集团重点客户私有化部署框架协议与补充协议，机密级。',
  keywords: ['私有化', '框架协议'],
  updatedAt: '2026-12-16T15:30:00',
  files: [
    {
      id: 'af_021',
      archiveNo: 'LEGAL·2023·HT-0311-001',
      title: '私有化部署框架协议（签署正本）',
      docDate: '2024-06-01',
      pageCount: 68,
      size: 3145728,
      format: 'PDF',
      securityLevel: 'SECRET',
      status: '原件'
    }
  ],
  versions: [
    { version: 'v1.2', note: '补录第二次补充协议并更新到期日', author: '温故', createdAt: '2026-12-16T15:30:00', current: true }
  ],
  accessLogs: [
    { id: 'al_021', at: '2026-12-16T15:30:00', user: '温故', action: '登记新版本', detail: 'v1.1 → v1.2', ip: '10.20.21.16' }
  ]
}

const borrow = {
  id: 'br_001',
  code: 'JY-2026-0031',
  volumeId: 'ar_003',
  volumeTitle: volume.title,
  fileTitle: '第二次补充协议（交付范围调整）',
  applicant: '林清越',
  department: '产品研发部',
  purpose: '核对私有化部署交付范围',
  borrowType: 'COPY',
  status: 'PENDING',
  submittedAt: '2026-12-17T10:20:00',
  days: 7,
  dueAt: '',
  approver: '',
  comment: ''
}

const filters = {
  keyword: '',
  categoryId: 'ALL',
  retention: 'ALL',
  retentionStatus: 'ALL',
  status: 'ALL'
}

function renderView(overrides = {}) {
  return render(ArchiveView, {
    props: {
      categories,
      items: [volume],
      total: 1,
      filters,
      selected: volume,
      borrows: [borrow],
      canWrite: true,
      canApprove: true,
      ...overrides
    }
  })
}

describe('档案管理', () => {
  it('展示分类、案卷、密级与到期提醒，并切换卷内文件、版本与访问日志', async () => {
    renderView()

    expect(screen.getAllByText('法务与合同档案').length).toBeGreaterThan(0)
    expect(screen.getAllByText('机密').length).toBeGreaterThan(0)
    expect(screen.getAllByText('保管 30年').length).toBeGreaterThan(0)
    expect(screen.getAllByText('18 天后到期').length).toBeGreaterThan(0)
    expect(screen.getByText('临期 30 天内')).toBeInTheDocument()

    await fireEvent.click(screen.getByRole('button', { name: /卷内文件/ }))
    expect(screen.getByText('私有化部署框架协议（签署正本）')).toBeInTheDocument()

    await fireEvent.click(screen.getByRole('button', { name: /^版本/ }))
    expect(screen.getByText('补录第二次补充协议并更新到期日')).toBeInTheDocument()

    await fireEvent.click(screen.getByRole('button', { name: /^访问日志/ }))
    expect(screen.getByText('v1.1 → v1.2')).toBeInTheDocument()
    expect(screen.getByText(/IP 10.20.21.16/)).toBeInTheDocument()
  })

  it('登记新版本需填写变更说明并提交版本动作', async () => {
    const { emitted } = renderView()

    await fireEvent.click(screen.getByRole('button', { name: '登记新版本' }))
    await fireEvent.click(screen.getByRole('button', { name: '确认登记' }))
    expect(screen.getByText('请填写版本变更说明')).toBeInTheDocument()

    await fireEvent.update(screen.getByLabelText('版本变更说明'), '补充第二次补充协议签署页')
    await fireEvent.click(screen.getByRole('button', { name: '确认登记' }))
    expect(emitted()['register-version'][0][0]).toMatchObject({
      id: 'ar_003',
      note: '补充第二次补充协议签署页'
    })
  })

  it('无档案著录权限时隐藏版本登记并说明原因', () => {
    renderView({ canWrite: false })

    expect(screen.queryByRole('button', { name: '登记新版本' })).not.toBeInTheDocument()
    expect(screen.getByText(/缺少 oac:archive:write/)).toBeInTheDocument()
  })

  it('借阅申请校验用途并提交完整申请信息', async () => {
    const { emitted } = renderView()

    await fireEvent.click(screen.getByRole('button', { name: '发起借阅' }))
    await fireEvent.click(screen.getByRole('button', { name: '提交申请' }))
    expect(screen.getByText(/请填写借阅用途/)).toBeInTheDocument()

    await fireEvent.update(screen.getByLabelText('借阅用途'), '核对交付范围与保密条款')
    await fireEvent.update(screen.getByLabelText('借阅天数'), '5')
    await fireEvent.click(screen.getByRole('button', { name: '提交申请' }))

    const payload = emitted()['apply-borrow'][0][0]
    expect(payload).toMatchObject({
      volumeId: 'ar_003',
      borrowType: 'VIEW',
      purpose: '核对交付范围与保密条款',
      days: 5
    })
  })

  it('借阅台账按权限显示审批动作，驳回需填写原因', async () => {
    const { emitted } = renderView()

    await fireEvent.click(screen.getByRole('tab', { name: '借阅台账' }))
    expect(screen.getByText('JY-2026-0031')).toBeInTheDocument()

    await fireEvent.click(screen.getByRole('button', { name: '驳回' }))
    await fireEvent.click(screen.getByRole('button', { name: '确认驳回' }))
    expect(screen.getByText('驳回借阅申请需填写原因')).toBeInTheDocument()

    await fireEvent.update(screen.getByLabelText('审批意见'), '请补充保密承诺')
    await fireEvent.click(screen.getByRole('button', { name: '确认驳回' }))
    expect(emitted()['review-borrow'][0][0]).toMatchObject({
      id: 'br_001',
      approved: false,
      comment: '请补充保密承诺'
    })
  })

  it('无审批权限时隐藏通过/驳回并提示所需权限点', async () => {
    renderView({ canApprove: false })

    await fireEvent.click(screen.getByRole('tab', { name: '借阅台账' }))
    expect(screen.queryByRole('button', { name: '通过' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: '驳回' })).not.toBeInTheDocument()
    expect(screen.getByText(/缺少 oac:archive:borrow/)).toBeInTheDocument()
  })
})
