import { describe, expect, it } from 'vitest'
import { fireEvent, render, screen } from '@testing-library/vue'
import SlaCountdown from './SlaCountdown.vue'

const request = {
  status: 'IN_PROGRESS',
  priority: 'P2',
  reportedAt: '2026-12-19T10:00:00',
  responseDueAt: '2026-12-19T12:00:00',
  resolveDueAt: '2026-12-19T18:00:00',
  resolveMinutes: 480
}

function renderSla(props = {}) {
  return render(SlaCountdown, {
    props: {
      request,
      now: new Date('2026-12-19T12:00:00'),
      ...props
    }
  })
}

describe('SlaCountdown 倒计时组件', () => {
  it('展示 SLA 正常、剩余时间与进度条', () => {
    const { container } = renderSla()
    expect(screen.getByText('SLA 正常')).toBeInTheDocument()
    expect(screen.getByText('6 小时')).toBeInTheDocument()
    expect(container.querySelector('.crm-sla-bar span')).toBeTruthy()
  })

  it('即将超时时展示升级提示与升级按钮', async () => {
    const { emitted } = renderSla({
      now: new Date('2026-12-19T17:15:00'),
      showHint: true,
      canEscalate: true
    })
    expect(screen.getByText('SLA 即将超时')).toBeInTheDocument()
    expect(screen.getByText('45 分')).toBeInTheDocument()
    expect(screen.getByText(/建议提前升级/)).toBeInTheDocument()
    await fireEvent.click(screen.getByRole('button', { name: '升级' }))
    expect(emitted().escalate).toBeTruthy()
  })

  it('已升级工单不再展示升级按钮', () => {
    renderSla({
      now: new Date('2026-12-19T17:15:00'),
      canEscalate: true,
      request: { ...request, escalated: true }
    })
    expect(screen.getByText('已升级')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: '升级' })).toBeNull()
  })

  it('超过解决时限展示已超时文案', () => {
    renderSla({ now: new Date('2026-12-19T19:20:00'), showHint: true })
    expect(screen.getByText('SLA 已超时')).toBeInTheDocument()
    expect(screen.getByText('已超时 1 小时 20 分')).toBeInTheDocument()
  })
})
