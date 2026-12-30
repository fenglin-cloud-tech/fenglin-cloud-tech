import { describe, expect, it } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/vue'
import ForecastView from './ForecastView.vue'
import { createPermissionSet } from '../../permissions'
import { SCM_PERMISSIONS } from '../../constants'

const forecast = {
  id: 'fc_003',
  materialId: 'mat_003',
  materialCode: 'PT-MOTOR-010',
  materialName: '伺服电机',
  unit: '台',
  warehouseName: '苏州电子仓',
  abcClass: 'A',
  method: 'LINEAR_REGRESSION',
  accuracy: 0.886,
  accuracyLevel: 'WATCH',
  bias: 0.041,
  trend: 'UP',
  leadDays: 21,
  updatedAt: '2026-12-18T02:00:00',
  historyAvg: 101.83,
  nextQty: 124,
  nextPeriod: '2026-12',
  totalForecast: 372,
  history: [
    { period: '2026-10', qty: 112 },
    { period: '2026-11', qty: 118 }
  ],
  forecast: [
    { period: '2026-12', qty: 124, lower: 96, upper: 152 },
    { period: '2027-01', qty: 116, lower: 84, upper: 148 }
  ]
}

const summary = { total: 1, avgAccuracy: 0.886, belowTarget: 1, good: 0, nextPeriodQty: 124 }

function renderView(permissionSet) {
  return render(ForecastView, {
    props: {
      forecasts: {
        items: [forecast],
        total: 1,
        page: 1,
        size: 10,
        loading: false,
        error: '',
        summary,
        filters: { keyword: '', abcClass: 'ALL' },
        selectedId: 'fc_003'
      },
      permissionSet,
      permissionNotes: permissionSet?.has('scm:replenish:write')
        ? []
        : [{ permission: 'scm:replenish:write', label: '安全库存策略与补货执行' }]
    }
  })
}

describe('ForecastView 需求预测与准确率', () => {
  it('渲染预测曲线、准确率与下期预测量', () => {
    const { container } = renderView(createPermissionSet([SCM_PERMISSIONS.REPLENISH_READ]))
    expect(screen.getByText('伺服电机 · 需求曲线')).toBeInTheDocument()
    expect(screen.getAllByText('88.6%').length).toBeGreaterThan(0)
    expect(screen.getAllByText('124').length).toBeGreaterThan(0)
    expect(container.querySelector('.scm-chart-line.is-history')).not.toBeNull()
    expect(container.querySelector('.scm-chart-line.is-forecast')).not.toBeNull()
    expect(container.querySelectorAll('.scm-chart-dot')).toHaveLength(4)
    expect(screen.getByText((content) => content.includes('区间 96 ~ 152'))).toBeInTheDocument()
  })

  it('点击表格行切换选中物料', async () => {
    const { emitted } = renderView(createPermissionSet([SCM_PERMISSIONS.REPLENISH_READ]))
    await fireEvent.click(screen.getAllByText('伺服电机')[1])
    expect(emitted().select[0]).toEqual(['fc_003'])
  })

  it('准确率偏低时展示关注标记与权限说明', () => {
    renderView(createPermissionSet([SCM_PERMISSIONS.REPLENISH_READ]))
    expect(screen.getByText('关注')).toBeInTheDocument()
    expect(screen.getByText('预测参数与补货动作已按权限收起')).toBeInTheDocument()
  })
})
