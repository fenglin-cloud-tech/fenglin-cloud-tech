import { describe, expect, it } from 'vitest'
import { render, screen } from '@testing-library/vue'
import StockMovementView from './StockMovementView.vue'
import { createPermissionSet } from '../../permissions'
import { SCM_PERMISSIONS } from '../../constants'

const stock = {
  items: [
    {
      id: 'st_001',
      materialId: 'mat_001',
      materialCode: 'RM-STEEL-001',
      materialName: '冷轧钢板',
      spec: 'SPCC 1.5mm',
      unit: '张',
      warehouseId: 'wh_001',
      warehouseName: '上海原料仓',
      locationCode: 'A-01-01',
      onHand: 426,
      reserved: 86,
      available: 340,
      safetyStock: 320,
      movingAvgCost: 281.42,
      stockValue: 119884.92,
      stockStatus: 'NORMAL'
    },
    {
      id: 'st_003',
      materialId: 'mat_003',
      materialCode: 'PT-MOTOR-010',
      materialName: '伺服电机',
      spec: '750W',
      unit: '台',
      warehouseId: 'wh_002',
      warehouseName: '苏州电子仓',
      locationCode: 'E-01-01',
      onHand: 38,
      reserved: 12,
      available: 26,
      safetyStock: 60,
      movingAvgCost: 1662.4,
      stockValue: 63171.2,
      stockStatus: 'BELOW_SAFETY'
    }
  ],
  total: 2,
  page: 1,
  size: 20,
  loading: false,
  error: '',
  summary: { materialKinds: 2, onHand: 464, reserved: 98, stockValue: 183056.12, belowSafety: 1 }
}

const movements = {
  items: [
    {
      id: 'mv_001',
      no: 'MV-20261218-001',
      type: 'INBOUND',
      date: '2026-12-18',
      warehouseName: '上海原料仓',
      materialCode: 'RM-STEEL-001',
      materialName: '冷轧钢板',
      quantity: 100,
      unit: '张',
      unitCost: 280,
      amount: 28000,
      operator: '徐建国',
      sourceNo: 'PO-2026-0088'
    }
  ],
  total: 1,
  page: 1,
  size: 20,
  loading: false,
  error: ''
}

const warehouses = [{ id: 'wh_001', name: '上海原料仓' }, { id: 'wh_002', name: '苏州电子仓' }]
const materials = [{ id: 'mat_001', code: 'RM-STEEL-001', name: '冷轧钢板', standardCost: 286 }]

function renderView(permissionSet) {
  return render(StockMovementView, {
    props: {
      stock,
      movements,
      warehouses,
      materials,
      permissionSet,
      permissionNotes: [{ permission: 'scm:inventory:write', label: '库存调拨' }]
    }
  })
}

describe('StockMovementView 库存与流水', () => {
  it('展示库存数量、移动加权平均成本与安全库存状态', () => {
    renderView(createPermissionSet([SCM_PERMISSIONS.INVENTORY_READ]))
    expect(screen.getAllByText('冷轧钢板').length).toBeGreaterThan(0)
    expect(screen.getByText('¥281.42')).toBeInTheDocument()
    expect(screen.getByText('¥1,662.40')).toBeInTheDocument()
    expect(screen.getAllByText('低于安全库存').length).toBeGreaterThan(0)
    expect(screen.getByText('MV-20261218-001')).toBeInTheDocument()
  })

  it('只读角色隐藏出入库与调拨入口并说明权限点', () => {
    renderView(createPermissionSet([SCM_PERMISSIONS.INVENTORY_READ]))
    expect(screen.queryByRole('button', { name: '入库' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: '库存调拨' })).not.toBeInTheDocument()
    expect(screen.getByText('库存作业已按权限收起')).toBeInTheDocument()
    expect(screen.getByText('库存调拨')).toBeInTheDocument()
  })

  it('具备库存写权限时开放入库、出库与调拨（后端统一使用 scm:inventory:write）', () => {
    renderView(createPermissionSet([
      SCM_PERMISSIONS.INVENTORY_READ,
      SCM_PERMISSIONS.INVENTORY_WRITE
    ]))
    expect(screen.getByRole('button', { name: '入库' })).toBeEnabled()
    expect(screen.getByRole('button', { name: '出库' })).toBeEnabled()
    expect(screen.getByRole('button', { name: '库存调拨' })).toBeEnabled()
  })
})
