import { describe, expect, it } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/vue'
import SupplierListView from './SupplierListView.vue'
import { createPermissionSet } from '../../permissions'
import { SCM_PERMISSIONS } from '../../constants'

const supplier = {
  id: 'sup_001',
  code: 'SUP-2026-001',
  name: '宁波精工机械有限公司',
  category: 'MACHINING',
  grade: 'A',
  status: 'ACTIVE',
  contactName: '陈立群',
  contactPhone: '138-5741-2290',
  buyer: '周明',
  performanceScore: 92.4,
  performanceLevel: 'A',
  performancePeriod: '2026-Q4',
  onTimeRate: 0.972,
  orderCount: 46,
  amountYtd: 8620000,
  pendingQualifications: 1,
  updatedAt: '2026-12-12T08:00:00',
  tags: []
}

const pending = {
  ...supplier,
  id: 'sup_007',
  code: 'SUP-2026-007',
  name: '常州瑞达紧固件有限公司',
  status: 'PENDING_REVIEW',
  grade: 'C',
  performanceScore: 0,
  performanceLevel: '',
  pendingQualifications: 0
}

const summary = {
  total: 2,
  active: 1,
  pendingReview: 1,
  frozen: 0,
  blacklist: 0,
  amountYtd: 8620000
}

function renderList(permissionSet) {
  return render(SupplierListView, {
    props: {
      items: [supplier, pending],
      total: 2,
      page: 1,
      size: 10,
      loading: false,
      error: '',
      filters: { keyword: '', status: 'ALL', category: 'ALL', grade: 'ALL' },
      summary,
      permissionSet,
      permissionNotes: permissionSet.has(SCM_PERMISSIONS.SUPPLIER_WRITE)
        ? []
        : [{ permission: SCM_PERMISSIONS.SUPPLIER_WRITE, label: '维护供应商档案' }]
    }
  })
}

describe('SupplierListView 供应商列表', () => {
  it('渲染供应商档案与绩效信息，并向父组件发出查看事件', async () => {
    const { emitted } = renderList(createPermissionSet([
      SCM_PERMISSIONS.SUPPLIER_READ,
      SCM_PERMISSIONS.SUPPLIER_WRITE
    ]))
    expect(screen.getByText('宁波精工机械有限公司')).toBeInTheDocument()
    expect(screen.getByText('SUP-2026-001')).toBeInTheDocument()
    expect(screen.getByText('92.4')).toBeInTheDocument()
    expect(screen.getByText('1 项资质临期或过期')).toBeInTheDocument()

    await fireEvent.click(screen.getByText('宁波精工机械有限公司'))
    expect(emitted().view[0]).toEqual(['sup_001'])
  })

  it('缺少供应商维护权限时禁用新建并说明权限点', () => {
    renderList(createPermissionSet([SCM_PERMISSIONS.SUPPLIER_READ]))
    const createButton = screen.getByRole('button', { name: '新建供应商' })
    expect(createButton).toBeDisabled()
    expect(createButton.getAttribute('title')).toContain('scm:supplier:write')
    expect(screen.getByText('供应商写操作已按权限收起')).toBeInTheDocument()
    expect(screen.getByText('维护供应商档案')).toBeInTheDocument()
  })

  it('查询条件变化时提交筛选参数', async () => {
    const { emitted } = renderList(createPermissionSet([
      SCM_PERMISSIONS.SUPPLIER_READ,
      SCM_PERMISSIONS.SUPPLIER_WRITE
    ]))
    await fireEvent.update(screen.getByLabelText('搜索供应商'), '华芯')
    await fireEvent.update(screen.getByLabelText('供应商状态'), 'ACTIVE')
    await fireEvent.click(screen.getByRole('button', { name: '查询' }))
    expect(emitted().search[0][0]).toMatchObject({ keyword: '华芯', status: 'ACTIVE' })
  })

  it('待准入供应商显示审核按钮并触发审核事件', async () => {
    const { emitted } = renderList(createPermissionSet([
      SCM_PERMISSIONS.SUPPLIER_READ,
      SCM_PERMISSIONS.SUPPLIER_REVIEW
    ]))
    const approveButtons = screen.getAllByRole('button', { name: '准入审核' })
    expect(approveButtons).toHaveLength(1)
    expect(approveButtons[0]).toBeEnabled()
    await fireEvent.click(approveButtons[0])
    expect(emitted().review[0][0].id).toBe('sup_007')
  })
})
