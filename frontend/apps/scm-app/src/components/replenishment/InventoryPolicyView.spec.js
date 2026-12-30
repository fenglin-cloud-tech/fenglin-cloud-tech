import { describe, expect, it } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/vue'
import InventoryPolicyView from './InventoryPolicyView.vue'
import { createPermissionSet } from '../../permissions'
import { SCM_PERMISSIONS } from '../../constants'

const policy = {
  id: 'pol_003',
  materialId: 'mat_003',
  materialCode: 'PT-MOTOR-010',
  materialName: '伺服电机',
  unit: '台',
  warehouseName: '苏州电子仓',
  abcClass: 'A',
  policy: 'ROP',
  safetyStock: 60,
  serviceLevel: 0.99,
  leadDays: 21,
  avgDailyDemand: 3.9,
  demandStdDev: 1.6,
  reorderPoint: 96,
  maxStock: 220,
  reviewCycleDays: 7,
  available: 26,
  gap: -70,
  coverageDays: 6.67,
  risk: 'CRITICAL',
  suggestedSafetyStock: 67.4,
  updatedAt: '2026-12-16T06:20:00',
  updatedBy: '孙悦'
}

const summary = { total: 1, critical: 1, high: 0, avgServiceLevel: 0.99, safetyStockValue: 60 }

function renderView(permissionSet) {
  return render(InventoryPolicyView, {
    props: {
      policies: {
        items: [policy],
        total: 1,
        page: 1,
        size: 10,
        loading: false,
        error: '',
        summary,
        filters: { keyword: '', abcClass: 'ALL' }
      },
      permissionSet,
      permissionNotes: permissionSet?.has('scm:replenish:write')
        ? []
        : [{ permission: 'scm:replenish:write', label: '安全库存策略与补货执行' }]
    }
  })
}

describe('InventoryPolicyView 安全库存与服务水平', () => {
  it('渲染策略、风险与覆盖天数', () => {
    renderView(createPermissionSet([SCM_PERMISSIONS.REPLENISH_READ]))
    expect(screen.getByText('PT-MOTOR-010')).toBeInTheDocument()
    expect(screen.getAllByText('低于安全库存').length).toBeGreaterThan(0)
    expect(screen.getAllByText('99.0%').length).toBeGreaterThan(0)
    expect(screen.getByText('6.67 天')).toBeInTheDocument()
    expect(screen.getByText('缺口 -70')).toBeInTheDocument()
  })

  it('缺少策略维护权限时禁用调整入口', () => {
    renderView(createPermissionSet([SCM_PERMISSIONS.REPLENISH_READ]))
    const button = screen.getByRole('button', { name: '调整策略' })
    expect(button).toBeDisabled()
    expect(button.getAttribute('title')).toContain('scm:replenish:write')
    expect(screen.getByText('安全库存与服务水平维护已按权限收起')).toBeInTheDocument()
  })

  it('有权限时打开策略对话框并提交修改', async () => {
    const { emitted } = renderView(createPermissionSet([
      SCM_PERMISSIONS.REPLENISH_READ,
      SCM_PERMISSIONS.REPLENISH_WRITE
    ]))
    await fireEvent.click(screen.getByRole('button', { name: '调整策略' }))
    expect(screen.getByText('调整库存策略 · 伺服电机')).toBeInTheDocument()
    expect(screen.getByText(/建议安全库存/)).toBeInTheDocument()

    await fireEvent.update(screen.getByLabelText('安全库存 (台)'), '80')
    await fireEvent.update(screen.getByLabelText('提前期 (天)'), '25')
    await fireEvent.click(screen.getByRole('button', { name: '保存策略' }))

    expect(emitted().update[0][0].id).toBe('pol_003')
    expect(emitted().update[0][1]).toMatchObject({ safetyStock: 80, leadDays: 25, serviceLevel: 0.99 })
  })

  it('服务水平越界时阻止提交', async () => {
    const { emitted } = renderView(createPermissionSet([
      SCM_PERMISSIONS.REPLENISH_READ,
      SCM_PERMISSIONS.REPLENISH_WRITE
    ]))
    await fireEvent.click(screen.getByRole('button', { name: '调整策略' }))
    const select = screen.getByLabelText('服务水平')
    select.value = '1'
    await fireEvent.change(select)
    await fireEvent.click(screen.getByRole('button', { name: '保存策略' }))
    expect(emitted().update).toBeUndefined()
  })
})
